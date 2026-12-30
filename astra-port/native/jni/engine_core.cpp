#include "engine_core.h"

#include "patch_engine.h"

#include <cstdint>
#include <cstring>
#include <limits>
#include <sys/mman.h>
#include <unistd.h>
#include <vector>

namespace astra {
namespace {

bool runPatchEngineSelfTest() {
    const long pageSize = sysconf(_SC_PAGESIZE);
    if (pageSize <= 0) return false;

    void* memory = mmap(nullptr, static_cast<std::size_t>(pageSize),
                        PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS,
                        -1, 0);
    if (memory == MAP_FAILED) return false;

    auto* bytes = static_cast<std::uint8_t*>(memory);
    const std::vector<std::uint8_t> original{0x10, 0x20, 0x30, 0x40};
    const std::vector<std::uint8_t> replacement{0x11, 0x21, 0x31, 0x41};
    constexpr std::size_t offset = 32;
    std::memcpy(bytes + offset, original.data(), original.size());

    const std::vector<Patch> patchSet{
        Patch{offset, original, replacement}
    };

    const PatchResult applied = applyPatches(
            bytes, static_cast<std::size_t>(pageSize), patchSet,
            PROT_READ | PROT_WRITE);
    const bool replacementPresent = applied == PatchResult::Ok
            && std::memcmp(bytes + offset, replacement.data(),
                           replacement.size()) == 0;

    bool restored = false;
    if (replacementPresent) {
        const PatchResult reverted = applyPatches(
                bytes, static_cast<std::size_t>(pageSize), inverse(patchSet),
                PROT_READ | PROT_WRITE);
        restored = reverted == PatchResult::Ok
                && std::memcmp(bytes + offset, original.data(),
                               original.size()) == 0;
    }

    // Reject a base + size range that would wrap uintptr_t before touching memory.
    auto* nearAddressLimit = reinterpret_cast<std::uint8_t*>(
            std::numeric_limits<std::uintptr_t>::max() - 3U);
    const std::vector<Patch> baseOverflowSet{
        Patch{0, std::vector<std::uint8_t>{0x10},
              std::vector<std::uint8_t>{0x11}}
    };
    const PatchResult baseOverflow = applyPatches(
            nearAddressLimit, 8, baseOverflowSet, PROT_READ | PROT_WRITE);
    const bool baseOverflowRejected = baseOverflow == PatchResult::OutOfRange;

    // Negative-path checks must fail closed without changing the target bytes.
    const std::vector<Patch> emptySet{
        Patch{offset, {}, {}}
    };
    const PatchResult emptyPatch = applyPatches(
            bytes, static_cast<std::size_t>(pageSize), emptySet,
            PROT_READ | PROT_WRITE);
    const bool emptyPatchRejected = emptyPatch == PatchResult::Invalid
            && std::memcmp(bytes + offset, original.data(), original.size()) == 0;

    const std::vector<Patch> sizeMismatchSet{
        Patch{offset, std::vector<std::uint8_t>{0x10, 0x20},
              replacement}
    };
    const PatchResult sizeMismatch = applyPatches(
            bytes, static_cast<std::size_t>(pageSize), sizeMismatchSet,
            PROT_READ | PROT_WRITE);
    const bool sizeMismatchRejected = sizeMismatch == PatchResult::Invalid
            && std::memcmp(bytes + offset, original.data(), original.size()) == 0;

    const std::vector<Patch> mismatchSet{
        Patch{offset, std::vector<std::uint8_t>{0xFF, 0xFF, 0xFF, 0xFF},
              replacement}
    };
    const PatchResult mismatch = applyPatches(
            bytes, static_cast<std::size_t>(pageSize), mismatchSet,
            PROT_READ | PROT_WRITE);
    const bool mismatchRejected = mismatch == PatchResult::Mismatch
            && std::memcmp(bytes + offset, original.data(), original.size()) == 0;

    const std::vector<Patch> outOfRangeSet{
        Patch{static_cast<std::size_t>(pageSize) - 2, original, replacement}
    };
    const PatchResult outOfRange = applyPatches(
            bytes, static_cast<std::size_t>(pageSize), outOfRangeSet,
            PROT_READ | PROT_WRITE);
    const bool outOfRangeRejected = outOfRange == PatchResult::OutOfRange;

    const std::vector<Patch> overlapSet{
        Patch{offset, original, replacement},
        Patch{offset + 2, original, replacement}
    };
    const PatchResult overlap = applyPatches(
            bytes, static_cast<std::size_t>(pageSize), overlapSet,
            PROT_READ | PROT_WRITE);
    const bool overlapRejected = overlap == PatchResult::Invalid
            && std::memcmp(bytes + offset, original.data(), original.size()) == 0;

    const bool unmapped = munmap(memory, static_cast<std::size_t>(pageSize)) == 0;
    return replacementPresent && restored && baseOverflowRejected && emptyPatchRejected
            && sizeMismatchRejected && mismatchRejected && outOfRangeRejected
            && overlapRejected && unmapped;
}

}  // namespace

EngineCore& EngineCore::instance() {
    static EngineCore core;
    return core;
}

bool EngineCore::initialize() {
    std::lock_guard<std::mutex> lock(mutex_);
    patchEngineSelfTestPassed_ = runPatchEngineSelfTest();
    initialized_ = patchEngineSelfTestPassed_;
    return initialized_;
}

void EngineCore::shutdown() {
    std::lock_guard<std::mutex> lock(mutex_);
    initialized_ = false;
}

std::string EngineCore::status() const {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!initialized_) {
        return "Astra native engine core: stopped or self-test failed\n"
               "Patch engine self-test: "
               + std::string(patchEngineSelfTestPassed_ ? "passed" : "not passed")
               + "\nGame adapter: not connected";
    }
    return "Astra native engine core: initialized\n"
           "Target ABI: armeabi-v7a\n"
           "Patch engine: offline self-test only\n"
           "Patch engine self-test: passed (apply + inverse verified)\n"
           "Patch target: isolated test memory only\n"
           "Minecraft game adapter: not connected\n"
           "Live MCBE patching: unavailable";
}

}  // namespace astra
