package com.astra.launcher.compat.legacy.script;

import org.junit.Test;

import static org.junit.Assert.*;

public final class RhinoScriptRuntimeTest {
    @Test
    public void evaluatesOrdinaryJavaScriptInSafeScope() {
        Object value = RhinoScriptRuntime.evaluate(
                "var total = 7 * 6; total;",
                "runtime-test.js"
        );
        assertEquals(42.0, ((Number) value).doubleValue(), 0.0);
    }

    @Test
    public void forwardsAllowListedHostCall() {
        final String[] message = new String[1];
        ModPeApi.Host host = new ModPeApi.Host() {
            @Override public void clientMessage(String value) { message[0] = value; }
            @Override public double getPlayerX() { return Double.NaN; }
            @Override public double getPlayerY() { return Double.NaN; }
            @Override public double getPlayerZ() { return Double.NaN; }
            @Override public int getTile(int x, int y, int z) { return 0; }
            @Override public boolean setTile(int x, int y, int z, int id, int data) {
                return false;
            }
        };

        RhinoScriptRuntime.evaluate("clientMessage('test message');", "host-test.js", host);
        assertEquals("test message", message[0]);
    }

    @Test
    public void rejectsJavaClassAccess() {
        try {
            RhinoScriptRuntime.evaluate(
                    "java.lang.System.getProperty('user.home');",
                    "sandbox-test.js"
            );
            fail("Java class access must not be available to scripts");
        } catch (RuntimeException expected) {
            // Safe standard objects and the class shutter deny Java access.
        }
    }

    @Test
    public void rejectsScriptsLargerThanSourceLimit() {
        StringBuilder source = new StringBuilder(256 * 1024 + 1);
        for (int i = 0; i < 256 * 1024 + 1; i++) {
            source.append(' ');
        }
        try {
            RhinoScriptRuntime.evaluate(source.toString(), "oversize-test.js");
            fail("Oversized source must be rejected before evaluation");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("256 KiB"));
        }
    }

    @Test
    public void stopsInfiniteScriptExecution() {
        try {
            RhinoScriptRuntime.evaluate("while (true) {}", "instruction-limit-test.js");
            fail("Non-terminating scripts must hit the execution limit");
        } catch (RuntimeException expected) {
            assertTrue(expected.getMessage().contains("limit exceeded"));
        }
    }
}
