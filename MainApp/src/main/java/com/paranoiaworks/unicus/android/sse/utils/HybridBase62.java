package com.paranoiaworks.unicus.android.sse.utils;

import java.math.BigInteger;
import java.util.Arrays;

public final class HybridBase62 {

    private static final char[] ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();
    private static final int BASE = ALPHABET.length;
    
    // 62^10 fits comfortably inside a primitive long
    private static final BigInteger BIG_BASE = BigInteger.valueOf(839299365868340224L);

    // Thresholds for the Routing Strategy
    private static final int MAX_LEGACY_BYTES = 51200; // 50 KB
    private static final int ROUTING_CHAR_THRESHOLD = 70000; // Safe dead-zone between legacy max and chunked min

    private static final int[] LOOKUP = new int[128];
    static {
        Arrays.fill(LOOKUP, -1);
        for (int i = 0; i < ALPHABET.length; i++) {
            LOOKUP[ALPHABET[i]] = i;
        }
    }

    private HybridBase62() {}

    // =========================================================================
    // 1. SMART ROUTERS
    // =========================================================================

    /**
     * Routes to the appropriate mathematical algorithm based on byte length.
     */
    public static String encode(byte[] data) {
        if (data == null || data.length == 0) return "";

        if (data.length <= MAX_LEGACY_BYTES) {
            return encodeBatchedLegacy(data);
        } else {
            return encodeChunked(data);
        }
    }

    /**
     * Routes to the appropriate decoder based on string length threshold.
     */
    public static byte[] decode(String base62) {
        if (base62 == null || base62.isEmpty()) return new byte[0];

        if (base62.length() > ROUTING_CHAR_THRESHOLD) {
            return decodeChunked(base62);
        } else {
            return decodeLegacy(base62); // Handles both batched and unbatched legacy strings
        }
    }

    // =========================================================================
    // 2. CHUNKED ALGORITHM (> 50 KB) - O(N) Time, O(N) Space
    // =========================================================================

    private static String encodeChunked(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length * 10) / 7 + 10);

        int offset = 0;
        while (offset < data.length) {
            int length = Math.min(7, data.length - offset);

            long chunkValue = 0;
            for (int i = 0; i < length; i++) {
                chunkValue = (chunkValue << 8) | (data[offset + i] & 0xFF);
            }
            String encodedChunk = encodePrimitive(chunkValue);

            // Expected length maps byte count to Base62 character count
            int expectedLength = getExpectedCharLength(length);

            // Pad with leading zeros (ALPHABET[0])
            while (encodedChunk.length() < expectedLength) {
                sb.append(ALPHABET[0]);
                expectedLength--;
            }
            sb.append(encodedChunk);
            offset += length;
        }
        return sb.toString();
    }

    private static byte[] decodeChunked(String base62) {
        byte[] result = new byte[(base62.length() * 7) / 10 + 7];
        int resultOffset = 0;

        int offset = 0;
        while (offset < base62.length()) {
            int remainingChars = base62.length() - offset;
            int charsToRead = Math.min(10, remainingChars);

            // If the remaining characters don't match a standard chunk size,
            // read only the valid remaining bytes mapped to chars.
            int bytesForChunk = 7;
            if (remainingChars < 10) {
                bytesForChunk = getExpectedByteLength(remainingChars);
                charsToRead = remainingChars;
            }

            long chunkValue = decodePrimitiveToLong(base62, offset, offset + charsToRead);

            for (int i = bytesForChunk - 1; i >= 0; i--) {
                result[resultOffset + i] = (byte) (chunkValue & 0xFF);
                chunkValue >>>= 8;
            }
            resultOffset += bytesForChunk;

            offset += charsToRead;
        }

        return Arrays.copyOf(result, resultOffset);
    }

    // Mapping helper: Bytes -> Base62 Chars
    private static int getExpectedCharLength(int byteLength) {
        switch (byteLength) {
            case 1: return 2;
            case 2: return 3;
            case 3: return 5;
            case 4: return 6;
            case 5: return 7;
            case 6: return 9;
            case 7: return 10;
            default: throw new IllegalArgumentException("Invalid chunk size");
        }
    }

    // Mapping helper: Base62 Chars -> Bytes
    private static int getExpectedByteLength(int charLength) {
        switch (charLength) {
            case 2: return 1;
            case 3: return 2;
            case 5: return 3;
            case 6: return 4;
            case 7: return 5;
            case 9: return 6;
            case 10: return 7;
            default: throw new IllegalArgumentException("Invalid char chunk size: " + charLength);
        }
    }

    // =========================================================================
    // 3. BATCHED LEGACY ALGORITHM (<= 50 KB) - O(N^2) Time, Low Memory
    // =========================================================================

    private static String encodeBatchedLegacy(byte[] data) {
        BigInteger value = new BigInteger(1, data);
        StringBuilder sb = new StringBuilder();

        while (value.compareTo(BigInteger.ZERO) > 0) {
            BigInteger[] divmod = value.divideAndRemainder(BIG_BASE);
            value = divmod[0];
            long remainder = divmod[1].longValue();
            
            if (value.compareTo(BigInteger.ZERO) == 0) {
                String chunk = encodePrimitive(remainder);
                for (int i = chunk.length() - 1; i >= 0; i--) {
                    sb.append(chunk.charAt(i));
                }
            } else {
                for (int i = 0; i < 10; i++) {
                    sb.append(ALPHABET[(int) (remainder % BASE)]);
                    remainder /= BASE;
                }
            }
        }

        // Preserve leading zero bytes
        for (int i = 0; i < data.length && data[i] == 0; i++) {
            sb.append(ALPHABET[0]);
        }

        return sb.reverse().toString();
    }

    private static byte[] decodeLegacy(String base62) {
        BigInteger value = BigInteger.ZERO;
        BigInteger bigBase = BigInteger.valueOf(BASE);

        for (int i = 0; i < base62.length(); i++) {
            char c = base62.charAt(i);
            value = value.multiply(bigBase).add(BigInteger.valueOf(LOOKUP[c]));
        }

        byte[] result = value.toByteArray();
        boolean hasSignByte = result.length > 1 && result[0] == 0 && result[1] < 0;
        
        int leadingZeros = 0;
        while (leadingZeros < base62.length() && base62.charAt(leadingZeros) == ALPHABET[0]) {
            leadingZeros++;
        }

        if (leadingZeros == base62.length()) {
            return new byte[leadingZeros];
        }

        int startIndex = hasSignByte ? 1 : 0;
        int payloadLength = result.length - startIndex;
        byte[] finalResult = new byte[leadingZeros + payloadLength];
        
        System.arraycopy(result, startIndex, finalResult, leadingZeros, payloadLength);
        return finalResult;
    }

    // =========================================================================
    // 4. PRIMITIVE HELPERS
    // =========================================================================

    private static String encodePrimitive(long value) {
        if (value == 0) return String.valueOf(ALPHABET[0]);
        char[] buffer = new char[11];
        int index = 10;
        while (value > 0) {
            buffer[index--] = ALPHABET[(int) (value % BASE)];
            value /= BASE;
        }
        return new String(buffer, index + 1, 10 - index);
    }

    private static long decodePrimitiveToLong(String base62, int from, int to) {
        long result = 0;
        for (int i = from; i < to; i++) {
            result = result * BASE + LOOKUP[base62.charAt(i)];
        }
        return result;
    }
	
	public static String getAlphabetRegex()
    {
    	return "^[0-9a-zA-Z]+$";
    }
}