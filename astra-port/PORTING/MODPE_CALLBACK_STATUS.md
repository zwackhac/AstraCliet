# ModPE callback runtime status

## Implemented in the launcher runtime

The local script manager accepts only the callback names listed by
`ModPeCallbackRegistry`:

- `newLevel`
- `leaveGame`
- `modTick`
- `attackHook`
- `useItem`
- `destroyBlock`
- `entityAddedHook`
- `entityRemovedHook`
- `entityHurtHook`
- `entityDeathHook`
- `projectileHitEntityHook`
- `procCmd`
- `chatHook`
- `serverMessageReceiveHook`
- `levelEventHook`

This is a callback-name allow-list for the isolated JavaScript runtime. It is
not evidence that Minecraft Bedrock emits these events to ASTRA, and it does
not verify argument counts, argument types, or legacy-to-Bedrock semantics.

## Launcher event bridge

`ModPeRuntimeEventBridge` owns a bounded `ModPeEventQueue` for one runtime
lifecycle. The script manager starts and stops the bridge with its existing
Start enabled / Stop all actions. The bridge rejects posts before start and
after stop, drains only when explicitly called by a host-selected thread, and
clears queued events before dispatching `leaveGame` during shutdown.

The Activity does not currently post or drain Minecraft events. There is no
verified Bedrock event source, so this integration establishes lifecycle and
queue ownership only; it does not provide live in-game callbacks.

## Native/game event source contract

`ModPeEventSource` defines the boundary expected of a future verified
adapter. `ModPeEventSourceController` coordinates that source with the runtime
bridge: it starts the script runtime before event observation, queues events,
records source errors, and shuts down the source before closing script sessions.
If source startup fails, it stops the bridge so the runtime is not left half-live.

The controller is covered by JVM tests using a fake event source. These tests
validate lifecycle and queue wiring only; they do not simulate or prove a real
Minecraft integration. The source interface provides a listener for immutable
`ModPeEvent` values, an error callback, and explicit start/stop/running lifecycle
methods.

The contract requires an adapter to:
- Roll back partial registration if startup fails.
- Stop observing and prevent listener calls after `stop()` returns.
- Forward immutable event envelopes only; never execute JavaScript on a
  native/game callback thread.
- Leave script execution to the host-selected thread that drains the queue.

This is an interface only. No production implementation is connected or
claimed. The next adapter must be backed by evidence from the exact matching
APK/DEX and native library, including method descriptors, registration paths,
argument semantics, and thread/looper behavior.

## Still not implemented

- A verified event source from the target Minecraft Bedrock process.
- Verified JNI prototypes and native symbol addresses for the exact target
  package/version/ABI/library hash.
- Verified conversion from real game events to legacy ModPE callback arguments.
- A reviewed game-world Host implementation.

Until those items are verified, the Activity deliberately uses a disconnected
Host: player coordinates are unavailable, tile reads return the inert default,
and tile writes return false. The runtime can load scripts and exercise
launcher-side callback dispatch tests, but cannot modify the Minecraft world.

## Safety / compatibility gate

Do not add guessed offsets, guessed JNI prototypes, or guessed native function
signatures to a patch profile. Native patching remains disabled unless an exact
reviewed profile and a separately reviewed runtime adapter are present.
