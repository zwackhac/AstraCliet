package com.astra.launcher.compat.legacy.script;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns multiple isolated legacy ModPE script sessions and fans lifecycle
 * callbacks out to enabled scripts. It supplies no game access itself.
 */
public final class ModPeScriptManager {
    public static final int MAX_REGISTERED_SCRIPTS = 64;
    private static final int MAX_REPORTED_ERRORS = 100;
    private static final int MAX_ERROR_CHARS = 512;
    private final ModPeApi.Host host;
    private final Map<String, ModPeScriptSession> sessions = new LinkedHashMap<>();
    private boolean closed;

    public ModPeScriptManager(ModPeApi.Host host) {
        this.host = host == null ? ModPeApi.NO_OP_HOST : host;
    }

    /** Loads or replaces one script. A failed load leaves the old session intact. */
    public synchronized void register(String scriptId, String source) {
        ensureOpen();
        if (scriptId == null || scriptId.trim().isEmpty()) {
            throw new IllegalArgumentException("Script id is required");
        }
        if (!sessions.containsKey(scriptId) && sessions.size() >= MAX_REGISTERED_SCRIPTS) {
            throw new IllegalStateException("Script limit reached (64)");
        }
        ModPeScriptSession candidate = new ModPeScriptSession(scriptId, host);
        candidate.load(source);
        ModPeScriptSession previous = sessions.put(scriptId, candidate);
        if (previous != null) previous.close();
    }

    public synchronized boolean unregister(String scriptId) {
        ModPeScriptSession removed = sessions.remove(scriptId);
        if (removed == null) return false;
        removed.close();
        return true;
    }

    /**
     * Dispatches only known legacy callback names. The allow-list does not
     * establish event parameter semantics or a live Minecraft bridge.
     */
    public synchronized DispatchReport dispatch(String callback, Object... args) {
        ModPeCallbackRegistry.requireSupportedName(callback);
        if (closed) return new DispatchReport(0, 0, Collections.<String>emptyList());
        int invoked = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, ModPeScriptSession> entry : sessions.entrySet()) {
            try {
                if (entry.getValue().dispatch(callback, args)) invoked++;
            } catch (RuntimeException error) {
                failed++;
                String detail = error.getMessage();
                addBoundedError(errors, entry.getKey() + ": "
                        + (detail == null ? error.getClass().getSimpleName() : detail));
            }
        }
        return new DispatchReport(invoked, failed, errors);
    }

    public synchronized int size() {
        return sessions.size();
    }

    public synchronized void close() {
        if (closed) return;
        closed = true;
        for (ModPeScriptSession session : sessions.values()) session.close();
        sessions.clear();
    }

    private static void addBoundedError(List<String> errors, String message) {
        if (errors.size() >= MAX_REPORTED_ERRORS) return;
        String safe = message == null || message.trim().isEmpty()
                ? "Unknown script error" : message;
        if (safe.length() > MAX_ERROR_CHARS) {
            safe = safe.substring(0, MAX_ERROR_CHARS - 1) + "…";
        }
        errors.add(safe);
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Manager is closed");
    }

    public static final class DispatchReport {
        public final int invoked;
        public final int failed;
        public final List<String> errors;

        DispatchReport(int invoked, int failed, List<String> errors) {
            this.invoked = invoked;
            this.failed = failed;
            List<String> bounded = new ArrayList<>();
            if (errors != null) {
                for (String error : errors) addBoundedError(bounded, error);
            }
            this.errors = Collections.unmodifiableList(bounded);
        }

        public boolean hasErrors() {
            return failed > 0;
        }
    }
}
