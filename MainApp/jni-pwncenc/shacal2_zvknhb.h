// shacal2_zvknhb.h - SHACAL-2 (256-bit block, 512-bit key) via RISC-V Vector
// Crypto Hash extension (Zvknhb).
//
// SHACAL-2 = SHA-256 compression function used as a block cipher:
//   - 256-bit plaintext is the initial state {a,b,c,d,e,f,g,h}.
//   - 512-bit user key is W[0..15] (the first 16 message-schedule words).
//   - W[16..63] are derived via the same SHA-256 message schedule.
//   - 64 rounds, identical round function to SHA-256, with per-round addend
//     K_sha256[i] + W[i].
//   - Output is the final state directly (NO feedforward addition with the
//     initial state — that's what makes it a cipher rather than a hash).
//
// The Zvknhb instructions vsha2cl.vv / vsha2ch.vv each perform 2 rounds of
// the SHA-2 compression. State layout per Linux kernel reference:
//   FEBA[lane 0..3] = {f, e, b, a}
//   HGDC[lane 0..3] = {h, g, d, c}
// Per round-quad: VTMP = K_sha[i..i+3] + W[i..i+3]; vsha2cl(HGDC, FEBA, VTMP);
// vsha2ch(FEBA, HGDC, VTMP).
//
// QEMU-validated against a Crypto++ scalar SHACAL-2 reference vector (see
// _hosttest/_shacal2_zvknhb_test.cpp).
//
// Decrypt is hand-rolled scalar (Zvknhb has only forward round instructions).
// CTR mode (the dominant SHACAL-2 use case in pwncenc) only invokes encrypt;
// the scalar decrypt path is here for CBC support.

#ifndef PWN_SHACAL2_ZVKNHB_H
#define PWN_SHACAL2_ZVKNHB_H

#include "config.h"
#include "misc.h"

#if defined(__riscv_zvknhb)
# include <riscv_vector.h>
# define PWN_HAS_SHACAL2_ZVKNHB 1
#endif

NAMESPACE_BEGIN(CryptoPP)
NAMESPACE_BEGIN(Shacal2Zvknhb)

#if defined(PWN_HAS_SHACAL2_ZVKNHB)

typedef vuint32m1_t sha2_lane_t __attribute__((riscv_rvv_vector_bits(128)));

// SHA-256 round constants K[0..63].
inline const uint32_t* sha256_K() {
    static const uint32_t K[64] = {
        0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
        0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
        0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
        0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
        0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
        0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
        0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
        0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2
    };
    return K;
}

// Schedule = expanded round keys W[0..63] computed from the user key.
struct Shacal2Schedule {
    uint32_t W[64];
};

// Big-endian load of a 32-bit word.
static inline uint32_t load_be32(const byte* p) {
    return ((uint32_t)p[0] << 24) | ((uint32_t)p[1] << 16) |
           ((uint32_t)p[2] <<  8) | ((uint32_t)p[3]      );
}
static inline void store_be32(byte* p, uint32_t v) {
    p[0] = (byte)(v >> 24); p[1] = (byte)(v >> 16);
    p[2] = (byte)(v >>  8); p[3] = (byte)(v      );
}

// Expand 512-bit user key into W[0..63]. SHACAL-2 uses the same message
// schedule expansion as SHA-256.
inline void shacal2_expand_key(const byte* userKey, Shacal2Schedule& s) {
    for (int i = 0; i < 16; i++)
        s.W[i] = load_be32(userKey + 4*i);
    for (int i = 16; i < 64; i++) {
        uint32_t s0 = ((s.W[i-15]>>7)|(s.W[i-15]<<25)) ^ ((s.W[i-15]>>18)|(s.W[i-15]<<14)) ^ (s.W[i-15]>>3);
        uint32_t s1 = ((s.W[i-2 ]>>17)|(s.W[i-2 ]<<15)) ^ ((s.W[i-2 ]>>19)|(s.W[i-2 ]<<13)) ^ (s.W[i-2 ]>>10);
        s.W[i] = s.W[i-16] + s0 + s.W[i-7] + s1;
    }
}

// SHA-256 round function components (used in scalar decrypt only — encrypt
// uses the Zvknhb instructions which compute these implicitly).
static inline uint32_t sha2_Sigma0(uint32_t x) {
    return ((x>>2)|(x<<30)) ^ ((x>>13)|(x<<19)) ^ ((x>>22)|(x<<10));
}
static inline uint32_t sha2_Sigma1(uint32_t x) {
    return ((x>>6)|(x<<26)) ^ ((x>>11)|(x<<21)) ^ ((x>>25)|(x<<7));
}
static inline uint32_t sha2_Ch (uint32_t x, uint32_t y, uint32_t z) { return (x & y) ^ (~x & z); }
static inline uint32_t sha2_Maj(uint32_t x, uint32_t y, uint32_t z) { return (x & y) ^ (x & z) ^ (y & z); }

// Decrypt one 256-bit block. Pure scalar — Zvknhb provides only forward
// (encrypt) round instructions, so the inverse round is hand-rolled.
//
// Inverse of forward round at step i: given state-after (a',b',...,h'),
//   a = b';  b = c';  c = d';  e = f';  f = g';  g = h';
//   T2 = Sigma0(a) + Maj(a,b,c);  T1 = a' - T2;
//   d = e' - T1;
//   h = T1 - Sigma1(e) - Ch(e,f,g) - K[i] - W[i].
//
// Decryption applies inverse rounds 63, 62, …, 0 to the ciphertext.
inline void shacal2_decrypt_block(const Shacal2Schedule& sched, const byte* in, byte* out) {
    const uint32_t* K = sha256_K();
    uint32_t a = load_be32(in +  0), b = load_be32(in +  4),
             c = load_be32(in +  8), d = load_be32(in + 12),
             e = load_be32(in + 16), f = load_be32(in + 20),
             g = load_be32(in + 24), h = load_be32(in + 28);

    for (int i = 63; i >= 0; --i) {
        uint32_t a1 = a, e1 = e;  // ' = state-after for this round
        a = b; b = c; c = d; e = f; f = g; g = h;
        uint32_t T2 = sha2_Sigma0(a) + sha2_Maj(a, b, c);
        uint32_t T1 = a1 - T2;
        d = e1 - T1;
        h = T1 - sha2_Sigma1(e) - sha2_Ch(e, f, g) - K[i] - sched.W[i];
    }

    store_be32(out +  0, a); store_be32(out +  4, b);
    store_be32(out +  8, c); store_be32(out + 12, d);
    store_be32(out + 16, e); store_be32(out + 20, f);
    store_be32(out + 24, g); store_be32(out + 28, h);
}

// Encrypt one 256-bit block.
inline void shacal2_encrypt_block(const Shacal2Schedule& sched, const byte* in, byte* out) {
    size_t vl = __riscv_vsetvl_e32m1(4);

    // Load plaintext as initial state H'[0..7] in big-endian word order.
    uint32_t H[8];
    for (int i = 0; i < 8; i++) H[i] = load_be32(in + 4*i);

    // FEBA = {f, e, b, a},  HGDC = {h, g, d, c}.
    uint32_t feba[4] = { H[5], H[4], H[1], H[0] };
    uint32_t hgdc[4] = { H[7], H[6], H[3], H[2] };
    sha2_lane_t v_feba = __riscv_vle32_v_u32m1(feba, vl);
    sha2_lane_t v_hgdc = __riscv_vle32_v_u32m1(hgdc, vl);

    const uint32_t* K = sha256_K();
    for (int i = 0; i < 64; i += 4) {
        uint32_t kw[4] = {
            K[i  ] + sched.W[i  ], K[i+1] + sched.W[i+1],
            K[i+2] + sched.W[i+2], K[i+3] + sched.W[i+3]
        };
        sha2_lane_t v_kw = __riscv_vle32_v_u32m1(kw, vl);
        v_hgdc = __riscv_vsha2cl_vv_u32m1(v_hgdc, v_feba, v_kw, vl);  // rounds i+0, i+1
        v_feba = __riscv_vsha2ch_vv_u32m1(v_feba, v_hgdc, v_kw, vl);  // rounds i+2, i+3
    }

    // Store final state directly (NO feedforward — this is the cipher
    // distinction from SHA-256-the-hash).
    uint32_t out_feba[4], out_hgdc[4];
    __riscv_vse32_v_u32m1(out_feba, v_feba, vl);
    __riscv_vse32_v_u32m1(out_hgdc, v_hgdc, vl);
    H[0] = out_feba[3];  H[1] = out_feba[2];  H[4] = out_feba[1];  H[5] = out_feba[0];
    H[2] = out_hgdc[3];  H[3] = out_hgdc[2];  H[6] = out_hgdc[1];  H[7] = out_hgdc[0];

    for (int i = 0; i < 8; i++) store_be32(out + 4*i, H[i]);
}

#endif // PWN_HAS_SHACAL2_ZVKNHB

NAMESPACE_END  // Shacal2Zvknhb
NAMESPACE_END  // CryptoPP

#endif  // PWN_SHACAL2_ZVKNHB_H
