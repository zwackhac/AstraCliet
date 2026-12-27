# ASTRA migration checkpoints

## Implemented in this branch

- Original BlockLauncher source pinned as a Git submodule.
- Modern Gradle Android application shell.
- Android 11+ package visibility declaration for Minecraft Bedrock.
- Installed-game detection and launch handoff.
- NDK 27.2 native probe restricted to `armeabi-v7a`.
- CI workflow for the ARMv7 native build.

## Not yet ported

The original BlockLauncher Java implementation depends on a custom Minecraft
`MainActivity` class and legacy support projects that are not part of this
repository. The original JNI engine also links against game-private libraries
and version-specific symbols. These pieces must not be blindly linked against
a current Minecraft release.

The next migration tasks are to isolate the independent Java modules
(add-on import, script management, resource-pack handling), replace obsolete
support libraries, and introduce explicit compatibility adapters. The old
Minecraft activity subclass and native patch layer remain disabled until
there is a verified, authorized compatibility interface for the target game.

## Current APK behavior

The initial ASTRA APK is a launcher shell: it detects the installed package
`com.mojang.minecraftpe` and hands off to its normal launch activity. It does
not inject code, patch the game, or claim BlockLauncher mod compatibility.
