package com.astra.launcher.compat.legacy.script;

import org.junit.Test;

import static org.junit.Assert.*;

public final class ModPeScriptManagerTest {
    @Test
    public void dispatchesCallbackToEveryRegisteredScript() {
        RecordingHost host = new RecordingHost();
        ModPeScriptManager manager = new ModPeScriptManager(host);
        manager.register("first.js", "function modTick() { clientMessage('first'); }");
        manager.register("second.js", "function modTick() { clientMessage('second'); }");

        ModPeScriptManager.DispatchReport report = manager.dispatch("modTick");

        assertEquals(2, report.invoked);
        assertEquals(0, report.failed);
        assertFalse(report.hasErrors());
        assertEquals("second", host.lastMessage);
        manager.close();
    }

    @Test
    public void oneScriptFailureDoesNotBlockOtherScripts() {
        RecordingHost host = new RecordingHost();
        ModPeScriptManager manager = new ModPeScriptManager(host);
        manager.register("broken.js", "function modTick() { throw new Error('script broke'); }");
        manager.register("healthy.js", "function modTick() { clientMessage('healthy ran'); }");

        ModPeScriptManager.DispatchReport report = manager.dispatch("modTick");

        assertEquals(1, report.invoked);
        assertEquals(1, report.failed);
        assertTrue(report.hasErrors());
        assertTrue(report.errors.get(0).contains("broken.js"));
        assertTrue(report.errors.get(0).contains("script broke"));
        assertEquals("healthy ran", host.lastMessage);
        manager.close();
    }

    @Test
    public void failedReplacementKeepsPreviousScript() {
        RecordingHost host = new RecordingHost();
        ModPeScriptManager manager = new ModPeScriptManager(host);
        manager.register("stable.js", "function modTick() { clientMessage('old version'); }");

        try {
            manager.register("stable.js", "function {");
            fail("Invalid replacement should fail");
        } catch (RuntimeException expected) {
            // Existing session must remain registered.
        }

        ModPeScriptManager.DispatchReport report = manager.dispatch("modTick");
        assertEquals(1, report.invoked);
        assertEquals(0, report.failed);
        assertEquals("old version", host.lastMessage);
        manager.close();
    }

    @Test
    public void unregisterAndCloseReleaseSessions() {
        ModPeScriptManager manager = new ModPeScriptManager(new RecordingHost());
        manager.register("one.js", "function modTick() {}");
        manager.register("two.js", "function modTick() {}");

        assertTrue(manager.unregister("one.js"));
        assertFalse(manager.unregister("missing.js"));
        assertEquals(1, manager.size());

        manager.close();
        assertEquals(0, manager.size());
        assertEquals(0, manager.dispatch("modTick").invoked);
        try {
            manager.register("three.js", "function modTick() {}");
            fail("Closed manager must reject new scripts");
        } catch (IllegalStateException expected) {
            assertEquals("Manager is closed", expected.getMessage());
        }
    }

    @Test
    public void enforcesScriptLimitButAllowsReplacementAtLimit() {
        ModPeScriptManager manager = new ModPeScriptManager(new RecordingHost());
        for (int i = 0; i < ModPeScriptManager.MAX_REGISTERED_SCRIPTS; i++) {
            manager.register("script-" + i + ".js", "function modTick() {}");
        }
        assertEquals(64, manager.size());
        manager.register("script-0.js", "function modTick() { clientMessage('replaced'); }");
        assertEquals(64, manager.size());
        try {
            manager.register("overflow.js", "function modTick() {}");
            fail("Script limit must be enforced");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("64"));
        }
        manager.close();
    }

    @Test
    public void dispatchReportCapsErrorCountAndMessageLength() {
        java.util.List<String> errors = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) {
            errors.add("error-" + i + "-" + new String(new char[600]).replace('\\0', 'x'));
        }
        ModPeScriptManager.DispatchReport report =
                new ModPeScriptManager.DispatchReport(0, 150, errors);
        assertEquals(150, report.failed);
        assertEquals(100, report.errors.size());
        assertEquals(512, report.errors.get(0).length());
        assertTrue(report.errors.get(0).endsWith("…"));
    }

    @Test
    public void rejectsUnknownCallbackNamesBeforeDispatch() {
        ModPeScriptManager manager = new ModPeScriptManager(new RecordingHost());
        manager.register("one.js", "function modTick() { clientMessage('tick'); }");
        try {
            manager.dispatch("arbitraryHostMethod");
            fail("Unknown callback must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("arbitraryHostMethod"));
        }
        assertEquals(1, manager.size());
        manager.close();
    }

    @Test
    public void callbackRegistryContainsExpectedLifecycleNames() {
        assertTrue(ModPeCallbackRegistry.isSupportedName("newLevel"));
        assertTrue(ModPeCallbackRegistry.isSupportedName("leaveGame"));
        assertTrue(ModPeCallbackRegistry.isSupportedName("modTick"));
        assertFalse(ModPeCallbackRegistry.isSupportedName("constructor"));
        assertFalse(ModPeCallbackRegistry.isSupportedName(null));
    }

    private static final class RecordingHost implements ModPeApi.Host {
        String lastMessage;

        @Override public void clientMessage(String message) { lastMessage = message; }
        @Override public double getPlayerX() { return 0; }
        @Override public double getPlayerY() { return 0; }
        @Override public double getPlayerZ() { return 0; }
        @Override public int getTile(int x, int y, int z) { return 0; }
        @Override public boolean setTile(int x, int y, int z, int blockId, int data) {
            return false;
        }
    }
}
