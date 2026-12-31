package com.astra.launcher.compat.legacy.script;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Names of legacy lifecycle/event callbacks that the launcher runtime may
 * dispatch. This is a name allow-list only: it does not claim that the
 * corresponding Bedrock event bridge or parameter mapping is implemented.
 */
public final class ModPeCallbackRegistry {
    private static final Set<String> CALLBACKS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "newLevel",
                    "leaveGame",
                    "modTick",
                    "attackHook",
                    "useItem",
                    "destroyBlock",
                    "entityAddedHook",
                    "entityRemovedHook",
                    "entityHurtHook",
                    "entityDeathHook",
                    "projectileHitEntityHook",
                    "procCmd",
                    "chatHook",
                    "serverMessageReceiveHook",
                    "levelEventHook",
                    // ASTRA-originated app events; these are not Minecraft hooks.
                    "astraAppStarted",
                    "astraDashboardAction",
                    "astraWorldFolderSelected",
                    "astraBackupCompleted",
                    "astraBackupFailed",
                    "astraRestoreCompleted",
                    "astraRestoreFailed",
                    "astraScriptImported",
                    "astraScriptEnabled",
                    "astraScriptDisabled",
                    "astraRuntimeStarted"
            )));

    private ModPeCallbackRegistry() {
    }

    public static boolean isSupportedName(String callback) {
        return callback != null && CALLBACKS.contains(callback);
    }

    public static void requireSupportedName(String callback) {
        if (!isSupportedName(callback)) {
            throw new IllegalArgumentException(
                    "Unsupported ModPE callback name: " + callback);
        }
    }

    public static Set<String> supportedNames() {
        return CALLBACKS;
    }
}
