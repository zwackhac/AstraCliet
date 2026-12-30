package com.astra.launcher.compat.legacy.script;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Host used while there is no Minecraft adapter. Game calls return the same inert values as
 * before, but say so in the log once. Script output is bounded so a loop cannot flood the UI.
 */
public final class DisconnectedHost implements ModPeApi.Host {
    static final int MAX_MESSAGES = 200;
    static final int MAX_MESSAGE_CHARS = 1000;

    private final Consumer<String> log;
    private final Set<String> warned = new HashSet<>();
    private int messages;

    public DisconnectedHost(Consumer<String> log) {
        this.log = log;
    }

    @Override public void clientMessage(String message) {
        if (messages > MAX_MESSAGES) return;
        if (messages++ == MAX_MESSAGES) {
            log.accept("Further script messages are hidden for this run.");
            return;
        }
        String text = String.valueOf(message);
        if (text.length() > MAX_MESSAGE_CHARS) text = text.substring(0, MAX_MESSAGE_CHARS) + "…";
        log.accept("[script] " + text);
    }

    @Override public double getPlayerX() { unavailable("getPlayerX"); return Double.NaN; }
    @Override public double getPlayerY() { unavailable("getPlayerY"); return Double.NaN; }
    @Override public double getPlayerZ() { unavailable("getPlayerZ"); return Double.NaN; }
    @Override public int getTile(int x, int y, int z) { unavailable("getTile"); return 0; }
    @Override public boolean setTile(int x, int y, int z, int blockId, int data) {
        unavailable("setTile");
        return false;
    }

    private void unavailable(String function) {
        if (warned.add(function)) {
            log.accept("WARNING " + function + " has no effect: no Minecraft adapter is connected.");
        }
    }
}
