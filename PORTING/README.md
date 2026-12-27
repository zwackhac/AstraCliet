# ASTRA BlockLauncher port

This repository tracks the original BlockLauncher source as a pinned Git submodule at
`upstream/MCPELauncher`. The upstream project is archived and its last master commit
is pinned in the parent Git tree; update it deliberately rather than tracking a moving branch.

## Port status

- [x] Preserve the original upstream source as a submodule without rewriting its history.
- [x] Add an isolated modern NDK build configuration targeting 32-bit ARMv7 only.
- [x] Add a small native ABI probe so CI can verify the toolchain and output ABI.
- [ ] Migrate the original Java/Android application from Ant to Gradle.
- [ ] Port the original native engine away from the removed `gnustl_shared` runtime.
- [ ] Replace legacy Android APIs and verify runtime integration on Android 12.
- [ ] Validate game-specific compatibility against an authorized Minecraft installation.

## Why the native probe is separate

The upstream `jni/Android.mk` links against private game libraries such as
`libminecraftpe.so` and `libfmod.so`, and contains version-sensitive native patching.
Those libraries are not included here. The probe intentionally does not link to or
modify Minecraft; it only confirms that the modern NDK can build an ARMv7 shared library.

## Build locally

Install Android NDK r27c (or another NDK with the required toolchain), then run:

```sh
cd astra-port/native
$ANDROID_NDK_HOME/ndk-build
```

Expected output: `libs/armeabi-v7a/libastra_port_probe.so`.

## Licensing and redistribution

The upstream BlockLauncher repository is primarily Apache-2.0, but its README identifies
third-party components under separate licenses (including EPL and LGPL components).
Review each upstream license before redistributing binaries or modified third-party code.
Do not add proprietary Minecraft or FMOD libraries to this repository.
