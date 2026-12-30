package com.astra.launcher.compat.legacy.script;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Connects the local script repository to the isolated multi-script runtime.
 * This is a launcher-side runtime only; the supplied host must be a verified
 * adapter before any script can affect Minecraft.
 */
public final class ModPeRuntimeController {
    private static final int MAX_START_ERRORS = 100;
    private static final int MAX_ERROR_CHARS = 512;
    private final ModPeScriptSource repository;
    private final ModPeScriptManager manager;
    private boolean started;
    private boolean closed;

    public ModPeRuntimeController(ModPeScriptSource repository, ModPeApi.Host host) {
        if (repository == null) throw new IllegalArgumentException("Repository is required");
        this.repository = repository;
        this.manager = new ModPeScriptManager(host);
    }

    /**
     * Loads enabled scripts once and dispatches newLevel to successfully
     * loaded scripts. Individual import/load errors are returned, not fatal.
     */
    public synchronized StartReport startEnabledScripts() {
        if (closed) throw new IllegalStateException("Runtime is closed");
        if (started) throw new IllegalStateException("Runtime already started");
        started = true;
        int loaded = 0;
        List<String> errors = new ArrayList<>();
        for (ScriptDescriptor descriptor : repository.listScripts()) {
            if (!descriptor.enabled) continue;
            try {
                String source = repository.readSource(descriptor.id);
                manager.register(descriptor.id, source);
                loaded++;
            } catch (IOException | RuntimeException error) {
                addBoundedError(errors, descriptor.id + ": " + message(error));
            }
        }
        ModPeScriptManager.DispatchReport callbacks = manager.dispatch("newLevel");
        for (String error : callbacks.errors) addBoundedError(errors, error);
        return new StartReport(loaded, callbacks.invoked, errors);
    }

    public synchronized ModPeScriptManager.DispatchReport dispatch(
            String callback, Object... args) {
        if (!started) return new ModPeScriptManager.DispatchReport(
                0, 0, Collections.<String>emptyList());
        return manager.dispatch(callback, args);
    }

    /**
     * Dispatches leaveGame and closes every script scope. The callback report
     * is returned so the UI can surface per-script shutdown failures.
     */
    public synchronized ModPeScriptManager.DispatchReport stop() {
        if (!started) {
            manager.close();
            closed = true;
            return new ModPeScriptManager.DispatchReport(
                    0, 0, Collections.<String>emptyList());
        }
        ModPeScriptManager.DispatchReport report = manager.dispatch("leaveGame");
        manager.close();
        started = false;
        closed = true;
        return report;
    }

    public synchronized int loadedScriptCount() {
        return manager.size();
    }

    private static void addBoundedError(List<String> errors, String message) {
        if (errors.size() >= MAX_START_ERRORS) return;
        String safe = message == null || message.trim().isEmpty()
                ? "Unknown script startup error" : message;
        if (safe.length() > MAX_ERROR_CHARS) {
            safe = safe.substring(0, MAX_ERROR_CHARS - 1) + "…";
        }
        errors.add(safe);
    }

    private static String message(Throwable error) {
        String value = error.getMessage();
        return value == null || value.trim().isEmpty()
                ? error.getClass().getSimpleName() : value;
    }

    public static final class StartReport {
        public final int loaded;
        public final int newLevelCallbacks;
        public final List<String> errors;

        StartReport(int loaded, int newLevelCallbacks, List<String> errors) {
            this.loaded = loaded;
            this.newLevelCallbacks = newLevelCallbacks;
            List<String> bounded = new ArrayList<>();
            if (errors != null) {
                for (String error : errors) addBoundedError(bounded, error);
            }
            this.errors = Collections.unmodifiableList(bounded);
        }

        public boolean hasErrors() {
            return !errors.isEmpty();
        }
    }
}
