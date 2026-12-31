# Preloader ARMv7 adapter investigation

## Status

This work adds `PreloaderEventSource` (an adapter shape behind `ModPeEventSource`) with a test-only fake backend, next to the existing standalone test fake source. It does not contain a Minecraft hook, a Preloader SDK integration, or a production backend. Nothing in the launcher constructs the adapter.

## Current ASTRA boundary

ASTRA defines `ModPeEventSource` with `start(Listener)`, idempotent `stop()`, and `isRunning()`. `ModPeEventSourceController` starts the runtime, registers the source, queues immutable `ModPeEvent` values through `ModPeRuntimeEventBridge`, and stops the source before closing the runtime.

A production adapter must guarantee:
- registration either succeeds completely or rolls back before returning an error;
- no listener callback occurs after `stop()` returns;
- callbacks enqueue events only and never execute script code on a game-owned thread;
- event names, argument meaning, and callback threading are verified for the exact target build.

If the backend cannot remove a registration, the adapter stops delivering, reports the failure, and refuses to restart until a later `stop()` removes it.

## License

Reviewed snapshot: LiteLDev/preloader-android at `cc08b40a31471d3e2dedb267f5f17b28da2b0604`. No license file was found in it, and GitHub reported no license. Do not copy, bundle, or redistribute SDK source or `lib/ARM/libGlossHook.a` without permission from the authors. The upstream GlossHook license does not automatically license the SDK wrapper or bundled binary, and the version of the bundled binary was not verified. This is an engineering note, not legal advice.

## Compatibility blockers

1. **Process boundary.** ASTRA hands off to the installed Minecraft app. In-process hooks must run inside the game process, so the SDK cannot work with the current launch path.
2. **JNI names.** Exported JNI symbols are bound to `org.levimc.launcher.*` classes. ASTRA's package is `com.astra.launcher`.
3. **Lifecycle.** The SDK's game hooks install once, return no status to the caller, are not removed, and a partial install is not rolled back.
4. **Events.** The reviewed game hooks cover pause menu and HUD state only. No `newLevel` or `modTick` equivalent was found. `ModMenuBridge.cpp` and the public headers were not reviewed.
5. **ABI safety.** Hook rules are selected by Minecraft version only. The matching does not check ABI, so it would not stop arm64 rules being applied to ARMv7.
6. **Build.** The SDK needs CMake 3.22+ and C++20 and downloads dependencies at configure time. ASTRA uses ndk-build, so the SDK would need a separate module or a prebuilt library.

## Required Minecraft evidence

- Confirmation that the target release ships an `armeabi-v7a` `libminecraftpe.so`, obtained lawfully.
- Its exact version and SHA-256.
- For each callback: a signature verified against that binary, argument types and meaning, calling thread, and safe removal behaviour.

SDK ABI support and a passing ARMv7 build are not proof of game compatibility.

## Safe next steps

1. Obtain written licensing terms before considering distribution.
2. Record the target library's identity with ASTRA's evidence export.
3. Prefer a documented, supported event API where available.
4. Keep any future native integration isolated behind `ModPeEventSource`.

The fake source and fake backend are test infrastructure only. They must never be selected by the production launcher as a substitute for Minecraft events.
