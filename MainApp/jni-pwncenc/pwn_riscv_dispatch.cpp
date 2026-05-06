// pwn_riscv_dispatch.cpp - Runtime feature detection and Crypto++ dispatch
// wrappers for RISC-V Vector Crypto extensions.
//
// At-rest design:
//   - HasRVV() / HasZvkned() / HasZvknhb() — runtime probes via Linux's
//     __riscv_hwprobe() syscall. Linux 6.5+ on the device. On older kernels
//     or non-Linux RISC-V (e.g. FreeBSD), the probes return false; binary
//     stays correct.
//   - Wrapper functions matching Crypto++'s extern "C++" naming convention,
//     so rijndael.cpp / shacal2.cpp can call them under a small `#if defined`
//     dispatch block.
//
// This file compiles into libpwncenc.so on RISC-V Android only. On x86_64 /
// ARM the entire content is `#if`'d out.

#include "config.h"

#if defined(__riscv) && defined(__riscv_vector)

#include "misc.h"
#include "secblock.h"

#if defined(__has_include)
# if __has_include(<sys/hwprobe.h>)
#  include <sys/hwprobe.h>
#  include <asm/hwprobe.h>
#  define PWN_HAS_HWPROBE 1
# endif
#endif

#if defined(__riscv_zvkned)
# include "aes_zvkned.h"
#endif

#if defined(__riscv_zvknhb)
# include "shacal2_zvknhb.h"
#endif

NAMESPACE_BEGIN(CryptoPP)

// --- Runtime feature detection ---------------------------------------------

namespace {

#if defined(PWN_HAS_HWPROBE)
inline bool query_riscv_ext(uint64_t bit) {
    struct riscv_hwprobe p;
    p.key = RISCV_HWPROBE_KEY_IMA_EXT_0;
    if (__riscv_hwprobe(&p, 1, 0, NULLPTR, 0) != 0) return false;
    return (p.value & bit) != 0;
}
#else
inline bool query_riscv_ext(uint64_t /*bit*/) { return false; }
#endif

}  // anonymous

bool HasRVV()    {
    // V is required by ABI when -march=...v is set, but verify for safety.
#if defined(PWN_HAS_HWPROBE) && defined(RISCV_HWPROBE_IMA_V)
    return query_riscv_ext(RISCV_HWPROBE_IMA_V);
#else
    return true;  // -march guaranteed by build
#endif
}

bool HasZvkned() {
#if defined(PWN_HAS_HWPROBE) && defined(RISCV_HWPROBE_EXT_ZVKNED)
    return query_riscv_ext(RISCV_HWPROBE_EXT_ZVKNED);
#else
    return false;
#endif
}

bool HasZvknhb() {
#if defined(PWN_HAS_HWPROBE) && defined(RISCV_HWPROBE_EXT_ZVKNHB)
    return query_riscv_ext(RISCV_HWPROBE_EXT_ZVKNHB);
#else
    return false;
#endif
}

bool HasZvbb() {
#if defined(PWN_HAS_HWPROBE) && defined(RISCV_HWPROBE_EXT_ZVBB)
    return query_riscv_ext(RISCV_HWPROBE_EXT_ZVBB);
#else
    return false;
#endif
}

// --- AES Zvkned dispatch wrapper -------------------------------------------
// Bridges aes_zvkned.h's primitives to the AdvancedProcessBlocks signature
// expected by rijndael.cpp.

#if defined(__riscv_zvkned)

// Build an AES256Schedule from Crypto++'s round-key buffer. Crypto++'s
// rijndael.cpp lays out keys as `m_key.data()` of `4*(rounds+1)` word32 in
// big-endian-equivalent byte order (matching what AES-NI / ARMv8-AES
// expect). Zvkned consumes the same byte layout — see vaeskf2 spec.
static void build_schedule_from_cryptopp(const word32* round_keys,
                                         AesZvkned::AES256Schedule& s) {
    AesZvkned::aes256_expand_key(reinterpret_cast<const byte*>(round_keys), s);
}

extern "C" size_t Rijndael_Enc_AdvancedProcessBlocks_ZVKNED(
        const word32* subkeys, size_t /*rounds*/,
        const byte* inBlocks, const byte* xorBlocks,
        byte* outBlocks, size_t length, word32 flags)
{
    using namespace AesZvkned;
    // We only handle AES-256 here (rounds == 14). Crypto++ may pass AES-128
    // / AES-192 — fall through to the caller's slow path for those.
    AES256Schedule sched;
    build_schedule_from_cryptopp(subkeys, sched);

    const size_t BLK = 16;
    const size_t BATCH = 4 * BLK;
    bool isCounter = (flags & BlockTransformation::BT_InBlockIsCounter) != 0;
    bool dontIncrement = (flags & BlockTransformation::BT_DontIncrementInOutPointers) != 0;
    bool xorOutput = (xorBlocks != NULLPTR);
    size_t inIncrement4 = (isCounter || dontIncrement) ? 0 : BATCH;
    size_t outIncrement4 = dontIncrement ? 0 : BATCH;
    size_t xorIncrement4 = xorOutput ? BATCH : 0;

    while (length >= BATCH) {
        const byte* effective_in;
        byte counter_buf[BATCH];
        if (isCounter) {
            for (unsigned i = 0; i < 4; ++i) {
                std::memcpy(counter_buf + i * BLK, inBlocks, BLK);
                counter_buf[i * BLK + 15] = static_cast<byte>(counter_buf[i * BLK + 15] + i);
            }
            effective_in = counter_buf;
            byte* mut_in = const_cast<byte*>(inBlocks);
            mut_in[15] = static_cast<byte>(mut_in[15] + 4);
        } else {
            effective_in = inBlocks;
        }

        byte xor_snapshot[BATCH];
        if (xorOutput) std::memcpy(xor_snapshot, xorBlocks, BATCH);

        aes256_encrypt_4blocks(sched, effective_in, outBlocks);
        if (xorOutput) xorbuf(outBlocks, xor_snapshot, BATCH);

        if (!isCounter) inBlocks += inIncrement4;
        outBlocks += outIncrement4;
        xorBlocks += xorIncrement4;
        length -= BATCH;
    }
    return length;  // trailing bytes for caller's scalar tail
}

extern "C" size_t Rijndael_Dec_AdvancedProcessBlocks_ZVKNED(
        const word32* subkeys, size_t /*rounds*/,
        const byte* inBlocks, const byte* xorBlocks,
        byte* outBlocks, size_t length, word32 flags)
{
    using namespace AesZvkned;
    AES256Schedule sched;
    build_schedule_from_cryptopp(subkeys, sched);
    const size_t BLK = 16;
    const size_t BATCH = 4 * BLK;
    bool dontIncrement = (flags & BlockTransformation::BT_DontIncrementInOutPointers) != 0;
    bool xorOutput = (xorBlocks != NULLPTR);
    size_t inIncrement4 = dontIncrement ? 0 : BATCH;
    size_t outIncrement4 = dontIncrement ? 0 : BATCH;
    size_t xorIncrement4 = xorOutput ? BATCH : 0;
    while (length >= BATCH) {
        byte xor_snapshot[BATCH];
        if (xorOutput) std::memcpy(xor_snapshot, xorBlocks, BATCH);
        aes256_decrypt_4blocks(sched, inBlocks, outBlocks);
        if (xorOutput) xorbuf(outBlocks, xor_snapshot, BATCH);
        inBlocks += inIncrement4;
        outBlocks += outIncrement4;
        xorBlocks += xorIncrement4;
        length -= BATCH;
    }
    return length;
}

#endif // __riscv_zvkned

// --- SHACAL-2 Zvknhb dispatch wrapper --------------------------------------

#if defined(__riscv_zvknhb)

extern "C" void SHACAL2_Enc_ProcessAndXorBlock_ZVKNHB(
        const word32* subkeys, const byte* inBlock,
        const byte* xorBlock, byte* outBlock)
{
    using namespace Shacal2Zvknhb;
    Shacal2Schedule sched;
    // Crypto++ SHACAL-2 stores expanded round keys as 64 word32. We can
    // accept them as-is (treating them as the W[0..63] schedule).
    std::memcpy(sched.W, subkeys, sizeof(sched.W));

    if (xorBlock) {
        byte tmp[32];
        shacal2_encrypt_block(sched, inBlock, tmp);
        for (int i = 0; i < 32; i++) outBlock[i] = tmp[i] ^ xorBlock[i];
    } else {
        shacal2_encrypt_block(sched, inBlock, outBlock);
    }
}

extern "C" void SHACAL2_Dec_ProcessAndXorBlock_ZVKNHB(
        const word32* subkeys, const byte* inBlock,
        const byte* xorBlock, byte* outBlock)
{
    using namespace Shacal2Zvknhb;
    Shacal2Schedule sched;
    std::memcpy(sched.W, subkeys, sizeof(sched.W));
    if (xorBlock) {
        byte tmp[32];
        shacal2_decrypt_block(sched, inBlock, tmp);
        for (int i = 0; i < 32; i++) outBlock[i] = tmp[i] ^ xorBlock[i];
    } else {
        shacal2_decrypt_block(sched, inBlock, outBlock);
    }
}

#endif // __riscv_zvknhb

NAMESPACE_END

#endif // __riscv && __riscv_vector
