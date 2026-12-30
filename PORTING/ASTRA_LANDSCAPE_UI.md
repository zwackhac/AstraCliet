# ASTRA Landscape Dashboard

The integration branch restores the approved purple/neon landscape dashboard in the Android app.

## Layout
- Force-landscape orientation for the launcher and its internal activities.
- Fixed left workspace sidebar with Dashboard, Manage, Packs, World Backup, Scripts, and Inspection navigation.
- Main dashboard with a Minecraft Bedrock hero panel and Play action.
- Quick-access cards for Manage, Inspection, Backup, and Reports.
- Library section with a World Library entry that opens World Backup.
- Tools section for offline native-library and APK inspection.
- Diagnostics output panel.

## Behavior retained
The dashboard retains the existing Minecraft package detection and normal launch handoff, read-only inspection actions, and JSON/TXT build-evidence export methods from the integration source. The Play action launches the installed Minecraft package; it does not attach to or modify the game process.

## Notes
The World Library area is an entry point and explanatory placeholder; it is not yet a live recent-worlds browser. Live Minecraft process integration remains disabled pending a separately verified adapter.

This UI integration is isolated on `port/astra-landscape-integration`; it does not merge or close any pull request.
