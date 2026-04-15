package com.paranoiaworks.unicus.android.sse.dao;

import com.paranoiaworks.unicus.android.sse.utils.KEMCipherProvider;

import java.util.ArrayList;
import java.util.List;

/**
 * KEM data model and text block parser/serializer.
 * Cross-platform compatible with iOS and Android versions.
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
public class KEMDataModel {

	public static final int VARIANT_ML_KEM_512 = 0;
	public static final int VARIANT_ML_KEM_768 = 1;
	public static final int VARIANT_ML_KEM_1024 = 2;

	public static final int ENCODING_BASE64 = 0;
	public static final int ENCODING_HEX = 1;

	public static final String HEADER_PATTERN = "#\uD83D\uDD11# KEM - ";
	public static final String HEADER_SUFFIX = " #\uD83D\uDD11#";

	private static final String[] VARIANT_DISPLAY_NAMES = {"ML-KEM-512", "ML-KEM-768", "ML-KEM-1024"};
	private static final String[] ENCODING_DISPLAY_NAMES = {"Base64", "HEX"};

	private static final int[] PUBLIC_KEY_LENGTHS = {800, 1184, 1568};
	private static final int[] SECRET_KEY_LENGTHS = {1632, 2400, 3168};
	private static final int[] CIPHERTEXT_LENGTHS = {768, 1088, 1568};
	private static final int SHARED_SECRET_LENGTH = 32;

	private int variant = VARIANT_ML_KEM_1024;
	private int encoding = ENCODING_HEX;
	private String publicKey = "";
	private String privateKey = "";
	private String sharedSecret = "";
	private String encapsulatedSecret = "";
	private String note = "";

	public KEMDataModel() {
	}

	// Getters and setters
	public int getVariant() { return variant; }
	public void setVariant(int variant) { this.variant = variant; }

	public int getEncoding() { return encoding; }
	public void setEncoding(int encoding) { this.encoding = encoding; }

	public String getPublicKey() { return publicKey; }
	public void setPublicKey(String publicKey) { this.publicKey = publicKey; }

	public String getPrivateKey() { return privateKey; }
	public void setPrivateKey(String privateKey) { this.privateKey = privateKey; }

	public String getSharedSecret() { return sharedSecret; }
	public void setSharedSecret(String sharedSecret) { this.sharedSecret = sharedSecret; }

	public String getEncapsulatedSecret() { return encapsulatedSecret; }
	public void setEncapsulatedSecret(String encapsulatedSecret) { this.encapsulatedSecret = encapsulatedSecret; }

	public String getNote() { return note; }
	public void setNote(String note) { this.note = note; }

	// Display names
	public static String getVariantDisplayName(int variant) {
		return VARIANT_DISPLAY_NAMES[variant];
	}

	public static String getEncodingDisplayName(int encoding) {
		return ENCODING_DISPLAY_NAMES[encoding];
	}

	public String getAlgorithmName() {
		return VARIANT_DISPLAY_NAMES[variant];
	}

	// Sizes
	public int getPublicKeyByteLength() { return PUBLIC_KEY_LENGTHS[variant]; }
	public int getSecretKeyByteLength() { return SECRET_KEY_LENGTHS[variant]; }
	public int getCiphertextByteLength() { return CIPHERTEXT_LENGTHS[variant]; }
	public int getSharedSecretByteLength() { return SHARED_SECRET_LENGTH; }

	public static int expectedEncodedLength(int byteLength, int encoding) {
		if (encoding == ENCODING_HEX) {
			return byteLength * 2;
		} else {
			return ((byteLength + 2) / 3) * 4;
		}
	}

	// Validation
	public boolean isPublicKeyValid() {
		return validateField(publicKey, getPublicKeyByteLength());
	}

	public boolean isPrivateKeyValid() {
		return validateField(privateKey, getSecretKeyByteLength());
	}

	public boolean isEncapsulatedSecretValid() {
		return validateField(encapsulatedSecret, getCiphertextByteLength());
	}

	public boolean isSharedSecretValid() {
		return validateField(sharedSecret, getSharedSecretByteLength());
	}

	private boolean validateField(String value, int expectedByteLength) {
		if (value == null || value.isEmpty()) return true;
		String cleaned = value.replaceAll("\\s+", "");
		int expectedLen = expectedEncodedLength(expectedByteLength, encoding);
		return cleaned.length() == expectedLen;
	}

	/**
	 * Convert all field values from Base64 to HEX and set encoding to HEX.
	 * If the model is already HEX, does nothing.
	 */
	public void convertToHex() {
		if (encoding == ENCODING_HEX) return;
		if (!publicKey.isEmpty())
			publicKey = new String(KEMCipherProvider.base64ToHex(publicKey.toCharArray()));
		if (!privateKey.isEmpty())
			privateKey = new String(KEMCipherProvider.base64ToHex(privateKey.toCharArray()));
		if (!sharedSecret.isEmpty())
			sharedSecret = new String(KEMCipherProvider.base64ToHex(sharedSecret.toCharArray()));
		if (!encapsulatedSecret.isEmpty())
			encapsulatedSecret = new String(KEMCipherProvider.base64ToHex(encapsulatedSecret.toCharArray()));
		encoding = ENCODING_HEX;
	}

	public static boolean isValidBase64(String text) {
		return text.matches("[A-Za-z0-9+/=\\s]*");
	}

	public static boolean isValidHex(String text) {
		return text.matches("[0-9a-fA-F\\s]*");
	}

	// Detection
	public static boolean containsKEMBlock(String text) {
		return text != null && text.contains(HEADER_PATTERN);
	}

	// Parser
	public static KEMDataModel parse(String text) {
		if (text == null || !text.contains(HEADER_PATTERN)) return null;

		KEMDataModel data = new KEMDataModel();
		String[] lines = text.split("\n");

		// Parse header to get variant
		for (String line : lines) {
			if (line.contains(HEADER_PATTERN)) {
				String variantStr = line.substring(line.indexOf(HEADER_PATTERN) + HEADER_PATTERN.length());
				int suffixIdx = variantStr.indexOf(HEADER_SUFFIX);
				if (suffixIdx >= 0) variantStr = variantStr.substring(0, suffixIdx);
				variantStr = variantStr.trim();

				for (int i = 0; i < VARIANT_DISPLAY_NAMES.length; i++) {
					if (variantStr.contains(VARIANT_DISPLAY_NAMES[i])) {
						data.variant = i;
						break;
					}
				}
				break;
			}
		}

		// Parse sections
		String[] sectionHeaders = {"ENCODING:", "PUBLIC KEY:", "PRIVATE KEY:", "SHARED SECRET:", "ENCAPSULATED SECRET:", "NOTE:"};
		String currentSection = null;
		StringBuilder currentValue = new StringBuilder();

		for (String line : lines) {
			String trimmed = line.trim();

			// Skip header line
			if (trimmed.contains(HEADER_PATTERN)) continue;

			// Check if this is a section header
			String foundSection = null;
			String upperTrimmed = trimmed.toUpperCase();
			for (String header : sectionHeaders) {
				if (upperTrimmed.equals(header) || upperTrimmed.startsWith(header)) {
					foundSection = header;
					break;
				}
			}

			if (foundSection != null) {
				// Save previous section
				if (currentSection != null) {
					applySection(data, currentSection, currentValue.toString().trim());
				}
				currentSection = foundSection;
				// Check if value is on same line
				String afterHeader = trimmed.substring(foundSection.length()).trim();
				currentValue = new StringBuilder(afterHeader);
			} else if (currentSection != null) {
				if (currentValue.length() == 0) {
					currentValue.append(trimmed);
				} else {
					currentValue.append("\n").append(trimmed);
				}
			}
		}

		// Save last section
		if (currentSection != null) {
			applySection(data, currentSection, currentValue.toString().trim());
		}

		return data;
	}

	private static void applySection(KEMDataModel data, String section, String value) {
		switch (section) {
			case "ENCODING:":
				if (value.toUpperCase().equals("HEX")) {
					data.encoding = ENCODING_HEX;
				} else {
					data.encoding = ENCODING_BASE64;
				}
				break;
			case "PUBLIC KEY:":
				data.publicKey = value;
				break;
			case "PRIVATE KEY:":
				data.privateKey = value;
				break;
			case "SHARED SECRET:":
				data.sharedSecret = value;
				break;
			case "ENCAPSULATED SECRET:":
				data.encapsulatedSecret = value;
				break;
			case "NOTE:":
				data.note = value;
				break;
		}
	}

	// Serializer
	public String toTextBlock() {
		List<String> lines = new ArrayList<String>();

		// Header
		lines.add(HEADER_PATTERN + getVariantDisplayName(variant) + HEADER_SUFFIX);
		lines.add("");

		// Encoding
		lines.add("ENCODING: " + getEncodingDisplayName(encoding));
		lines.add("");

		// Public Key
		if (publicKey != null && !publicKey.isEmpty()) {
			lines.add("PUBLIC KEY:");
			lines.add(publicKey);
			lines.add("");
		}

		// Private Key
		if (privateKey != null && !privateKey.isEmpty()) {
			lines.add("PRIVATE KEY:");
			lines.add(privateKey);
			lines.add("");
		}

		// Shared Secret
		if (sharedSecret != null && !sharedSecret.isEmpty()) {
			lines.add("SHARED SECRET:");
			lines.add(sharedSecret);
			lines.add("");
		}

		// Encapsulated Secret
		if (encapsulatedSecret != null && !encapsulatedSecret.isEmpty()) {
			lines.add("ENCAPSULATED SECRET:");
			lines.add(encapsulatedSecret);
			lines.add("");
		}

		// Note
		if (note != null && !note.isEmpty()) {
			lines.add("NOTE:");
			lines.add(note);
		}

		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) sb.append("\n");
			sb.append(lines.get(i));
		}
		return sb.toString();
	}
}
