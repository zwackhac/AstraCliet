package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public final class ModPeEventQueueTest {
    @Test
    public void drainsEventsInOrderAndHonorsBatchLimit() {
        RecordingHost host = new RecordingHost();
        ModPeRuntimeController runtime = new ModPeRuntimeController(new Source(), host);
        runtime.startEnabledScripts();
        ModPeEventQueue queue = new ModPeEventQueue(new ModPeEventDispatcher(runtime), 3);
        assertTrue(queue.enqueue(new ModPeEvent("procCmd", "one")));
        assertTrue(queue.enqueue(new ModPeEvent("procCmd", "two")));
        assertTrue(queue.enqueue(new ModPeEvent("procCmd", "three")));

        ModPeEventQueue.DrainReport first = queue.drain(2);
        assertEquals(2, first.processed);
        assertEquals(2, first.invoked);
        assertEquals(1, first.remaining);
        assertEquals(Arrays.asList("one", "two"), host.messages);

        ModPeEventQueue.DrainReport second = queue.drain(2);
        assertEquals(1, second.processed);
        assertEquals(0, second.remaining);
        assertEquals(Arrays.asList("one", "two", "three"), host.messages);
        runtime.stop();
    }

    @Test
    public void rejectsOverflowAndDoesNotOverwriteQueuedEvents() {
        ModPeRuntimeController runtime = new ModPeRuntimeController(new Source(), new RecordingHost());
        runtime.startEnabledScripts();
        ModPeEventQueue queue = new ModPeEventQueue(new ModPeEventDispatcher(runtime), 1);
        assertTrue(queue.enqueue(new ModPeEvent("procCmd", "kept")));
        assertFalse(queue.enqueue(new ModPeEvent("procCmd", "rejected")));
        assertEquals(1, queue.size());
        runtime.stop();
    }

    @Test
    public void closeClearsQueueAndRejectsFutureEvents() {
        ModPeRuntimeController runtime = new ModPeRuntimeController(new Source(), new RecordingHost());
        runtime.startEnabledScripts();
        ModPeEventQueue queue = new ModPeEventQueue(new ModPeEventDispatcher(runtime));
        assertTrue(queue.enqueue(new ModPeEvent("modTick")));
        queue.close();
        assertEquals(0, queue.size());
        assertFalse(queue.enqueue(new ModPeEvent("modTick")));
        assertTrue(queue.drain(4).closed);
        runtime.stop();
    }

    @Test
    public void validatesDrainBatchAndCapacity() {
        try {
            new ModPeEventQueue(new ModPeEventDispatcher(
                    new ModPeRuntimeController(new Source(), new RecordingHost())), 0);
            fail("Zero capacity must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Capacity"));
        }
        ModPeEventQueue queue = new ModPeEventQueue(new ModPeEventDispatcher(
                new ModPeRuntimeController(new Source(), new RecordingHost())));
        try {
            queue.drain(ModPeEventQueue.MAX_DRAIN_BATCH + 1);
            fail("Oversized drain batch must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Drain batch"));
        }
    }

    @Test
    public void drainReportDefensivelyBoundsSuppliedDiagnostics() {
        java.util.List<String> errors = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) errors.add(new String(new char[600]).replace('\\0', 'x'));
        ModPeEventQueue.DrainReport report = new ModPeEventQueue.DrainReport(
                1, 0, 1, 0, false, errors);
        assertEquals(100, report.errors.size());
        assertEquals(512, report.errors.get(0).length());
        assertTrue(report.errors.get(0).endsWith("…"));
    }

    private static final class Source implements ModPeScriptSource {
        @Override public List<ScriptDescriptor> listScripts() {
            return Arrays.asList(new ScriptDescriptor("queue.js", new File("queue.js"), true));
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
