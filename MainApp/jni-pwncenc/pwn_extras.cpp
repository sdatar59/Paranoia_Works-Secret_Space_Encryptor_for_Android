// Explicit template instantiations + tiny stubs to avoid pulling pubkey/Integer
// machinery into the linked image.

#include "algparam.h"
#include "modes.h"
#include "strciphr.h"
#include "filters.h"
#include "misc.h"

NAMESPACE_BEGIN(CryptoPP)

// IntToString<word64>: body copied verbatim from integer.cpp:4837
// (we do not link integer.cpp).
template <> CRYPTOPP_DLL
std::string IntToString<word64>(word64 value, unsigned int base)
{
    static const unsigned int HIGH_BIT = (1U << 31);
    const char CH = !!(base & HIGH_BIT) ? 'A' : 'a';
    base &= ~HIGH_BIT;

    CRYPTOPP_ASSERT(base >= 2);
    if (value == 0)
        return "0";

    std::string result;
    while (value > 0) {
        word64 digit = value % base;
        result = char((digit < 10 ? '0' : (CH - 10)) + digit) + result;
        value /= base;
    }
    return result;
}

// AlgorithmParameters template instantiations.
template class AlgorithmParametersTemplate<int>;
template class AlgorithmParametersTemplate<bool>;
template class AlgorithmParametersTemplate<ConstByteArrayParameter>;

// CTR_Mode template instantiation.

// Stub: integer.cpp body is not linked; no Integer conversions exercised.
bool AssignIntToInteger(const std::type_info &, void *, const void *)
{
    return false;
}


// AllocatorWithCleanup needs explicit instantiation on 32-bit ABIs because
// strciphr.cpp template instantiations do not always force the inline
// allocate/deallocate methods to be emitted.
#include "secblock.h"
template class AllocatorWithCleanup<byte, false>;
template class AllocatorWithCleanup<word32, false>;

// CPU_Probe* stubs. cpu.cpp's DetectArmFeatures() (gated by
// !CRYPTOPP_DISABLE_ASM) calls these as a fallback after CPU_Query*. The real
// probe bodies live in cpu_simd.cpp upstream and use SIGILL handlers to test
// instructions; we don't ship cpu_simd.cpp. On Android, android_getCpuFeatures()
// in CPU_Query* answers correctly for AES/NEON/etc., so these stubs returning
// false never lose detections in practice.
#if defined(__arm__) || defined(__aarch64__) || defined(__aarch32__) || defined(_M_ARM64)
// CPU_ProbeAES is provided by rijndael_simd.cpp itself (it has the probe
// gated under CRYPTOPP_ARM_AES_AVAILABLE), so do not re-define it here.
bool CPU_ProbeARMv7()  { return false; }
bool CPU_ProbeNEON()   { return false; }
bool CPU_ProbeCRC32()  { return false; }
bool CPU_ProbePMULL()  { return false; }
bool CPU_ProbeSHA1()   { return false; }
bool CPU_ProbeSHA256() { return false; }
bool CPU_ProbeSHA512() { return false; }
bool CPU_ProbeSHA3()   { return false; }
bool CPU_ProbeSM3()    { return false; }
bool CPU_ProbeSM4()    { return false; }
#endif

NAMESPACE_END
