package com.astra.launcher.compat.legacy.script;

import org.junit.Test;

import static org.junit.Assert.*;

public final class ModPeScriptSessionTest {
    @Test
    public void dispatchesAllowedCallbackIntoHost() {
        RecordingHost host = new RecordingHost();
        ModPeScriptSession session = new ModPeScriptSession("callback-test.js", host);
        session.load("function newLevel() { clientMessage('world ready'); }");

        assertTrue(session.dispatch("newLevel"));
        assertEquals("world ready", host.lastMessage);
        assertFalse(session.dispatch("modTick"));

        session.close();
        assertFalse(session.dispatch("newLevel"));
    }

    @Test
    public void exposesOnlyExpectedHostMethods() {
        RecordingHost host = new RecordingHost();
        ModPeScriptSession session = new ModPeScriptSession("api-test.js", host);
        session.load(
                "var coords = [getPlayerX(), getPlayerY(), getPlayerZ()];" +
                "var tile = getTile(1, 2, 3);" +
                "var changed = setTile(4, 5, 6, 7);"
        );

        assertEquals(12.5, host.x, 0.0);
        assertEquals(6, host.lastTile);
        assertTrue(host.tileChanged);
        session.close();
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownCallbacks() {
        ModPeScriptSession session = new ModPeScriptSession("unknown-callback.js", new RecordingHost());
        session.load("function newLevel() {}");
        session.dispatch("onArbitraryEvent");
    }

    @Test
    public void rejectsFractionalBlockCoordinates() {
        ModPeScriptSession session = new ModPeScriptSession("fractional-coordinate.js", new RecordingHost());
        try {
            session.load("getTile(1.5, 2, 3);");
            fail("Fractional block coordinates must be rejected");
        } catch (RuntimeException expected) {
            // Block coordinates must be finite 32-bit integers.
        } finally {
            session.close();
        }
    }

    @Test
    public void failedLoadCanBeRetriedWithoutKeepingBrokenScope() {
        ModPeScriptSession session = new ModPeScriptSession("retry-test.js", new RecordingHost());
        try {
            session.load("function {");
            fail("Invalid JavaScript should fail to load");
        } catch (RuntimeException expected) {
            // Expected: the session must discard the partial scope.
        }

        session.load("function newLevel() {}");
        assertTrue(session.dispatch("newLevel"));
        session.close();
    }

    private static final class RecordingHost implements ModPeApi.Host {
        String lastMessage;
        double x = 12.5;
        int lastTile;
        boolean tileChanged;

        @Override public void clientMessage(String message) { lastMessage = message; }
        @Override public double getPlayerX() { return x; }
        @Override public double getPlayerY() { return 70.0; }
        @Override public double getPlayerZ() { return -4.0; }
        @Override public int getTile(int x, int y, int z) {
            lastTile = x + y + z;
            return lastTile;
        }
        @Override public boolean setTile(int x, int y, int z, int blockId, int data) {
            tileChanged = x == 4 && y == 5 && z == 6 && blockId == 7 && data == 0;
            return tileChanged;
        }
    }
}
