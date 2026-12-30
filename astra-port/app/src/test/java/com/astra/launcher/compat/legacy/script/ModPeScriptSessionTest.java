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


    @Test
    public void callbackFailureDoesNotDestroySession() {
        RecordingHost host = new RecordingHost();
        ModPeScriptSession session = new ModPeScriptSession("callback-error.js", host);
        session.load(
                "function newLevel() { throw new Error('startup failed'); }" +
                "function modTick() { clientMessage('still alive'); }"
        );

        try {
            session.dispatch("newLevel");
            fail("Callback exception should be reported to the caller");
        } catch (RuntimeException expected) {
            assertTrue(expected.getMessage().contains("Callback 'newLevel' failed"));
            assertTrue(expected.getMessage().contains("startup failed"));
        }

        assertTrue(session.dispatch("modTick"));
        assertEquals("still alive", host.lastMessage);
        session.close();
    }

    @Test
    public void rejectsNonTerminatingCallbackWithinExecutionBudget() {
        ModPeScriptSession session = new ModPeScriptSession("callback-limit.js", new RecordingHost());
        session.load("function modTick() { while (true) {} }");
        try {
            session.dispatch("modTick");
            fail("Non-terminating callbacks must hit the execution limit");
        } catch (RuntimeException expected) {
            assertTrue(expected.getMessage().contains("limit exceeded"));
        } finally {
            session.close();
        }
    }

    @Test
    public void rejectsExtraArgumentsForFixedArityFunctions() {
        String[] invalidCalls = {
                "clientMessage('ok', 'extra');",
                "getPlayerX(1);",
                "getPlayerY(1);",
                "getPlayerZ(1);",
                "getTile(1, 2, 3, 4);"
        };
        for (String source : invalidCalls) {
            ModPeScriptSession session = new ModPeScriptSession("extra-args.js", new RecordingHost());
            try {
                session.load(source);
                fail("Unexpected extra arguments must be rejected: " + source);
            } catch (RuntimeException expected) {
                assertTrue(expected.getMessage().contains("expects exactly"));
            } finally {
                session.close();
            }
        }
    }

    @Test
    public void rejectsOversizedClientMessage() {
        ModPeScriptSession session = new ModPeScriptSession("message-limit.js", new RecordingHost());
        try {
            session.load("clientMessage('x'.repeat(16385));");
            fail("clientMessage must enforce its 16 KiB limit");
        } catch (RuntimeException expected) {
            assertTrue(expected.getMessage().contains("clientMessage exceeds 16 KiB"));
        } finally {
            session.close();
        }
    }

    @Test
    public void rejectsInvalidSetTileArgumentCount() {
        ModPeScriptSession session = new ModPeScriptSession("set-tile-arity.js", new RecordingHost());
        try {
            session.load("setTile(1, 2, 3);");
            fail("setTile must require four or five arguments");
        } catch (RuntimeException expected) {
            assertTrue(expected.getMessage().contains("setTile expects 4 or 5 arguments"));
        } finally {
            session.close();
        }
    }

    @Test
    public void rejectsNonFiniteAndOutOfRangeBlockValues() {
        String[] invalidCalls = {
                "getTile(NaN, 2, 3);",
                "getTile(Infinity, 2, 3);",
                "setTile(1, 2, 3, 2147483648);"
        };
        for (String source : invalidCalls) {
            ModPeScriptSession session = new ModPeScriptSession("invalid-number.js", new RecordingHost());
            try {
                session.load(source);
                fail("Invalid numeric API arguments must be rejected: " + source);
            } catch (RuntimeException expected) {
                assertTrue(expected.getMessage().contains("finite 32-bit integer"));
            } finally {
                session.close();
            }
        }
    }

    @Test
    public void forwardsFiveArgumentSetTileIncludingDataValue() {
        RecordingHost host = new RecordingHost();
        ModPeScriptSession session = new ModPeScriptSession("set-tile-data.js", host);
        session.load("var result = setTile(8, 9, 10, 11, 12);");
        assertTrue(host.tileChangedWithData);
        session.close();
    }

    @Test
    public void rejectsFractionalAndNonFiniteSetTileValues() {
        String[] invalidCalls = {
                "setTile(1.5, 2, 3, 4);",
                "setTile(1, 2, 3, 4, NaN);",
                "setTile(1, 2, 3, 4, Infinity);",
                "setTile(1, 2, 3, 4, -2147483649);"
        };
        for (String source : invalidCalls) {
            ModPeScriptSession session = new ModPeScriptSession("invalid-set-tile.js", new RecordingHost());
            try {
                session.load(source);
                fail("Invalid setTile numeric argument must be rejected: " + source);
            } catch (RuntimeException expected) {
                assertTrue(expected.getMessage().contains("finite 32-bit integer"));
            } finally {
                session.close();
            }
        }
    }

    @Test
    public void hidesRhinoJavaInteropGlobals() {
        RecordingHost host = new RecordingHost();
        ModPeScriptSession session = new ModPeScriptSession("sandbox-test.js", host);
        session.load(
                "function newLevel() {" +
                "clientMessage(typeof Packages + '|' + typeof java + '|' + typeof Java);" +
                "}"
        );

        assertTrue(session.dispatch("newLevel"));
        assertEquals("undefined|undefined|undefined", host.lastMessage);
        session.close();
    }

    @Test
    public void closedSessionCannotBeLoadedAgain() {
        ModPeScriptSession session = new ModPeScriptSession("closed-session.js", new RecordingHost());
        session.close();
        try {
            session.load("function newLevel() {}");
            fail("A closed session must not be reusable");
        } catch (IllegalStateException expected) {
            assertEquals("Session is closed", expected.getMessage());
        }
    }


    @Test
    public void scriptCannotReplaceOrDeleteHostApiFunctions() {
        RecordingHost host = new RecordingHost();
        ModPeScriptSession session = new ModPeScriptSession("api-immutability.js", host);
        session.load(
                "clientMessage = function(message) { throw new Error('replaced'); };" +
                "delete clientMessage;" +
                "function newLevel() { clientMessage('api remains installed'); }"
        );

        assertTrue(session.dispatch("newLevel"));
        assertEquals("api remains installed", host.lastMessage);
        session.close();
    }

    private static final class RecordingHost implements ModPeApi.Host {
        String lastMessage;
        double x = 12.5;
        int lastTile;
        boolean tileChanged;
        boolean tileChangedWithData;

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
            tileChangedWithData = x == 8 && y == 9 && z == 10 && blockId == 11 && data == 12;
            return tileChanged || tileChangedWithData;
        }
    }

    @Test(timeout = 20_000)
    public void scriptCannotCatchTheExecutionLimit() {
        ModPeScriptSession session = new ModPeScriptSession("trap", null);
        try {
            session.load("while (true) { try { while (true) {} } catch (e) {} }");
            org.junit.Assert.fail("Expected the execution limit to stop the script");
        } catch (org.mozilla.javascript.EvaluatorException expected) {
            org.junit.Assert.assertTrue(expected.getMessage().contains("limit"));
        }
    }
}
