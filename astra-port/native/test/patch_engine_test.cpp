// Host test (Linux) for patch_engine. Uses only this process's own test memory.
#include "../jni/patch_engine.h"

#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <string>
#include <sys/mman.h>
#include <unistd.h>

using astra::Patch;
using astra::PatchResult;
using astra::applyPatches;

static int failures = 0;
#define CHECK(c) do { if (!(c)) { std::printf("FAIL line %d: %s\n", __LINE__, #c); ++failures; } } while (0)

static std::size_t page;

// Returns "rw-p" style permissions of the mapping that holds `at`.
static std::string permissions(const void* at) {
    FILE* maps = std::fopen("/proc/self/maps", "r");
    if (!maps) return "";
    char line[512];
    std::string result;
    const auto wanted = reinterpret_cast<unsigned long>(at);
    while (std::fgets(line, sizeof line, maps)) {
        unsigned long from = 0, to = 0;
        char perms[5] = {};
        if (std::sscanf(line, "%lx-%lx %4s", &from, &to, perms) == 3 && wanted >= from && wanted < to) {
            result = perms;
            break;
        }
    }
    std::fclose(maps);
    return result;
}

// Page 0 is ordinary memory; page 1 is a shared read-only file mapping, which the kernel
// refuses to make writable. That gives a real mprotect failure without mocks.
static std::uint8_t* twoPages() {
    char path[] = "/tmp/astra-patch-XXXXXX";
    int writable = mkstemp(path);
    if (writable < 0 || ftruncate(writable, static_cast<off_t>(page)) != 0) std::exit(2);
    int readOnly = open(path, O_RDONLY);
    close(writable);
    unlink(path);
    void* base = mmap(nullptr, page * 2, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    if (base == MAP_FAILED || readOnly < 0) std::exit(2);
    auto* bytes = static_cast<std::uint8_t*>(base);
    if (mmap(bytes + page, page, PROT_READ, MAP_SHARED | MAP_FIXED, readOnly, 0) == MAP_FAILED) std::exit(2);
    close(readOnly);
    return bytes;
}

int main() {
    page = static_cast<std::size_t>(sysconf(_SC_PAGESIZE));
    const std::vector<std::uint8_t> zero{0, 0}, ones{1, 1};

    {   // apply, then inverse
        std::uint8_t* m = twoPages();
        const std::vector<Patch> set{{8, zero, ones}, {32, zero, ones}};
        CHECK(applyPatches(m, page, set, PROT_READ) == PatchResult::Ok);
        CHECK(m[8] == 1 && m[33] == 1 && permissions(m) == "r--p");
        CHECK(applyPatches(m, page, astra::inverse(set), PROT_READ) == PatchResult::Ok);
        CHECK(m[8] == 0 && m[33] == 0);
    }
    {   // any rejected patch means nothing is written
        std::uint8_t* m = twoPages();
        CHECK(applyPatches(m, page, {{8, zero, ones}, {32, ones, zero}}, PROT_READ) == PatchResult::Mismatch);
        CHECK(applyPatches(m, page, {{8, zero, ones}, {9, zero, ones}}, PROT_READ) == PatchResult::Invalid);
        CHECK(applyPatches(m, page, {{8, zero, ones}, {page - 1, zero, ones}}, PROT_READ) == PatchResult::OutOfRange);
        CHECK(applyPatches(m, page, {}, PROT_READ) == PatchResult::Invalid);
        CHECK(m[8] == 0);
    }
    {   // second patch cannot be made writable: the first is rolled back
        std::uint8_t* m = twoPages();
        const auto result = applyPatches(m, page * 2, {{8, zero, ones}, {page + 8, zero, ones}}, PROT_READ);
        CHECK(result == PatchResult::ProtectFailed);
        CHECK(m[8] == 0 && m[page + 8] == 0);
        CHECK(permissions(m) == "r--p");
    }
    {   // one patch across both pages fails without leaving the first page writable
        std::uint8_t* m = twoPages();
        CHECK(mprotect(m, page, PROT_READ) == 0);
        CHECK(applyPatches(m, page * 2, {{page - 1, zero, ones}}, PROT_READ) == PatchResult::ProtectFailed);
        CHECK(m[page - 1] == 0);
        CHECK(permissions(m) == "r--p");
    }
    std::printf(failures ? "%d check(s) failed\n" : "patch_engine tests passed\n", failures);
    return failures ? 1 : 0;
}
