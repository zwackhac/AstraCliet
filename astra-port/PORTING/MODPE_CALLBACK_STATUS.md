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

## Still not implemented

- A verified event source from the target Minecraft Bedrock process.
- Verified JNI prototypes and native symbol addresses for the exact target
  package/version/ABI/library hash.
- Event argument conversion and thread/looper dispatch rules.
- A reviewed game-world Host implementation.

Until those items are verified, the Activity deliberately uses a disconnected
Host: player coordinates are unavailable, tile reads return the inert default,
and tile writes return false. The runtime can load scripts and exercise
launcher-side callback dispatch tests, but cannot modify the Minecraft world.

## Safety / compatibility gate

Do not add guessed offsets, guessed JNI prototypes, or guessed native function
signatures to a patch profile. Native patching remains disabled unless an exact
reviewed profile and a separately reviewed runtime adapter are present.
