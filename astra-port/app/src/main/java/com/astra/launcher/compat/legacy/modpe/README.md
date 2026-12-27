# Legacy ModPE API compatibility layer

This package preserves a small, dependency-free subset of BlockLauncher's historical
ModPE constants and callback annotation for migration and source-compatibility work.

These numeric IDs are historical API values. They are **not** verified mappings to
Minecraft Bedrock 26.71, and this package does not call private game functions or
enable native patching. Any runtime bridge must be implemented separately and tested
against a documented, authorized interface.

The source lineage is BlockLauncher (Apache-2.0 for most project code); see
`upstream/MCPELauncher/LICENSE` and the upstream third-party notices before copying
additional files.
