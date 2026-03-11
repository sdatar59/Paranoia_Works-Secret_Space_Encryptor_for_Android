package com.paranoiaworks.unicus.android.sse.utils;

import java.math.BigInteger;
import java.util.Arrays;

/**
 * Optimized Base62 encoder/decoder.
 * Supports both fast primitive (long) operations and arbitrary byte arrays.
 * 
 * v1.0 - Paranoia Works
 */
public final class Base62 {

    // Standard Base62 alphabet
    private static final char[] ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();
    private static final int BASE = ALPHABET.length;
    
    // O(1) lookup table for blazing fast decoding
    private static final int[] LOOKUP = new int[128];

    static {
        Arrays.fill(LOOKUP, -1);
        for (int i = 0; i < ALPHABET.length; i++) {
            LOOKUP[ALPHABET[i]] = i;
        }
    }

    private Base62() {
        // Prevent instantiation
    }

    // =========================================================================
    // PRIMITIVE (LONG) OPERATIONS - Optimized for speed & zero allocation
    // =========================================================================

    /**
     * Encodes a positive long value into a Base62 string.
     * Uses a pre-allocated char array to avoid memory allocation overhead.
     *
     * @param value A positive long value
     * @return The Base62 encoded string
     */
    public static String encode(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("Cannot encode negative values: " + value);
        }
        if (value == 0) {
            return String.valueOf(ALPHABET[0]);
        }

        // Long.MAX_VALUE in Base62 is 11 characters long
        char[] buffer = new char[11];
        int index = 10;

        while (value > 0) {
            buffer[index--] = ALPHABET[(int) (value % BASE)];
            value /= BASE;
        }

        return new String(buffer, index + 1, 10 - index);
    }

    /**
     * Decodes a Base62 string back into a long.
     *
     * @param base62 The Base62 string
     * @return The decoded long value
     */
	public static long decodeToLong(String base62) {
		if (base62 == null || base62.isEmpty()) {
			throw new IllegalArgumentException("Input cannot be null or empty");
		}

		long result = 0;

		// Iterate left-to-right (Horner's Method)
		for (int i = 0; i < base62.length(); i++) {
			char c = base62.charAt(i);
			if (c >= LOOKUP.length || LOOKUP[c] == -1) {
				throw new IllegalArgumentException("Invalid Base62 character: " + c);
			}
			
			int digit = LOOKUP[c];

			// Exact overflow check: result * 62 + digit > Long.MAX_VALUE
			if (result > (Long.MAX_VALUE - digit) / BASE) {
				throw new ArithmeticException("Base62 string exceeds Long.MAX_VALUE");
			}
			
			result = result * BASE + digit;
		}

		return result;
	}

    // =========================================================================
    // BYTE ARRAY OPERATIONS - Arbitrary data conversion
    // =========================================================================

    /**
     * Encodes an arbitrary byte array into a Base62 string.
     * Preserves leading zeros.
     *
     * @param data The byte array to encode
     * @return The Base62 encoded string
     */
    public static String encode(byte[] data) {
        if (data == null || data.length == 0) {
            return "";
        }

        // 1 means positive, ensuring unsigned conversion
        BigInteger value = new BigInteger(1, data);
        StringBuilder sb = new StringBuilder();

        while (value.compareTo(BigInteger.ZERO) > 0) {
            BigInteger[] divmod = value.divideAndRemainder(BigInteger.valueOf(BASE));
            sb.append(ALPHABET[divmod[1].intValue()]);
            value = divmod[0];
        }

        // Preserve leading zero bytes
        for (int i = 0; i < data.length && data[i] == 0; i++) {
            sb.append(ALPHABET[0]);
        }

        return sb.reverse().toString();
    }

    /**
     * Decodes a Base62 string back into a byte array.
     * Preserves leading zeros.
     *
     * @param base62 The Base62 string
     * @return The decoded byte array
     */
	public static byte[] decode(String base62) {
		if (base62 == null || base62.isEmpty()) {
			return new byte[0];
		}

		BigInteger value = BigInteger.ZERO;
		BigInteger bigBase = BigInteger.valueOf(BASE);

		// Iterate left-to-right (Horner's Method) - Cuts BigInteger math in half!
		for (int i = 0; i < base62.length(); i++) {
			char c = base62.charAt(i);
			if (c >= LOOKUP.length || LOOKUP[c] == -1) {
				throw new IllegalArgumentException("Invalid Base62 character: " + c);
			}
			
			value = value.multiply(bigBase).add(BigInteger.valueOf(LOOKUP[c]));
		}

		byte[] result = value.toByteArray();
		
		// Strip the extra sign byte appended by BigInteger if present
		boolean hasSignByte = result.length > 1 && result[0] == 0 && result[1] < 0;
		
		// Count leading zeros in the base62 string
		int leadingZeros = 0;
		while (leadingZeros < base62.length() && base62.charAt(leadingZeros) == ALPHABET[0]) {
			leadingZeros++;
		}

		// Special case: "0" translates to an empty byte array if not handled
		if (leadingZeros == base62.length()) {
			return new byte[leadingZeros];
		}

		// Assemble final array with correct leading zeros
		int startIndex = hasSignByte ? 1 : 0;
		int payloadLength = result.length - startIndex;
		byte[] finalResult = new byte[leadingZeros + payloadLength];
		
		System.arraycopy(result, startIndex, finalResult, leadingZeros, payloadLength);
		
		return finalResult;
	}
	
    public static String getAlphabetRegex()
    {
    	return "^[0-9a-zA-Z]+$";
    }
}