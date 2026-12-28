package com.astra.launcher.compat.legacy.script;

import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

/**
 * Small, explicitly allow-listed ModPE compatibility surface.
 * A real game adapter must be supplied by a separately verified integration.
 */
public final class ModPeApi {
    private static final int MAX_CLIENT_MESSAGE_CHARS = 16 * 1024;
    public interface Host {
        void clientMessage(String message);
        double getPlayerX();
        double getPlayerY();
        double getPlayerZ();
        int getTile(int x, int y, int z);
        boolean setTile(int x, int y, int z, int blockId, int data);
    }

    static final Host NO_OP_HOST = new Host() {
        @Override public void clientMessage(String message) { }
        @Override public double getPlayerX() { return Double.NaN; }
        @Override public double getPlayerY() { return Double.NaN; }
        @Override public double getPlayerZ() { return Double.NaN; }
        @Override public int getTile(int x, int y, int z) { return 0; }
        @Override public boolean setTile(int x, int y, int z, int blockId, int data) {
            return false;
        }
    };

    private ModPeApi() {
    }

    public static void install(Scriptable scope, Host host) {
        define(scope, "clientMessage", new ApiFunction("clientMessage", host));
        define(scope, "getPlayerX", new ApiFunction("getPlayerX", host));
        define(scope, "getPlayerY", new ApiFunction("getPlayerY", host));
        define(scope, "getPlayerZ", new ApiFunction("getPlayerZ", host));
        define(scope, "getTile", new ApiFunction("getTile", host));
        define(scope, "setTile", new ApiFunction("setTile", host));
    }

    private static void define(Scriptable scope, String name, ApiFunction function) {
        ScriptableObject.defineProperty(
                scope,
                name,
                function,
                ScriptableObject.READONLY | ScriptableObject.PERMANENT
        );
    }

    private static final class ApiFunction extends BaseFunction {
        private final String name;
        private final Host host;

        ApiFunction(String name, Host host) {
            this.name = name;
            this.host = host;
        }

        @Override
        public String getFunctionName() {
            return name;
        }

        @Override
        public Object call(Context context, Scriptable scope, Scriptable thisObject,
                           Object[] args) {
            switch (name) {
                case "clientMessage":
                    requireExactArgs(args, 1, "clientMessage");
                    String message = Context.toString(args[0]);
                    if (message.length() > MAX_CLIENT_MESSAGE_CHARS) {
                        throw Context.reportRuntimeError("clientMessage exceeds 16 KiB");
                    }
                    host.clientMessage(message);
                    return Context.getUndefinedValue();
                case "getPlayerX":
                    requireExactArgs(args, 0, "getPlayerX");
                    return host.getPlayerX();
                case "getPlayerY":
                    requireExactArgs(args, 0, "getPlayerY");
                    return host.getPlayerY();
                case "getPlayerZ":
                    requireExactArgs(args, 0, "getPlayerZ");
                    return host.getPlayerZ();
                case "getTile":
                    requireExactArgs(args, 3, "getTile");
                    return host.getTile(integer(args[0]), integer(args[1]), integer(args[2]));
                case "setTile":
                    if (args.length < 4 || args.length > 5) {
                        throw Context.reportRuntimeError("setTile expects 4 or 5 arguments");
                    }
                    int data = args.length == 5 ? integer(args[4]) : 0;
                    return host.setTile(integer(args[0]), integer(args[1]),
                            integer(args[2]), integer(args[3]), data);
                default:
                    throw Context.reportRuntimeError("Unknown ModPE function");
            }
        }

        private static int integer(Object value) {
            double number = Context.toNumber(value);
            if (Double.isNaN(number) || Double.isInfinite(number)
                    || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE
                    || number != Math.rint(number)) {
                throw Context.reportRuntimeError("Expected a finite 32-bit integer");
            }
            return (int) number;
        }

        private static void requireExactArgs(Object[] args, int count, String function) {
            if (args.length != count) {
                throw Context.reportRuntimeError(
                        function + " expects exactly " + count + " argument(s)");
            }
        }
    }
}
