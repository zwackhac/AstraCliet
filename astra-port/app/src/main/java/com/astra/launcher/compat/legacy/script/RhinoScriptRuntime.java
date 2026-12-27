package com.astra.launcher.compat.legacy.script;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.EvaluatorException;
import org.mozilla.javascript.Scriptable;

/**
 * Restricted JavaScript runtime foundation for legacy script migration.
 * Only the explicitly supplied ModPeApi.Host bridge is visible to scripts.
 */
public final class RhinoScriptRuntime {
    private static final int MAX_SOURCE_CHARS = 256 * 1024;
    private static final int INSTRUCTION_LIMIT = 250_000;
    private static final long TIME_LIMIT_NANOS = 1_500_000_000L;

    private RhinoScriptRuntime() {
    }

    public static Object evaluate(String source, String sourceName) {
        return evaluate(source, sourceName, ModPeApi.NO_OP_HOST);
    }

    public static Object evaluate(String source, String sourceName, ModPeApi.Host host) {
        if (source == null || source.trim().isEmpty() || source.length() > MAX_SOURCE_CHARS) {
            throw new IllegalArgumentException("Script is empty or exceeds 256 KiB.");
        }

        LimitedContextFactory factory = new LimitedContextFactory();
        Context context = factory.enterContext();
        try {
            context.setOptimizationLevel(-1);
            context.setLanguageVersion(Context.VERSION_ES6);
            context.setClassShutter(className -> false);

            Scriptable scope = context.initSafeStandardObjects(null, true);
            ModPeApi.install(scope, host == null ? ModPeApi.NO_OP_HOST : host);
            return context.evaluateString(
                    scope,
                    source,
                    sourceName == null ? "legacy-script" : sourceName,
                    1,
                    null
            );
        } finally {
            Context.exit();
        }
    }

    private static final class LimitedContextFactory extends ContextFactory {
        private final long deadlineNanos = System.nanoTime() + TIME_LIMIT_NANOS;
        private int instructions;

        @Override
        protected Context makeContext() {
            Context context = super.makeContext();
            context.setInstructionObserverThreshold(10_000);
            return context;
        }

        @Override
        protected void observeInstructionCount(Context context, int instructionCount) {
            instructions += instructionCount;
            if (instructions > INSTRUCTION_LIMIT || System.nanoTime() > deadlineNanos) {
                throw new EvaluatorException("Script execution limit exceeded.");
            }
        }
    }
}
