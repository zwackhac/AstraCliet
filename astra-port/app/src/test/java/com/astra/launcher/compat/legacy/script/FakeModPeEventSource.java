package com.astra.launcher.compat.legacy.script;

/**
 * Deterministic test-only event source. Never use this as a production
 * Minecraft adapter: emitted events are supplied directly by the test.
 */
final class FakeModPeEventSource implements ModPeEventSource {
    private Listener listener;
    private boolean running;
    boolean failAfterRegistration;
    boolean reportNotRunningAfterStart;

    @Override
    public synchronized void start(Listener listener) throws Exception {
        if (listener == null) throw new IllegalArgumentException("Listener is required");
        if (running) throw new IllegalStateException("Fake source already running");
        this.listener = listener;
        running = !reportNotRunningAfterStart;
        if (failAfterRegistration) {
            running = false;
            this.listener = null;
            throw new Exception("Simulated partial registration failure");
        }
    }

    @Override
    public synchronized void stop() {
        running = false;
        listener = null;
    }

    @Override
    public synchronized boolean isRunning() {
        return running;
    }

    synchronized boolean emit(ModPeEvent event) {
        if (!running || listener == null) return false;
        listener.onEvent(event);
        return true;
    }

    synchronized void reportError(String message) {
        if (running && listener != null) listener.onError(message);
    }
}
