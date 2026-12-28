#include "engine_core.h"

namespace astra {

EngineCore& EngineCore::instance() {
    static EngineCore core;
    return core;
}

bool EngineCore::initialize() {
    std::lock_guard<std::mutex> lock(mutex_);
    initialized_ = true;
    return initialized_;
}

void EngineCore::shutdown() {
    std::lock_guard<std::mutex> lock(mutex_);
    initialized_ = false;
}

std::string EngineCore::status() const {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!initialized_) {
        return "Astra native engine core: stopped\nGame adapter: not connected";
    }
    return "Astra native engine core: initialized\n"
           "Target ABI: armeabi-v7a\n"
           "Game adapter: not connected\n"
           "ModPE native callbacks: unavailable";
}

}  // namespace astra
