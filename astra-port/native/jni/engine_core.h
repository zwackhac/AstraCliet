#pragma once

#include <mutex>
#include <string>

namespace astra {

class EngineCore final {
public:
    static EngineCore& instance();
    bool initialize();
    void shutdown();
    std::string status() const;

private:
    EngineCore() = default;
    mutable std::mutex mutex_;
    bool initialized_ = false;
    bool patchEngineSelfTestPassed_ = false;
};

}  // namespace astra
