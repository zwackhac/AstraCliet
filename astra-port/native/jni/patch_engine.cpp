#include "patch_engine.h"

#include <sys/mman.h>
#include <unistd.h>
#include <cstring>
#include <utility>
#include <limits>

namespace astra {
namespace {

// NotWritten: no bytes changed and original protection was restored.
// NotRestored: protection could not be restored; bytes may or may not have changed.
enum class Write { Ok, NotWritten, NotRestored };

Write writeBytes(std::uint8_t* at, const std::vector<std::uint8_t>& bytes, int prot) {
    if (at == nullptr || bytes.empty()) return Write::NotWritten;

    const long pageSize = sysconf(_SC_PAGESIZE);
    if (pageSize <= 0) return Write::NotWritten;

    const auto page = static_cast<std::uintptr_t>(pageSize);
    // The alignment mask below is valid only for power-of-two page sizes.
    if ((page & (page - 1)) != 0) return Write::NotWritten;

    const auto address = reinterpret_cast<std::uintptr_t>(at);
    if (bytes.size() > std::numeric_limits<std::uintptr_t>::max() - address) {
        return Write::NotWritten;
    }

    const auto end = address + bytes.size();
    const auto start = address & ~(page - 1);
    if (end <= start) return Write::NotWritten;

    const std::size_t length = static_cast<std::size_t>(end - start);
    void* region = reinterpret_cast<void*>(start);
    if (mprotect(region, length, PROT_READ | PROT_WRITE) != 0) {
        // Linux may have changed the earlier pages of the range before failing.
        // A failed range change may have partially affected earlier pages. If
        // restoring the requested protection also fails, report an uncertain
        // state so the caller performs rollback and surfaces failure if needed.
        return mprotect(region, length, prot) == 0
                ? Write::NotWritten : Write::NotRestored;
    }
    std::memcpy(at, bytes.data(), bytes.size());
    __builtin___clear_cache(reinterpret_cast<char*>(at),
                            reinterpret_cast<char*>(at + bytes.size()));
    return mprotect(region, length, prot) == 0 ? Write::Ok : Write::NotRestored;
}

}  // namespace

PatchResult applyPatches(std::uint8_t* base, std::size_t size,
                         const std::vector<Patch>& patches, int prot) {
    if (base == nullptr || patches.empty()) return PatchResult::Invalid;
    const auto baseAddress = reinterpret_cast<std::uintptr_t>(base);
    if (size > std::numeric_limits<std::uintptr_t>::max() - baseAddress) {
        return PatchResult::OutOfRange;
    }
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
        const Write written = writeBytes(base + patches[i].offset, patches[i].replacement, prot);
        if (written != Write::Ok) {
            bool rollbackSucceeded = true;
            // Patch i needs undoing only if its bytes were actually written.
            const std::size_t changed = written == Write::NotWritten ? i : i + 1;
            for (std::size_t j = changed; j > 0; --j) {
                const std::size_t rollbackIndex = j - 1;
                if (writeBytes(base + patches[rollbackIndex].offset,
                               patches[rollbackIndex].expected, prot) != Write::Ok) {
                    rollbackSucceeded = false;
                }
            }
            return rollbackSucceeded ? PatchResult::ProtectFailed
                                     : PatchResult::RollbackFailed;
        }
    }
    return PatchResult::Ok;
}

std::vector<Patch> inverse(std::vector<Patch> patches) {
    for (Patch& p : patches) std::swap(p.expected, p.replacement);
    return patches;
}

}  // namespace astra
