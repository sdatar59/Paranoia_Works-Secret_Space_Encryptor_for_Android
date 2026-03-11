package com.paranoiaworks.steganography.stego;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Payload format helper for text/file discrimination.
 *
 * Format:
 *   Text: raw UTF-8 bytes (no prefix). Backward-compatible with old F5 software.
 *   File: [0xFF][2-byte LE filename length][filename UTF-8][file content]
 *
 * Valid UTF-8 text never starts with 0xFF, so byte 0 safely discriminates.
 *
 * Backward compatibility with legacy web app payloads (inside PTE encryption):
 *   0x01 → legacy text (strip prefix)
 *   0x02 → legacy file (BE filename length)
 */
public class PayloadHelper {

    private static final int FILE_MARKER = 0xFF;
    private static final int LEGACY_TEXT_MARKER = 0x01;
    private static final int LEGACY_FILE_MARKER = 0x02;

    /**
     * Encode a text payload: raw UTF-8 bytes, no prefix.
     */
    public static byte[] encodeText(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Encode a file payload: 0xFF + 2-byte LE filename length + filename UTF-8 + file data.
     */
    public static byte[] encodeFile(String filename, byte[] fileData) {
        byte[] nameBytes = filename.getBytes(StandardCharsets.UTF_8);
        int nameLen = nameBytes.length;
        byte[] payload = new byte[1 + 2 + nameLen + fileData.length];
        payload[0] = (byte) FILE_MARKER;
        payload[1] = (byte) (nameLen & 0xFF);         // LE low byte
        payload[2] = (byte) ((nameLen >> 8) & 0xFF);   // LE high byte
        System.arraycopy(nameBytes, 0, payload, 3, nameLen);
        System.arraycopy(fileData, 0, payload, 3 + nameLen, fileData.length);
        return payload;
    }

    /**
     * Decode a payload, detecting format from first byte.
     */
    public static PayloadResult decode(byte[] raw) {
        if (raw == null || raw.length == 0) {
            return PayloadResult.text("");
        }

        int marker = raw[0] & 0xFF;

        // New file format: 0xFF sentinel
        if (marker == FILE_MARKER && raw.length >= 3) {
            int nameLen = (raw[1] & 0xFF) | ((raw[2] & 0xFF) << 8); // LE
            if (3 + nameLen <= raw.length) {
                String filename = new String(raw, 3, nameLen, StandardCharsets.UTF_8);
                byte[] fileData = Arrays.copyOfRange(raw, 3 + nameLen, raw.length);
                return PayloadResult.file(filename, fileData);
            }
        }

        // Legacy web app text (0x01 prefix inside PTE encryption)
        if (marker == LEGACY_TEXT_MARKER) {
            return PayloadResult.text(new String(raw, 1, raw.length - 1, StandardCharsets.UTF_8));
        }

        // Legacy web app file (0x02 prefix, BE filename length)
        if (marker == LEGACY_FILE_MARKER && raw.length >= 3) {
            int nameLen = ((raw[1] & 0xFF) << 8) | (raw[2] & 0xFF); // BE (old format)
            if (3 + nameLen <= raw.length) {
                String filename = new String(raw, 3, nameLen, StandardCharsets.UTF_8);
                byte[] fileData = Arrays.copyOfRange(raw, 3 + nameLen, raw.length);
                return PayloadResult.file(filename, fileData);
            }
        }

        // Raw UTF-8 text (new format + backward compat with Java raw embeddings)
        return PayloadResult.text(new String(raw, StandardCharsets.UTF_8));
    }

    /**
     * Result of decoding a payload.
     */
    public static class PayloadResult {
        public final boolean isFile;
        public final String text;       // non-null if !isFile
        public final String filename;   // non-null if isFile
        public final byte[] fileData;   // non-null if isFile

        private PayloadResult(boolean isFile, String text, String filename, byte[] fileData) {
            this.isFile = isFile;
            this.text = text;
            this.filename = filename;
            this.fileData = fileData;
        }

        static PayloadResult text(String text) {
            return new PayloadResult(false, text, null, null);
        }

        static PayloadResult file(String filename, byte[] data) {
            return new PayloadResult(true, null, filename, data);
        }

        @Override
        public String toString() {
            if (isFile) return "File[" + filename + ", " + fileData.length + " bytes]";
            return "Text[" + (text.length() > 50 ? text.substring(0, 50) + "..." : text) + "]";
        }
    }
}
