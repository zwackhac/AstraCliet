# ARMv7 NMod Loader Reference Review

Review date: 2026-12-30

Status: read-only reference analysis. No third-party source or binary was copied into ASTRA.

## Why this repository matters

The InPie/ModdedMCPE-Android project is a useful ARMv7 architecture reference. Its app Gradle configuration filters the app build to `armeabi-v7a`. Its launcher selects an NMod support directory for the active ABI, arranges native library loading, and enters a dedicated game activity/process.

Relevant upstream files:
- [App ABI configuration](https://github.com/InPie/ModdedMCPE-Android/blob/main/app/build.gradle)
- [Launcher native-library setup](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/operator/Launcher.java)
- [Game process activity](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/AgentMainActivity.java)
- [NMod preparation](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/operator/instance/NModPreparer.java)

The architecture is more than a simple launcher-side `.so` load: native libraries are prepared for the game runtime and loaded through the game-side process arrangement. Its use of Android class-loader internals is implementation-sensitive; ASTRA should not copy that reflection-based mechanism without a separate Android-version compatibility review.

## Security review findings

### 1. Manifest override paths need containment validation

In the reviewed source, `NModPackage` checks whether override entries exist in the package ZIP by concatenating the support/assets prefix with manifest-provided paths. The reviewed `FileOverrider`, `JsonOverrider`, and `TextOverrider` then construct source and destination `File` objects from those names without an evident canonical-path containment check.

This is a code-review finding, not a demonstrated exploit. A crafted NMod manifest and matching archive entry may cause a path to resolve outside the intended assets root unless validated before file access.

Relevant upstream files:
- [NModPackage.java](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/mod/nmod/NModPackage.java)
- [FileOverrider.java](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/mod/nmod/overrider/FileOverrider.java)
- [JsonOverrider.java](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/mod/nmod/overrider/JsonOverrider.java)
- [TextOverrider.java](https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/mod/nmod/overrider/TextOverrider.java)

### 2. Base-asset extraction also uses raw ZIP entry names

`NModPreparer` checks only that a game APK entry name starts with `assets/` before using the raw entry name in a destination `File`. The extraction path shown in the reviewed code does not visibly call a path validator or verify canonical containment. This should also be treated as a defensive review finding; it is separate from the manifest override path issue.

The reviewed copy helper streams until EOF without a per-entry or cumulative byte ceiling. ASTRA should not copy this unbounded extraction pattern.

### 3. ZIP resource lifecycle should be explicit

The reviewed `NModPackage` retains a `ZipFile` field and exposes streams from it. The inspected class does not expose a close/dispose method. Call-site ownership should be verified before adopting this pattern so ZIP handles and entry streams are closed deterministically.

## ASTRA design decision

ASTRA already has `WorldArchivePathValidator`, which rejects absolute paths, traversal components, backslashes, colon characters, duplicate paths, and file/directory collisions. Its tests cover traversal and collision cases.

For any future NMod or mod-asset importer, ASTRA should:
1. Validate every archive entry path and every manifest-provided relative path before constructing a destination `File`.
2. Resolve and compare canonical paths to prove the destination remains inside the intended staging root.
3. Enforce archive-entry count, per-entry size, total expanded size, and compression-ratio limits.
4. Use try-with-resources for ZIP entries and output streams, and stage changes before atomically promoting a completed result.
5. Keep native loading disabled until the exact game process, ABI, game version, library identity, and loading lifecycle are independently verified.

## Compatibility boundary

The upstream project's ARMv7 build configuration proves that it builds an ARMv7 application; it does not prove compatibility with ASTRA's target Minecraft version or device. ASTRA's current debug APK contains its own ARMv7 native libraries only. It does not include `libminecraftpe.so` and does not contain a production Minecraft event adapter or native game hook.

This document records architecture and security lessons only. It does not authorize copying or redistributing upstream code or binaries; any reuse requires a separate license and compatibility review.
