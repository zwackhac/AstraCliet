package com.astra.launcher.compat.legacy.script;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Evidence catalog for Minecraft Script API references and legacy ModPE callbacks.
 *
 * <p>This is metadata only. It does not subscribe to Minecraft events and does
 * not make any event available to scripts running in the ASTRA launcher process.</p>
 */
public final class EventCapabilityRegistry {
    public enum Area {
        WORLD_BEFORE,
        WORLD_AFTER,
        SYSTEM_BEFORE,
        SYSTEM_AFTER,
        SYSTEM_SCHEDULER,
        LEGACY_MODPE
    }

    /** Describes what the published reference currently says, not ASTRA support. */
    public enum ReferenceState {
        DOCUMENTED_STABLE,
        DOCUMENTED_PRE_RELEASE,
        NOT_VERIFIED
    }

    /** Describes where the event can actually be observed today. */
    public enum RuntimeBoundary {
        MINECRAFT_ADDON_SCRIPT_RUNTIME_ONLY,
        NO_VERIFIED_MINECRAFT_GAME_EVENT_SOURCE
    }

    public static final class Capability {
        public final String id;
        public final Area area;
        public final ReferenceState referenceState;
        public final RuntimeBoundary runtimeBoundary;
        public final String description;
        public final String referenceUrl;

        private Capability(String id, Area area, ReferenceState referenceState,
                           RuntimeBoundary runtimeBoundary, String description,
                           String referenceUrl) {
            this.id = id;
            this.area = area;
            this.referenceState = referenceState;
            this.runtimeBoundary = runtimeBoundary;
            this.description = description;
            this.referenceUrl = referenceUrl;
        }
    }

    private static final String WORLD_BEFORE =
            "https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldbeforeevents";
    private static final String WORLD_AFTER =
            "https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldafterevents";
    private static final String SYSTEM_BEFORE =
            "https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/systembeforeevents";
    private static final String SYSTEM_AFTER =
            "https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/systemafterevents";
    private static final String SYSTEM =
            "https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/system";

    private static Capability scriptApi(String id, Area area, ReferenceState state,
                                         String description, String url) {
        return new Capability(id, area, state,
                RuntimeBoundary.MINECRAFT_ADDON_SCRIPT_RUNTIME_ONLY,
                description, url);
    }

    private static Capability modPe(String callback, String description) {
        return new Capability("modpe." + callback, Area.LEGACY_MODPE,
                ReferenceState.NOT_VERIFIED,
                RuntimeBoundary.NO_VERIFIED_MINECRAFT_GAME_EVENT_SOURCE,
                description,
                "https://github.com/zwackhac/AstraCliet/blob/port/astra-addon-builder/astra-port/PORTING/MODPE_CALLBACK_STATUS.md");
    }

    private static final List<Capability> CAPABILITIES;

    static {
        List<Capability> values = new ArrayList<>();

        values.add(scriptApi("world.beforeEvents.itemUse", Area.WORLD_BEFORE,
                ReferenceState.DOCUMENTED_STABLE, "Before an item is used.", WORLD_BEFORE));
        values.add(scriptApi("world.beforeEvents.playerBreakBlock", Area.WORLD_BEFORE,
                ReferenceState.DOCUMENTED_STABLE, "Before a player breaks a block.", WORLD_BEFORE));
        values.add(scriptApi("world.beforeEvents.playerInteractWithBlock", Area.WORLD_BEFORE,
                ReferenceState.DOCUMENTED_STABLE, "Before a player interacts with a block.", WORLD_BEFORE));
        values.add(scriptApi("world.beforeEvents.playerInteractWithEntity", Area.WORLD_BEFORE,
                ReferenceState.DOCUMENTED_STABLE, "Before a player interacts with an entity.", WORLD_BEFORE));
        values.add(scriptApi("world.beforeEvents.playerPlaceBlock", Area.WORLD_BEFORE,
                ReferenceState.DOCUMENTED_PRE_RELEASE, "Before a player places a block; reference marks this pre-release.", WORLD_BEFORE));

        values.add(scriptApi("world.afterEvents.itemUse", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "After an item is successfully used.", WORLD_AFTER));
        values.add(scriptApi("world.afterEvents.playerJoin", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "When a player joins a world.", WORLD_AFTER));
        values.add(scriptApi("world.afterEvents.playerLeave", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "When a player leaves a world.", WORLD_AFTER));
        values.add(scriptApi("world.afterEvents.playerPlaceBlock", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "After a player places a block.", WORLD_AFTER));
        values.add(scriptApi("world.afterEvents.playerSpawn", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "When a player spawns or respawns.", WORLD_AFTER));
        values.add(scriptApi("world.afterEvents.playerInteractWithBlock", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "When a player interacts with a block.", WORLD_AFTER));
        values.add(scriptApi("world.afterEvents.playerInventoryItemChange", Area.WORLD_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "When an item is added to or removed from player inventory.", WORLD_AFTER));

        values.add(scriptApi("system.beforeEvents.startup", Area.SYSTEM_BEFORE,
                ReferenceState.DOCUMENTED_STABLE, "System startup lifecycle event.", SYSTEM_BEFORE));
        values.add(scriptApi("system.beforeEvents.shutdown", Area.SYSTEM_BEFORE,
                ReferenceState.DOCUMENTED_STABLE, "System shutdown lifecycle event.", SYSTEM_BEFORE));
        values.add(scriptApi("system.beforeEvents.watchdogTerminate", Area.SYSTEM_BEFORE,
                ReferenceState.DOCUMENTED_PRE_RELEASE, "Watchdog termination event; reference marks it pre-release.", SYSTEM_BEFORE));

        values.add(scriptApi("system.afterEvents.scriptEventReceive", Area.SYSTEM_AFTER,
                ReferenceState.DOCUMENTED_STABLE, "Receives /scriptevent messages inside the add-on script runtime.", SYSTEM_AFTER));

        values.add(scriptApi("system.currentTick", Area.SYSTEM_SCHEDULER,
                ReferenceState.DOCUMENTED_STABLE, "Current world tick counter; a property, not an event callback.", SYSTEM));
        values.add(scriptApi("system.run", Area.SYSTEM_SCHEDULER,
                ReferenceState.DOCUMENTED_STABLE, "Schedules a callback for a future script tick; not native modTick.", SYSTEM));
        values.add(scriptApi("system.runInterval", Area.SYSTEM_SCHEDULER,
                ReferenceState.DOCUMENTED_STABLE, "Schedules repeated script callbacks; not native modTick.", SYSTEM));

        values.add(modPe("modTick", "Legacy tick callback; no verified ASTRA Minecraft event source."));
        values.add(modPe("newLevel", "Legacy world-entry callback; no verified ASTRA Minecraft event source."));
        values.add(modPe("leaveGame", "Legacy world-exit callback; no verified ASTRA Minecraft event source."));
        values.add(modPe("useItem", "Legacy item-use callback; no verified ASTRA Minecraft event source."));
        values.add(modPe("destroyBlock", "Legacy block-destruction callback; no verified ASTRA Minecraft event source."));
        values.add(modPe("attackHook", "Legacy attack callback; no verified ASTRA Minecraft event source."));

        CAPABILITIES = Collections.unmodifiableList(values);
    }

    private EventCapabilityRegistry() { }

    public static List<Capability> all() {
        return CAPABILITIES;
    }

    public static Capability find(String id) {
        if (id == null) return null;
        for (Capability capability : CAPABILITIES) {
            if (capability.id.equals(id)) return capability;
        }
        return null;
    }

    public static List<Capability> forArea(Area area) {
        if (area == null) return Collections.emptyList();
        List<Capability> matches = new ArrayList<>();
        for (Capability capability : CAPABILITIES) {
            if (capability.area == area) matches.add(capability);
        }
        return Collections.unmodifiableList(matches);
    }

    /** Safe text for the launcher UI; it deliberately avoids claiming game-hook support. */
    public static String launcherBoundarySummary() {
        int stable = 0;
        int preRelease = 0;
        int unverifiedLegacy = 0;
        for (Capability capability : CAPABILITIES) {
            if (capability.referenceState == ReferenceState.DOCUMENTED_STABLE) stable++;
            else if (capability.referenceState == ReferenceState.DOCUMENTED_PRE_RELEASE) preRelease++;
            else if (capability.area == Area.LEGACY_MODPE) unverifiedLegacy++;
        }
        return "Reference catalog: " + stable + " stable and " + preRelease
                + " pre-release API reference entries. Script API runs inside Minecraft's add-on "
                + "runtime; ASTRA does not host it. Legacy ModPE callbacks not verified: "
                + unverifiedLegacy + ".";
    }
}
