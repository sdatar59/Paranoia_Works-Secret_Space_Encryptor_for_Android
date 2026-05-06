APP_ABI := arm64-v8a armeabi-v7a x86_64
APP_PLATFORM := android-21
APP_STL := c++_static
APP_CPPFLAGS := -fexceptions -frtti -std=c++17 -O3 -DNDEBUG
APP_LDFLAGS := -Wl,--build-id=none

# Build libpwncenc.so (this directory) plus libargon2jni.so and libscrypt.so
# (sibling JNI directories under CryptoLibs/). All three end up in the APK's
# lib/<abi>/ alongside libblake3mt.so (built separately by release.sh).
APP_BUILD_SCRIPT := Android.mk
APP_BUILD_SCRIPT += ../../CryptoLibs/jni-Argon2/Android.mk
APP_BUILD_SCRIPT += ../../CryptoLibs/jni-scrypt/Android.mk
