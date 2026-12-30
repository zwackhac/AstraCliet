package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public final class ModPeEventDispatcherTest {
    @Test
    public void validatesAndCopiesEventArguments() {
        Object[] supplied = new Object[] {"hello", 7, true};
        ModPeEvent event = new ModPeEvent("procCmd", supplied);
        supplied[0] = "changed";
        Object[] returned = event.getArguments();
        assertEquals("hello", returned[0]);
        returned[1] = 99;
        assertEquals(7, event.getArguments()[1]);
    }

    @Test
    public void rejectsUnknownCallbackAndUnsafeArguments() {
        try {
            new ModPeEvent("notARealCallback");
            fail("Unknown callback must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Unsupported"));
        }
        try {
            new ModPeEvent("modTick", new Object());
            fail("Arbitrary objects must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Event arguments"));
        }
    }

    @Test
    public void rejectsTooManyAndNonFiniteArguments() {
        try {
            new ModPeEvent("procCmd", 1, 2, 3, 4, 5, 6, 7, 8, 9);
            fail("More than eight arguments must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Too many"));
        }

        try {
            new ModPeEvent("modTick", Double.NaN);
            fail("NaN must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Event arguments"));
        }

        try {
            new ModPeEvent("modTick", Float.POSITIVE_INFINITY);
            fail("Infinite values must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Event arguments"));
        }
    }

    @Test
    public void rejectsOversizedStringArguments() {
        char[] chars = new char[16 * 1024 + 1];
        java.util.Arrays.fill(chars, 'x');
        try {
            new ModPeEvent("chatHook", new String(chars));
            fail("Oversized string arguments must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Event arguments"));
        }
    }

    @Test
    public void rejectsExcessiveCombinedStringPayload() {
        char[] chars = new char[12 * 1024];
        java.util.Arrays.fill(chars, 'x');
        String part = new String(chars);
        try {
            new ModPeEvent("chatHook", part, part, part);
            fail("Combined event string payload above 32 KiB must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("payload"));
        }
    }

    @Test
    public void rejectsLongValuesOutsideJavaScriptSafeIntegerRange() {
        long[] invalid = {9_007_199_254_740_992L, -9_007_199_254_740_992L,
                Long.MAX_VALUE, Long.MIN_VALUE};
        for (long value : invalid) {
            try {
                new ModPeEvent("procCmd", value);
                fail("Unsafe JavaScript integer must be rejected: " + value);
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("Event arguments"));
            }
        }
        new ModPeEvent("procCmd", 9_007_199_254_740_991L);
        new ModPeEvent("procCmd", -9_007_199_254_740_991L);
    }

    @Test
    public void dispatchesValidatedEventToLoadedScripts() {
        ModPeScriptSource source = new ModPeScriptSource() {
            @Override public List<ScriptDescriptor> listScripts() {
                return Arrays.asList(new ScriptDescriptor("event.js", new File("event.js"), true));
            }
            @Override public String readSource(String id) throws IOException {
                return "function procCmd(command){clientMessage(command);}";
            }
        };
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController runtime = new ModPeRuntimeController(source, host);
        runtime.startEnabledScripts();
        ModPeEventDispatcher dispatcher = new ModPeEventDispatcher(runtime);

        ModPeScriptManager.DispatchReport report = dispatcher.dispatch(
                new ModPeEvent("procCmd", "status"));

        assertEquals(1, report.invoked);
        assertEquals(0, report.failed);
        assertTrue(host.message.equals("status"));
        runtime.stop();
    }

    @Test
    public void dispatcherDoesNotInvokeScriptsBeforeStartOrAfterStop() {
        ModPeScriptSource source = new ModPeScriptSource() {
            @Override public List<ScriptDescriptor> listScripts() {
                return Arrays.asList(new ScriptDescriptor("event.js", new File("event.js"), true));
            }
            @Override public String readSource(String id) throws IOException {
                return "function modTick(){clientMessage('tick');}";
            }
        };
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController runtime = new ModPeRuntimeController(source, host);
        ModPeEventDispatcher dispatcher = new ModPeEventDispatcher(runtime);

        ModPeScriptManager.DispatchReport beforeStart =
                dispatcher.dispatch(new ModPeEvent("modTick"));
        assertEquals(0, beforeStart.invoked);
        assertEquals(0, beforeStart.failed);
        assertNull(host.message);

        runtime.startEnabledScripts();
        ModPeScriptManager.DispatchReport active =
                dispatcher.dispatch(new ModPeEvent("modTick"));
        assertEquals(1, active.invoked);
        assertEquals("tick", host.message);

        runtime.stop();
        host.message = null;
        ModPeScriptManager.DispatchReport afterStop =
                dispatcher.dispatch(new ModPeEvent("modTick"));
        assertEquals(0, afterStop.invoked);
        assertEquals(0, afterStop.failed);
        assertNull(host.message);
    }

    private static final class RecordingHost implements ModPeApi.Host {
        String message;
        @Override public void clientMessage(String value) { message = value; }
        @Override public double getPlayerX() { return Double.NaN; }
        @Override public double getPlayerY() { return Double.NaN; }
        @Override public double getPlayerZ() { return Double.NaN; }
        @Override public int getTile(int x, int y, int z) { return 0; }
        @Override public boolean setTile(int x, int y, int z, int id, int data) { return false; }
    }
}
