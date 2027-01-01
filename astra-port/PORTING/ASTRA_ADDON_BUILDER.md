# ASTRA Bedrock Add-on Builder

`AddonTemplateBuilder` creates a starter `.mcaddon` archive with the standard folder layout:

- `BehaviorPack/manifest.json` — empty data module scaffold.
- `ResourcePack/manifest.json` — empty resource module scaffold.

Each manifest receives independent random header and module UUIDs. Names are restricted to a short safe character set and JSON strings are escaped before writing.

The builder does not generate executable scripts, inject code into Minecraft, install packs, or claim that a generated pack has been accepted by the game. It only writes a local archive. Import remains subject to ASTRA's existing archive validation and Minecraft's own import flow.

The generated archive is deliberately compatible with the current `PackRepository` manifest discovery: both manifests are inside separate pack directories. Nested `.mcpack`-inside-`.mcaddon` archives are not emitted.

Unit tests verify archive layout, UUID uniqueness, name validation, and round-trip import through `PackRepository`.
