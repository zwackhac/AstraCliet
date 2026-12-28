package com.astra.launcher.compat.legacy.script;

/** Persistence boundary for per-script enabled flags. */
interface ScriptEnabledStore {
    boolean isEnabled(String scriptId);
    void setEnabled(String scriptId, boolean enabled);
    void remove(String scriptId);
}
