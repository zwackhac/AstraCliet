# BedrockTools typed event system: reference review

## Scope and pinned source

Reviewed the public `QYCottage/BedrockTools` release tag `v1.5.18`
(published 2026-12-18), including its README, event headers, EventBus, and
`src/core/GameHooks.cpp`.

This is a source-level reference review. It does not establish that the
implementation supports ASTRA's Minecraft build or ARMv7 target.

## What is present in the source

The project declares a typed event system with these event types in
`include/bedrocktools/events/Event.hpp`:

- Frame
- LocalPlayerTick
- ClientInstanceUpdate
- Attack
- MouseInput
- ScreenState
- LocalPlayerPreTick
- GameModeAction
- ContainerSlotSelected

`LocalPlayerPreTickEvent` and `LocalPlayerTickEvent` each contain a
`sdk::Player*` member named `player`.

The README shows a consumer subscribing to `LocalPlayerTickEvent` through a
`RuntimeListener`. `src/core/GameHooks.cpp` contains a `tickDetour` that
publishes `LocalPlayerPreTickEvent`, calls the original tick function, and
then publishes `LocalPlayerTickEvent`. This is direct source evidence that
these typed events are implemented in this project; it is not a ModPE
`modTick` implementation or a proof of target-version compatibility.

## EventBus behavior and lifecycle caveat

`include/bedrocktools/events/EventBus.hpp` provides:
- typed `subscribe<Event>()` and raw subscription;
- monotonically assigned subscription IDs;
- priority ordering;
- `unsubscribe(id)`; and
- typed/raw `publish()`.

The publisher copies the listener list while holding a shared lock, releases
the lock, and then invokes the copied callbacks synchronously. Therefore,
`unsubscribe(id)` prevents later publications from finding that listener,
but it does **not** guarantee that a callback already copied by an in-flight
publication cannot still run afterward. ASTRA must not treat this EventBus
pattern as satisfying a strict "no callback after stop returns" contract
without an additional quiescence mechanism.

The inspected tick detour publishes directly on the caller's thread; the
reviewed code does not marshal these events to a separate executor. Any
consumer must respect the callback thread and avoid running script work there.

## ARM and compatibility limits

The BedrockTools README explicitly lists a 64-bit ARM device
(`arm64-v8a`) as a system requirement and documents an ARM64-only Android
build command. Its inspected GameHooks implementation calls
`resolveArm64Address`, and the signature database contains AArch64 instruction
patterns. This is not a ready-made ARMv7 implementation.

The README requires a Minecraft Bedrock version supported by the corresponding
BedrockTools release, but the reviewed README does not provide a definitive
compatibility matrix for ASTRA's target build. No support claim for ASTRA's
target version is made here.

The event enum includes `LocalPlayerTick` and several UI/game-mode events, but
does not declare a `newLevel`/world-loaded event. The signature ID list having
names such as `LevelInit` or `LevelDtor` is not by itself evidence that a
public world lifecycle event is published.

## ASTRA decision

1. Treat BedrockTools as an architectural reference only.
2. Do not import its ARM64 binary or present it as compatible with ASTRA ARMv7.
3. Keep `LocalPlayerTickEvent` as evidence that a separate native project
   implements a typed local-player tick callback, not proof that ASTRA can use
   the same callback on its target.
4. Preserve the strict lifecycle rule: stop must wait for or otherwise exclude
   in-flight callbacks before closing the runtime.
5. Keep `newLevel` and a world-loaded callback marked `UNVERIFIED` until an
   exact, supported API contract for ASTRA's target is evidenced.

## Licensing note

The reviewed BedrockTools repository declares the MIT License. This note only
records that source metadata; ASTRA does not copy BedrockTools source or
binaries, and the Preloader dependency has separate licensing considerations.

## Source files reviewed

Pinned to BedrockTools tag `v1.5.18`:
- `README.md`
- `LICENSE`
- `include/bedrocktools/events/Event.hpp`
- `include/bedrocktools/events/EventBus.hpp`
- `include/bedrocktools/events/Events.hpp`
- `include/bedrocktools/events/LocalPlayerPreTickEvent.hpp`
- `include/bedrocktools/events/LocalPlayerTickEvent.hpp`
- `include/bedrocktools/events/FrameEvent.hpp`
- `src/core/GameHooks.cpp`
- `include/bedrocktools/memory/Signatures.hpp`
