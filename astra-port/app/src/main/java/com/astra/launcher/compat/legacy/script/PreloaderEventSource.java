package com.astra.launcher.compat.legacy.script;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Adapter shape for a possible Preloader-backed event source. It contains no
 * Preloader SDK code and no native hooks. Only a test fake implements
 * {@link Backend}, and nothing in the launcher constructs this class.
 *
 * <p>A single gate guards delivery, so no listener call starts after
 * {@link #stop()} returns. stop() removes registrations outside the gate.</p>
 */
final class PreloaderEventSource implements ModPeEventSource {
    interface Backend {
        /** Registers one callback, or throws leaving nothing behind for it. */
        Registration register(String callback, Sink sink) throws Exception;
    }

    interface Registration {
        /** Must not wait for a thread that is delivering to a Sink. */
        void unregister() throws Exception;
    }

    interface Sink {
        void event(Object... arguments);
        void error(String message);
    }

    private final Backend backend;
    private final List<String> callbacks;
    private final Object gate = new Object();
    private final List<Registration> registrations = new ArrayList<>();
    private Session current;
    private boolean stopping;

    PreloaderEventSource(Backend backend, String... callbacks) {
        if (backend == null) throw new IllegalArgumentException("Backend is required");
        if (callbacks == null || callbacks.length == 0) {
            throw new IllegalArgumentException("At least one callback is required");
        }
        this.backend = backend;
        this.callbacks = new ArrayList<>(Arrays.asList(callbacks));
        for (String callback : this.callbacks) {
            ModPeCallbackRegistry.requireSupportedName(callback);
        }
    }

    @Override
    public void start(Listener listener) throws Exception {
        if (listener == null) throw new IllegalArgumentException("Listener is required");
        synchronized (gate) {
            if (current != null || stopping || !registrations.isEmpty()) {
                throw new IllegalStateException("Source is running or awaiting cleanup");
            }
            Session session = new Session(listener);
            try {
                for (String callback : callbacks) {
                    Registration registration =
                            backend.register(callback, session.sink(callback));
                    if (registration == null) {
                        throw new IllegalStateException("No registration for " + callback);
                    }
                    registrations.add(registration);
                }
            } catch (Exception | Error error) {
                List<Registration> partial = new ArrayList<>(registrations);
                registrations.clear();
                for (Exception cleanup : unregister(partial, registrations)) {
                    error.addSuppressed(cleanup);
                }
                throw error;
            }
            // Reentrant callbacks from register() are dropped. Cross-thread
            // callbacks wait on gate until this transaction commits or rolls back.
            current = session;
        }
    }

    @Override
    public void stop() {
        List<Registration> pending;
        synchronized (gate) {
            current = null;
            if (stopping || registrations.isEmpty()) return;
            stopping = true;
            pending = new ArrayList<>(registrations);
            registrations.clear();
        }
        List<Registration> failed = new ArrayList<>();
        List<Exception> failures = unregister(pending, failed);
        synchronized (gate) {
            registrations.addAll(failed);
            stopping = false;
        }
        if (!failures.isEmpty()) {
            IllegalStateException error = new IllegalStateException(
                    "Could not remove " + failures.size() + " registration(s)");
            for (Exception failure : failures) error.addSuppressed(failure);
            throw error;
        }
    }

    @Override
    public boolean isRunning() {
        synchronized (gate) {
            return current != null;
        }
    }

    /** Removes in reverse order and keeps failures, in original order, for a retry. */
    private static List<Exception> unregister(List<Registration> pending,
                                              List<Registration> failed) {
        List<Exception> failures = new ArrayList<>();
        for (int i = pending.size() - 1; i >= 0; i--) {
            try {
                pending.get(i).unregister();
            } catch (Exception error) {
                failures.add(error);
                failed.add(pending.get(i));
            }
        }
        Collections.reverse(failed);
        return failures;
    }

    private final class Session {
        private final Listener listener;

        Session(Listener listener) {
            this.listener = listener;
        }

        Sink sink(final String callback) {
            return new Sink() {
                @Override public void event(Object... arguments) {
                    synchronized (gate) {
                        if (current != Session.this) return;
                        try {
                            listener.onEvent(new ModPeEvent(callback, arguments));
                        } catch (RuntimeException error) {
                            report(callback + " event dropped: " + error.getMessage());
                        }
                    }
                }

                @Override public void error(String message) {
                    synchronized (gate) {
                        if (current == Session.this) report(message);
                    }
                }
            };
        }

        private void report(String message) {
            try {
                listener.onError(message);
            } catch (RuntimeException ignored) {
                // Never throw back into the thread that raised the callback.
            }
        }
    }
}