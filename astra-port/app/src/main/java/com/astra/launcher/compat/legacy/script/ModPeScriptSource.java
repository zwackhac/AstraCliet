package com.astra.launcher.compat.legacy.script;

import java.io.IOException;
import java.util.List;

/** Read-only source contract used by the ModPE runtime controller. */
public interface ModPeScriptSource {
    List<ScriptDescriptor> listScripts();
    String readSource(String fileName) throws IOException;
}
