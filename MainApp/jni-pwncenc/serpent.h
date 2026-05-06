// serpent.h - originally written and placed in the public domain by Wei Dai

/// \file serpent.h
/// \brief Classes for the Serpent block cipher
/// \sa <a href="https://www.cl.cam.ac.uk/~rja14/serpent.html">A
///  Candidate Block Cipher for the Advanced Encryption Standard</a>

#ifndef CRYPTOPP_SERPENT_H
#define CRYPTOPP_SERPENT_H

#include "seckey.h"
#include "secblock.h"

NAMESPACE_BEGIN(CryptoPP)

/// \brief Serpent block cipher information
/// \since Crypto++ 3.1
struct Serpent_Info : public FixedBlockSize<16>, public VariableKeyLength<16, 16, 32, 8>, public FixedRounds<32>
{
	CRYPTOPP_STATIC_CONSTEXPR const char* StaticAlgorithmName() {return "Serpent";}
};

/// \brief Serpent block cipher
/// \sa <a href="http://www.cryptopp.com/wiki/Serpent">Serpent</a> on the
///  Crypto++ wiki, <a href="https://www.cl.cam.ac.uk/~rja14/serpent.html">A
///  Candidate Block Cipher for the Advanced Encryption Standard</a>
/// \since Crypto++ 3.1
class Serpent : public Serpent_Info, public BlockCipherDocumentation
{
public:
	static void ReverseBytes(const byte *data, size_t len); //PW: helper for Tnepres byte-reversal
private:
	/// \brief Serpen block cipher base implementation
	/// \details Provides implementation common to encryption and decryption
	/// \since Crypto++ 3.1
	class CRYPTOPP_NO_VTABLE Base : public BlockCipherImpl<Serpent_Info>
	{
	public:
		void UncheckedSetKey(const byte *userKey, unsigned int length, const NameValuePairs &params);

		// PW: per-instance Serpent flavor selector.
		//   0 = Tnepres (default; byte-reversal at key + I/O boundaries — matches OLD 5.6.2 with setModeCode(0) or (1))
		//   1 = Standard Crypto++ Serpent (no byte-reversal — vanilla Serpent)
		// Call AFTER SetKey() takes effect (or call before SetKey on the same instance — UncheckedSetKey re-reads m_modeCode).
		// SIMD bitslice path is gated off in mode 1 and falls back to scalar; perf sensitivity should be minimal for the
		// new-format use-case (vault opt-in), and avoids maintaining a _Std SIMD twin for every backend.
		void SetModeCode(int code) { m_modeCode = code; }
		int GetModeCode() const { return m_modeCode; }

	protected:
		FixedSizeSecBlock<word32, 33*4> m_key;
		int m_modeCode = 0;
	};

	/// \brief Serpent encryption transformation
	/// \details Enc provides the encryption transformation.
	///  All key sizes are supported.
	/// \since Crypto++ 3.1
	class CRYPTOPP_NO_VTABLE Enc : public Base
	{
	public:
		void ProcessAndXorBlock(const byte *inBlock, const byte *xorBlock, byte *outBlock) const;
		size_t AdvancedProcessBlocks(const byte *inBlocks, const byte *xorBlocks, byte *outBlocks, size_t length, word32 flags) const;
	};

	/// \brief Serpent decryption transformation
	/// \details Dec provides the decryption transformation.
	///  All key sizes are supported.
	/// \since Crypto++ 3.1
	class CRYPTOPP_NO_VTABLE Dec : public Base
	{
	public:
		void ProcessAndXorBlock(const byte *inBlock, const byte *xorBlock, byte *outBlock) const;
		size_t AdvancedProcessBlocks(const byte *inBlocks, const byte *xorBlocks, byte *outBlocks, size_t length, word32 flags) const;
	};

public:
	typedef BlockCipherFinal<ENCRYPTION, Enc> Encryption;
	typedef BlockCipherFinal<DECRYPTION, Dec> Decryption;
};

typedef Serpent::Encryption SerpentEncryption;
typedef Serpent::Decryption SerpentDecryption;

NAMESPACE_END

#endif  // CRYPTOPP_SERPENT_H
