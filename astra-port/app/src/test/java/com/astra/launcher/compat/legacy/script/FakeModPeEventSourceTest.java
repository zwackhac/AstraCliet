package com.astra.launcher.compat.legacy.script;

import org.junit.Test;
import static org.junit.Assert.*;

public final class FakeModPeEventSourceTest {
    @Test
    public void emitsOnlyWhileRunningAndStopIsIdempotent() throws Exception {
        FakeModPeEventSource source = new FakeModPeEventSource();
        final int[] received = {0};
        source.start(new ModPeEventSource.Listener() {
            @Override public void onEvent(ModPeEvent event) { received[0]++; }
            @Override public void onError(String message) { }
        });

        assertTrue(source.isRunning());
        assertTrue(source.emit(new ModPeEvent("newLevel")));
        assertEquals(1, received[0]);

        source.stop();
        source.stop();
        assertFalse(source.isRunning());
        assertFalse(source.emit(new ModPeEvent("leaveGame")));
        assertEquals(1, received[0]);
    }

    @Test
    public void partialRegistrationFailureRollsBack() {
        FakeModPeEventSource source = new FakeModPeEventSource();
        source.failAfterRegistration = true;
        try {
            source.start(new ModPeEventSource.Listener() {
                @Override public void onEvent(ModPeEvent event) { }
                @Override public void onError(String message) { }
            });
            fail("Expected simulated registration failure");
        } catch (Exception expected) {
            assertTrue(expected.getMessage().contains("partial registration"));
        }
        assertFalse(source.isRunning());
        assertFalse(source.emit(new ModPeEvent("newLevel")));
    }

    @Test
    public void rejectsStartThatDoesNotBecomeRunning() throws Exception {
        FakeModPeEventSource source = new FakeModPeEventSource();
        source.reportNotRunningAfterStart = true;
        source.start(new ModPeEventSource.Listener() {
            @Override public void onEvent(ModPeEvent event) { }
            @Override public void onError(String message) { }
        });
        assertFalse(source.isRunning());
        source.stop();
    }
}
