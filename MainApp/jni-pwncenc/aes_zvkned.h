// aes_zvkned.h - AES-256 via RISC-V Vector Crypto (Zvkned) extensions.
//
// Standalone primitives — not yet hooked into Crypto++'s Rijndael class. The
// hookup will live in rijndael.cpp once we have real RISC-V hardware to
// validate timing/integration on; until then, these primitives are
// QEMU-validated against FIPS-197 NIST vectors and round-trip.
//
// ISA: rv64gcv_zvkned_zvl128b. Each `vaesem.vs` / `vaesef.vs` operates on
// 128-bit element groups (one AES state). At LMUL=4 with VLEN=128 we process
// 4 AES blocks per round-instruction (16-element vector / 4-element-group).
//
// GCC 14 intrinsic notes:
//   - `vaeskf2_vi(rk_n_minus_2, rk_n_minus_1, n, vl)` returns rk[n] (this
//     order is the OPPOSITE of the assembly mnemonic vd/vs2 ordering — verified
//     against FIPS-197 by computing rk[2]).
//   - The "_vs" intrinsics require the source-key LMUL to MATCH the
//     destination LMUL, even though the instruction reads only the lowest
//     128-bit element group. We promote our u32m1 round keys to u32m4 via
//     `vlmul_ext_v_u32m1_u32m4` for the 4-block path.

#ifndef PWN_AES_ZVKNED_H
#define PWN_AES_ZVKNED_H

#include "config.h"
#include "misc.h"

#if defined(__riscv_zvkned)
# include <riscv_vector.h>
# define PWN_HAS_AES_ZVKNED 1
#endif

NAMESPACE_BEGIN(CryptoPP)
NAMESPACE_BEGIN(AesZvkned)

#if defined(PWN_HAS_AES_ZVKNED)

// One AES round key = 4 word32 = 128 bits. Pinned-width so it can live in
// a class member and as an argument to a non-templated function.
typedef vuint32m1_t aes_state_t  __attribute__((riscv_rvv_vector_bits(128)));

// AES-256 has 14 rounds → 15 round keys (round 0..14).
struct AES256Schedule {
    aes_state_t rk[15];
};

// Expand a 256-bit user key into the 15 round keys.
inline void aes256_expand_key(const byte* userKey, AES256Schedule& sched) {
    size_t vl = __riscv_vsetvl_e32m1(4);
    sched.rk[0] = __riscv_vle32_v_u32m1((const uint32_t*)(userKey +  0), vl);
    sched.rk[1] = __riscv_vle32_v_u32m1((const uint32_t*)(userKey + 16), vl);
    sched.rk[2]  = __riscv_vaeskf2_vi_u32m1(sched.rk[0],  sched.rk[1],  2,  vl);
    sched.rk[3]  = __riscv_vaeskf2_vi_u32m1(sched.rk[1],  sched.rk[2],  3,  vl);
    sched.rk[4]  = __riscv_vaeskf2_vi_u32m1(sched.rk[2],  sched.rk[3],  4,  vl);
    sched.rk[5]  = __riscv_vaeskf2_vi_u32m1(sched.rk[3],  sched.rk[4],  5,  vl);
    sched.rk[6]  = __riscv_vaeskf2_vi_u32m1(sched.rk[4],  sched.rk[5],  6,  vl);
    sched.rk[7]  = __riscv_vaeskf2_vi_u32m1(sched.rk[5],  sched.rk[6],  7,  vl);
    sched.rk[8]  = __riscv_vaeskf2_vi_u32m1(sched.rk[6],  sched.rk[7],  8,  vl);
    sched.rk[9]  = __riscv_vaeskf2_vi_u32m1(sched.rk[7],  sched.rk[8],  9,  vl);
    sched.rk[10] = __riscv_vaeskf2_vi_u32m1(sched.rk[8],  sched.rk[9],  10, vl);
    sched.rk[11] = __riscv_vaeskf2_vi_u32m1(sched.rk[9],  sched.rk[10], 11, vl);
    sched.rk[12] = __riscv_vaeskf2_vi_u32m1(sched.rk[10], sched.rk[11], 12, vl);
    sched.rk[13] = __riscv_vaeskf2_vi_u32m1(sched.rk[11], sched.rk[12], 13, vl);
    sched.rk[14] = __riscv_vaeskf2_vi_u32m1(sched.rk[12], sched.rk[13], 14, vl);
}

// --- 1-block primitives (u32m1) ---

inline void aes256_encrypt_block(const AES256Schedule& s, const byte* in, byte* out) {
    size_t vl = __riscv_vsetvl_e32m1(4);
    aes_state_t st = __riscv_vle32_v_u32m1((const uint32_t*)in, vl);
    st = __riscv_vxor_vv_u32m1(st, s.rk[0], vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[1],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[2],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[3],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[4],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[5],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[6],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[7],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[8],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[9],  vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[10], vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[11], vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[12], vl);
    st = __riscv_vaesem_vs_u32m1_u32m1(st, s.rk[13], vl);
    st = __riscv_vaesef_vs_u32m1_u32m1(st, s.rk[14], vl);
    __riscv_vse32_v_u32m1((uint32_t*)out, st, vl);
}

inline void aes256_decrypt_block(const AES256Schedule& s, const byte* in, byte* out) {
    size_t vl = __riscv_vsetvl_e32m1(4);
    aes_state_t st = __riscv_vle32_v_u32m1((const uint32_t*)in, vl);
    st = __riscv_vxor_vv_u32m1(st, s.rk[14], vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[13], vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[12], vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[11], vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[10], vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[9],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[8],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[7],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[6],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[5],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[4],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[3],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[2],  vl);
    st = __riscv_vaesdm_vs_u32m1_u32m1(st, s.rk[1],  vl);
    st = __riscv_vaesdf_vs_u32m1_u32m1(st, s.rk[0],  vl);
    __riscv_vse32_v_u32m1((uint32_t*)out, st, vl);
}

// --- 4-block parallel primitives (u32m4) ---
//
// Throughput path. The "_vs" intrinsics require the source key LMUL to match
// the destination LMUL, so we lmul_ext-promote each u32m1 round key to u32m4
// at the call site. The promotion is a no-op at the assembly level (the
// scalar instruction only reads the lowest 128 bits of the register group).

#define PWN_RK_M4(idx) __riscv_vlmul_ext_v_u32m1_u32m4(s.rk[idx])

inline void aes256_encrypt_4blocks(const AES256Schedule& s, const byte* in, byte* out) {
    size_t vl = __riscv_vsetvl_e32m4(16);
    vuint32m4_t st = __riscv_vle32_v_u32m4((const uint32_t*)in, vl);
    // vaesz.vs broadcasts the scalar round-0 key across all element groups
    // and XORs (initial AddRoundKey).
    st = __riscv_vaesz_vs_u32m4_u32m4 (st, PWN_RK_M4(0),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(1),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(2),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(3),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(4),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(5),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(6),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(7),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(8),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(9),  vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(10), vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(11), vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(12), vl);
    st = __riscv_vaesem_vs_u32m4_u32m4(st, PWN_RK_M4(13), vl);
    st = __riscv_vaesef_vs_u32m4_u32m4(st, PWN_RK_M4(14), vl);
    __riscv_vse32_v_u32m4((uint32_t*)out, st, vl);
}

inline void aes256_decrypt_4blocks(const AES256Schedule& s, const byte* in, byte* out) {
    size_t vl = __riscv_vsetvl_e32m4(16);
    vuint32m4_t st = __riscv_vle32_v_u32m4((const uint32_t*)in, vl);
    st = __riscv_vaesz_vs_u32m4_u32m4 (st, PWN_RK_M4(14), vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(13), vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(12), vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(11), vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(10), vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(9),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(8),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(7),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(6),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(5),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(4),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(3),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(2),  vl);
    st = __riscv_vaesdm_vs_u32m4_u32m4(st, PWN_RK_M4(1),  vl);
    st = __riscv_vaesdf_vs_u32m4_u32m4(st, PWN_RK_M4(0),  vl);
    __riscv_vse32_v_u32m4((uint32_t*)out, st, vl);
}

#undef PWN_RK_M4

#endif // PWN_HAS_AES_ZVKNED

NAMESPACE_END  // AesZvkned
NAMESPACE_END  // CryptoPP

#endif  // PWN_AES_ZVKNED_H
