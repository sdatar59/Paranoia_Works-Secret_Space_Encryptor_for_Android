// serpent.cpp - originally written and placed in the public domain by Wei Dai
// + PW modifications (to be compatible with Bouncy Castle Tnepres implementation)

#include "pch.h"

#include "serpent.h"
#include "secblock.h"
#include "misc.h"
#include "cpu.h"
#include "modes.h"

#include "serpentp.h"
#include "serpent_simd.h"

NAMESPACE_BEGIN(CryptoPP)


void Serpent_KeySchedule(word32 *k, unsigned int rounds, const byte *userKey, size_t keylen)
{
	FixedSizeSecBlock<word32, 8> k0;
	GetUserKey(LITTLE_ENDIAN_ORDER, k0.begin(), 8, userKey, keylen);
	if (keylen < 32)
		k0[keylen/4] |= word32(1) << ((keylen%4)*8);

	word32 t = k0[7];
	unsigned int i;
	for (i = 0; i < 8; ++i)
		k[i] = k0[i] = t = rotlConstant<11>(k0[i] ^ k0[(i + 3) % 8] ^ k0[(i + 5) % 8] ^ t ^ 0x9e3779b9 ^ i);
	for (i = 8; i < 4*(rounds+1); ++i)
		k[i] = t = rotlConstant<11>(k[i-8] ^ k[i-5] ^ k[i-3] ^ t ^ 0x9e3779b9 ^ i);
	k -= 20;

	word32 a,b,c,d,e;
	for (i=0; i<rounds/8; i++)
	{
		afterS2(LK); afterS2(S3); afterS3(SK);
		afterS1(LK); afterS1(S2); afterS2(SK);
		afterS0(LK); afterS0(S1); afterS1(SK);
		beforeS0(LK); beforeS0(S0); afterS0(SK);
		k += 8*4;
		afterS6(LK); afterS6(S7); afterS7(SK);
		afterS5(LK); afterS5(S6); afterS6(SK);
		afterS4(LK); afterS4(S5); afterS5(SK);
		afterS3(LK); afterS3(S4); afterS4(SK);
	}
	afterS2(LK); afterS2(S3); afterS3(SK);
}

void Serpent::Base::UncheckedSetKey(const byte *userKey, unsigned int keylen, const NameValuePairs &params)
{
	AssertValidKeyLength(keylen);
	// PW: read optional "SerpentMode" parameter — 0 (default) = Tnepres,
	// 1 = Standard Crypto++ Serpent. Absent → keep whatever SetModeCode set
	// (or the default 0). Direct callers can also use SetModeCode() before SetKey.
	int mode = m_modeCode;
	(void)params.GetIntValue("SerpentMode", mode);
	m_modeCode = mode;

	if (m_modeCode == 1) {
		// Standard Serpent: schedule directly from the user key.
		Serpent_KeySchedule(m_key, 32, userKey, keylen);
	} else {
		// Tnepres (default, m_modeCode == 0): schedule from the byte-reversed user
		// key. Use a local copy so the caller's buffer is not mutated.
		SecByteBlock keyRev(userKey, keylen);
		Serpent::ReverseBytes(keyRev, keylen);
		Serpent_KeySchedule(m_key, 32, keyRev, keylen);
	}
}

typedef BlockGetAndPut<word32, LittleEndian> Block;

void Serpent::Enc::ProcessAndXorBlock(const byte *inBlock, const byte *xorBlock, byte *outBlock) const
{
	// Algorithm:
	//   m_modeCode == 0 (Tnepres):  out = REVERSE(STD_SERPENT(REVERSE(in))) XOR xor (byte-wise).
	//   m_modeCode == 1 (Standard): out = STD_SERPENT(in) XOR xor (byte-wise).
	// Stack-local buffers for the byte-reversal so caller buffers are not mutated.
	const bool tnepres = (m_modeCode != 1);

	CRYPTOPP_ALIGN_DATA(16) byte localIn[16];
	const byte *effectiveIn;
	if (tnepres) {
		for (int i = 0; i < 16; ++i) localIn[i] = inBlock[15 - i];
		effectiveIn = localIn;
	} else {
		effectiveIn = inBlock;
	}

	word32 a, b, c, d, e;
	Block::Get(effectiveIn)(a)(b)(c)(d);

	const word32 *k = m_key;
	unsigned int i=1;
	do
	{
		beforeS0(KX); beforeS0(S0); afterS0(LT);
		afterS0(KX); afterS0(S1); afterS1(LT);
		afterS1(KX); afterS1(S2); afterS2(LT);
		afterS2(KX); afterS2(S3); afterS3(LT);
		afterS3(KX); afterS3(S4); afterS4(LT);
		afterS4(KX); afterS4(S5); afterS5(LT);
		afterS5(KX); afterS5(S6); afterS6(LT);
		afterS6(KX); afterS6(S7);

		if (i == 4)
			break;

		++i;
		c = b;
		b = e;
		e = d;
		d = a;
		a = e;
		k += 32;
		beforeS0(LT);
	}
	while (true);

	afterS7(KX);

	CRYPTOPP_ALIGN_DATA(16) byte stdOut[16];
	Block::Put(NULLPTR, stdOut)(d)(e)(b)(a);

	if (tnepres) {
		if (xorBlock) {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[15 - j] ^ xorBlock[j];
		} else {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[15 - j];
		}
	} else {
		if (xorBlock) {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[j] ^ xorBlock[j];
		} else {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[j];
		}
	}
}

void Serpent::Dec::ProcessAndXorBlock(const byte *inBlock, const byte *xorBlock, byte *outBlock) const
{
	const bool tnepres = (m_modeCode != 1);

	CRYPTOPP_ALIGN_DATA(16) byte localIn[16];
	const byte *effectiveIn;
	if (tnepres) {
		for (int i = 0; i < 16; ++i) localIn[i] = inBlock[15 - i];
		effectiveIn = localIn;
	} else {
		effectiveIn = inBlock;
	}

	word32 a, b, c, d, e=0;
	Block::Get(effectiveIn)(a)(b)(c)(d);

	const word32 *k = m_key + 96;
	unsigned int i=4;

	beforeI7(KX);
	goto start;

	do
	{
		c = b;
		b = d;
		d = e;
		k -= 32;
		beforeI7(ILT);
start:
		            beforeI7(I7); afterI7(KX);
		afterI7(ILT); afterI7(I6); afterI6(KX);
		afterI6(ILT); afterI6(I5); afterI5(KX);
		afterI5(ILT); afterI5(I4); afterI4(KX);
		afterI4(ILT); afterI4(I3); afterI3(KX);
		afterI3(ILT); afterI3(I2); afterI2(KX);
		afterI2(ILT); afterI2(I1); afterI1(KX);
		afterI1(ILT); afterI1(I0); afterI0(KX);
	}
	while (--i != 0);

	CRYPTOPP_ALIGN_DATA(16) byte stdOut[16];
	Block::Put(NULLPTR, stdOut)(a)(d)(b)(e);

	if (tnepres) {
		if (xorBlock) {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[15 - j] ^ xorBlock[j];
		} else {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[15 - j];
		}
	} else {
		if (xorBlock) {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[j] ^ xorBlock[j];
		} else {
			for (int j = 0; j < 16; ++j) outBlock[j] = stdOut[j];
		}
	}
}


//PW modification
void Serpent::ReverseBytes(const byte *data, size_t len)
{
	unsigned char *lo = (unsigned char*)data;
	unsigned char *hi = (unsigned char*)data + len - 1;
	unsigned char swap;
	while (lo < hi) {
		swap = *lo;
		*lo++ = *hi;
		*hi-- = swap;
	}
}


// =================================================================================
// Bitslice SIMD multi-block override (Tnepres-flavoured).
//
// When the CPU supports SSE2+SSSE3 (x86) or NEON (ARM), groups of 4 blocks are
// processed via the bitslice path in serpent_simd.h. Trailing blocks (and any
// flag combinations we do not handle) fall back to the scalar Tnepres
// ProcessAndXorBlock loop in BlockTransformation::AdvancedProcessBlocks.
//
// Supported flag combinations (CTR mode, plain bulk, simple xor-after):
//   0 (no flags), BlockTransformation::BT_InBlockIsCounter, BlockTransformation::BT_DontIncrementInOutPointers,
//   BlockTransformation::BT_InBlockIsCounter | BlockTransformation::BT_DontIncrementInOutPointers
// Not handled in SIMD path (falls through to scalar):
//   BlockTransformation::BT_XorInput, BlockTransformation::BT_ReverseDirection, BlockTransformation::BT_AllowParallel
// =================================================================================

#if defined(PWN_SERPENT_HAS_SIMD)

namespace {

inline bool serpent_simd_runtime_available() {
#if defined(PWN_HAS_SIMD_X86)
    return HasSSE2() && HasSSSE3();
#elif defined(PWN_HAS_NEON)
    return HasNEON();
#elif defined(PWN_HAS_RVV)
    // RVV: any binary built with -march=rv64gcv has the V extension at
    // runtime by ABI contract. A more careful build for a heterogeneous
    // RVV/non-RVV deployment would gate via __riscv_hwprobe(); for now
    // we trust the compile-time march.
    return true;
#else
    return false;
#endif
}

#if defined(PWN_HAS_AVX2)
inline bool serpent_avx2_runtime_available() {
    return HasAVX2();
}
#endif

inline bool serpent_simd_supported_flags(word32 flags) {
    const word32 unsupported = BlockTransformation::BT_XorInput | BlockTransformation::BT_ReverseDirection;
    return (flags & unsupported) == 0;
}

// Encrypt loop: returns trailing length (bytes not consumed by SIMD).
// Updates inBlocks/xorBlocks/outBlocks pointers via reference to where SIMD left off.
size_t Serpent_SIMD_Enc_Loop(const word32* round_keys,
                             const byte*& inBlocks, const byte*& xorBlocks, byte*& outBlocks,
                             size_t length, word32 flags)
{
    using namespace SerpentSimd;
    const size_t BLK = 16;
    const size_t BATCH = 4 * BLK;

    const bool isCounter = (flags & BlockTransformation::BT_InBlockIsCounter) != 0;
    const bool dontIncrement = (flags & BlockTransformation::BT_DontIncrementInOutPointers) != 0;
    const bool xorOutput = (xorBlocks != NULLPTR);

    const size_t inIncrement4  = (isCounter || dontIncrement) ? 0 : BATCH;
    const size_t outIncrement4 = dontIncrement ? 0 : BATCH;
    const size_t xorIncrement4 = (xorBlocks != NULLPTR) ? BATCH : 0;

    while (length >= BATCH) {
        const byte* effective_in;
        byte counter_buf[BATCH];

        if (isCounter) {
            // Make 4 successive counters by incrementing the LAST byte (mod 256).
            // Matches Crypto++'s adv_simd.h convention: mode framework batches with
            // at most 256 blocks per AdvancedProcessBlocks call.
            std::memcpy(counter_buf,            inBlocks, BLK);
            std::memcpy(counter_buf + 1*BLK,    inBlocks, BLK);
            counter_buf[1*BLK + 15] = static_cast<byte>(counter_buf[1*BLK + 15] + 1);
            std::memcpy(counter_buf + 2*BLK,    inBlocks, BLK);
            counter_buf[2*BLK + 15] = static_cast<byte>(counter_buf[2*BLK + 15] + 2);
            std::memcpy(counter_buf + 3*BLK,    inBlocks, BLK);
            counter_buf[3*BLK + 15] = static_cast<byte>(counter_buf[3*BLK + 15] + 3);
            effective_in = counter_buf;

            // Advance the caller's counter by 4 (last-byte increment).
            byte* mut_in = const_cast<byte*>(inBlocks);
            mut_in[15] = static_cast<byte>(mut_in[15] + 4);
        } else {
            effective_in = inBlocks;
        }

        // Snapshot the xor mask before encrypt-into-output, in case the caller
        // is doing in-place CTR (xorBlocks aliasing outBlocks).
        byte xor_snapshot[BATCH];
        if (xorOutput) {
            std::memcpy(xor_snapshot, xorBlocks, BATCH);
        }

        Serpent_SIMD_Encrypt_4Blocks_Tnepres(round_keys, effective_in, outBlocks);

        if (xorOutput) {
            xorbuf(outBlocks, xor_snapshot, BATCH);
        }

        if (!isCounter) inBlocks += inIncrement4;
        outBlocks += outIncrement4;
        xorBlocks += xorIncrement4;
        length -= BATCH;
    }

    return length;
}

// Decrypt loop: BlockTransformation::BT_InBlockIsCounter never set for Dec (CTR uses Enc). Mostly used
// by CBC decrypt where xorBlocks holds the previous ciphertext.
size_t Serpent_SIMD_Dec_Loop(const word32* round_keys,
                             const byte*& inBlocks, const byte*& xorBlocks, byte*& outBlocks,
                             size_t length, word32 flags)
{
    using namespace SerpentSimd;
    const size_t BLK = 16;
    const size_t BATCH = 4 * BLK;

    const bool dontIncrement = (flags & BlockTransformation::BT_DontIncrementInOutPointers) != 0;
    const bool xorOutput = (xorBlocks != NULLPTR);

    const size_t inIncrement4  = dontIncrement ? 0 : BATCH;
    const size_t outIncrement4 = dontIncrement ? 0 : BATCH;
    const size_t xorIncrement4 = (xorBlocks != NULLPTR) ? BATCH : 0;

    while (length >= BATCH) {
        byte xor_snapshot[BATCH];
        if (xorOutput) {
            std::memcpy(xor_snapshot, xorBlocks, BATCH);
        }

        Serpent_SIMD_Decrypt_4Blocks_Tnepres(round_keys, inBlocks, outBlocks);

        if (xorOutput) {
            xorbuf(outBlocks, xor_snapshot, BATCH);
        }

        inBlocks += inIncrement4;
        outBlocks += outIncrement4;
        xorBlocks += xorIncrement4;
        length -= BATCH;
    }

    return length;
}

#if defined(PWN_HAS_AVX2)
// 8-block AVX2 encrypt loop. Same flag handling as the 4-block loop, BATCH=128.
size_t Serpent_SIMD_Enc8_Loop(const word32* round_keys,
                              const byte*& inBlocks, const byte*& xorBlocks, byte*& outBlocks,
                              size_t length, word32 flags)
{
    using namespace SerpentSimd;
    const size_t BLK = 16;
    const size_t BATCH = 8 * BLK;

    const bool isCounter = (flags & BlockTransformation::BT_InBlockIsCounter) != 0;
    const bool dontIncrement = (flags & BlockTransformation::BT_DontIncrementInOutPointers) != 0;
    const bool xorOutput = (xorBlocks != NULLPTR);

    const size_t inIncrement8  = (isCounter || dontIncrement) ? 0 : BATCH;
    const size_t outIncrement8 = dontIncrement ? 0 : BATCH;
    const size_t xorIncrement8 = (xorBlocks != NULLPTR) ? BATCH : 0;

    while (length >= BATCH) {
        const byte* effective_in;
        byte counter_buf[BATCH];

        if (isCounter) {
            for (unsigned int i = 0; i < 8; ++i) {
                std::memcpy(counter_buf + i * BLK, inBlocks, BLK);
                counter_buf[i * BLK + 15] = static_cast<byte>(counter_buf[i * BLK + 15] + i);
            }
            effective_in = counter_buf;

            byte* mut_in = const_cast<byte*>(inBlocks);
            mut_in[15] = static_cast<byte>(mut_in[15] + 8);
        } else {
            effective_in = inBlocks;
        }

        byte xor_snapshot[BATCH];
        if (xorOutput) {
            std::memcpy(xor_snapshot, xorBlocks, BATCH);
        }

        Serpent_SIMD_Encrypt_8Blocks_Tnepres(round_keys, effective_in, outBlocks);

        if (xorOutput) {
            xorbuf(outBlocks, xor_snapshot, BATCH);
        }

        if (!isCounter) inBlocks += inIncrement8;
        outBlocks += outIncrement8;
        xorBlocks += xorIncrement8;
        length -= BATCH;
    }

    return length;
}

size_t Serpent_SIMD_Dec8_Loop(const word32* round_keys,
                              const byte*& inBlocks, const byte*& xorBlocks, byte*& outBlocks,
                              size_t length, word32 flags)
{
    using namespace SerpentSimd;
    const size_t BLK = 16;
    const size_t BATCH = 8 * BLK;

    const bool dontIncrement = (flags & BlockTransformation::BT_DontIncrementInOutPointers) != 0;
    const bool xorOutput = (xorBlocks != NULLPTR);

    const size_t inIncrement8  = dontIncrement ? 0 : BATCH;
    const size_t outIncrement8 = dontIncrement ? 0 : BATCH;
    const size_t xorIncrement8 = (xorBlocks != NULLPTR) ? BATCH : 0;

    while (length >= BATCH) {
        byte xor_snapshot[BATCH];
        if (xorOutput) {
            std::memcpy(xor_snapshot, xorBlocks, BATCH);
        }

        Serpent_SIMD_Decrypt_8Blocks_Tnepres(round_keys, inBlocks, outBlocks);

        if (xorOutput) {
            xorbuf(outBlocks, xor_snapshot, BATCH);
        }

        inBlocks += inIncrement8;
        outBlocks += outIncrement8;
        xorBlocks += xorIncrement8;
        length -= BATCH;
    }

    return length;
}
#endif // PWN_HAS_AVX2

} // anonymous namespace

#endif // PWN_SERPENT_HAS_SIMD

size_t Serpent::Enc::AdvancedProcessBlocks(const byte *inBlocks, const byte *xorBlocks,
                                           byte *outBlocks, size_t length, word32 flags) const
{
    // SIMD bitslice paths are Tnepres-flavored only. Standard Serpent (m_modeCode == 1)
    // falls through to BlockTransformation::AdvancedProcessBlocks → scalar ProcessAndXorBlock.
    const bool simdEligible = (m_modeCode != 1);
#if defined(PWN_HAS_AVX2)
    if (simdEligible && serpent_avx2_runtime_available() && serpent_simd_supported_flags(flags) && length >= 128) {
        length = Serpent_SIMD_Enc8_Loop(m_key.data(), inBlocks, xorBlocks, outBlocks, length, flags);
    }
#endif
#if defined(PWN_SERPENT_HAS_SIMD)
    if (simdEligible && serpent_simd_runtime_available() && serpent_simd_supported_flags(flags) && length >= 64) {
        length = Serpent_SIMD_Enc_Loop(m_key.data(), inBlocks, xorBlocks, outBlocks, length, flags);
    }
#endif
    return BlockTransformation::AdvancedProcessBlocks(inBlocks, xorBlocks, outBlocks, length, flags);
}

size_t Serpent::Dec::AdvancedProcessBlocks(const byte *inBlocks, const byte *xorBlocks,
                                           byte *outBlocks, size_t length, word32 flags) const
{
    // See Enc::AdvancedProcessBlocks — SIMD bitslice is Tnepres-flavored only.
    const bool simdEligible = (m_modeCode != 1);
#if defined(PWN_HAS_AVX2)
    if (simdEligible && serpent_avx2_runtime_available() && serpent_simd_supported_flags(flags) && length >= 128) {
        length = Serpent_SIMD_Dec8_Loop(m_key.data(), inBlocks, xorBlocks, outBlocks, length, flags);
    }
#endif
#if defined(PWN_SERPENT_HAS_SIMD)
    if (simdEligible && serpent_simd_runtime_available() && serpent_simd_supported_flags(flags) && length >= 64) {
        length = Serpent_SIMD_Dec_Loop(m_key.data(), inBlocks, xorBlocks, outBlocks, length, flags);
    }
#endif
    return BlockTransformation::AdvancedProcessBlocks(inBlocks, xorBlocks, outBlocks, length, flags);
}

NAMESPACE_END
