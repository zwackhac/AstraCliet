package com.astra.launcher.compat.legacy.script;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Coordinates a verified game event source with the launcher-side runtime
 * bridge. This class does not provide or discover a native event source.
 */
public final class ModPeEventSourceController {
    private final ModPeEventSource source;
    private final ModPeRuntimeEventBridge bridge;
    private static final int MAX_SOURCE_ERRORS = 100;
    private static final int MAX_ERROR_CHARS = 512;
    private final List<String> sourceErrors = Collections.synchronizedList(new ArrayList<String>());
    private boolean started;
    private boolean stopped;

    public ModPeEventSourceController(ModPeEventSource source,
                                      ModPeRuntimeEventBridge bridge) {
        if (source == null) throw new IllegalArgumentException("Event source is required");
        if (bridge == null) throw new IllegalArgumentException("Runtime bridge is required");
        this.source = source;
        this.bridge = bridge;
    }

    /**
     * Starts the script runtime first, then starts event observation. If the
     * source fails to start, the bridge is stopped to avoid a half-live runtime.
     */
    public synchronized StartReport start() {
        if (stopped) throw new IllegalStateException("Event source controller is stopped");
        if (started) throw new IllegalStateException("Event source controller already started");

        ModPeRuntimeController.StartReport runtimeReport = bridge.start();
        try {
            source.start(new ModPeEventSource.Listener() {
                @Override public void onEvent(ModPeEvent event) {
                    if (event == null) {
                        onError("Event source delivered a null event");
                        return;
                    }
                    if (!bridge.post(event)) {
                        onError("Event rejected because runtime bridge is not accepting events");
                    }
                }

                @Override public void onError(String message) {
                    recordSourceError(message);
                }
            });
            if (!source.isRunning()) {
                throw new IllegalStateException("Event source did not enter running state");
            }
            started = true;
            return new StartReport(runtimeReport, Collections.<String>emptyList());
        } catch (Exception error) {
            try {
                source.stop();
            } catch (RuntimeException stopError) {
                recordSourceError("Event source cleanup failed: " + describe(stopError));
            }
            bridge.stop();
            stopped = true;
            List<String> errors;
            synchronized (sourceErrors) {
                errors = new ArrayList<>(sourceErrors);
            }
            errors.add("Event source start failed: " + describe(error));
            return new StartReport(runtimeReport, errors);
        }
    }

    /** Drains queued events on the caller's thread. */
    public ModPeEventQueue.DrainReport drain(int maxEvents) {
        return bridge.drain(maxEvents);
    }

    /** Stops observation before closing the runtime and its script sessions. */
    public synchronized ModPeScriptManager.DispatchReport stop() {
        if (stopped) {
            return new ModPeScriptManager.DispatchReport(0, 0,
                    Collections.<String>emptyList());
        }
        stopped = true;
        started = false;
        try {
            source.stop();
        } catch (RuntimeException error) {
            recordSourceError("Event source stop failed: " + describe(error));
        }
        return bridge.stop();
    }

    /** Keeps adapter diagnostics bounded even if a faulty source reports repeatedly. */
    private void recordSourceError(String message) {
        String safe = message == null || message.trim().isEmpty()
                ? "Unknown event source error" : message;
        if (safe.length() > MAX_ERROR_CHARS) {
            safe = safe.substring(0, MAX_ERROR_CHARS - 1) + "…";
        }
        synchronized (sourceErrors) {
            if (sourceErrors.size() == MAX_SOURCE_ERRORS) {
                sourceErrors.remove(0);
            }
            sourceErrors.add(safe);
        }
    }

    public List<String> getSourceErrors() {
        synchronized (sourceErrors) {
            return Collections.unmodifiableList(new ArrayList<>(sourceErrors));
        }
    }

    public synchronized boolean isStarted() {
        return started && !stopped && source.isRunning();
    }

    private static String describe(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? error.getClass().getSimpleName() : message;
    }

    public static final class StartReport {
        public final ModPeRuntimeController.StartReport runtime;
        public final List<String> errors;

        StartReport(ModPeRuntimeController.StartReport runtime, List<String> errors) {
            this.runtime = runtime;
            List<String> bounded = new ArrayList<>();
            if (errors != null) {
                for (String error : errors) {
                    if (bounded.size() >= MAX_SOURCE_ERRORS) break;
                    String safe = error == null || error.trim().isEmpty()
                            ? "Unknown event source error" : error;
                    if (safe.length() > MAX_ERROR_CHARS) {
                        safe = safe.substring(0, MAX_ERROR_CHARS - 1) + "…";
                    }
                    bounded.add(safe);
                }
            }
            this.errors = Collections.unmodifiableList(bounded);
        }

        public boolean hasErrors() {
            return !errors.isEmpty() || runtime.hasErrors();
        }
    }
}
