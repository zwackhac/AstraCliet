package com.astra.launcher.events;

import com.astra.launcher.compat.legacy.script.ModPeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Process-local event bus for actions ASTRA itself controls.
 *
 * These are launcher/app events, not Minecraft world or gameplay events.
 * Delivery is synchronous on the publishing thread; listeners that need a
 * specific thread must post to their own executor.
 */
public final class AstraAppEventBus {
    public enum Type {
        APP_STARTED("astraAppStarted"),
        DASHBOARD_ACTION("astraDashboardAction"),
        WORLD_FOLDER_SELECTED("astraWorldFolderSelected"),
        BACKUP_COMPLETED("astraBackupCompleted"),
        BACKUP_FAILED("astraBackupFailed"),
        RESTORE_COMPLETED("astraRestoreCompleted"),
        RESTORE_FAILED("astraRestoreFailed"),
        SCRIPT_IMPORTED("astraScriptImported"),
        SCRIPT_ENABLED("astraScriptEnabled"),
        SCRIPT_DISABLED("astraScriptDisabled"),
        RUNTIME_STARTED("astraRuntimeStarted");

        public final String callbackName;

        Type(String callbackName) {
            this.callbackName = callbackName;
        }
    }

    public interface Listener {
        void onEvent(Event event);
    }

    public interface Subscription {
        void unsubscribe();
    }

    private static final int MAX_LISTENERS = 128;
    private static final int MAX_REPORTED_ERRORS = 32;
    private static final AstraAppEventBus DEFAULT = new AstraAppEventBus();

    private final List<Registration> listeners = new ArrayList<>();

    public static AstraAppEventBus getDefault() {
        return DEFAULT;
    }

    public synchronized Subscription subscribe(Listener listener) {
        if (listener == null) throw new IllegalArgumentException("Listener is required");
        if (listeners.size() >= MAX_LISTENERS) {
            throw new IllegalStateException("ASTRA event listener limit reached");
        }
        Registration registration = new Registration(listener);
        listeners.add(registration);
        return registration;
    }

    /**
     * Publishes an event to a stable listener snapshot. One failing listener
     * does not prevent other listeners from receiving the same event.
     */
    public PublishReport publish(Type type, Object... arguments) {
        Event event = new Event(type, arguments);
        List<Registration> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<>(listeners);
        }

        int delivered = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (Registration registration : snapshot) {
            if (!registration.active) continue;
            try {
                registration.listener.onEvent(event);
                delivered++;
            } catch (RuntimeException error) {
                failed++;
                if (errors.size() < MAX_REPORTED_ERRORS) {
                    String detail = error.getMessage();
                    if (detail == null || detail.trim().isEmpty()) {
                        detail = error.getClass().getSimpleName();
                    }
                    if (detail.length() > 256) detail = detail.substring(0, 255) + "…";
                    errors.add(detail);
                }
            }
        }
        return new PublishReport(delivered, failed, errors);
    }

    public synchronized int listenerCount() {
        return listeners.size();
    }

    public static final class Event {
        private final Type type;
        private final Object[] arguments;
        private final ModPeEvent scriptEvent;

        Event(Type type, Object... arguments) {
            if (type == null) throw new IllegalArgumentException("Event type is required");
            Object[] supplied = arguments == null ? new Object[0] : arguments;
            this.type = type;
            this.scriptEvent = new ModPeEvent(type.callbackName, supplied);
            this.arguments = this.scriptEvent.getArguments();
        }

        public Type getType() {
            return type;
        }

        public String getCallbackName() {
            return type.callbackName;
        }

        public Object[] getArguments() {
            return arguments.clone();
        }

        /** Converts only to an ASTRA-prefixed script callback, never a game hook. */
        public ModPeEvent toModPeEvent() {
            return new ModPeEvent(type.callbackName, arguments);
        }

        @Override
        public String toString() {
            return getCallbackName() + java.util.Arrays.deepToString(arguments);
        }
    }

    public static final class PublishReport {
        public final int delivered;
        public final int failed;
        public final List<String> errors;

        PublishReport(int delivered, int failed, List<String> errors) {
            this.delivered = delivered;
            this.failed = failed;
            this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
        }
    }

    private final class Registration implements Subscription {
        private final Listener listener;
        private volatile boolean active = true;

        Registration(Listener listener) {
            this.listener = listener;
        }

        @Override
        public void unsubscribe() {
            synchronized (AstraAppEventBus.this) {
                if (!active) return;
                active = false;
                listeners.remove(this);
            }
        }
    }
}
