package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public final class ModPeRuntimeEventBridgeTest {
    @Test
    public void lifecycleStartsPostsDrainsAndStops() {
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController runtime = new ModPeRuntimeController(new Source(), host);
        ModPeRuntimeEventBridge bridge = new ModPeRuntimeEventBridge(runtime, 4);

        assertFalse(bridge.post(new ModPeEvent("procCmd", "before")));
        bridge.start();
        assertTrue(bridge.post(new ModPeEvent("procCmd", "hello")));
        assertEquals(1, bridge.pendingCount());

        ModPeEventQueue.DrainReport report = bridge.drain(4);
        assertEquals(1, report.processed);
        assertEquals(Arrays.asList("hello"), host.messages);

        bridge.stop();
        assertTrue(bridge.isStopped());
        assertFalse(bridge.post(new ModPeEvent("procCmd", "after")));
        assertEquals(0, bridge.pendingCount());
    }

    @Test
    public void stopDiscardsPendingEventsAndIsIdempotent() {
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController runtime = new ModPeRuntimeController(new Source(), host);
        ModPeRuntimeEventBridge bridge = new ModPeRuntimeEventBridge(runtime);
        bridge.start();
        assertTrue(bridge.post(new ModPeEvent("procCmd", "must-not-run")));
        bridge.stop();
        assertTrue(host.messages.isEmpty());
        assertEquals(0, bridge.pendingCount());
        assertEquals(0, bridge.stop().invoked);
    }

    @Test
    public void rejectsRestartAfterStop() {
        ModPeRuntimeEventBridge bridge = new ModPeRuntimeEventBridge(
                new ModPeRuntimeController(new Source(), new RecordingHost()));
        bridge.start();
        bridge.stop();
        try {
            bridge.start();
            fail("Stopped bridge must not restart");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("stopped"));
        }
    }

    private static final class Source implements ModPeScriptSource {
        @Override public List<ScriptDescriptor> listScripts() {
            return Arrays.asList(new ScriptDescriptor("bridge.js", new File("bridge.js"), true));
        }
        @Override public String readSource(String id) throws IOException {
            return "function procCmd(value){clientMessage(value);}";
        }
    }

    private static final class RecordingHost implements ModPeApi.Host {
        final java.util.List<String> messages = new java.util.ArrayList<>();
        @Override public void clientMessage(String value) { messages.add(value); }
        @Override public double getPlayerX() { return Double.NaN; }
        @Override public double getPlayerY() { return Double.NaN; }
        @Override public double getPlayerZ() { return Double.NaN; }
        @Override public int getTile(int x, int y, int z) { return 0; }
        @Override public boolean setTile(int x, int y, int z, int id, int data) { return false; }
    }
}
