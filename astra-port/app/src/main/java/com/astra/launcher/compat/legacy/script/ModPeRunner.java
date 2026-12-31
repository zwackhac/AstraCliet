package com.astra.launcher.compat.legacy.script;

import com.astra.launcher.events.AstraAppEventBus;

import java.util.concurrent.Executor;

/**
 * Start and stop lifecycle of the script runtime. Scripts run on {@code worker}, which must
 * execute one task at a time in order. {@link #start}, {@link #stop} and {@link #state} are
 * called from the {@code callback} thread, where the listener is also notified.
 */
public final class ModPeRunner {
    public enum State { STOPPED, STARTING, RUNNING, STOPPING }

    public interface Listener {
        void onState(State state);
        void onLog(String line);
    }

    private final ModPeScriptSource source;
    private final Executor worker;
    private final Executor callback;
    private final Listener listener;
    private State state = State.STOPPED;
    private ModPeRuntimeEventBridge bridge; // used only on the worker
    private final AstraAppEventBus.Subscription appEventSubscription;

    public ModPeRunner(ModPeScriptSource source, Executor worker, Executor callback,
                       Listener listener) {
        this.source = source;
        this.worker = worker;
        this.callback = callback;
        this.listener = listener;
        this.appEventSubscription = AstraAppEventBus.getDefault()
                .subscribe(this::dispatchAstraEvent);
    }

    public State state() {
        return state;
    }

    public boolean start() {
        if (state != State.STOPPED) return false;
        change(State.STARTING);
        worker.execute(this::startOnWorker);
        return true;
    }

    /** Safe to call at any time; a start still in progress is stopped once it finishes. */
    public boolean stop() {
        if (state == State.STOPPED || state == State.STOPPING) return false;
        change(State.STOPPING);
        worker.execute(this::stopOnWorker);
        return true;
    }

    private void startOnWorker() {
        ModPeRuntimeController controller =
                new ModPeRuntimeController(source, new DisconnectedHost(this::log));
        ModPeRuntimeEventBridge candidate = new ModPeRuntimeEventBridge(controller);
        try {
            ModPeRuntimeController.StartReport report = candidate.start();
            for (String error : report.errors) log("ERROR " + error);
            if (report.loaded == 0) {
                candidate.stop();
                log("Nothing to run: no enabled script loaded.");
                callback.execute(() -> change(State.STOPPED));
                return;
            }
            bridge = candidate;
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.RUNTIME_STARTED, report.loaded,
                    report.newLevelCallbacks);
            log("Runtime started: " + report.loaded + " script(s) loaded, "
                    + report.newLevelCallbacks + " newLevel callback(s) succeeded.");
            callback.execute(() -> {
                if (state == State.STARTING) change(State.RUNNING);
            });
        } catch (Throwable error) {
            controller.stop();
            log("Runtime start failed: " + describe(error));
            callback.execute(() -> change(State.STOPPED));
        }
    }

    private void stopOnWorker() {
        ModPeRuntimeEventBridge current = bridge;
        bridge = null;
        try {
            if (current != null) {
                ModPeScriptManager.DispatchReport report = current.stop();
                for (String error : report.errors) log("STOP ERROR " + error);
                log("Runtime stopped: " + report.invoked + " leaveGame callback(s) succeeded, "
                        + report.failed + " failed.");
            }
        } catch (Throwable error) {
            log("Runtime stop error: " + describe(error));
        } finally {
            callback.execute(() -> change(State.STOPPED));
        }
    }

    private void dispatchAstraEvent(AstraAppEventBus.Event event) {
        try {
            worker.execute(() -> {
                ModPeRuntimeEventBridge current = bridge;
                if (current == null) return;
                if (!current.post(event.toModPeEvent())) {
                    log("ASTRA event queue full or runtime stopped: " + event.getCallbackName());
                    return;
                }
                ModPeEventQueue.DrainReport report = current.drain(16);
                for (String error : report.errors) {
                    log("ASTRA EVENT ERROR " + error);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Activity teardown has already shut down the worker.
        }
    }

    public void close() {
        appEventSubscription.unsubscribe();
    }

    private void change(State next) {
        if (state == next) return;
        state = next;
        listener.onState(next);
    }

    private void log(String line) {
        callback.execute(() -> listener.onLog(line));
    }

    private static String describe(Throwable error) {
        return error.getClass().getSimpleName() + " — " + error.getMessage();
    }
}
