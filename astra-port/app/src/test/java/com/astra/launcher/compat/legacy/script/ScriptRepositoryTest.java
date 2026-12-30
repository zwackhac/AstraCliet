package com.astra.launcher.compat.legacy.script;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public final class ScriptRepositoryTest {
    @Rule public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    private ScriptRepository repository() throws Exception {
        return new ScriptRepository(new File(temporaryFolder.getRoot(), "scripts"));
    }

    @Test
    public void importsListsAndReadsJavaScript() throws Exception {
        ScriptRepository repository = repository();
        repository.importScript("Hello.JS",
                new ByteArrayInputStream("clientMessage('hi');".getBytes(StandardCharsets.UTF_8)));

        List<ScriptDescriptor> scripts = repository.listScripts();
        assertEquals(1, scripts.size());
        assertEquals("Hello.js", scripts.get(0).id);
        assertEquals("clientMessage('hi');", repository.readSource("Hello.js"));
        assertFalse(scripts.get(0).enabled);
    }

    @Test
    public void rejectsUnsafeAndEmptyScriptNames() throws Exception {
        ScriptRepository repository = repository();
        String[] invalid = {"../escape.js", "folder/script.js", ".js", "bad..name.js", "no.txt"};
        for (String name : invalid) {
            try {
                repository.importScript(name, new ByteArrayInputStream(new byte[0]));
                fail("Expected filename to be rejected: " + name);
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("filename"));
            }
        }
        assertTrue(repository.listScripts().isEmpty());
    }

    @Test
    public void rejectsNullInputWithoutCreatingScript() throws Exception {
        ScriptRepository repository = repository();
        try {
            repository.importScript("missing.js", null);
            fail("Null input must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("content"));
        }
        assertTrue(repository.listScripts().isEmpty());
    }

    @Test
    public void oversizedImportDoesNotReplaceExistingScript() throws Exception {
        ScriptRepository repository = repository();
        repository.importScript("stable.js",
                new ByteArrayInputStream("old source".getBytes(StandardCharsets.UTF_8)));

        InputStream oversized = new InputStream() {
            private long remaining = (long) ScriptRepository.MAX_SCRIPT_BYTES + 1;
            @Override public int read() {
                if (remaining-- <= 0) return -1;
                return 'x';
            }
            @Override public int read(byte[] buffer, int offset, int length) {
                if (remaining <= 0) return -1;
                int count = (int) Math.min(remaining, length);
                java.util.Arrays.fill(buffer, offset, offset + count, (byte) 'x');
                remaining -= count;
                return count;
            }
        };
        try {
            repository.importScript("stable.js", oversized);
            fail("Oversized script must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("256 KiB"));
        }
        assertEquals("old source", repository.readSource("stable.js"));
        assertEquals(1, repository.listScripts().size());
    }

    @Test
    public void enabledStatePersistsAcrossRepositoryInstancesAndIsRemovedOnDelete()
            throws Exception {
        File directory = new File(temporaryFolder.getRoot(), "persistent-scripts");
        Map<String, Boolean> values = new HashMap<>();
        ScriptEnabledStore store = new ScriptEnabledStore() {
            @Override public boolean isEnabled(String id) {
                return Boolean.TRUE.equals(values.get(id));
            }
            @Override public void setEnabled(String id, boolean enabled) {
                values.put(id, enabled);
            }
            @Override public void remove(String id) {
                values.remove(id);
            }
        };

        ScriptRepository first = new ScriptRepository(directory, store);
        first.importScript("persist.js",
                new ByteArrayInputStream("clientMessage('persist');"
                        .getBytes(StandardCharsets.UTF_8)));
        first.setEnabled("persist.js", true);

        ScriptRepository reopened = new ScriptRepository(directory, store);
        assertTrue(reopened.isEnabled("persist.js"));
        assertTrue(reopened.listScripts().get(0).enabled);

        reopened.setEnabled("persist.js", false);
        assertFalse(first.isEnabled("persist.js"));
        reopened.setEnabled("persist.js", true);
        reopened.deleteScript("persist.js");
        assertFalse(values.containsKey("persist.js"));
    }

    @Test
    public void deleteRemovesScriptFromLibrary() throws Exception {
        ScriptRepository repository = repository();
        repository.importScript("remove.js",
                new ByteArrayInputStream("".getBytes(StandardCharsets.UTF_8)));
        repository.deleteScript("remove.js");
        assertTrue(repository.listScripts().isEmpty());
        try {
            repository.readSource("remove.js");
            fail("Deleted script must not be readable");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void enforcesMaximumScriptLibraryCountAndAllowsReplacement() throws Exception {
        ScriptRepository repository = repository();
        for (int i = 0; i < ScriptRepository.MAX_SCRIPTS; i++) {
            repository.importScript("script-" + i + ".js",
                    new ByteArrayInputStream(new byte[0]));
        }
        assertEquals(64, repository.listScripts().size());
        repository.importScript("script-0.js",
                new ByteArrayInputStream("replacement".getBytes(StandardCharsets.UTF_8)));
        assertEquals("replacement", repository.readSource("script-0.js"));
        try {
            repository.importScript("overflow.js", new ByteArrayInputStream(new byte[0]));
            fail("Script library limit must be enforced");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("64"));
        }
        assertEquals(64, repository.listScripts().size());
    }

    @Test
    public void importLimitMatchesRuntimeLimitAndAllowsDownloadNames() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("scripts").toFile();
        ScriptRepository repository = new ScriptRepository(dir);
        repository.importScript("mod (1).js",
                new java.io.ByteArrayInputStream(new byte[256 * 1024]));
        try {
            repository.importScript("big.js",
                    new java.io.ByteArrayInputStream(new byte[256 * 1024 + 1]));
            org.junit.Assert.fail("Expected oversized script to be rejected");
        } catch (java.io.IOException expected) {
            org.junit.Assert.assertEquals(1, repository.listScripts().size());
        }
    }
}
