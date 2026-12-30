package com.astra.launcher.compat.legacy.script;

/**
 * Narrow boundary for forwarding validated events into the script runtime.
 * A native/game adapter must be independently verified before it may create
 * and submit these events.
 */
public final class ModPeEventDispatcher {
    private final ModPeRuntimeController runtime;

    public ModPeEventDispatcher(ModPeRuntimeController runtime) {
        if (runtime == null) throw new IllegalArgumentException("Runtime is required");
        this.runtime = runtime;
    }

    public ModPeScriptManager.DispatchReport dispatch(ModPeEvent event) {
        if (event == null) throw new IllegalArgumentException("Event is required");
        return runtime.dispatch(event.getCallback(), event.getArguments());
    }
}
