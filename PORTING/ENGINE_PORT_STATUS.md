# Native BlockLauncher engine port status

## Honest status

The native BlockLauncher game engine is **not ported** into the Gradle app yet. The app now builds two separate native libraries: `libastra_port_probe.so` for ABI diagnostics and `libastra_engine.so` for an isolated ASTRA engine-core lifecycle/JNI boundary. The upstream `upstream/MCPELauncher` submodule is source reference material, not a linked runtime.

## What the pinned upstream engine actually depends on

At pinned upstream revision `75dccc348ef7a136e916a8231f266c62fb71ca96`:

- `jni/modscript.cpp` contains the legacy ModPE-to-Java callback bridge and hooks
  into game objects such as GameMode, Player, Level and MinecraftClient.
- `jni/modscript_nextgen.cpp` and `jni/modscript_renderer.cpp` contain additional
  script and rendering integration.
- `jni/mcpelauncher.h` and `jni/mcpe/*.h` describe version-sensitive game layouts,
  classes and vtables.
- `jni/dobby.cpp`, `jni/dobby_public.h`, native patching and symbol lookup files
  provide the hook / symbol machinery.
- The upstream `jni/Android.mk` links `-lminecraftpe` and `-lfmod`, imports
  TinySubstrate, and builds ARM-specific assembly and fake-symbol stubs.

These are not generic JNI components. They rely on the exact Minecraft native ABI,
symbol names, object layouts, vtable indices, and supporting native libraries.

## Why the old engine cannot simply be enabled

The current Astra app targets Android API 26+ and NDK 27 with C++17. The upstream
project uses an older Ant/NDK build and a historical Minecraft native interface.
A successful ARMv7 compile alone would not prove that its hooks are safe or compatible.

Minecraft Bedrock 26.71 has not yet been validated against the pinned BlockLauncher
symbols or object layouts. The project also does not bundle proprietary Minecraft or
FMOD libraries. Enabling the old hook code without a verified game ABI risks crashes
or memory corruption, so the Gradle build intentionally does not compile or load it.

## Port sequence

1. **Build isolation:** migrate only self-contained upstream native utilities into a
   separate ARMv7 static target; keep all game hooks excluded.
2. **JNI contract:** define a stable Java/native boundary for engine lifecycle,
   callback dispatch, errors and capability reporting.
3. **Game adapter:** implement a version-specific adapter only after the target
   Minecraft build's exported symbols, required libraries and ABI have been verified.
4. **Hook validation:** test attach/detach, callback thread ownership, JNI reference
   lifetime and failure rollback before exposing any ModPE game APIs.
5. **Feature migration:** bring over ModPE callbacks and renderer hooks in small,
   independently testable groups.

## Current safe boundary

- ARMv7 native library load and ABI reporting: implemented.
- Isolated native engine-core initialize/status/shutdown JNI lifecycle: implemented; this is not a Minecraft adapter.
- Rhino script parsing and restricted callback sessions: implemented.
- Live Minecraft process attachment: not implemented.
- Live world/player/block/entity APIs: not implemented.
- Native rendering hooks: not implemented.
- Minecraft 26.71 compatibility: unverified.

Do not label this port as a working BlockLauncher engine until the game adapter and
in-game integration tests pass on the target Bedrock build.
## MCPE target preflight

`GameTargetInspector` now reports the installed package version name/code, target SDK, native-library directory path/existence, split-APK count, device ABIs and APK source path. This is read-only metadata obtained through PackageManager. Android's app sandbox still prevents ASTRA from opening another app's private native libraries, so this preflight does not extract symbols or patch the installed package. The next implementation step is a user-selected, legally obtained APK input and offline patch plan; live process hooks remain disabled until the exact 26.71 native ABI is verified.
