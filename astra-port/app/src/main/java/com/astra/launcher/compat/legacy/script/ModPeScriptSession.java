package com.astra.launcher.compat.legacy.script;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.EvaluatorException;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

/**
 * Activity-scoped ModPE script session. Keeps one isolated Rhino scope alive
 * for lifecycle callbacks; it does not provide Minecraft game access.
 */
public final class ModPeScriptSession {
    private static final int MAX_SOURCE_CHARS = 256 * 1024;
    private static final int MAX_INSTRUCTIONS = 250_000;
    private static final long MAX_RUNTIME_NANOS = 1_500_000_000L;

    private final String sourceName;
    private final ModPeApi.Host host;
    private Scriptable scope;
    private boolean closed;

    public ModPeScriptSession(String sourceName, ModPeApi.Host host) {
        this.sourceName = sourceName == null ? "legacy-script" : sourceName;
        this.host = host == null ? ModPeApi.NO_OP_HOST : host;
    }

    public synchronized void load(String source) {
        if (closed) throw new IllegalStateException("Session is closed");
        if (scope != null) throw new IllegalStateException("Script already loaded");
        if (source == null || source.trim().isEmpty() || source.length() > MAX_SOURCE_CHARS) {
            throw new IllegalArgumentException("Script is empty or exceeds 256 KiB");
        }
        LimitedFactory factory = new LimitedFactory();
        Context context = factory.enterContext();
        try {
            configure(context);
            scope = context.initSafeStandardObjects(null, true);
            ModPeApi.install(scope, host);
            context.evaluateString(scope, source, sourceName, 1, null);
        } catch (RuntimeException error) {
            scope = null;
            throw error;
        } catch (StackOverflowError | OutOfMemoryError error) {
            scope = null;
            throw new EvaluatorException("Script ran out of " + resource(error));
        } finally {
            Context.exit();
        }
    }

    public synchronized boolean dispatch(String callback, Object... args) {
        if (closed || scope == null) return false;
        if (!isAllowed(callback)) throw new IllegalArgumentException("Unsupported callback");
        LimitedFactory factory = new LimitedFactory();
        Context context = factory.enterContext();
        try {
            configure(context);
            Object value = ScriptableObject.getProperty(scope, callback);
            if (!(value instanceof Function)) return false;
            try {
                ((Function) value).call(
                        context, scope, scope, args == null ? new Object[0] : args);
            } catch (RuntimeException error) {
                String detail = error.getMessage();
                if (detail == null || detail.trim().isEmpty()) {
                    detail = error.getClass().getSimpleName();
                }
                throw new EvaluatorException(
                        "Callback '" + callback + "' failed: " + detail);
            } catch (StackOverflowError | OutOfMemoryError error) {
                throw new EvaluatorException(
                        "Callback '" + callback + "' failed: out of " + resource(error));
            }
            return true;
        } finally {
            Context.exit();
        }
    }

    public synchronized void close() {
        closed = true;
        scope = null;
    }

    private static String resource(Error error) {
        return error instanceof StackOverflowError ? "stack" : "memory";
    }

    private static boolean isAllowed(String callback) {
        return ModPeCallbackRegistry.isSupportedName(callback);
    }

    private static void configure(Context context) {
        context.setOptimizationLevel(-1);
        context.setLanguageVersion(Context.VERSION_ES6);
        context.setClassShutter(className -> false);
        context.setInstructionObserverThreshold(10_000);
    }

    private static final class LimitedFactory extends ContextFactory {
        private final long deadline = System.nanoTime() + MAX_RUNTIME_NANOS;
        private int instructions;

        @Override
        protected void observeInstructionCount(Context context, int count) {
            instructions += count;
            if (instructions > MAX_INSTRUCTIONS || System.nanoTime() > deadline) {
                throw new EvaluatorException("Script execution limit exceeded");
            }
        }
    }
}
