LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := pwncenc
LOCAL_C_INCLUDES := $(LOCAL_PATH)
LOCAL_STATIC_LIBRARIES := cpufeatures
LOCAL_SRC_FILES := $(notdir $(wildcard $(LOCAL_PATH)/*.cpp))

# Per-ABI SIMD enablement.
# x86_64: AES-NI, PCLMUL, SSSE3, SSE4.2 — universally available on x86_64
#   Android (Bay Trail or newer). Activates rijndael_simd.cpp's AES-NI path
#   (~30x AES throughput on BlueStacks / Chromebooks / x86 tablets) and
#   serpent_simd.h's 4-way bitslice Serpent.
#   Skip -msha (Goldmont 2016+ only — would SIGILL on Bay/Cherry Trail).
#   Skip -mavx2 (Haswell 2013+ only — too narrow a deployment baseline).
# arm64-v8a: ARMv8 AES + SHA crypto extensions are available; we keep the
#   default NDK toolchain flags which already enable +crypto for arm64.
# armeabi-v7a: no SIMD bitslice (NEON not enabled in this build); CRYPTOPP
#   inline ASM disabled to avoid 32-bit ARM assembler edge cases.
ifeq ($(TARGET_ARCH_ABI),x86_64)
    # x86_64 Android: enable AES-NI, PCLMUL, SSSE3, SSE4.2 — universally
    # available on x86_64 Android (Bay Trail or newer). Activates
    # rijndael_simd.cpp's AES-NI path (~30x AES throughput on BlueStacks /
    # Chromebooks / x86 tablets) and serpent_simd.h's 4-way bitslice Serpent.
    # Skip -msha (Goldmont 2016+ only — would SIGILL on Bay/Cherry Trail).
    # Skip -mavx2 (Haswell 2013+ only — too narrow for arbitrary x86 Android).
    # CRYPTOPP_DISABLE_SHANI disables shacal2_simd.cpp's SHA-NI path (which
    # Crypto++'s config_asm.h would otherwise auto-enable on modern clang
    # regardless of -msha), without affecting the AES-NI / CLMUL / SSSE3
    # paths in rijndael_simd.cpp and serpent_simd.h.
    LOCAL_CFLAGS += -mssse3 -msse4.2 -maes -mpclmul -DCRYPTOPP_DISABLE_SHANI
endif
ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
    # arm64-v8a: bitslice Serpent (NEON) is on by default via serpent_simd.h.
    # ARMv8-AES hardware path is enabled — AES is the default cipher and
    # arm64 cores universally ship the +crypto extension. -march=armv8-a+crypto
    # makes vaeseq_u8/vaesdq_u8 in rijndael_simd.cpp emittable; runtime
    # dispatch in rijndael.cpp falls back to the scalar table-lookup path
    # when HasAES() is false, so software fallback is preserved.
    # ARMv8 SHA / PMULL / CRC32 / SM3 / SM4 paths stay off — would only
    # accelerate SHACAL-2 and the upstream Crypto++ subset has no ARMv8
    # SHACAL-2 implementation anyway. CPU_Probe* externs in cpu.cpp are
    # stubbed in pwn_extras.cpp — Android's android_getCpuFeatures() answers
    # HasAES() without needing the SIGILL-probe machinery from cpu_simd.cpp.
    LOCAL_CFLAGS += -march=armv8-a+crypto \
                    -DCRYPTOPP_DISABLE_ARM_SHA \
                    -DCRYPTOPP_DISABLE_ARM_SHA3 \
                    -DCRYPTOPP_DISABLE_ARM_PMULL \
                    -DCRYPTOPP_DISABLE_ARM_CRC32 \
                    -DCRYPTOPP_DISABLE_ARM_SM3 \
                    -DCRYPTOPP_DISABLE_ARM_SM4
endif
ifeq ($(TARGET_ARCH_ABI),armeabi-v7a)
    # 32-bit ARM: no SIMD bitslice (NEON disabled in this build) and disable
    # Crypto++ inline asm to avoid 32-bit ARM assembler edge cases.
    LOCAL_CFLAGS += -DCRYPTOPP_DISABLE_ASM
endif

include $(BUILD_SHARED_LIBRARY)
$(call import-module,android/cpufeatures)
