package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

public final class PreloaderEventSourceTest {
    @Test
    public void deliversThroughControllerAndCleansUp() {
        FakeBackend backend = new FakeBackend();
        final List<String> messages = new ArrayList<>();
        ModPeEventSourceController controller = controller(source(backend), messages);

        assertFalse(controller.start().hasErrors());
        backend.sinks.get("modTick").event();
        assertEquals(1, controller.drain(8).processed);
        assertEquals(Arrays.asList("tick"), messages);

        controller.stop();
        assertEquals(Arrays.asList("leaveGame", "modTick", "newLevel"), backend.removed);
    }


    @Test
    public void reentrantCallbacksDuringRegistrationAreDropped() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.emitDuringRegister = "leaveGame";
        PreloaderEventSource source = source(backend);
        Recorder recorder = new Recorder();

        source.start(recorder);

        // Registration callback must not enter the runtime before all callbacks
        // have been registered and the source session has been committed.
        assertTrue(recorder.events.isEmpty());
        backend.sinks.get("leaveGame").event();
        assertEquals(1, recorder.events.size());
        assertEquals("leaveGame", recorder.events.get(0).getCallback());
        source.stop();
    }

    @Test
    public void partialRegistrationRollsBackInReverse() {
        FakeBackend backend = new FakeBackend();
        backend.failRegister = "leaveGame";
        PreloaderEventSource source = source(backend);
        Recorder recorder = new Recorder();
        try {
            source.start(recorder);
            fail("Registration must fail");
        } catch (Exception expected) {
            assertEquals("register leaveGame", expected.getMessage());
        }
        assertEquals(Arrays.asList("modTick", "newLevel"), backend.removed);
        assertFalse(source.isRunning());
        backend.sinks.get("newLevel").event();
        assertTrue(recorder.events.isEmpty());
    }

    @Test
    public void controllerReportsFailedStart() {
        FakeBackend backend = new FakeBackend();
        backend.failRegister = "modTick";
        ModPeEventSourceController controller =
                controller(source(backend), new ArrayList<String>());

        assertTrue(controller.start().hasErrors());
        assertFalse(controller.isStarted());
        assertEquals(Arrays.asList("newLevel"), backend.removed);
    }

    @Test
    public void failedRollbackIsReportedAndRetriedByStop() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.failRegister = "leaveGame";
        backend.failUnregister = "newLevel";
        PreloaderEventSource source = source(backend);
        try {
            source.start(new Recorder());
            fail("Registration must fail");
        } catch (Exception expected) {
            assertEquals(1, expected.getSuppressed().length);
        }
        backend.failRegister = null;
        try {
            source.start(new Recorder());
            fail("Leftover registration must block restart");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("cleanup"));
        }
        backend.failUnregister = null;
        source.stop();
        source.start(new Recorder());
        assertTrue(source.isRunning());
        source.stop();
    }

    @Test
    public void stopAttemptsEveryRemovalThenReportsFailure() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.failUnregister = "modTick";
        PreloaderEventSource source = source(backend);
        Recorder recorder = new Recorder();
        source.start(recorder);
        try {
            source.stop();
            fail("Cleanup failure must be reported");
        } catch (IllegalStateException expected) {
            assertEquals(1, expected.getSuppressed().length);
        }
        assertEquals(Arrays.asList("leaveGame", "newLevel"), backend.removed);
        backend.sinks.get("modTick").event();
        assertTrue(recorder.events.isEmpty());
        backend.failUnregister = null;
        source.stop();
        source.stop();
        assertEquals(3, backend.removed.size());
    }

    @Test
    public void oldSinksStayDeadAfterRestart() throws Exception {
        FakeBackend backend = new FakeBackend();
        PreloaderEventSource source = source(backend);
        Recorder first = new Recorder();
        source.start(first);
        PreloaderEventSource.Sink stale = backend.sinks.get("modTick");
        source.stop();
        Recorder second = new Recorder();
        source.start(second);
        stale.event();
        stale.error("late");
        assertTrue(first.events.isEmpty());
        assertTrue(second.events.isEmpty());
        assertTrue(second.errors.isEmpty());
        source.stop();
    }

    @Test
    public void badArgumentsAndListenerFailuresDoNotEscape() throws Exception {
        FakeBackend backend = new FakeBackend();
        PreloaderEventSource source = source(backend);
        Recorder recorder = new Recorder();
        source.start(recorder);
        backend.sinks.get("modTick").event(new Object());
        recorder.throwOnEvent = true;
        backend.sinks.get("modTick").event();
        assertEquals(2, recorder.errors.size());
        assertTrue(source.isRunning());
        source.stop();
    }

    @Test
    public void stopWaitsForInFlightDelivery() throws Exception {
        FakeBackend backend = new FakeBackend();
        final PreloaderEventSource source = source(backend);
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        source.start(new ModPeEventSource.Listener() {
            @Override public void onEvent(ModPeEvent event) {
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                }
            }
            @Override public void onError(String message) { }
        });
        final PreloaderEventSource.Sink sink = backend.sinks.get("modTick");
        Thread delivery = new Thread(new Runnable() {
            @Override public void run() { sink.event(); }
        });
        delivery.start();
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        Thread stopper = new Thread(new Runnable() {
            @Override public void run() { source.stop(); }
        });
        stopper.start();
        stopper.join(100);
        assertTrue(stopper.isAlive());
        release.countDown();
        stopper.join(5000);
        delivery.join(5000);
        assertFalse(stopper.isAlive());
        assertFalse(source.isRunning());
    }

    private static PreloaderEventSource source(FakeBackend backend) {
        return new PreloaderEventSource(backend, "newLevel", "modTick", "leaveGame");
    }

    private static ModPeEventSourceController controller(
            PreloaderEventSource source, final List<String> messages) {
        ModPeScriptSource scripts = new ModPeScriptSource() {
            @Override public List<ScriptDescriptor> listScripts() {
                return Arrays.asList(new ScriptDescriptor(
                        "tick.js", new File("tick.js"), true));
            }
            @Override public String readSource(String id) throws IOException {
                return "function modTick(){clientMessage('tick');}";
            }
        };
        ModPeApi.Host host = new ModPeApi.Host() {
            @Override public void clientMessage(String message) { messages.add(message); }
            @Override public double getPlayerX() { return Double.NaN; }
            @Override public double getPlayerY() { return Double.NaN; }
            @Override public double getPlayerZ() { return Double.NaN; }
            @Override public int getTile(int x, int y, int z) { return 0; }
            @Override public boolean setTile(int x, int y, int z, int id, int data) {
                return false;
            }
        };
        return new ModPeEventSourceController(source,
                new ModPeRuntimeEventBridge(new ModPeRuntimeController(scripts, host)));
    }

    private static final class FakeBackend implements PreloaderEventSource.Backend {
        final Map<String, PreloaderEventSource.Sink> sinks = new HashMap<>();
        final List<String> removed = new ArrayList<>();
        String failRegister;
        String failUnregister;
        String emitDuringRegister;

        @Override
        public PreloaderEventSource.Registration register(
                final String callback, PreloaderEventSource.Sink sink) throws Exception {
            if (callback.equals(failRegister)) throw new IOException("register " + callback);
            sinks.put(callback, sink);
            if (callback.equals(emitDuringRegister)) sink.event();
            return new PreloaderEventSource.Registration() {
                @Override public void unregister() throws Exception {
                    if (callback.equals(failUnregister)) {
                        throw new IOException("unregister " + callback);
                    }
                    removed.add(callback);
                }
            };
        }
    }

    private static final class Recorder implements ModPeEventSource.Listener {
        final List<ModPeEvent> events = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        boolean throwOnEvent;

        @Override public void onEvent(ModPeEvent event) {
            if (throwOnEvent) throw new IllegalStateException("listener failed");
            events.add(event);
        }

        @Override public void onError(String message) { errors.add(message); }
    }
}