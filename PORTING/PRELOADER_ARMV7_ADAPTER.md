# Preloader ARMv7 adapter investigation

## Status

This branch contains a test-only event source and an integration decision record. It does not contain a Minecraft hook, a Preloader SDK integration, or a production event source.

## Current ASTRA boundary

ASTRA already defines `ModPeEventSource` with `start(Listener)`, idempotent `stop()`, and `isRunning()`. `ModPeEventSourceController` starts the runtime, registers the source, queues immutable `ModPeEvent` values through `ModPeRuntimeEventBridge`, and stops the source before closing the runtime.

A production adapter must guarantee:
- registration either succeeds completely or rolls back before returning an error;
- no listener callback occurs after `stop()` returns;
- callbacks enqueue events only and never execute script code on a game-owned thread;
- event names, argument meaning, and callback threading are verified for the exact target build.

## Preloader SDK blockers

The reviewed SDK snapshot is `cc08b40`. Its repository did not include a license file. Do not copy, bundle, or redistribute SDK source or `libGlossHook.a` without explicit permission from the authors. The upstream GlossHook license does not automatically license the SDK wrapper or bundled binary.

The SDK's JNI entry points use the `org.levimc.launcher.*` package names. ASTRA cannot assume these resolve in its own package. The current launcher hands off to the installed Minecraft app, while in-process hooks must execute inside the game process. A separate process boundary is therefore a fundamental integration blocker.

The reviewed hooks did not establish ModPE-compatible `newLevel` or `modTick` events. Hook installation and teardown also do not meet ASTRA's source lifecycle contract without a verified rollback and stop mechanism.

ARMv7 build configuration alone is not proof of game compatibility. No production adapter should be enabled until the exact ARMv7 game library is obtained lawfully and its identity, ABI, callback signatures, arguments, and threading are independently verified.

## Safe next steps

1. Obtain written permission and licensing terms for the SDK and any bundled binary before considering distribution.
2. Confirm whether the exact target Minecraft release has an ARMv7 build and record its SHA-256.
3. Prefer a documented, supported event API where available.
4. Keep any future native integration isolated behind `ModPeEventSource`.
5. Require lifecycle, rollback, thread, and compatibility tests before connecting it to the script runtime.

The fake source in this branch is test infrastructure only. It must never be selected by the production launcher as a substitute for Minecraft events.
