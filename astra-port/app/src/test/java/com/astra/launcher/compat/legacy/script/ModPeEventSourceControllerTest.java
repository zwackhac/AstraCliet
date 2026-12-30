package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public final class ModPeEventSourceControllerTest {
    @Test
    public void startsSourceQueuesEventsAndDrainsOnHostThread() {
        RecordingHost host = new RecordingHost();
        FakeEventSource source = new FakeEventSource();
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(host));

        ModPeEventSourceController.StartReport start = controller.start();

        assertFalse(start.hasErrors());
        assertTrue(controller.isStarted());
        source.emit(new ModPeEvent("procCmd", "from-game"));
        assertEquals(1, controller.drain(8).processed);
        assertEquals(Arrays.asList("from-game"), host.messages);

        controller.stop();
        assertFalse(source.isRunning());
        assertFalse(controller.isStarted());
    }

    @Test
    public void lateEventAfterStopIsRejectedAndNeverRunsScript() {
        RecordingHost host = new RecordingHost();
        FakeEventSource source = new FakeEventSource();
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(host));
        controller.start();

        controller.stop();
        source.emit(new ModPeEvent("procCmd", "too-late"));

        assertTrue(host.messages.isEmpty());
        assertEquals(0, controller.drain(8).processed);
        assertFalse(controller.isStarted());
    }

    @Test
    public void eventEmittedDuringSourceStartIsQueuedUntilDrain() {
        RecordingHost host = new RecordingHost();
        FakeEventSource source = new FakeEventSource();
        source.eventOnStart = new ModPeEvent("procCmd", "startup-event");
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(host));

        ModPeEventSourceController.StartReport report = controller.start();

        assertFalse(report.hasErrors());
        assertTrue(host.messages.isEmpty());
        assertEquals(1, controller.drain(8).processed);
        assertEquals(Arrays.asList("startup-event"), host.messages);
        controller.stop();
    }

    @Test
    public void failedSourceStartStopsSourceAndRuntimeBridge() {
        FakeEventSource source = new FakeEventSource();
        source.failStart = true;
        source.failAfterRegister = true;
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(new RecordingHost()));

        ModPeEventSourceController.StartReport report = controller.start();

        assertTrue(report.hasErrors());
        assertTrue(report.errors.get(0).contains("Event source start failed"));
        assertFalse(source.isRunning());
        assertFalse(controller.isStarted());
        assertTrue(controller.getSourceErrors().isEmpty());
        try {
            controller.start();
            fail("Controller must not restart after failed startup");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("stopped"));
        }
    }

    @Test
    public void sourceErrorsAreRecordedAndReturnedAsSnapshot() {
        FakeEventSource source = new FakeEventSource();
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(new RecordingHost()));
        controller.start();

        source.fail("native adapter unavailable");

        assertEquals(1, controller.getSourceErrors().size());
        assertEquals("native adapter unavailable", controller.getSourceErrors().get(0));
        controller.stop();
    }

    @Test
    public void sourceDiagnosticsAreBoundedAndLongMessagesAreTruncated() {
        FakeEventSource source = new FakeEventSource();
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(new RecordingHost()));
        controller.start();

        for (int i = 0; i < 105; i++) {
            source.fail("error-" + i);
        }
        source.fail(new String(new char[600]).replace('\0', 'x'));

        List<String> errors = controller.getSourceErrors();
        assertEquals(100, errors.size());
        assertEquals("error-6", errors.get(0));
        assertEquals(512, errors.get(99).length());
        assertTrue(errors.get(99).endsWith("…"));
        controller.stop();
    }

    @Test
    public void startReportDefensivelyBoundsSuppliedDiagnostics() {
        java.util.List<String> errors = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) errors.add(new String(new char[600]).replace('\\0', 'x'));
        ModPeRuntimeController.StartReport runtime = new ModPeRuntimeController.StartReport(
                0, 0, java.util.Collections.<String>emptyList());
        ModPeEventSourceController.StartReport report =
                new ModPeEventSourceController.StartReport(runtime, errors);
        assertEquals(100, report.errors.size());
        assertEquals(512, report.errors.get(0).length());
        assertTrue(report.errors.get(0).endsWith("…"));
    }

    @Test
    public void nullEventIsRejectedAndRecordedAsSourceError() {
        FakeEventSource source = new FakeEventSource();
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(new RecordingHost()));
        controller.start();

        source.emit(null);

        assertEquals(1, controller.getSourceErrors().size());
        assertEquals("Event source delivered a null event",
                controller.getSourceErrors().get(0));
        assertEquals(0, controller.drain(8).processed);
        controller.stop();
    }

    @Test
    public void sourceThatDoesNotEnterRunningStateIsCleanedUp() {
        FakeEventSource source = new FakeEventSource();
        source.startWithoutRunning = true;
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(new RecordingHost()));

        ModPeEventSourceController.StartReport report = controller.start();

        assertTrue(report.hasErrors());
        assertTrue(report.errors.get(0).contains(
                "Event source did not enter running state"));
        assertFalse(source.isRunning());
        assertFalse(controller.isStarted());
        try {
            controller.start();
            fail("Controller must not restart after failed startup");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("stopped"));
        }
    }

    @Test
    public void stopCanJoinCallbackThreadWithoutControllerLockDeadlock() {
        JoiningStopEventSource source = new JoiningStopEventSource();
        ModPeEventSourceController controller = new ModPeEventSourceController(
                source, bridge(new RecordingHost()));
        controller.start();

        controller.stop();

        assertTrue(source.callbackFinished);
        assertEquals(Arrays.asList("stop callback completed"),
                controller.getSourceErrors());
    }

    private static ModPeRuntimeEventBridge bridge(RecordingHost host) {
        return new ModPeRuntimeEventBridge(new ModPeRuntimeController(
                new ScriptSource(), host));
    }

    private static final class JoiningStopEventSource implements ModPeEventSource {
        private Listener listener;
        private boolean running;
        volatile boolean callbackFinished;

        @Override public void start(Listener listener) {
            this.listener = listener;
            running = true;
        }

        @Override public void stop() {
            running = false;
            Thread callback = new Thread(new Runnable() {
                @Override public void run() {
                    listener.onError("stop callback completed");
                    callbackFinished = true;
                }
            });
            callback.start();
            try {
                callback.join(1000L);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(error);
            }
            if (callback.isAlive()) {
                throw new IllegalStateException("Callback thread was blocked during stop");
            }
        }

        @Override public boolean isRunning() { return running; }
    }

    private static final class FakeEventSource implements ModPeEventSource {
        private Listener listener;
        private boolean running;
        boolean failStart;
        boolean failAfterRegister;
        boolean startWithoutRunning;
        ModPeEvent eventOnStart;

        @Override public void start(Listener listener) throws Exception {
            if (failStart && !failAfterRegister) {
                throw new IOException("simulated start failure");
            }
            this.listener = listener;
            running = !startWithoutRunning;
            if (eventOnStart != null) listener.onEvent(eventOnStart);
            if (failStart) throw new IOException("simulated partial registration failure");
        }

        @Override public void stop() { running = false; }
        @Override public boolean isRunning() { return running; }

        void emit(ModPeEvent event) {
            assertNotNull(listener);
            listener.onEvent(event);
        }

        void fail(String message) {
            assertNotNull(listener);
            listener.onError(message);
        }
    }

    private static final class ScriptSource implements ModPeScriptSource {
        @Override public List<ScriptDescriptor> listScripts() {
            return Arrays.asList(new ScriptDescriptor(
                    "test.js", new File("test.js"), true));
        }

        @Override public String readSource(String id) throws IOException {
            return "function procCmd(value){clientMessage(value);}";
        }
    }

    private static final class RecordingHost implements ModPeApi.Host {
        final java.util.List<String> messages = new java.util.ArrayList<>();
        @Override public void clientMessage(String message) { messages.add(message); }
        @Override public double getPlayerX() { return Double.NaN; }
        @Override public double getPlayerY() { return Double.NaN; }
        @Override public double getPlayerZ() { return Double.NaN; }
        @Override public int getTile(int x, int y, int z) { return 0; }
        @Override public boolean setTile(int x, int y, int z, int id, int data) { return false; }
    }
}
