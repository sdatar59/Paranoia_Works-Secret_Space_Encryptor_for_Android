APP_ABI := arm64-v8a armeabi-v7a x86_64
APP_PLATFORM := android-21
APP_STL := c++_static
APP_CPPFLAGS := -fexceptions -frtti -std=c++17 -O3 -DNDEBUG
APP_LDFLAGS := -Wl,--build-id=none
