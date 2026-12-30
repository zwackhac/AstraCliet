# MCBE 26.71 ARMv7 native binary inspection

## Input and provenance

- Input archive: user-provided `astrafiles.zip`
- Binary path in archive: `astrafiles/arm/libminecraftpe.so`
- Reported game version: Minecraft Bedrock 26.71 (user-confirmed)
- Version caveat: the ELF file itself does not establish the app's marketing/version number. The 26.71 attribution is based on the user's statement and should be cross-checked against package metadata before enabling any build-specific patch profile.

## Verified file identity

- File size: 231,349,184 bytes
- SHA-256: `8ae412898c44671391e66e2648ee72d74ef398b7bcd60b219c281b9d83f739fd`
- ELF class: ELF32
- Endianness: little-endian
- ELF type: ET_DYN (shared object)
- Machine: EM_ARM
- EABI flags: Version 5, soft-float ABI
- Program headers: 13
- Section headers: 27
- SONAME: `libminecraftpe.so`

## Dynamic dependencies

The binary declares these DT_NEEDED libraries:

- `libMallocRedirect.so`
- `libGLESv2.so`
- `libPlayFabMultiplayer.so`
- `libEGL.so`
- `libfmod.so`
- `liblog.so`
- `libHttpClient.Android.so`
- `libmaesdk.so`
- `libdl.so`
- `libandroid.so`
- `libc++_shared.so`
- `libm.so`
- `libc.so`

## Symbol inventory

- Dynamic symbol entries: 94,239
- Defined, non-zero-value dynamic symbols: 93,207
- Defined functions: 81,625
- Defined objects: 11,582
- Defined global symbols: 58,502
- Defined weak symbols: 34,705

The symbol table is unusually useful for static analysis because it retains many names. A symbol being present does not by itself prove that it is safe or stable to hook, nor does it establish a runtime calling convention or object layout.

## Patch readiness

Status: **inspection only; no patch profile approved**.

This report intentionally does not provide guessed patch offsets or modify the binary. Before any build-specific patch can be considered, verify the package name, version code, exact binary hash from the target installation, relevant symbol semantics and ARM calling conventions, and test in an isolated, user-authorized environment. The Astra runtime patch gate should remain disabled until that review is complete.
