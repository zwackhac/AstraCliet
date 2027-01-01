# ASTRA Bedrock Script API Event Boundary

Status: research/documentation only. This file does not claim that ASTRA currently hosts or hooks the Minecraft Script API.

## Official API event groups

Microsoft documents four event collections:

| Collection | Scope | Examples / notes |
|---|---|---|
| `world.beforeEvents` | World actions before they occur | `playerBreakBlock`, `playerInteractWithBlock`, `itemUse`. Before-event listeners have restrictions: gameplay-state mutation APIs generally cannot be called there. |
| `world.afterEvents` | World actions after they occur | `playerJoin`, `playerLeave`, `playerPlaceBlock`, `playerInteractWithBlock`, inventory changes. |
| `system.beforeEvents` | System lifecycle | Startup and shutdown signals. |
| `system.afterEvents` | Script messaging | Receives `/scriptevent` messages. |

The exact members and availability depend on the installed `@minecraft/server` API version and stable/experimental channel. Check the versioned reference and changelog before marking an individual event as supported. Some documented members are explicitly pre-release.

## Tick and ModPE distinction

- `system.currentTick` exposes the current Script API tick count.
- `system.run` / `system.runInterval` schedule Script API callbacks.
- These are not proof of a native ModPE `modTick` callback.
- Script API events run inside Minecraft's supported add-on scripting environment. An external companion app cannot subscribe to them merely by importing the TypeScript package.

## ASTRA capability rules

Use explicit capability states:

- `SUPPORTED`: verified implementation exists for the exact host and API version.
- `UNAVAILABLE`: the host does not expose the capability.
- `NOT_VERIFIED`: documentation or research exists, but no implementation/device evidence.
- `PRE_RELEASE`: the referenced API member is marked pre-release; do not promise stable behavior.

Do not map Script API events directly to ModPE callbacks unless a separately reviewed adapter proves equivalent semantics, lifecycle, thread behavior, and version compatibility.

## Current ASTRA status

- Official Script API event reference: researched.
- ASTRA-hosted `@minecraft/server` runtime: not implemented.
- Native ModPE event source: not verified.
- `modTick`, `newLevel`, `onItemUse` native compatibility: not verified.
- No native patch or injection behavior is enabled by this documentation.

## Official references

- Working With Events: https://learn.microsoft.com/en-us/minecraft/creator/documents/scripting/events?view=minecraft-bedrock-stable
- WorldBeforeEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldbeforeevents?view=minecraft-bedrock-stable
- WorldAfterEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldafterevents?view=minecraft-bedrock-stable
- System class: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/System?view=minecraft-bedrock-stable
