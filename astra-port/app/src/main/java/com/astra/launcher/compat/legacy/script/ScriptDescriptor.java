package com.astra.launcher.compat.legacy.script;

import java.io.File;

/** Metadata for a locally stored legacy ModPE script. */
public final class ScriptDescriptor {
    public final String id;
    public final String displayName;
    public final long sizeBytes;
    public final long modifiedAt;
    public final boolean enabled;

    ScriptDescriptor(String id, File file, boolean enabled) {
        this.id = id;
        this.displayName = id;
        this.sizeBytes = file.length();
        this.modifiedAt = file.lastModified();
        this.enabled = enabled;
    }
}
