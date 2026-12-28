# ASTRA BlockLauncher port

This repository tracks the original BlockLauncher source as a pinned Git submodule at
`upstream/MCPELauncher`. The upstream project is archived; update the pinned commit
deliberately rather than tracking a moving branch.

## Current implementation

- [x] Preserve the upstream source and history as a pinned Git submodule.
- [x] Add a modern Gradle Android application shell.
- [x] Detect and launch an installed Minecraft Bedrock package.
- [x] Restrict the Android APK native ABI to `armeabi-v7a`.
- [x] Add a small native ABI probe using modern NDK build settings.
- [x] Add GitHub Actions workflows for native and APK builds.
- [x] Add JVM tests and a GitHub Actions workflow for the restricted legacy script session.
- [ ] Migrate independent BlockLauncher Java modules into Gradle.
- [ ] Replace obsolete support libraries and old Android APIs.
- [ ] Port the legacy native engine and validate it against a supported game interface.

## Build

The APK is built in GitHub Actions using Gradle 8.9, Android Gradle Plugin 8.7.3,
JDK 17 and Android NDK 27.2. The output is an ARMv7 debug APK.

## Compatibility boundary

The first APK is only a launcher shell: it detects `com.mojang.minecraftpe`
and starts its regular launch activity. It does not inject code, patch game files,
or claim BlockLauncher mod compatibility.

The upstream native engine references private Minecraft/FM0D libraries and
version-sensitive native symbols. Those components are not bundled here and
must not be assumed compatible with Minecraft 26.71.

## Licensing

Most upstream code is Apache-2.0, but the upstream README identifies third-party
components under separate licenses, including EPL and LGPL components. Review
individual licenses before redistributing any copied or modified component.
Do not add proprietary Minecraft or FMOD libraries to this repository.


## Legacy script test coverage

The Android module includes JVM tests for allow-listed callback dispatch, the small host API surface, rejection of unknown callbacks, and recovery after a syntax error. The test workflow runs `:app:testDebugUnitTest` on pushes to the ARMv7 port branch. These tests validate the isolated Rhino compatibility layer only; they do not validate Minecraft integration.

## Native bridge status

The Android shell now loads `libastra_port_probe.so` through a small JNI
diagnostics bridge and displays the compiled ABI and pointer width. This is
a build/runtime verification step only. It does not attach to the Minecraft
process, resolve game symbols, or dispatch live ModPE callbacks.


### Legacy script safety checks

The legacy script test workflow provisions Gradle 8.9 directly and runs from the
`astra-port` project directory. Unit tests cover callback dispatch, retry after
syntax errors, the allow-listed host API, Java class-access denial, and strict
integer validation for block coordinates. These tests validate the isolated
Rhino compatibility layer only; they do not demonstrate Minecraft event
integration or in-game block access.
