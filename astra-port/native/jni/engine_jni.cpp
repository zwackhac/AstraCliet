#include <jni.h>
#include <string>
#include "engine_core.h"

extern "C" JNIEXPORT jboolean JNICALL
Java_com_astra_launcher_NativeEngineBridge_nativeInitialize(JNIEnv*, jclass) {
    return astra::EngineCore::instance().initialize() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_astra_launcher_NativeEngineBridge_nativeGetStatus(JNIEnv* env, jclass) {
    const std::string status = astra::EngineCore::instance().status();
    return env->NewStringUTF(status.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_astra_launcher_NativeEngineBridge_nativeShutdown(JNIEnv*, jclass) {
    astra::EngineCore::instance().shutdown();
}
