#pragma once
#include <cstddef>
#include <cstdint>
#include <vector>

namespace astra {

struct Patch {
    std::size_t offset;
    std::vector<std::uint8_t> expected;
    std::vector<std::uint8_t> replacement;
};

enum class PatchResult { Ok, Invalid, OutOfRange, Mismatch, ProtectFailed, RollbackFailed };

// Checks every patch before writing any. `prot` is restored after writing.
// Call only while no thread is executing in the target pages.
PatchResult applyPatches(std::uint8_t* base, std::size_t size,
                         const std::vector<Patch>& patches, int prot);

// Swaps expected/replacement, for reverting.
std::vector<Patch> inverse(std::vector<Patch> patches);

}  // namespace astra
