package com.astra.launcher.compat.legacy.script;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public final class EventCapabilityRegistryTest {
    @Test
    public void catalogHasUniqueIdsAndIsImmutable() {
        Set<String> ids = new HashSet<>();
        for (EventCapabilityRegistry.Capability capability : EventCapabilityRegistry.all()) {
            assertTrue("Duplicate capability: " + capability.id, ids.add(capability.id));
        }
        try {
            EventCapabilityRegistry.all().clear();
            fail("Catalog must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }
    }

    @Test
    public void scriptApiEventsAreDocumentedButOnlyRunInAddonRuntime() {
        EventCapabilityRegistry.Capability join =
                EventCapabilityRegistry.find("world.afterEvents.playerJoin");
        assertNotNull(join);
        assertEquals(EventCapabilityRegistry.ReferenceState.DOCUMENTED_STABLE,
                join.referenceState);
        assertEquals(EventCapabilityRegistry.RuntimeBoundary.MINECRAFT_ADDON_SCRIPT_RUNTIME_ONLY,
                join.runtimeBoundary);
    }

    @Test
    public void prereleaseEventIsNotReportedAsStable() {
        EventCapabilityRegistry.Capability place =
                EventCapabilityRegistry.find("world.beforeEvents.playerPlaceBlock");
        assertNotNull(place);
        assertEquals(EventCapabilityRegistry.ReferenceState.DOCUMENTED_PRE_RELEASE,
                place.referenceState);
    }

    @Test
    public void schedulerApisAreNotMisclassifiedAsModPeTick() {
        EventCapabilityRegistry.Capability interval =
                EventCapabilityRegistry.find("system.runInterval");
        assertNotNull(interval);
        assertEquals(EventCapabilityRegistry.Area.SYSTEM_SCHEDULER, interval.area);
        assertEquals(EventCapabilityRegistry.RuntimeBoundary.MINECRAFT_ADDON_SCRIPT_RUNTIME_ONLY,
                interval.runtimeBoundary);
        assertNull(EventCapabilityRegistry.find("modpe.system.runInterval"));
    }

    @Test
    public void nativeModPeCallbacksRemainUnverified() {
        for (String callback : new String[]{"modTick", "newLevel", "useItem"}) {
            EventCapabilityRegistry.Capability capability =
                    EventCapabilityRegistry.find("modpe." + callback);
            assertNotNull(capability);
            assertEquals(EventCapabilityRegistry.ReferenceState.NOT_VERIFIED,
                    capability.referenceState);
            assertEquals(
                    EventCapabilityRegistry.RuntimeBoundary.NO_VERIFIED_MINECRAFT_GAME_EVENT_SOURCE,
                    capability.runtimeBoundary);
        }
    }

    @Test
    public void filtersReturnOnlyRequestedArea() {
        List<EventCapabilityRegistry.Capability> values =
                EventCapabilityRegistry.forArea(EventCapabilityRegistry.Area.LEGACY_MODPE);
        assertTrue(values.size() >= 5);
        for (EventCapabilityRegistry.Capability value : values) {
            assertEquals(EventCapabilityRegistry.Area.LEGACY_MODPE, value.area);
        }
    }

    @Test
    public void uiSummaryKeepsTheRuntimeBoundaryExplicit() {
        String summary = EventCapabilityRegistry.launcherBoundarySummary();
        assertTrue(summary.contains("ASTRA does not host it"));
        assertTrue(summary.contains("not verified"));
    }
}
