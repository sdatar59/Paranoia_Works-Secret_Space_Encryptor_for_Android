// serpent_simd.h - SIMD bitslice Serpent for Crypto++ 8.9 fusion build (SSE2/SSSE3 + NEON).
//
// Bitslice S-box expressions are by Dag Arne Osvik ("Speeding Up Serpent",
// AES Candidate Conf., 2000), ported from Botan 3's templated form (BSD-2).
// Linear-transform constants are from the Serpent specification.
//
// Integration: this header provides primitives. The actual entry points
// (Serpent_SIMD_Encrypt_4Blocks_Tnepres / Serpent_SIMD_Decrypt_4Blocks_Tnepres)
// live in serpent.cpp's AdvancedProcessBlocks overrides.

#ifndef PWN_SERPENT_SIMD_H
#define PWN_SERPENT_SIMD_H

#include "config.h"
#include "misc.h"

#if defined(__SSE2__)
# include <emmintrin.h>
#endif
#if defined(__SSSE3__)
# include <tmmintrin.h>
#endif
#if defined(__AVX2__)
# include <immintrin.h>
#endif
#if defined(__ARM_NEON) || defined(__ARM_NEON__) || defined(__aarch64__)
# include <arm_neon.h>
# define PWN_HAS_NEON 1
#endif

#if defined(__riscv_vector)
# include <riscv_vector.h>
# define PWN_HAS_RVV 1
#endif

#if defined(__SSE2__) && defined(__SSSE3__)
# define PWN_HAS_SIMD_X86 1
#endif

#if defined(__AVX2__)
# define PWN_HAS_AVX2 1
#endif

#if defined(PWN_HAS_SIMD_X86) || defined(PWN_HAS_NEON) || defined(PWN_HAS_RVV)
# define PWN_SERPENT_HAS_SIMD 1
#endif

NAMESPACE_BEGIN(CryptoPP)
NAMESPACE_BEGIN(SerpentSimd)

#if defined(PWN_HAS_SIMD_X86)

// --- SSE2 / SSSE3 backend (x86_64 + i686) ---

class Vec128 {
public:
    __m128i v;
    Vec128() = default;
    Vec128(__m128i x) : v(x) {}

    Vec128& operator^=(const Vec128& o) { v = _mm_xor_si128(v, o.v); return *this; }
    Vec128& operator|=(const Vec128& o) { v = _mm_or_si128(v, o.v); return *this; }
    Vec128& operator&=(const Vec128& o) { v = _mm_and_si128(v, o.v); return *this; }

    Vec128 operator^(const Vec128& o) const { return Vec128(_mm_xor_si128(v, o.v)); }
    Vec128 operator|(const Vec128& o) const { return Vec128(_mm_or_si128(v, o.v)); }
    Vec128 operator&(const Vec128& o) const { return Vec128(_mm_and_si128(v, o.v)); }
    Vec128 operator~() const { return Vec128(_mm_xor_si128(v, _mm_set1_epi32(-1))); }
};

template <unsigned int N>
inline Vec128 rotl(const Vec128& a) {
    static_assert(N > 0 && N < 32, "rotl<N>: N must be in [1,31]");
    return Vec128(_mm_or_si128(_mm_slli_epi32(a.v, N), _mm_srli_epi32(a.v, 32 - N)));
}

template <unsigned int N>
inline Vec128 rotr(const Vec128& a) {
    static_assert(N > 0 && N < 32, "rotr<N>: N must be in [1,31]");
    return Vec128(_mm_or_si128(_mm_srli_epi32(a.v, N), _mm_slli_epi32(a.v, 32 - N)));
}

template <unsigned int N>
inline Vec128 shl(const Vec128& a) {
    return Vec128(_mm_slli_epi32(a.v, N));
}

inline Vec128 broadcast32(word32 x) { return Vec128(_mm_set1_epi32((int)x)); }

inline Vec128 vec_load(const byte* p)        { return Vec128(_mm_loadu_si128((const __m128i*)p)); }
inline void   vec_store(byte* p, Vec128 v)   { _mm_storeu_si128((__m128i*)p, v.v); }

// Reverse the 16 bytes within a 128-bit vector (Tnepres byte-reversal).
inline Vec128 byte_reverse_16(Vec128 a) {
    static const __m128i mask = _mm_setr_epi8(15,14,13,12,11,10,9,8,7,6,5,4,3,2,1,0);
    return Vec128(_mm_shuffle_epi8(a.v, mask));
}

// 4x4 32-bit lane transpose: B_i originally holds 4 words of block i;
// after transpose, B_j holds word j from each of the 4 blocks.
inline void transpose4(Vec128& B0, Vec128& B1, Vec128& B2, Vec128& B3) {
    __m128i T0 = _mm_unpacklo_epi32(B0.v, B1.v);
    __m128i T1 = _mm_unpacklo_epi32(B2.v, B3.v);
    __m128i T2 = _mm_unpackhi_epi32(B0.v, B1.v);
    __m128i T3 = _mm_unpackhi_epi32(B2.v, B3.v);
    B0.v = _mm_unpacklo_epi64(T0, T1);
    B1.v = _mm_unpackhi_epi64(T0, T1);
    B2.v = _mm_unpacklo_epi64(T2, T3);
    B3.v = _mm_unpackhi_epi64(T2, T3);
}

#elif defined(PWN_HAS_NEON)

// --- NEON backend (armv7-a NEON + arm64) ---

class Vec128 {
public:
    uint32x4_t v;
    Vec128() = default;
    Vec128(uint32x4_t x) : v(x) {}

    Vec128& operator^=(const Vec128& o) { v = veorq_u32(v, o.v); return *this; }
    Vec128& operator|=(const Vec128& o) { v = vorrq_u32(v, o.v); return *this; }
    Vec128& operator&=(const Vec128& o) { v = vandq_u32(v, o.v); return *this; }

    Vec128 operator^(const Vec128& o) const { return Vec128(veorq_u32(v, o.v)); }
    Vec128 operator|(const Vec128& o) const { return Vec128(vorrq_u32(v, o.v)); }
    Vec128 operator&(const Vec128& o) const { return Vec128(vandq_u32(v, o.v)); }
    Vec128 operator~() const { return Vec128(vmvnq_u32(v)); }
};

template <unsigned int N>
inline Vec128 rotl(const Vec128& a) {
    static_assert(N > 0 && N < 32, "rotl<N>: N must be in [1,31]");
    return Vec128(vorrq_u32(vshlq_n_u32(a.v, N), vshrq_n_u32(a.v, 32 - N)));
}

template <unsigned int N>
inline Vec128 rotr(const Vec128& a) {
    static_assert(N > 0 && N < 32, "rotr<N>: N must be in [1,31]");
    return Vec128(vorrq_u32(vshrq_n_u32(a.v, N), vshlq_n_u32(a.v, 32 - N)));
}

template <unsigned int N>
inline Vec128 shl(const Vec128& a) {
    return Vec128(vshlq_n_u32(a.v, N));
}

inline Vec128 broadcast32(word32 x) { return Vec128(vdupq_n_u32(x)); }

inline Vec128 vec_load(const byte* p)        { return Vec128(vld1q_u32((const uint32_t*)p)); }
inline void   vec_store(byte* p, Vec128 v)   { vst1q_u32((uint32_t*)p, v.v); }

inline Vec128 byte_reverse_16(Vec128 a) {
    // Reverse all 16 bytes within the 128-bit vector.
    // vrev64q_u8 reverses bytes within each 64-bit half: {0..7}->{7..0}, {8..15}->{15..8}.
    // Then swap the two halves with vextq_u8.
    uint8x16_t bytes = vreinterpretq_u8_u32(a.v);
    uint8x16_t halfRev = vrev64q_u8(bytes);
    uint8x16_t swapped = vextq_u8(halfRev, halfRev, 8);
    return Vec128(vreinterpretq_u32_u8(swapped));
}

inline void transpose4(Vec128& B0, Vec128& B1, Vec128& B2, Vec128& B3) {
    uint32x4x2_t r01 = vtrnq_u32(B0.v, B1.v);
    uint32x4x2_t r23 = vtrnq_u32(B2.v, B3.v);
    B0.v = vcombine_u32(vget_low_u32(r01.val[0]),  vget_low_u32(r23.val[0]));
    B1.v = vcombine_u32(vget_low_u32(r01.val[1]),  vget_low_u32(r23.val[1]));
    B2.v = vcombine_u32(vget_high_u32(r01.val[0]), vget_high_u32(r23.val[0]));
    B3.v = vcombine_u32(vget_high_u32(r01.val[1]), vget_high_u32(r23.val[1]));
}

#elif defined(PWN_HAS_RVV)

// --- RISC-V Vector (RVV 1.0) backend ---
//
// Treats Vec128 as a 4-lane uint32 vector at LMUL=1. On VLEN=128 hardware that
// is the entire register; on VLEN=256+ hardware we just don't use the upper
// lanes (vl is pinned at 4). A future optimisation would scale to wider VLEN
// for an N-block bitslice (N = VLEN/32) — keeping it 4 here for parity with
// the existing SSE/NEON path and the templated S-boxes.
//
// KNOWN GCC 14.2 BUG: the bitslice round body produces wrong output when the
// containing TU (serpent.cpp) is compiled at -O1 / -O2 / -O3 — likely a code-
// gen bug around the `riscv_rvv_vector_bits(128)` class member combined with
// templated S-box operator overloads. -O0, -Os, and -Og all work correctly.
// QEMU-validated workaround: build serpent.cpp at -Os when targeting RVV
// (other TUs can stay -O3 — the bug is specific to the bitslice instantiation
// in serpent.cpp). Once NDK ships RISC-V support (clang-based) we can re-test
// at -O3.

namespace detail {
    constexpr size_t kRVVLanes = 4;  // 4 word32 = 128 bits = 1 Serpent block
    inline size_t vl4() { return __riscv_vsetvl_e32m1(kRVVLanes); }
}

// Pin the RVV type to a fixed 128-bit width so it can live as a class member.
// Without this attribute, vuint32m1_t is "sizeless" (varies with hardware VLEN)
// and the C++ ABI forbids it as a struct/class field.
typedef vuint32m1_t pwn_rvv_u32x4_t __attribute__((riscv_rvv_vector_bits(128)));

class Vec128 {
public:
    pwn_rvv_u32x4_t v;
    Vec128() = default;
    Vec128(vuint32m1_t x) : v(x) {}

    Vec128& operator^=(const Vec128& o) { v = __riscv_vxor_vv_u32m1(v, o.v, detail::vl4()); return *this; }
    Vec128& operator|=(const Vec128& o) { v = __riscv_vor_vv_u32m1 (v, o.v, detail::vl4()); return *this; }
    Vec128& operator&=(const Vec128& o) { v = __riscv_vand_vv_u32m1(v, o.v, detail::vl4()); return *this; }

    Vec128 operator^(const Vec128& o) const { return Vec128(__riscv_vxor_vv_u32m1(v, o.v, detail::vl4())); }
    Vec128 operator|(const Vec128& o) const { return Vec128(__riscv_vor_vv_u32m1 (v, o.v, detail::vl4())); }
    Vec128 operator&(const Vec128& o) const { return Vec128(__riscv_vand_vv_u32m1(v, o.v, detail::vl4())); }
    Vec128 operator~() const { return Vec128(__riscv_vnot_v_u32m1(v, detail::vl4())); }
};

template <unsigned int N>
inline Vec128 rotl(const Vec128& a) {
    static_assert(N > 0 && N < 32, "rotl<N>: N must be in [1,31]");
    size_t vl = detail::vl4();
    return Vec128(__riscv_vor_vv_u32m1(
        __riscv_vsll_vx_u32m1(a.v, N, vl),
        __riscv_vsrl_vx_u32m1(a.v, 32 - N, vl), vl));
}

template <unsigned int N>
inline Vec128 rotr(const Vec128& a) {
    static_assert(N > 0 && N < 32, "rotr<N>: N must be in [1,31]");
    size_t vl = detail::vl4();
    return Vec128(__riscv_vor_vv_u32m1(
        __riscv_vsrl_vx_u32m1(a.v, N, vl),
        __riscv_vsll_vx_u32m1(a.v, 32 - N, vl), vl));
}

template <unsigned int N>
inline Vec128 shl(const Vec128& a) {
    return Vec128(__riscv_vsll_vx_u32m1(a.v, N, detail::vl4()));
}

inline Vec128 broadcast32(word32 x) {
    return Vec128(__riscv_vmv_v_x_u32m1(x, detail::vl4()));
}

inline Vec128 vec_load(const byte* p) {
    return Vec128(__riscv_vle32_v_u32m1((const uint32_t*)p, detail::vl4()));
}
inline void vec_store(byte* p, Vec128 v) {
    __riscv_vse32_v_u32m1((uint32_t*)p, v.v, detail::vl4());
}

// Reverse the 16 bytes within a 128-bit vector (Tnepres byte-reversal).
// Two-step: byte-reverse within each word32 lane, then reverse lane order.
// Zvbb path (when available) collapses the per-word byte-reverse to a single
// `vbrev8.v`. The manual shift/AND/OR fallback is kept for V-only hardware.
inline Vec128 byte_reverse_16(Vec128 a) {
    size_t vl = detail::vl4();
#if defined(__riscv_zvbb)
    // Zvbb: 1 instruction for byte-reverse within each word32 lane.
    // vrev8 = byte-reverse within element (NOT vbrev8, which is BIT-reverse
    // within each byte and would scramble the AES/Serpent state).
    vuint32m1_t bswapped = __riscv_vrev8_v_u32m1(a.v, vl);
#else
    // Portable V-only: 11 ops (4 vsrl/vsll, 2 vand, 3 vor).
    //   bswap32(x) = (x >> 24) | ((x >> 8) & 0x0000FF00) |
    //                ((x << 8) & 0x00FF0000) | (x << 24)
    vuint32m1_t hi8  = __riscv_vsrl_vx_u32m1(a.v, 24, vl);
    vuint32m1_t hi16 = __riscv_vand_vx_u32m1(__riscv_vsrl_vx_u32m1(a.v, 8, vl),  0x0000FF00u, vl);
    vuint32m1_t lo16 = __riscv_vand_vx_u32m1(__riscv_vsll_vx_u32m1(a.v, 8, vl),  0x00FF0000u, vl);
    vuint32m1_t lo8  = __riscv_vsll_vx_u32m1(a.v, 24, vl);
    vuint32m1_t bswapped = __riscv_vor_vv_u32m1(
        __riscv_vor_vv_u32m1(hi8, hi16, vl),
        __riscv_vor_vv_u32m1(lo16, lo8, vl), vl);
#endif
    // Reverse lane order (0,1,2,3) -> (3,2,1,0) via vrgather.
    static const uint32_t rev_idx[4] = {3, 2, 1, 0};
    vuint32m1_t idx = __riscv_vle32_v_u32m1(rev_idx, vl);
    return Vec128(__riscv_vrgather_vv_u32m1(bswapped, idx, vl));
}

// 4x4 32-bit lane transpose: B_i originally holds 4 words of block i;
// after transpose, B_j holds word j from each of the 4 blocks.
// Implemented via memory spill + strided reload, which is the simplest
// correctness-first approach. A pure-register implementation using
// vrgather + slidedown is left as a future optimisation.
inline void transpose4(Vec128& B0, Vec128& B1, Vec128& B2, Vec128& B3) {
    size_t vl = detail::vl4();
    uint32_t mat[16];
    __riscv_vse32_v_u32m1(mat +  0, B0.v, vl);
    __riscv_vse32_v_u32m1(mat +  4, B1.v, vl);
    __riscv_vse32_v_u32m1(mat +  8, B2.v, vl);
    __riscv_vse32_v_u32m1(mat + 12, B3.v, vl);
    // Strided loads pick column j of the 4x4 matrix into B_j.
    B0.v = __riscv_vlse32_v_u32m1(mat + 0, /*stride bytes*/ 16, vl);
    B1.v = __riscv_vlse32_v_u32m1(mat + 1, 16, vl);
    B2.v = __riscv_vlse32_v_u32m1(mat + 2, 16, vl);
    B3.v = __riscv_vlse32_v_u32m1(mat + 3, 16, vl);
}

#endif // arch select

// =================================================================================
// Bitslice S-boxes (Osvik) and linear transforms.
// Templated on T = Vec128 (SIMD path). The same expressions also instantiate
// fine for T = word32 via the corresponding scalar overloads of rotl/rotr/shl
// in misc.h, but we don't need that here since Crypto++'s scalar code already
// provides single-block.
// =================================================================================

#if defined(PWN_SERPENT_HAS_SIMD)

template <typename T> inline void SBoxE0(T& a, T& b, T& c, T& d) {
    d ^= a; T t0 = b; b &= d; t0 ^= c; b ^= a; a |= d; a ^= t0;
    t0 ^= d; d ^= c; c |= b; c ^= t0; t0 = ~t0; t0 |= b;
    b ^= d; b ^= t0; d |= a; b ^= d; t0 ^= d;
    d = a; a = b; b = t0;
}

template <typename T> inline void SBoxE1(T& a, T& b, T& c, T& d) {
    a = ~a; c = ~c; T t0 = a; a &= b; c ^= a; a |= d; d ^= c;
    b ^= a; a ^= t0; t0 |= b; b ^= d; c |= a; c &= t0;
    a ^= b; b &= c; b ^= a; a &= c; t0 ^= a;
    a = c; c = d; d = b; b = t0;
}

template <typename T> inline void SBoxE2(T& a, T& b, T& c, T& d) {
    T t0 = a; a &= c; a ^= d; c ^= b; c ^= a; d |= t0; d ^= b;
    t0 ^= c; b = d; d |= t0; d ^= a; a &= b; t0 ^= a;
    b ^= d; b ^= t0;
    a = c; c = b; b = d; d = ~t0;
}

template <typename T> inline void SBoxE3(T& a, T& b, T& c, T& d) {
    T t0 = a; a |= d; d ^= b; b &= t0; t0 ^= c; c ^= d; d &= a;
    t0 |= b; d ^= t0; a ^= b; t0 &= a; b ^= d;
    t0 ^= c; b |= a; b ^= c; a ^= d; c = b;
    b |= d; a ^= b;
    b = c; c = d; d = t0;
}

template <typename T> inline void SBoxE4(T& a, T& b, T& c, T& d) {
    b ^= d; d = ~d; c ^= d; d ^= a; T t0 = b; b &= d; b ^= c;
    t0 ^= d; a ^= t0; c &= t0; c ^= a; a &= b;
    d ^= a; t0 |= b; t0 ^= a; a |= d;
    a ^= c; c &= d; a = ~a; t0 ^= c;
    c = a; a = b; b = t0;
}

template <typename T> inline void SBoxE5(T& a, T& b, T& c, T& d) {
    a ^= b; b ^= d; d = ~d; T t0 = b; b &= a; c ^= d;
    b ^= c; c |= t0; t0 ^= d; d &= b; d ^= a;
    t0 ^= b; t0 ^= c; c ^= a; a &= d; c = ~c;
    a ^= t0; t0 |= d; t0 ^= c;
    c = a; a = b; b = d; d = t0;
}

template <typename T> inline void SBoxE6(T& a, T& b, T& c, T& d) {
    c = ~c; T t0 = d; d &= a; a ^= t0; d ^= c; c |= t0;
    b ^= d; c ^= a; a |= b; c ^= b; t0 ^= a;
    a |= d; a ^= c; t0 ^= d; t0 ^= a; d = ~d;
    c &= t0; d ^= c;
    c = t0;
}

template <typename T> inline void SBoxE7(T& a, T& b, T& c, T& d) {
    T t0 = b; b |= c; b ^= d; t0 ^= c; c ^= b; d |= t0;
    d &= a; t0 ^= c; d ^= b; b |= t0; b ^= a; a |= t0;
    a ^= c; b ^= t0; c ^= b; b &= a; b ^= t0;
    c = ~c; c |= a; t0 ^= c;
    c = b; b = d; d = a; a = t0;
}

template <typename T> inline void SBoxD0(T& a, T& b, T& c, T& d) {
    c = ~c; T t0 = b; b |= a; t0 = ~t0; b ^= c; c |= t0; b ^= d;
    a ^= t0; c ^= a; a &= d; t0 ^= a; a |= b; a ^= c;
    d ^= t0; c ^= b; d ^= a; d ^= b; c &= d; t0 ^= c;
    c = b; b = t0;
}

template <typename T> inline void SBoxD1(T& a, T& b, T& c, T& d) {
    T t0 = b; b ^= d; d &= b; t0 ^= c; d ^= a; a |= b; c ^= d;
    a ^= t0; a |= c; b ^= d; a ^= b; b |= d; b ^= a;
    t0 = ~t0; t0 ^= b; b |= a; b ^= a;
    b |= t0; d ^= b;
    b = a; a = t0; t0 = c; c = d; d = t0;
}

template <typename T> inline void SBoxD2(T& a, T& b, T& c, T& d) {
    c ^= d; d ^= a; T t0 = d; d &= c; d ^= b; b |= c;
    b ^= t0; t0 &= d; c ^= d; t0 &= a; t0 ^= c; c &= b;
    c |= a; d = ~d; c ^= d; a ^= d; a &= b; d ^= t0;
    d ^= a;
    a = b; b = t0;
}

template <typename T> inline void SBoxD3(T& a, T& b, T& c, T& d) {
    T t0 = c; c ^= b; a ^= c; t0 &= c; t0 ^= a; a &= b;
    b ^= d; d |= t0; c ^= d; a ^= d; b ^= t0; d &= c;
    d ^= b; b ^= a; b |= c; a ^= d; b ^= t0;
    a ^= b;
    t0 = a; a = c; c = d; d = t0;
}

template <typename T> inline void SBoxD4(T& a, T& b, T& c, T& d) {
    T t0 = c; c &= d; c ^= b; b |= d; b &= a; t0 ^= c;
    t0 ^= b; b &= c; a = ~a; d ^= t0; b ^= d; d &= a;
    d ^= c; a ^= b; c &= a; d ^= a;
    c ^= t0; c |= d; d ^= a; c ^= b;
    b = d; d = t0;
}

template <typename T> inline void SBoxD5(T& a, T& b, T& c, T& d) {
    b = ~b; T t0 = d; c ^= b; d |= a; d ^= c; c |= b; c &= a;
    t0 ^= d; c ^= t0; t0 |= a; t0 ^= b; b &= c;
    b ^= d; t0 ^= c; d &= t0; t0 ^= b; d ^= t0;
    t0 = ~t0; d ^= a;
    a = b; b = t0; t0 = d; d = c; c = t0;
}

template <typename T> inline void SBoxD6(T& a, T& b, T& c, T& d) {
    a ^= c; T t0 = c; c &= a; t0 ^= d; c = ~c; d ^= b;
    c ^= d; t0 |= a; a ^= c; d ^= t0; t0 ^= b; b &= d;
    b ^= a; a ^= d; a |= c; d ^= b; t0 ^= a;
    a = b; b = c; c = t0;
}

template <typename T> inline void SBoxD7(T& a, T& b, T& c, T& d) {
    T t0 = c; c ^= a; a &= d; t0 |= d; c = ~c; d ^= b;
    b |= a; a ^= c; c &= t0; d &= t0; b ^= c; c ^= a;
    a |= c; t0 ^= b; a ^= d; d ^= t0; t0 |= a; d ^= c;
    t0 ^= c;
    c = b; b = a; a = d; d = t0;
}

// Linear transform L: applied between rounds 0..30 of encryption.
template <typename T>
inline void transform(T& B0, T& B1, T& B2, T& B3) {
    B0 = rotl<13>(B0);
    B2 = rotl<3>(B2);
    B1 ^= B0 ^ B2;
    B3 ^= B2 ^ shl<3>(B0);
    B1 = rotl<1>(B1);
    B3 = rotl<7>(B3);
    B0 ^= B1 ^ B3;
    B2 ^= B3 ^ shl<7>(B1);
    B0 = rotl<5>(B0);
    B2 = rotl<22>(B2);
}

// Inverse linear transform L^-1.
template <typename T>
inline void i_transform(T& B0, T& B1, T& B2, T& B3) {
    B2 = rotr<22>(B2);
    B0 = rotr<5>(B0);
    B2 ^= B3 ^ shl<7>(B1);
    B0 ^= B1 ^ B3;
    B3 = rotr<7>(B3);
    B1 = rotr<1>(B1);
    B3 ^= B2 ^ shl<3>(B0);
    B1 ^= B0 ^ B2;
    B2 = rotr<3>(B2);
    B0 = rotr<13>(B0);
}

// Apply round-key (4 word32) to (B0, B1, B2, B3) by broadcasting each word
// across all SIMD lanes and XORing in.
inline void key_xor(const word32* round_keys, unsigned int round,
                    Vec128& B0, Vec128& B1, Vec128& B2, Vec128& B3) {
    const word32* k = round_keys + round * 4;
    B0 ^= broadcast32(k[0]);
    B1 ^= broadcast32(k[1]);
    B2 ^= broadcast32(k[2]);
    B3 ^= broadcast32(k[3]);
}

// =================================================================================
// 4-block bitslice encrypt/decrypt entry points (Tnepres-flavoured).
// All byte-reversal happens inside this function — see Tnepres semantics in
// the patched serpent.cpp scalar code.
// =================================================================================

// Encrypt 4 blocks. Output is byte-reversed (Tnepres byte order); caller XORs
// with xor mask if non-NULL using raw byte ordering (matches CTR semantics with
// modeCode=1 and CBC encrypt with xorBlock=NULL).
inline void Serpent_SIMD_Encrypt_4Blocks_Tnepres(
        const word32* round_keys,
        const byte* in, byte* out)
{
    // Load 4 input blocks (LE word32 per lane).
    Vec128 B0 = vec_load(in + 0 * 16);
    Vec128 B1 = vec_load(in + 1 * 16);
    Vec128 B2 = vec_load(in + 2 * 16);
    Vec128 B3 = vec_load(in + 3 * 16);

    // Tnepres input boundary: byte-reverse each block.
    B0 = byte_reverse_16(B0);
    B1 = byte_reverse_16(B1);
    B2 = byte_reverse_16(B2);
    B3 = byte_reverse_16(B3);

    // Transpose to bitslice form: B_j now holds word j of each of the 4 blocks.
    transpose4(B0, B1, B2, B3);

    // 32 rounds = 4 cycles of 8 S-boxes.
    for (unsigned int cycle = 0; cycle < 4; ++cycle) {
        unsigned int base = cycle * 8;
        key_xor(round_keys, base + 0, B0, B1, B2, B3); SBoxE0(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 1, B0, B1, B2, B3); SBoxE1(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 2, B0, B1, B2, B3); SBoxE2(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 3, B0, B1, B2, B3); SBoxE3(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 4, B0, B1, B2, B3); SBoxE4(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 5, B0, B1, B2, B3); SBoxE5(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 6, B0, B1, B2, B3); SBoxE6(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 7, B0, B1, B2, B3); SBoxE7(B0, B1, B2, B3);
        if (cycle != 3) transform(B0, B1, B2, B3);
    }

    // Final whitening.
    key_xor(round_keys, 32, B0, B1, B2, B3);

    // Untranspose back to per-block layout.
    transpose4(B0, B1, B2, B3);

    // Tnepres output boundary: byte-reverse each block.
    B0 = byte_reverse_16(B0);
    B1 = byte_reverse_16(B1);
    B2 = byte_reverse_16(B2);
    B3 = byte_reverse_16(B3);

    vec_store(out + 0 * 16, B0);
    vec_store(out + 1 * 16, B1);
    vec_store(out + 2 * 16, B2);
    vec_store(out + 3 * 16, B3);
}

// Decrypt 4 blocks. Symmetric Tnepres treatment: byte-reverse in/out.
inline void Serpent_SIMD_Decrypt_4Blocks_Tnepres(
        const word32* round_keys,
        const byte* in, byte* out)
{
    Vec128 B0 = vec_load(in + 0 * 16);
    Vec128 B1 = vec_load(in + 1 * 16);
    Vec128 B2 = vec_load(in + 2 * 16);
    Vec128 B3 = vec_load(in + 3 * 16);

    B0 = byte_reverse_16(B0);
    B1 = byte_reverse_16(B1);
    B2 = byte_reverse_16(B2);
    B3 = byte_reverse_16(B3);

    transpose4(B0, B1, B2, B3);

    // Final whitening (round 32 in encryption order = first in decryption).
    key_xor(round_keys, 32, B0, B1, B2, B3);

    // Reverse 32 rounds.
    for (unsigned int cycle = 0; cycle < 4; ++cycle) {
        unsigned int base = (3 - cycle) * 8;
        if (cycle != 0) i_transform(B0, B1, B2, B3);
        SBoxD7(B0, B1, B2, B3); key_xor(round_keys, base + 7, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD6(B0, B1, B2, B3); key_xor(round_keys, base + 6, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD5(B0, B1, B2, B3); key_xor(round_keys, base + 5, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD4(B0, B1, B2, B3); key_xor(round_keys, base + 4, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD3(B0, B1, B2, B3); key_xor(round_keys, base + 3, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD2(B0, B1, B2, B3); key_xor(round_keys, base + 2, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD1(B0, B1, B2, B3); key_xor(round_keys, base + 1, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD0(B0, B1, B2, B3); key_xor(round_keys, base + 0, B0, B1, B2, B3);
    }

    transpose4(B0, B1, B2, B3);

    B0 = byte_reverse_16(B0);
    B1 = byte_reverse_16(B1);
    B2 = byte_reverse_16(B2);
    B3 = byte_reverse_16(B3);

    vec_store(out + 0 * 16, B0);
    vec_store(out + 1 * 16, B1);
    vec_store(out + 2 * 16, B2);
    vec_store(out + 3 * 16, B3);
}

#endif // PWN_SERPENT_HAS_SIMD

// =================================================================================
// AVX2 backend (8-block, 256-bit YMM). x86_64 desktop only — Android x86_64 NDK
// builds do not enable AVX2 by default, so this section disappears for Android.
// =================================================================================

#if defined(PWN_HAS_AVX2)

class Vec256 {
public:
    __m256i v;
    Vec256() = default;
    Vec256(__m256i x) : v(x) {}

    Vec256& operator^=(const Vec256& o) { v = _mm256_xor_si256(v, o.v); return *this; }
    Vec256& operator|=(const Vec256& o) { v = _mm256_or_si256(v, o.v);  return *this; }
    Vec256& operator&=(const Vec256& o) { v = _mm256_and_si256(v, o.v); return *this; }

    Vec256 operator^(const Vec256& o) const { return Vec256(_mm256_xor_si256(v, o.v)); }
    Vec256 operator|(const Vec256& o) const { return Vec256(_mm256_or_si256(v, o.v));  }
    Vec256 operator&(const Vec256& o) const { return Vec256(_mm256_and_si256(v, o.v)); }
    Vec256 operator~() const { return Vec256(_mm256_xor_si256(v, _mm256_set1_epi32(-1))); }
};

template <unsigned int N>
inline Vec256 rotl(const Vec256& a) {
    static_assert(N > 0 && N < 32, "rotl<N>: N must be in [1,31]");
    return Vec256(_mm256_or_si256(_mm256_slli_epi32(a.v, N), _mm256_srli_epi32(a.v, 32 - N)));
}

template <unsigned int N>
inline Vec256 rotr(const Vec256& a) {
    static_assert(N > 0 && N < 32, "rotr<N>: N must be in [1,31]");
    return Vec256(_mm256_or_si256(_mm256_srli_epi32(a.v, N), _mm256_slli_epi32(a.v, 32 - N)));
}

template <unsigned int N>
inline Vec256 shl(const Vec256& a) {
    return Vec256(_mm256_slli_epi32(a.v, N));
}

inline Vec256 broadcast32_256(word32 x) { return Vec256(_mm256_set1_epi32((int)x)); }

inline Vec256 vec_load_256(const byte* p)        { return Vec256(_mm256_loadu_si256((const __m256i*)p)); }
inline void   vec_store_256(byte* p, Vec256 v)   { _mm256_storeu_si256((__m256i*)p, v.v); }

// Reverse the bytes within each 128-bit lane (Tnepres byte-reversal applied
// independently to the two 16-byte blocks packed in one YMM).
inline Vec256 byte_reverse_per_block_256(Vec256 a) {
    static const __m256i mask = _mm256_setr_epi8(
        15,14,13,12,11,10,9,8,7,6,5,4,3,2,1,0,
        15,14,13,12,11,10,9,8,7,6,5,4,3,2,1,0);
    return Vec256(_mm256_shuffle_epi8(a.v, mask));
}

// 4-way transpose performed independently within each 128-bit lane: turns
// 4 YMMs each holding two consecutive 4-word blocks into 4 YMMs where
// register j holds word j of each of the 8 blocks. Lane order is swizzled
// (lanes [0..3] are blocks {0,2,4,6}, lanes [4..7] are blocks {1,3,5,7}),
// but as long as untranspose mirrors this the in/out block mapping stays
// consistent. Round-key broadcasts are lane-uniform so swizzle is a no-op
// for them.
inline void transpose8(Vec256& B0, Vec256& B1, Vec256& B2, Vec256& B3) {
    __m256i T0 = _mm256_unpacklo_epi32(B0.v, B1.v);
    __m256i T1 = _mm256_unpacklo_epi32(B2.v, B3.v);
    __m256i T2 = _mm256_unpackhi_epi32(B0.v, B1.v);
    __m256i T3 = _mm256_unpackhi_epi32(B2.v, B3.v);
    B0.v = _mm256_unpacklo_epi64(T0, T1);
    B1.v = _mm256_unpackhi_epi64(T0, T1);
    B2.v = _mm256_unpacklo_epi64(T2, T3);
    B3.v = _mm256_unpackhi_epi64(T2, T3);
}

// Apply round-key (4 word32) to (B0..B3) by broadcasting each word across
// all 8 SIMD lanes and XORing in.
inline void key_xor(const word32* round_keys, unsigned int round,
                    Vec256& B0, Vec256& B1, Vec256& B2, Vec256& B3) {
    const word32* k = round_keys + round * 4;
    B0 ^= broadcast32_256(k[0]);
    B1 ^= broadcast32_256(k[1]);
    B2 ^= broadcast32_256(k[2]);
    B3 ^= broadcast32_256(k[3]);
}

// =================================================================================
// 8-block bitslice encrypt/decrypt entry points (Tnepres-flavoured, AVX2).
// =================================================================================

inline void Serpent_SIMD_Encrypt_8Blocks_Tnepres(
        const word32* round_keys,
        const byte* in, byte* out)
{
    // Load 8 blocks (128 bytes) as four 256-bit YMMs.
    Vec256 B0 = vec_load_256(in + 0 * 32);
    Vec256 B1 = vec_load_256(in + 1 * 32);
    Vec256 B2 = vec_load_256(in + 2 * 32);
    Vec256 B3 = vec_load_256(in + 3 * 32);

    // Tnepres input boundary: byte-reverse each 16-byte block within the YMMs.
    B0 = byte_reverse_per_block_256(B0);
    B1 = byte_reverse_per_block_256(B1);
    B2 = byte_reverse_per_block_256(B2);
    B3 = byte_reverse_per_block_256(B3);

    // Transpose to bitslice form (per-lane 4x4 transpose).
    transpose8(B0, B1, B2, B3);

    for (unsigned int cycle = 0; cycle < 4; ++cycle) {
        unsigned int base = cycle * 8;
        key_xor(round_keys, base + 0, B0, B1, B2, B3); SBoxE0(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 1, B0, B1, B2, B3); SBoxE1(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 2, B0, B1, B2, B3); SBoxE2(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 3, B0, B1, B2, B3); SBoxE3(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 4, B0, B1, B2, B3); SBoxE4(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 5, B0, B1, B2, B3); SBoxE5(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 6, B0, B1, B2, B3); SBoxE6(B0, B1, B2, B3); transform(B0, B1, B2, B3);
        key_xor(round_keys, base + 7, B0, B1, B2, B3); SBoxE7(B0, B1, B2, B3);
        if (cycle != 3) transform(B0, B1, B2, B3);
    }

    key_xor(round_keys, 32, B0, B1, B2, B3);

    transpose8(B0, B1, B2, B3);

    B0 = byte_reverse_per_block_256(B0);
    B1 = byte_reverse_per_block_256(B1);
    B2 = byte_reverse_per_block_256(B2);
    B3 = byte_reverse_per_block_256(B3);

    vec_store_256(out + 0 * 32, B0);
    vec_store_256(out + 1 * 32, B1);
    vec_store_256(out + 2 * 32, B2);
    vec_store_256(out + 3 * 32, B3);
}

inline void Serpent_SIMD_Decrypt_8Blocks_Tnepres(
        const word32* round_keys,
        const byte* in, byte* out)
{
    Vec256 B0 = vec_load_256(in + 0 * 32);
    Vec256 B1 = vec_load_256(in + 1 * 32);
    Vec256 B2 = vec_load_256(in + 2 * 32);
    Vec256 B3 = vec_load_256(in + 3 * 32);

    B0 = byte_reverse_per_block_256(B0);
    B1 = byte_reverse_per_block_256(B1);
    B2 = byte_reverse_per_block_256(B2);
    B3 = byte_reverse_per_block_256(B3);

    transpose8(B0, B1, B2, B3);

    key_xor(round_keys, 32, B0, B1, B2, B3);

    for (unsigned int cycle = 0; cycle < 4; ++cycle) {
        unsigned int base = (3 - cycle) * 8;
        if (cycle != 0) i_transform(B0, B1, B2, B3);
        SBoxD7(B0, B1, B2, B3); key_xor(round_keys, base + 7, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD6(B0, B1, B2, B3); key_xor(round_keys, base + 6, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD5(B0, B1, B2, B3); key_xor(round_keys, base + 5, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD4(B0, B1, B2, B3); key_xor(round_keys, base + 4, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD3(B0, B1, B2, B3); key_xor(round_keys, base + 3, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD2(B0, B1, B2, B3); key_xor(round_keys, base + 2, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD1(B0, B1, B2, B3); key_xor(round_keys, base + 1, B0, B1, B2, B3); i_transform(B0, B1, B2, B3);
        SBoxD0(B0, B1, B2, B3); key_xor(round_keys, base + 0, B0, B1, B2, B3);
    }

    transpose8(B0, B1, B2, B3);

    B0 = byte_reverse_per_block_256(B0);
    B1 = byte_reverse_per_block_256(B1);
    B2 = byte_reverse_per_block_256(B2);
    B3 = byte_reverse_per_block_256(B3);

    vec_store_256(out + 0 * 32, B0);
    vec_store_256(out + 1 * 32, B1);
    vec_store_256(out + 2 * 32, B2);
    vec_store_256(out + 3 * 32, B3);
}

#endif // PWN_HAS_AVX2

NAMESPACE_END  // SerpentSimd
NAMESPACE_END  // CryptoPP

#endif // PWN_SERPENT_SIMD_H
