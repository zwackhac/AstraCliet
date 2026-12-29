#include "patch_engine.h"

#include <sys/mman.h>
#include <unistd.h>
#include <cstring>
#include <utility>

namespace astra {
namespace {

bool writeBytes(std::uint8_t* at, const std::vector<std::uint8_t>& bytes, int prot) {
    const auto page = static_cast<std::uintptr_t>(sysconf(_SC_PAGESIZE));
    const auto address = reinterpret_cast<std::uintptr_t>(at);
    const auto start = address & ~(page - 1);
    const std::size_t length = address + bytes.size() - start;
    void* region = reinterpret_cast<void*>(start);
    if (mprotect(region, length, PROT_READ | PROT_WRITE) != 0) return false;
    std::memcpy(at, bytes.data(), bytes.size());
    __builtin___clear_cache(reinterpret_cast<char*>(at),
                            reinterpret_cast<char*>(at + bytes.size()));
    return mprotect(region, length, prot) == 0;
}

}  // namespace

PatchResult applyPatches(std::uint8_t* base, std::size_t size,
                         const std::vector<Patch>& patches, int prot) {
    if (base == nullptr || patches.empty()) return PatchResult::Invalid;
    for (std::size_t i = 0; i < patches.size(); ++i) {
        const Patch& p = patches[i];
        const std::size_t n = p.replacement.size();
        if (n == 0 || p.expected.size() != n) return PatchResult::Invalid;
        if (n > size || p.offset > size - n) return PatchResult::OutOfRange;
        for (std::size_t j = 0; j < i; ++j) {
            const Patch& q = patches[j];
            if (p.offset < q.offset + q.replacement.size() && q.offset < p.offset + n) {
                return PatchResult::Invalid;  // overlapping patches
            }
        }
        if (std::memcmp(base + p.offset, p.expected.data(), n) != 0) return PatchResult::Mismatch;
    }
    for (std::size_t i = 0; i < patches.size(); ++i) {
        if (!writeBytes(base + patches[i].offset, patches[i].replacement, prot)) {
            for (std::size_t j = i + 1; j-- > 0;) {
                writeBytes(base + patches[j].offset, patches[j].expected, prot);
            }
            return PatchResult::ProtectFailed;
        }
    }
    return PatchResult::Ok;
}

std::vector<Patch> inverse(std::vector<Patch> patches) {
    for (Patch& p : patches) std::swap(p.expected, p.replacement);
    return patches;
}

}  // namespace astra
