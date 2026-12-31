package com.astra.launcher.events;

import com.astra.launcher.compat.legacy.script.ModPeEvent;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public final class AstraAppEventBusTest {
    @Test
    public void publishesTypedEventAndMapsAstroCallback() {
        AstraAppEventBus bus = new AstraAppEventBusForTest().bus;
        final AstraAppEventBus.Event[] received = new AstraAppEventBus.Event[1];
        bus.subscribe(event -> received[0] = event);

        AstraAppEventBus.PublishReport report =
                bus.publish(AstraAppEventBus.Type.BACKUP_COMPLETED, "My World", 4, 2048L);

        assertEquals(1, report.delivered);
        assertEquals(0, report.failed);
        assertNotNull(received[0]);
        assertEquals("astraBackupCompleted", received[0].getCallbackName());
        assertArrayEquals(new Object[]{"My World", 4, 2048L}, received[0].getArguments());
        ModPeEvent scriptEvent = received[0].toModPeEvent();
        assertEquals("astraBackupCompleted", scriptEvent.getCallback());
    }

    @Test
    public void unsubscribeStopsFutureDelivery() {
        AstraAppEventBus bus = new AstraAppEventBusForTest().bus;
        AtomicInteger calls = new AtomicInteger();
        AstraAppEventBus.Subscription subscription = bus.subscribe(event -> calls.incrementAndGet());

        bus.publish(AstraAppEventBus.Type.APP_STARTED);
        subscription.unsubscribe();
        bus.publish(AstraAppEventBus.Type.APP_STARTED);

        assertEquals(1, calls.get());
        assertEquals(0, bus.listenerCount());
    }

    @Test
    public void listenerFailureDoesNotBlockOtherListeners() {
        AstraAppEventBus bus = new AstraAppEventBusForTest().bus;
        AtomicInteger calls = new AtomicInteger();
        bus.subscribe(event -> { throw new IllegalStateException("listener failed"); });
        bus.subscribe(event -> calls.incrementAndGet());

        AstraAppEventBus.PublishReport report =
                bus.publish(AstraAppEventBus.Type.DASHBOARD_ACTION, "open-backup");

        assertEquals(1, report.delivered);
        assertEquals(1, report.failed);
        assertEquals(1, calls.get());
        assertEquals("listener failed", report.errors.get(0));
    }

    @Test
    public void rejectsUnsupportedAndUnsafePayloads() {
        AstraAppEventBus bus = new AstraAppEventBusForTest().bus;
        try {
            bus.publish(AstraAppEventBus.Type.APP_STARTED, new Object());
            fail("Arbitrary objects must not enter app events");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Event arguments"));
        }

        try {
            bus.publish(AstraAppEventBus.Type.APP_STARTED,
                    9_007_199_254_740_992L);
            fail("Unsafe JavaScript integers must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Event arguments"));
        }
    }

    private static final class AstraAppEventBusForTest {
        final AstraAppEventBus bus = new AstraAppEventBus();
    }
}
