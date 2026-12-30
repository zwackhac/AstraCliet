# ASTRA Client

ASTRA is an Android ARMv7 launcher shell and a gradual porting effort for Minecraft Bedrock / MCPE. The current build is an early **debug APK**, not a completed BlockLauncher replacement.

## What the current app includes

- Detects the installed Minecraft Bedrock package (`com.mojang.minecraftpe`) and hands off to its normal launch activity.
- World backup and restore through Android's folder and document pickers. Restores create a separate world folder and do not overwrite an existing world.
- Local `.mcpack` / `.mcaddon` archive management.
- Local ModPE `.js` script import and a restricted launcher-process runtime.
- Offline APK and native-library inspection, including ELF ABI checks and SHA-256 evidence export.
- An isolated native engine-core lifecycle and patch-engine self-test using test memory only.

## What is not implemented

- No attachment to, injection into, or live patching of the Minecraft process.
- No verified native patch profile for Minecraft Bedrock 1.26.71.1. The native profile registry is intentionally empty.
- No working BlockLauncher game adapter, in-game ModPE world/player/block APIs, or native rendering hooks.
- The native self-test does not prove Minecraft compatibility.
- The current Android app build targets `armeabi-v7a` and is distributed as a debug build.

Do not treat the current APK as a working BlockLauncher port or as a live Minecraft patcher. Minecraft-specific integration remains blocked until an exact build and ABI can be independently inspected and a reviewed adapter is implemented.

## Build configuration

- Android application ID: `com.astra.launcher`
- App version: `0.1.0-port`
- Minimum Android API: 26
- Compile / target SDK: 35
- Android NDK: 27.2.12479018
- Java: 17
- Native app ABI: `armeabi-v7a`

From the repository root, with Android SDK/NDK and Gradle installed:

```sh
gradle -p astra-port :app:testDebugUnitTest
gradle -p astra-port :app:assembleDebug
```

The APK output is:

```
astra-port/app/build/outputs/apk/debug/app-debug.apk
```

## Downloading the CI debug APK

1. Open [ASTRA Android ARMv7 APK workflow runs](https://github.com/zwackhac/AstraCliet/actions/workflows/astra-android-apk.yml).
2. Open a successful run for the branch you want.
3. Under **Artifacts**, download `astra-armv7-debug`.

GitHub Actions artifacts are temporary and may expire. Use the run's exact commit SHA when matching an APK to source.

## Project safety boundary

The installed-game inspector only reads package metadata exposed by Android. Offline inspection operates on files explicitly selected by the user. The native patch engine's self-test targets isolated test memory; it is not connected to Minecraft. Android security checks such as Play Protect are expected and should not be bypassed.
