package com.astra.launcher.compat.legacy.script;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;

/**
 * Bounded, serialized event queue for a future verified game-event adapter.
 * Producers may enqueue from different threads; exactly one caller drains at
 * a time. Draining is explicit so the host controls the callback thread.
 */
public final class ModPeEventQueue {
    public static final int DEFAULT_CAPACITY = 256;
    public static final int MAX_DRAIN_BATCH = 64;
    private static final int MAX_REPORTED_ERRORS = 100;
    private static final int MAX_ERROR_CHARS = 512;

    private final Queue<ModPeEvent> pending = new ArrayDeque<>();
    private final ModPeEventDispatcher dispatcher;
    private final int capacity;
    private boolean closed;
    private boolean draining;

    public ModPeEventQueue(ModPeEventDispatcher dispatcher) {
        this(dispatcher, DEFAULT_CAPACITY);
    }

    public ModPeEventQueue(ModPeEventDispatcher dispatcher, int capacity) {
        if (dispatcher == null) throw new IllegalArgumentException("Dispatcher is required");
        if (capacity < 1) throw new IllegalArgumentException("Capacity must be positive");
        this.dispatcher = dispatcher;
        this.capacity = capacity;
    }

    /** Returns false when closed or full; events are never silently overwritten. */
    public synchronized boolean enqueue(ModPeEvent event) {
        if (event == null) throw new IllegalArgumentException("Event is required");
        if (closed || pending.size() >= capacity) return false;
        pending.add(event);
        return true;
    }

    /**
     * Dispatches at most maxEvents on the calling thread. A concurrent or
     * reentrant drain returns an empty report rather than running callbacks in
     * parallel. Events queued by callbacks remain eligible for this batch.
     */
    public DrainReport drain(int maxEvents) {
        if (maxEvents < 1 || maxEvents > MAX_DRAIN_BATCH) {
            throw new IllegalArgumentException("Drain batch must be between 1 and "
                    + MAX_DRAIN_BATCH);
        }
        synchronized (this) {
            if (closed || draining) return snapshot(0, 0, 0, Collections.<String>emptyList());
            draining = true;
        }

        int processed = 0;
        int invoked = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        try {
            while (processed < maxEvents) {
                ModPeEvent event;
                synchronized (this) {
                    if (closed) break;
                    event = pending.poll();
                }
                if (event == null) break;
                processed++;
                try {
                    ModPeScriptManager.DispatchReport report = dispatcher.dispatch(event);
                    invoked += report.invoked;
                    failed += report.failed;
                    for (String detail : report.errors) addBoundedError(errors, detail);
                } catch (RuntimeException error) {
                    failed++;
                    String detail = error.getMessage();
                    addBoundedError(errors, detail == null ? error.getClass().getSimpleName() : detail);
                }
            }
        } finally {
            synchronized (this) {
                draining = false;
            }
        }
        synchronized (this) {
            return snapshot(processed, invoked, failed, errors);
        }
    }

    public synchronized void close() {
        closed = true;
        pending.clear();
    }

    public synchronized int size() {
        return pending.size();
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    private static void addBoundedError(List<String> errors, String message) {
        if (errors.size() >= MAX_REPORTED_ERRORS) return;
        String safe = message == null || message.trim().isEmpty()
                ? "Unknown event dispatch error" : message;
        if (safe.length() > MAX_ERROR_CHARS) {
            safe = safe.substring(0, MAX_ERROR_CHARS - 1) + "…";
        }
        errors.add(safe);
    }

    private DrainReport snapshot(int processed, int invoked, int failed, List<String> errors) {
        return new DrainReport(processed, invoked, failed, pending.size(), closed, errors);
    }

    public static final class DrainReport {
        public final int processed;
        public final int invoked;
        public final int failed;
        public final int remaining;
        public final boolean closed;
        public final List<String> errors;

        DrainReport(int processed, int invoked, int failed, int remaining,
                boolean closed, List<String> errors) {
            this.processed = processed;
            this.invoked = invoked;
            this.failed = failed;
            this.remaining = remaining;
            this.closed = closed;
            List<String> bounded = new ArrayList<>();
            if (errors != null) {
                for (String error : errors) {
                    if (bounded.size() >= MAX_REPORTED_ERRORS) break;
                    String safe = error == null || error.trim().isEmpty()
                            ? "Unknown event dispatch error" : error;
                    if (safe.length() > MAX_ERROR_CHARS) {
                        safe = safe.substring(0, MAX_ERROR_CHARS - 1) + "…";
                    }
                    bounded.add(safe);
                }
            }
            this.errors = Collections.unmodifiableList(bounded);
        }

        public boolean hasErrors() {
            return failed > 0;
        }
    }
}
