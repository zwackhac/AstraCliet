package com.astra.launcher.compat.legacy.script;

/**
 * Owns the event queue for one script-runtime lifecycle. This remains a
 * launcher-side adapter: only a separately verified source should post
 * Minecraft events into it.
 */
public final class ModPeRuntimeEventBridge {
    private final ModPeRuntimeController runtime;
    private final ModPeEventQueue queue;
    private boolean started;
    private boolean stopped;

    public ModPeRuntimeEventBridge(ModPeRuntimeController runtime) {
        this(runtime, ModPeEventQueue.DEFAULT_CAPACITY);
    }

    public ModPeRuntimeEventBridge(ModPeRuntimeController runtime, int capacity) {
        if (runtime == null) throw new IllegalArgumentException("Runtime is required");
        this.runtime = runtime;
        this.queue = new ModPeEventQueue(new ModPeEventDispatcher(runtime), capacity);
    }

    public synchronized ModPeRuntimeController.StartReport start() {
        if (stopped) throw new IllegalStateException("Event bridge is stopped");
        if (started) throw new IllegalStateException("Event bridge already started");
        ModPeRuntimeController.StartReport report = runtime.startEnabledScripts();
        started = true;
        return report;
    }

    /** Accepts validated events only while the script runtime is active. */
    public synchronized boolean post(ModPeEvent event) {
        return started && !stopped && queue.enqueue(event);
    }

    /** Must be called by the host on its chosen callback thread. */
    public ModPeEventQueue.DrainReport drain(int maxEvents) {
        synchronized (this) {
            if (!started || stopped) {
                return queue.drain(maxEvents);
            }
        }
        return queue.drain(maxEvents);
    }

    /**
     * Stops accepting events, discards pending work, then invokes leaveGame
     * and closes script sessions. An already-running callback completes before
     * the runtime's synchronized stop operation can close the sessions.
     */
    public synchronized ModPeScriptManager.DispatchReport stop() {
        if (stopped) {
            return new ModPeScriptManager.DispatchReport(0, 0,
                    java.util.Collections.<String>emptyList());
        }
        stopped = true;
        started = false;
        queue.close();
        return runtime.stop();
    }

    public synchronized int pendingCount() {
        return queue.size();
    }

    public synchronized boolean isStopped() {
        return stopped;
    }
}
