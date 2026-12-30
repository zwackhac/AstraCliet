package com.astra.launcher.compat.legacy.script;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public final class ModPeRunnerTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private final List<String> log = new ArrayList<>();
    private final List<ModPeRunner.State> states = new ArrayList<>();
    private final ArrayDeque<Runnable> work = new ArrayDeque<>();
    private final Set<String> enabled = new HashSet<>();

    private ScriptRepository repository() throws Exception {
        return new ScriptRepository(folder.newFolder(), new ScriptEnabledStore() {
            @Override public boolean isEnabled(String id) { return enabled.contains(id); }
            @Override public void setEnabled(String id, boolean on) {
                if (on) enabled.add(id); else enabled.remove(id);
            }
            @Override public void remove(String id) { enabled.remove(id); }
        });
    }

    private static void add(ScriptRepository repository, String name, String source, boolean on)
            throws Exception {
        repository.importScript(name,
                new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));
        repository.setEnabled(name, on);
    }

    private ModPeRunner runner(ScriptRepository repository) {
        return new ModPeRunner(repository, work::add, Runnable::run, new ModPeRunner.Listener() {
            @Override public void onState(ModPeRunner.State state) { states.add(state); }
            @Override public void onLog(String line) { log.add(line); }
        });
    }

    private void runWork() {
        while (!work.isEmpty()) work.remove().run();
    }

    private boolean logged(String text) {
        for (String line : log) if (line.contains(text)) return true;
        return false;
    }

    @Test
    public void importedEnabledScriptsStartStopAndStartAgain() throws Exception {
        ScriptRepository repository = repository();
        add(repository, "on (1).js", "function newLevel(){clientMessage('hello')}"
                + "function leaveGame(){clientMessage('bye')}", true);
        add(repository, "off.js", "function newLevel(){clientMessage('should not run')}", false);
        ModPeRunner runner = runner(repository);
        for (int run = 0; run < 2; run++) {
            log.clear();
            assertTrue(runner.start());
            assertFalse(runner.start());
            runWork();
            assertEquals(ModPeRunner.State.RUNNING, runner.state());
            assertTrue(logged("[script] hello"));
            assertFalse(logged("should not run"));
            assertTrue(runner.stop());
            runWork();
            assertEquals(ModPeRunner.State.STOPPED, runner.state());
            assertTrue(logged("[script] bye"));
        }
    }

    @Test
    public void stopWhileStartingEndsStoppedAndRunsLeaveGame() throws Exception {
        ScriptRepository repository = repository();
        add(repository, "a.js", "function leaveGame(){clientMessage('bye')}", true);
        ModPeRunner runner = runner(repository);
        runner.start();
        assertTrue(runner.stop());
        assertFalse(runner.stop());
        runWork();
        assertEquals(ModPeRunner.State.STOPPED, runner.state());
        assertFalse(states.contains(ModPeRunner.State.RUNNING));
        assertTrue(logged("[script] bye"));
    }

    @Test
    public void nothingEnabledOrNothingLoadableReturnsToStopped() throws Exception {
        ScriptRepository repository = repository();
        ModPeRunner runner = runner(repository);
        runner.start();
        runWork();
        assertEquals(ModPeRunner.State.STOPPED, runner.state());
        add(repository, "broken.js", "var = ;", true);
        runner.start();
        runWork();
        assertEquals(ModPeRunner.State.STOPPED, runner.state());
        assertTrue(logged("ERROR broken.js"));
    }

    @Test
    public void callbackErrorsAreLoggedAndOtherScriptsKeepRunning() throws Exception {
        ScriptRepository repository = repository();
        add(repository, "bad.js", "function newLevel(){throw new Error('boom')}", true);
        add(repository, "good.js", "function newLevel(){clientMessage('fine')}", true);
        ModPeRunner runner = runner(repository);
        runner.start();
        runWork();
        assertEquals(ModPeRunner.State.RUNNING, runner.state());
        assertTrue(logged("boom"));
        assertTrue(logged("[script] fine"));
    }

    @Test
    public void gameCallsWarnOnceAndMessagesAreBounded() throws Exception {
        ScriptRepository repository = repository();
        add(repository, "a.js", "function newLevel(){getPlayerX();getPlayerX();"
                + "for(var i=0;i<1000;i++)clientMessage('m')}", true);
        ModPeRunner runner = runner(repository);
        runner.start();
        runWork();
        int warnings = 0;
        int messages = 0;
        for (String line : log) {
            if (line.startsWith("WARNING getPlayerX")) warnings++;
            if (line.equals("[script] m")) messages++;
        }
        assertEquals(1, warnings);
        assertEquals(DisconnectedHost.MAX_MESSAGES, messages);
    }

    @Test
    public void stackOverflowFromAScriptCallIsAScriptError() {
        ModPeScriptSession session = new ModPeScriptSession("deep", new DisconnectedHost(line -> {
            throw new StackOverflowError();
        }));
        try {
            session.load("clientMessage('x')");
            fail("Expected a script error");
        } catch (org.mozilla.javascript.EvaluatorException expected) {
            assertTrue(expected.getMessage().contains("out of stack"));
        }
    }
}
