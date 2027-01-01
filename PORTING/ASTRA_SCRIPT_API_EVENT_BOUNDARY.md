# ASTRA Bedrock Script API Event Boundary

Status: research/catalog only. This document does not claim that ASTRA currently hosts or hooks the Minecraft Script API.

## Official API event groups

Microsoft documents four event collections:

| Collection | Scope | Examples / notes |
|---|---|---|
| `world.beforeEvents` | World actions before they occur | `itemUse`, `playerBreakBlock`, `playerInteractWithBlock`, `playerInteractWithEntity`. Before-event listeners have restrictions: gameplay-state mutation APIs generally cannot be called there. |
| `world.afterEvents` | World actions after they occur | `itemUse`, `playerJoin`, `playerLeave`, `playerPlaceBlock`, `playerSpawn`, `playerInteractWithBlock`, `playerInventoryItemChange`. |
| `system.beforeEvents` | System lifecycle | `startup` and `shutdown`; `watchdogTerminate` is marked pre-release. |
| `system.afterEvents` | Script messaging | `scriptEventReceive` receives `/scriptevent` messages. |

Important stability detail: Microsoft marks `world.beforeEvents.playerPlaceBlock` as pre-release, while `world.afterEvents.playerPlaceBlock` is listed in the stable WorldAfterEvents reference. The registry keeps these as separate entries.

The exact members and availability depend on the installed `@minecraft/server` API version and stable/experimental channel. Check the versioned reference and changelog before marking an individual event as available for a target Minecraft build.

## Tick and ModPE distinction

- `system.currentTick` exposes the current Script API tick count.
- `system.run` and `system.runInterval` schedule callbacks in the Script API runtime.
- These are not native ModPE `modTick` callbacks.
- Script API events run inside Minecraft's supported add-on scripting environment. An external companion app cannot subscribe to them merely by importing the TypeScript package.

## API version note for the historical ASTRA target

The Microsoft `@minecraft/server` module page currently lists stable `2.12.0` and a newer beta track; Microsoft's versioning guide explains that script-module semver is independent of the Minecraft product-version number. A community-maintained 26.70 release table associates stable `2.12.0` with Bedrock 26.70 and notes a measurement on Windows 1.26.71.1. That community measurement is not an official Microsoft compatibility guarantee and is not an Android-device test.

Therefore ASTRA records `2.12.0` only as a **candidate stable baseline** for further add-on testing against 1.26.71.1. Do not treat this as proof that every catalogued event exists in that build, or that ASTRA's launcher runtime can subscribe to it. Confirm the exact API dependency in Minecraft and on the target Android device before calling an event compatible.

## ASTRA event registry model

The Java `EventCapabilityRegistry` separates two facts:

1. Reference state: `DOCUMENTED_STABLE`, `DOCUMENTED_PRE_RELEASE`, or `NOT_VERIFIED`.
2. Runtime boundary: `MINECRAFT_ADDON_SCRIPT_RUNTIME_ONLY` or `NO_VERIFIED_MINECRAFT_GAME_EVENT_SOURCE`.

A documented Microsoft event is not automatically an ASTRA feature. ASTRA does not currently host `@minecraft/server` in its launcher-side Rhino runtime.

Legacy callbacks such as `modTick`, `newLevel`, `leaveGame`, `useItem`, `destroyBlock`, and `attackHook` remain `NOT_VERIFIED` because no exact, reviewed Minecraft game event source and callback mapping is connected.

Do not map Script API events directly to ModPE callbacks unless a separately reviewed adapter proves equivalent semantics, lifecycle, thread behavior, argument mapping, and version compatibility.

## Current ASTRA status

- Official Script API event catalog: documented in code and tests.
- Script Manager: displays the runtime boundary summary.
- ASTRA-hosted `@minecraft/server` runtime: not implemented.
- Native ModPE event source: not verified.
- Actual in-game event delivery: not implemented or device-verified.
- No native patch or injection behavior is enabled by this documentation.

## Official references

- Working With Events: https://learn.microsoft.com/en-us/minecraft/creator/documents/scripting/events?view=minecraft-bedrock-stable
- WorldBeforeEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldbeforeevents?view=minecraft-bedrock-stable
- WorldAfterEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldafterevents?view=minecraft-bedrock-stable
- SystemBeforeEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/systembeforeevents?view=minecraft-bedrock-stable
- SystemAfterEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/systemafterevents?view=minecraft-bedrock-stable
- System: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/system?view=minecraft-bedrock-stable
