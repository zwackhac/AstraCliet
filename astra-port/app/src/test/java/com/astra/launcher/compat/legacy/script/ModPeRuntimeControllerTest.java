package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public final class ModPeRuntimeControllerTest {
    @Test
    public void startsEnabledScriptsAndDispatchesLifecycleCallbacks() {
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController controller = new ModPeRuntimeController(
                new FakeSource(), host);

        ModPeRuntimeController.StartReport start = controller.startEnabledScripts();

        assertEquals(2, start.loaded);
        assertEquals(2, start.newLevelCallbacks);
        assertFalse(start.hasErrors());
        assertEquals(2, controller.loadedScriptCount());

        ModPeScriptManager.DispatchReport tick = controller.dispatch("modTick");
        assertEquals(2, tick.invoked);
        assertEquals(0, tick.failed);
        assertTrue(host.messages.contains("one tick"));
        assertTrue(host.messages.contains("two tick"));
    }

    @Test
    public void reportsLoadFailuresAndKeepsHealthyScriptsRunning() {
        FakeSource source = new FakeSource() {
            @Override public List<ScriptDescriptor> listScripts() {
                return Arrays.asList(
                        new ScriptDescriptor("broken.js", new File("broken.js"), true),
                        new ScriptDescriptor("one.js", new File("one.js"), true));
            }

            @Override public String readSource(String id) throws IOException {
                if ("broken.js".equals(id)) return "var broken = ;";
                return super.readSource(id);
            }
        };
        ModPeRuntimeController controller = new ModPeRuntimeController(source, new RecordingHost());

        ModPeRuntimeController.StartReport report = controller.startEnabledScripts();

        assertEquals(1, report.loaded);
        assertTrue(report.hasErrors());
        assertTrue(report.errors.get(0).contains("broken.js"));
        assertEquals(1, controller.loadedScriptCount());
    }

    @Test
    public void stopDispatchesLeaveGameAndCannotRestart() {
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController controller = new ModPeRuntimeController(new FakeSource(), host);
        controller.startEnabledScripts();

        ModPeScriptManager.DispatchReport stop = controller.stop();

        assertEquals(2, stop.invoked);
        assertEquals(0, stop.failed);
        assertTrue(host.messages.contains("one leave"));
        assertTrue(host.messages.contains("two leave"));
        assertEquals(0, controller.loadedScriptCount());
        try {
            controller.startEnabledScripts();
            fail("Closed runtime must not restart");
        } catch (IllegalStateException expected) {
            assertEquals("Runtime is closed", expected.getMessage());
        }
    }

    @Test
    public void startupReportCapsErrorsFromLargeBrokenLibrary() {
        ModPeScriptSource source = new ModPeScriptSource() {
            @Override public List<ScriptDescriptor> listScripts() {
                List<ScriptDescriptor> result = new ArrayList<>();
                for (int i = 0; i < 150; i++) {
                    result.add(new ScriptDescriptor("broken-" + i + ".js",
                            new File("broken-" + i + ".js"), true));
                }
                return result;
            }
            @Override public String readSource(String id) throws IOException {
                throw new IOException(new String(new char[700]).replace('\\0', 'x'));
            }
        };
        ModPeRuntimeController controller = new ModPeRuntimeController(source, new RecordingHost());
        ModPeRuntimeController.StartReport report = controller.startEnabledScripts();
        assertEquals(0, report.loaded);
        assertEquals(100, report.errors.size());
        assertEquals(512, report.errors.get(0).length());
        assertTrue(report.errors.get(0).endsWith("…"));
        controller.stop();
    }

    private static class FakeSource implements ModPeScriptSource {
        @Override public List<ScriptDescriptor> listScripts() {
            return Arrays.asList(
                    new ScriptDescriptor("one.js", new File("one.js"), true),
                    new ScriptDescriptor("two.js", new File("two.js"), true),
                    new ScriptDescriptor("disabled.js", new File("disabled.js"), false));
        }
        @Override public String readSource(String id) throws IOException {
            if ("one.js".equals(id)) return
                    "function newLevel(){clientMessage('one start');}"
                    + " function modTick(){clientMessage('one tick');}"
                    + " function leaveGame(){clientMessage('one leave');}";
            if ("two.js".equals(id)) return
                    "function newLevel(){clientMessage('two start');}"
                    + " function modTick(){clientMessage('two tick');}"
                    + " function leaveGame(){clientMessage('two leave');}";
            throw new IOException("missing");
        }
    }

    private static final class RecordingHost implements ModPeApi.Host {
        final List<String> messages = new ArrayList<>();
        @Override public void clientMessage(String message) { messages.add(message); }
        @Override public double getPlayerX() { return Double.NaN; }
        @Override public double getPlayerY() { return Double.NaN; }
        @Override public double getPlayerZ() { return Double.NaN; }
        @Override public int getTile(int x, int y, int z) { return 0; }
        @Override public boolean setTile(int x, int y, int z, int id, int data) { return false; }
    }
}
