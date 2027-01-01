# ASTRA Script API Event Probe

Status: generated test add-on, not a native launcher integration. The pack runs inside Minecraft's behavior-pack Script API runtime.

## What ASTRA generates

The Pack Manager action **Create Script API event test** writes a .mcaddon ZIP containing:

- BehaviorPack/manifest.json
- BehaviorPack/scripts/main.js

The manifest declares a JavaScript script module with entry point scripts/main.js and dependency @minecraft/server version 2.12.0.

**Compatibility warning:** 2.12.0 is a candidate dependency for testing, not a guarantee for every Bedrock version/device. The Microsoft module page currently documents 2.12.0 alongside a newer beta module and identifies the Minecraft product build context for the latest preview. ASTRA does not claim that 2.12.0 is installed or supported by a target Android build until the game accepts the pack and the callbacks are observed in-world.

## Event checks

The generated script subscribes to:

1. world.afterEvents.playerJoin — sends a message to the joining player.
2. world.afterEvents.playerPlaceBlock — sends a message to the player who placed a block.
3. system.afterEvents.scriptEventReceive — listens for the custom ID astra:event_test and broadcasts the received message.

The third test can be triggered in a world with the command:

    /scriptevent astra:event_test hello

## Manual test procedure

1. Open ASTRA Pack Manager.
2. Choose **Create Script API event test** and save the generated .mcaddon file.
3. Import/open the saved file in Minecraft using the normal Android file/app handoff.
4. In a test world, enable the imported Behavior Pack and activate it for that world.
5. Join the world and check for the playerJoin: OK message.
6. Place a block and check for the playerPlaceBlock: OK message.
7. Run the command above and check for the scriptEventReceive: hello message.
8. If no event appears, inspect Minecraft's Content Log and note the exact Minecraft version and script module error. A pack import alone is not proof the script module started.

## What the test does not prove

- It does not give ASTRA's launcher-side Rhino runtime access to @minecraft/server.
- It does not prove native ModPE callbacks such as modTick, newLevel, or useItem.
- It does not install a hook, patch a Minecraft library, or change game files.
- Automated JVM tests verify archive layout and manifest/script declarations only; they do not run the script inside Minecraft.
- Actual Android/Minecraft verification remains pending until the test steps are completed on the target device.

## Official references

- Script module manifest: https://learn.microsoft.com/en-us/minecraft/creator/reference/content/manifestreference/module?view=minecraft-bedrock-stable
- Add-on manifest: https://learn.microsoft.com/en-us/minecraft/creator/reference/content/addonsreference/examples/addonmanifest?view=minecraft-bedrock-stable
- Native module dependencies: https://learn.microsoft.com/en-us/minecraft/creator/reference/content/manifestreference/nativemoduledependency?view=minecraft-bedrock-stable
- Script module versions: https://learn.microsoft.com/en-us/minecraft/creator/documents/scripting/versioning
- WorldAfterEvents: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/worldafterevents?view=minecraft-bedrock-stable
- ScriptEventCommandMessageAfterEvent: https://learn.microsoft.com/en-us/minecraft/creator/scriptapi/minecraft/server/scripteventcommandmessageafterevent?view=minecraft-bedrock-stable
