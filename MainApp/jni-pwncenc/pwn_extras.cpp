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
NAMESPACE_END
