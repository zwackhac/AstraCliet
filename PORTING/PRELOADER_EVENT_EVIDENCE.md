# Preloader event evidence review

## Scope and pinned source

Reviewed the public `LiteLDev/preloader-android` source snapshot at commit
`cc08b40a31471d3e2dedb267f5f17b28da2b0604` (2026-11-05). This note records
what is declared and dispatched in that snapshot. It does not establish
compatibility with any particular Minecraft release or authorize bundling
Preloader code or binaries.

## Evidence classifications

- **API-CONTRACT-VERIFIED**: the pinned public header declares the callback
  type/event values and the implementation contains the matching dispatch path.
- **SOURCE-STATE-ONLY**: source contains an internal state wrapper or hook
  prototype, but the target Minecraft binary/signature has not been verified.
- **NOT-FOUND-IN-SNAPSHOT**: no declaration or implementation for the named
  event was found in this reviewed source snapshot.

## Verified Preloader APIs (not Minecraft world events)

| API | Public contract | Dispatch evidence | Classification and limits |
| --- | --- | --- | --- |
| Touch input | `pl::input::TouchEvent { action, pointerId, x, y }`; callback is `bool(const TouchEvent&)` in `include/pl/Input.hpp`. | `InputJni.cpp` calls `DispatchTouch`; `InputBridge.cpp` copies registered callbacks and invokes them synchronously. | **API-CONTRACT-VERIFIED** for Preloader input. Header describes it as input delivered from the Android view. Not a world/block/player event. |
| Key input | `pl::input::KeyEvent { keyCode, unicodeChar, isKeyDown }`; callback is `bool(const KeyEvent&)`. | `InputJni.cpp` calls `DispatchKeyEvent`; `InputBridge.cpp` invokes registered callbacks. | **API-CONTRACT-VERIFIED** for Preloader input. Not a Minecraft lifecycle or gameplay event. |
| Text input | `pl::input::TextInputEvent { text }`; callback is `bool(const TextInputEvent&)`. | `InputJni.cpp` decodes the Java string and calls `DispatchTextInput`. | **API-CONTRACT-VERIFIED** for committed text input. Fallback code may dispatch code points as key events; not a game event. |
| Mouse input | `pl::input::MouseEvent { button, isDown }`; callback is `bool(const MouseEvent&)`. | `InputJni.cpp` calls `DispatchMouse`; `InputBridge.cpp` dispatches registered callbacks. | **API-CONTRACT-VERIFIED** for Preloader input. Not a game-world event. |
| Mod Menu button | `ButtonEvent` values: `Click`, `Down`, `Up`, `StateChanged`, `Scroll`. Callback: `void(string_view buttonId, ButtonEvent event, float value)`. | `ExternalModBridgeJni.cpp` forwards the Java bridge event to `DispatchRegisteredButtonEvent`; `ModMenuBridge.cpp` finds and invokes the registered callback. | **API-CONTRACT-VERIFIED** for Mod Menu button interaction. This is UI interaction, not a Minecraft game event. |
| Module keybind | `ModuleInfo::onKeybind(moduleId, key, isDown)` in `include/pl/ModMenu.hpp`. | `ModMenuBridge.cpp` registers a Preloader key-input callback and dispatches matching configured keybinds. | **API-CONTRACT-VERIFIED** for configured Mod Menu keybinds. The underlying input is Android-view input, not a game tick. |

For input callbacks, the C++ dispatch functions invoke callbacks synchronously on
the thread that calls the corresponding JNI dispatch entry point. The reviewed
snapshot does not establish the exact host-side thread for every entry point.
ASTRA must not assume a game/main-thread callback guarantee.

## Game screen state hooks

`src/pl/runtime/GameHooks.cpp` contains internal wrappers for:
- pause-menu destructor and open methods;
- HUD-screen destructor and open methods; and
- an `isShowingMenu` query wrapper.

These wrappers update boolean state queried by JNI methods in
`InputJni.cpp`. They are **SOURCE-STATE-ONLY**, not a general-purpose event
API. The signature rules are loaded from version-ranged data in
`GameHookRules.cpp`; the inspected code does not itself prove that any rule
matches the target Minecraft binary or ARMv7 ABI.

The hook setup is guarded by `std::call_once`. A failed/partial setup is not a
verified usable event source. No callback removal/rollback guarantee was found
for these game hooks in the reviewed implementation.

## Events not verified in this snapshot

- `newLevel`: **NOT-FOUND-IN-SNAPSHOT**.
- `modTick`: **NOT-FOUND-IN-SNAPSHOT**.
- Player, block, item-use, world-load, or world-unload ModPE-compatible events:
  **NOT-FOUND-IN-SNAPSHOT** as a documented Preloader event contract.

This is a bounded finding about the pinned snapshot, not proof that no other
branch, SDK, or supported API could ever expose such events.

## ASTRA integration decision

1. Do not map Android input or Mod Menu callbacks to `newLevel`, `modTick`,
   or other gameplay callbacks.
2. Keep these API contracts separate from a future Minecraft event source.
3. Any future game event remains `UNVERIFIED` until its exact callback contract,
   target version, ABI, argument meaning, calling thread, and lifecycle are
   independently evidenced.
4. Do not enable a production Preloader backend from this source review. ASTRA
   currently launches the installed Minecraft process separately, and the
   reviewed Preloader SDK snapshot has unresolved process-boundary, package/JNI,
   build, hook-lifecycle, and licensing blockers.

## Source files reviewed

Pinned to `cc08b40a31471d3e2dedb267f5f17b28da2b0604`:
- `include/pl/Input.hpp`
- `include/pl/ModMenu.hpp`
- `src/pl/runtime/InputBridge.cpp`
- `src/pl/runtime/InputJni.cpp`
- `src/pl/runtime/ModMenuBridge.cpp`
- `src/pl/runtime/ModMenuBridge.h`
- `src/pl/runtime/ExternalModBridgeJni.cpp`
- `src/pl/runtime/GameHooks.cpp`
- `src/pl/runtime/GameHooks.h`
- `src/pl/runtime/GameHookRules.cpp`

This is a source-evidence inventory only. No Preloader SDK source or native
binary is copied into ASTRA by this document.


## Historical ModPE contract (reference only)

A separate historical BlockLauncher `ScriptManager.java` source mirror shows
how the legacy ModPE names were forwarded:
- `setLevelCallback(boolean hasLevel, boolean isRemote)` calls the script
  method `newLevel` with the single `hasLevel` boolean argument.
- `tickCallback()` calls `modTick` with no arguments.

The 2018 ModPE Hooks documentation also describes `newLevel(hasLevel)` as
being called when a level starts loading, and `modTick()` as a no-argument
game-tick callback. This is useful historical evidence for the *legacy
BlockLauncher scripting contract*. It does not show that the reviewed Preloader
snapshot implements either callback, and it does not establish compatibility
with modern Bedrock releases or ASTRA's ARMv7 target.

References:
- Historical BlockLauncher `ScriptManager.java` mirror:
  https://www.javatips.net/api/mcp-master/MCPELauncher-master/src/net/zhuoweizhang/mcpelauncher/ScriptManager.java
- ModPackPE ModPE Hooks documentation (last modified 2018-03-23):
  https://github.com/ModPackPE/ModPE-Docs/wiki/Hooks

For ASTRA, keep `newLevel(hasLevel: boolean)` and `modTick()` as legacy
callback contract references only. They remain `UNVERIFIED` as native events
for the current Preloader/ASTRA target.
