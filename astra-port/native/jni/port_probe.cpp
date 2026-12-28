#include <jni.h>
#include <android/log.h>
#include <string>

#define ASTRA_LOG_TAG "ASTRA-Port"
#define ASTRA_LOGI(...) __android_log_print(ANDROID_LOG_INFO, ASTRA_LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jint JNICALL
JNI_OnLoad(JavaVM* vm, void*) {
    ASTRA_LOGI("Native port probe loaded; pointer width=%zu-bit", sizeof(void*) * 8u);
#if defined(__arm__)
    ASTRA_LOGI("Compile target: 32-bit ARM");
#elif defined(__aarch64__)
    ASTRA_LOGI("Compile target: AArch64 (unexpected for this ARMv7-only target)");
#else
    ASTRA_LOGI("Compile target: other ABI");
#endif
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_astra_launcher_NativePortBridge_nativeBuildInfo(JNIEnv* env, jclass) {
#if defined(__arm__)
    const char* abi = "armeabi-v7a / 32-bit ARM";
#elif defined(__aarch64__)
    const char* abi = "arm64-v8a / 64-bit ARM";
#else
    const char* abi = "unknown ABI";
#endif
    const std::string info = std::string("Native bridge: loaded\\nBuild ABI: ") + abi
            + "\\nPointer width: " + std::to_string(sizeof(void*) * 8u) + "-bit"
            + "\\nGame hooks: not connected";
    return env->NewStringUTF(info.c_str());
}
