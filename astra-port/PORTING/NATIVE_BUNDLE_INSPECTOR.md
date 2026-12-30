# Native library ZIP bundle inspection

## Purpose

ASTRA can inventory a user-selected ZIP containing native .so libraries. The scanner searches every ZIP path recursively and identifies supported ARM ABIs from each ELF header. It does not trust folder names such as lib/armeabi-v7a/ or vendor-specific folders such as arm/.

## Validation

- Rejects unsafe paths, duplicate paths, file/directory collisions, and ZIP entries with unknown or excessive declared sizes.
- Limits the compressed input archive to 2 GiB and the entry count to 20,000.
- Limits total declared uncompressed ZIP data to 5 GiB and any individual entry to 1 GiB.
- Checks native-library compression ratios before reading native entries.
- Reads every native .so entry fully, checks its ELF class/machine, requires ET_DYN, and calculates SHA-256.
- Extracts only verified ARM ELF shared libraries to a unique directory under ASTRA's private cache.
- Uses canonical-path containment checks before creating output files and removes partial extraction output on failure.
- Limits verified native-library extraction to 768 MiB.

## Minecraft library identity

A unique libminecraftpe.so entry is reported with its path, ELF-derived ABI, and SHA-256 only after it has passed ELF validation and extraction. Multiple occurrences are reported as ambiguous. The ZIP itself does not establish the Minecraft package version or version code.

## Safety boundary

This feature is offline inspection and extraction only. It does not load extracted libraries, resolve runtime addresses, attach to Minecraft, modify another process, or enable a patch profile. The patch compatibility gate remains fail-closed until an exact package/version/ABI/library identity and a reviewed runtime adapter have independently passed review.

The private-cache extraction is temporary app data and may be removed by Android when cache space is needed.