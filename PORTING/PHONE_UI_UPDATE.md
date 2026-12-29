# ASTRA phone UI update

- The launcher home screen opens in portrait orientation for easier one-handed use on Android phones.
- Version Manager, Pack Manager, and Script Manager now all open in portrait orientation.
- Pack and script lists remain vertically scrollable, with import and per-item actions available in the phone layout.
- Pack import/export and script import behavior are unchanged.
- Script execution remains a local compatibility runtime only; game APIs are disconnected, so scripts cannot read or modify the live Minecraft world.
- This update does not add native Minecraft injection, binary patching, or verified MCBE 26.70/26.71 runtime compatibility.

- World Backup / Restore is available from the launcher home screen and uses Android's Storage Access Framework; the user must select the Minecraft `minecraftWorlds` folder.
- World backups are exported as ZIP files only after checking that the selected source contains a root `level.dat`; the generated archive is then reopened and verified before ASTRA reports success. Failed partial ZIPs are deleted when the document provider permits it.
- Backup and restore enforce matching limits of 1 GiB uncompressed data and 50,000 archive entries. Backup rejects duplicate output paths caused by filename normalization. Restore accepts `.zip` and `.mcworld` archives, including one enclosing world folder, creates a separate destination instead of overwriting, rejects unsafe or duplicate paths, validates `level.dat`, and attempts to clean up a failed import.
- APK installation remains user-confirmed through Android's package installer; ASTRA does not bypass Android install restrictions or guarantee downgrades or side-by-side game versions.
