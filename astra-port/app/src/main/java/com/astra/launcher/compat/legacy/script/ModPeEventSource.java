package com.astra.launcher.compat.legacy.script;

/**
 * Contract for a future, independently verified Minecraft event adapter.
 *
 * <p>No production implementation is provided yet. An implementation must
 * verify the exact target APK/library identity, native or Java callback
 * signatures, callback argument semantics, and callback-thread behavior
 * before it can be connected to {@link ModPeRuntimeEventBridge}.</p>
 *
 * <p>Implementations may receive callbacks on game-owned threads. They must
 * forward only immutable {@link ModPeEvent} values to the listener and must
 * not execute script code directly from a native/game callback. The listener
 * is expected to enqueue the event; the host must drain the queue on its
 * explicitly selected script-dispatch thread.</p>
 *
 * <p>{@link #start(Listener)} must either finish registration successfully or
 * roll back any partial registration before throwing. {@link #stop()} must
 * be idempotent and prevent further listener calls after it returns.</p>
 */
public interface ModPeEventSource {
    interface Listener {
        /** Called when a validated game event is available for queueing. */
        void onEvent(ModPeEvent event);

        /** Called when the source encounters a non-fatal adapter error. */
        void onError(String message);
    }

    /**
     * Starts event observation and registers the listener.
     *
     * @throws Exception if the source cannot be started; partial registration
     *                   must be rolled back before the exception is returned
     */
    void start(Listener listener) throws Exception;

    /** Stops observation; must be safe to call more than once. */
    void stop();

    /** Returns whether the source is currently observing game events. */
    boolean isRunning();
}
