# Native Patch Profile Verification

## Status

The registry intentionally contains no approved profiles. A profile candidate is not a verified profile, and a matching file hash alone does not prove that a patch is correct or safe.

## Evidence required before approval

1. **Lawful source and provenance** — record the source of the target application and native library. Do not use this process to validate or distribute unauthorized game binaries.
2. **Exact identity** — record package name, version code, ABI, ELF class, machine, build ID when present, and SHA-256 of the exact native library.
3. **Target evidence** — document the intended function or data structure, how it was identified, expected original bytes, replacement bytes, alignment, and why the change is valid for this exact build.
4. **Independent review** — a second reviewer must check the identity and target evidence. Do not approve guessed offsets, signatures, or symbols.
5. **Offline tests** — use a synthetic test binary or an authorized test build. Verify expected-byte mismatch rejection, bounds checks, source preservation, backup creation, output verification, and rollback.
6. **Runtime adapter review** — separately verify ABI, calling convention, thread requirements, lifecycle, and failure behavior before any runtime integration.

## Required profile record

A candidate record should include:

- profile ID and schema version
- package name and version code
- ABI and ELF identity
- SHA-256 of the exact native library
- target identifier and evidence reference
- expected and replacement bytes (equal length)
- test report and reviewer identities
- approval date and review status

Never place secrets, copyrighted game binaries, or binary dumps in this document or in the repository.

## Approval rule

Only profiles with complete evidence and explicit review may be added to `NativePatchProfileRegistry`. Keep the registry empty when evidence is missing. A verified profile does not, by itself, authorize live process modification; runtime adapter approval is a separate gate.


## Runtime compatibility diagnostics

The offline APK inspector reports a stable compatibility status code:

- `WRONG_PACKAGE` — package identity is not the expected Minecraft package.
- `VERSION_UNAVAILABLE` — the exact version code could not be read.
- `ARMV7_MISSING` — no verified ARMv7 native library was found.
- `MINECRAFT_LIBRARY_MISSING` — the expected Minecraft native library was not found.
- `UNSUPPORTED_ABI` — this ASTRA build's gate is limited to an ARMv7 Minecraft library.
- `INVALID_LIBRARY_HASH` — the inspected library did not produce a valid SHA-256 value.
- `PROFILE_NOT_MATCHED` — no reviewed profile matched the exact package, version, ABI, and library hash.
- `RUNTIME_ADAPTER_NOT_APPROVED` — the binary identity matched a profile, but runtime patching remains disabled.

The checker exposes profile-match state separately from runtime-adapter approval. In this build, `runtimeAdapterApproved` and `allowed` remain hard-coded false. A profile match must never be presented as permission or proof that a runtime patch works.
