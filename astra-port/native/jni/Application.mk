# ASTRA native port: legacy 32-bit ARM target.
# Keep this target explicit; the user's device is ARMv7 / 32-bit.
APP_ABI := armeabi-v7a
APP_PLATFORM := android-21
APP_CPPFLAGS := -std=c++17 -fexceptions -frtti
APP_CFLAGS := -O2 -Wall -Wextra
APP_OPTIM := release
APP_STL := c++_static
