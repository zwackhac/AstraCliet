# ARMv7 launcher reference review

## Scope

Reviewed public repository `InPie/ModdedMCPE-Android` at its `main` branch
on 2027-01-01. This review is limited to its README, Android ABI/build
configuration, and the script controller/native script sample.

## Findings

- The app build configuration selects `armeabi-v7a`, so this is a relevant
  historical ARMv7 comparison.
- The README lists older tested Bedrock versions: 1.2.9, 1.5, 1.16.201.01,
  and 1.17.41.01. It does not list the newer ASTRA target build.
- The README explicitly says NMods have not been tested in recent builds and
  are incomplete. Development documentation and the Modding API Toolbox are
  listed as TODO items.
- The reviewed Java `ScriptController` exposes a single custom JNI action.
  The matching native implementation logs a message and displays a toast;
  it is not a Minecraft event dispatcher.
- A code search of the repository did not find `newLevel`, `modTick`, or
  `callScriptMethod`. This is a bounded search result, not proof about every
  unindexed file or historical revision.
- The repository declares AGPL-3.0. ASTRA does not copy or port its source.

## ASTRA decision

This repository is useful as evidence that an ARMv7 launcher build exists,
but it is **not a verified ModPE event source** for ASTRA. Its published
version list does not establish compatibility with newer Bedrock releases,
and the reviewed script sample does not implement game events.

Do not adopt its native hook implementation as a shortcut to event access.
Keep ASTRA's `newLevel`, `modTick`, and other gameplay callbacks marked
`UNVERIFIED` until an exact, supported callback contract is established for
the intended game build and ABI.

## Sources reviewed

- Repository: https://github.com/InPie/ModdedMCPE-Android
- README: https://github.com/InPie/ModdedMCPE-Android/blob/main/README.md
- ARMv7 application configuration:
  https://github.com/InPie/ModdedMCPE-Android/blob/main/app/build.gradle
- Script controller:
  https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/java/org/endercore/android/mod/script/ScriptController.java
- Native script sample:
  https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/src/main/cpp/mjscript.cpp
- EnderCore build configuration:
  https://github.com/InPie/ModdedMCPE-Android/blob/main/endercore/build.gradle
