# ASTRA build evidence export

The Diagnostics screen can export the latest completed inspection as JSON or TXT using Android's document picker.

## JSON schema

The JSON export uses schema `astra.build-evidence.v1` and includes:
- Exact package name, version name, version code, APK SHA-256, and ZIP entry count.
- ELF-verified ARMv7/ARM64 library counts and invalid-header count.
- `libminecraftpe.so` presence, SHA-256, and ELF-derived ABI.
- FMOD presence, device ABI list, and patch-gate result/reason.
- Native library paths and reported sizes.
- Parsed symbol-table summary counts and the complete original report.

The raw report is preserved so fields not yet modeled by the schema are not silently discarded. Missing fields remain empty strings or null numeric/boolean values; the exporter does not infer missing build facts.

## Review boundary

Every export is marked `UNREVIEWED`. Exporting evidence does not create a `NativePatchProfile`, alter the profile registry, approve compatibility, load a library, attach to Minecraft, or modify a game process. The existing fail-closed patch gate remains unchanged.

## Use

1. Run **Analyze installed MCBE** or **Inspect MCPE APK**.
2. Select **Export build evidence (JSON)** or **Export build evidence (TXT)**.
3. Choose a destination in Android's document picker.

The export contains the latest completed inspection report held by the current ASTRA activity. Re-run inspection after changing Minecraft builds.