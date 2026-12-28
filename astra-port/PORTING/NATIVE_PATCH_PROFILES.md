# Native patch profiles

ASTRA uses an exact-binary compatibility gate before any future BlockLauncher
native adapter may be considered.

## Identity required

A reviewed profile must pin all of the following:

- Android package name (currently expected to be `com.mojang.minecraftpe`)
- exact package version code
- ABI (the current target is `armeabi-v7a`)
- SHA-256 of the extracted `libminecraftpe.so`
- at least one independently verified native symbol fingerprint
- explicit review approval

The offline APK inspector now reports both the APK SHA-256 and the extracted
Minecraft library SHA-256. The latter is the identity key for the native game
binary; APK-level hashes alone are not a substitute.

## Current status

There are deliberately **zero active profiles** in the repository. No MCBE
26.71 binary has been supplied and audited in this work session, so the
compatibility gate must remain blocked.

Even a profile match does not enable patching. The native runtime adapter,
symbol resolver, object-layout checks, and safe attach/detach lifecycle must
be separately implemented and reviewed before the gate can ever return
`allowed=true`.

Do not add guessed offsets, symbol names, vtable indices, or library hashes.
Do not access another app's private data directory or attempt to attach across
Android's application sandbox.
