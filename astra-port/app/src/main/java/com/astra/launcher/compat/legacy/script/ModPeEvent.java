package com.astra.launcher.compat.legacy.script;

/**
 * Immutable, validated event envelope between a future verified game adapter
 * and the launcher-side script runtime. It deliberately carries only scalar
 * values; it does not claim any Bedrock callback signature is verified.
 */
public final class ModPeEvent {
    private static final int MAX_ARGUMENTS = 8;
    private static final int MAX_STRING_ARGUMENT_CHARS = 16 * 1024;

    private final String callback;
    private final Object[] arguments;

    public ModPeEvent(String callback, Object... arguments) {
        ModPeCallbackRegistry.requireSupportedName(callback);
        Object[] supplied = arguments == null ? new Object[0] : arguments;
        if (supplied.length > MAX_ARGUMENTS) {
            throw new IllegalArgumentException("Too many event arguments");
        }
        this.callback = callback;
        this.arguments = supplied.clone();
        for (Object argument : this.arguments) {
            if (!isSafeScalar(argument)) {
                throw new IllegalArgumentException(
                        "Event arguments must be null, String, Boolean, or primitive numeric wrappers");
            }
        }
    }

    public String getCallback() {
        return callback;
    }

    public Object[] getArguments() {
        return arguments.clone();
    }

    private static boolean isSafeScalar(Object value) {
        if (value == null || value instanceof Boolean) return true;
        if (value instanceof String) return ((String) value).length() <= MAX_STRING_ARGUMENT_CHARS;
        if (value instanceof Byte || value instanceof Short
                || value instanceof Integer || value instanceof Long) return true;
        if (value instanceof Float) return !Float.isNaN((Float) value)
                && !Float.isInfinite((Float) value);
        if (value instanceof Double) return !Double.isNaN((Double) value)
                && !Double.isInfinite((Double) value);
        return false;
    }
}
