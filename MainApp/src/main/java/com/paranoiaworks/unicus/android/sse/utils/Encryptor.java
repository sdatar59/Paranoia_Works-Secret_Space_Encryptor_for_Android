package com.paranoiaworks.unicus.android.sse.utils;


import android.os.Handler;
import android.os.Message;

import com.lambdaworks.crypto.SCrypt;
import com.paranoiaworks.unicus.android.sse.FileEncActivity;
import com.paranoiaworks.unicus.android.sse.R;
import com.paranoiaworks.unicus.android.sse.config.Argon2Params;
import com.paranoiaworks.unicus.android.sse.config.DynamicConfig;
import com.paranoiaworks.unicus.android.sse.config.ScryptParams;
import com.paranoiaworks.unicus.android.sse.misc.CheckCodeParserInputStream;
import com.paranoiaworks.unicus.android.sse.misc.CipherInputStreamCTRPIV3;
import com.paranoiaworks.unicus.android.sse.misc.CipherInputStreamCTRPIV4;
import com.paranoiaworks.unicus.android.sse.misc.CipherInputStreamPI;
import com.paranoiaworks.unicus.android.sse.misc.CipherOutputStreamCTRPIV4;
import com.paranoiaworks.unicus.android.sse.misc.CryptFile;
import com.paranoiaworks.unicus.android.sse.misc.CryptFileWrapper;
import com.paranoiaworks.unicus.android.sse.misc.EncryptorException;
import com.paranoiaworks.unicus.android.sse.misc.EncryptorPI;
import com.paranoiaworks.unicus.android.sse.misc.ExtendedEntropyProvider;
import com.paranoiaworks.unicus.android.sse.misc.ExtendedInterruptedException;
import com.paranoiaworks.unicus.android.sse.misc.PWCipherInputStream;
import com.paranoiaworks.unicus.android.sse.misc.PWCipherOutputStream;
import com.paranoiaworks.unicus.android.sse.misc.ProgressBarToken;
import com.paranoiaworks.unicus.android.sse.misc.ProgressMessage;
import com.paranoiaworks.unicus.android.sse.misc.WithMAC;
import com.paranoiaworks.unicus.android.sse.nativecode.CipherInputStreamCTRNCV3;
import com.paranoiaworks.unicus.android.sse.nativecode.CipherInputStreamCTRNCV4;
import com.paranoiaworks.unicus.android.sse.nativecode.CipherInputStreamNC;
import com.paranoiaworks.unicus.android.sse.nativecode.CipherOutputStreamCTRNCV4;
import com.paranoiaworks.unicus.android.sse.nativecode.EncryptorNC;
import com.paranoiaworks.unicus.android.sse.StaticApp;
import com.paranoiaworks.sse.NativeZstd;

import org.apache.commons.compress.archivers.zip.Zip64Mode;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZ;
import org.tukaani.xz.XZInputStream;
import org.tukaani.xz.XZOutputStream;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.Inflater;

import ext.os.misc.Base32EAM;
import ext.os.misc.Base64;
import com.paranoiaworks.steganography.jpeg.RawImage;
import com.paranoiaworks.steganography.jpeg.JpegCoeffReader;
import com.paranoiaworks.steganography.jpeg.JpegEncoder;
import com.paranoiaworks.steganography.stego.StegoAlgorithm;
import com.paranoiaworks.steganography.stego.F5Algorithm;
import com.paranoiaworks.steganography.stego.JuniwardAlgorithm;
import com.paranoiaworks.steganography.stego.EmbedContext;
import com.paranoiaworks.steganography.stego.PayloadHelper;
import com.paranoiaworks.steganography.stego.StegoCapacity;
import io.lktk.NativeBlake3;
import sse.org.bouncycastle.crypto.BufferedBlockCipher;
import sse.org.bouncycastle.crypto.InvalidCipherTextException;
import sse.org.bouncycastle.crypto.PBEParametersGenerator;
import sse.org.bouncycastle.crypto.digests.Blake2bDigest;
import sse.org.bouncycastle.crypto.digests.SHA1Digest;
import sse.org.bouncycastle.crypto.digests.SHA256Digest;
import sse.org.bouncycastle.crypto.digests.SHA3Digest;
import sse.org.bouncycastle.crypto.digests.SHA512Digest;
import sse.org.bouncycastle.crypto.digests.SkeinDigest;
import sse.org.bouncycastle.crypto.engines.AESEngine;
import sse.org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import sse.org.bouncycastle.crypto.generators.PKCS12ParametersGenerator;
import sse.org.bouncycastle.crypto.modes.CBCBlockCipher;
import sse.org.bouncycastle.crypto.params.HKDFParameters;
import sse.org.bouncycastle.crypto.params.KeyParameter;
import sse.org.bouncycastle.crypto.params.ParametersWithIV;
import sse.org.bouncycastle.crypto.prng.ThreadedSeedGenerator;
import sse.org.bouncycastle.util.encoders.SSEBase64;
import com.paranoiaworks.sse.CompressionPlugin;

/**
 * Main Encryptor Class 
 *
 * @author Paranoia Works
 * @version 2.1.1 Revision 0
 */
public class Encryptor {
	
	public static final String SSE_FILEHEADER_PREFIX = CryptFile.ENC_FILE_HEADER_PREFIX;
	public static final int SSE_FILEHEADER_SIZE = 8;
	public static final String ENC_FILE_EXTENSION = CryptFile.ENC_FILE_EXTENSION;
	public static final String ENC_FILE_UNFINISHED_EXTENSION = "unfinished";
	
	public static final int OUTPUT_ENCODING_SSE64 = 0;
	public static final int OUTPUT_ENCODING_BASE62 = 1;
	public static final int OUTPUT_ENCODING_BASE32EAM = 2;
	public static final int OUTPUT_ENCODING_BASE10NUM= 3;

	public static final int PURPOSE_BASIC = -1;
	public static final int PURPOSE_AUTHENTICATION = 0;
	public static final int PURPOSE_PASSWORD_VAULT = 1;
	public static final int PURPOSE_TEXT_ENCRYPTION = 2;
	public static final int PURPOSE_FILE_ENCRYPTION = 3;
	
	public static final int STEGO_ALGORITHM_F5 = 0;
	public static final int STEGO_ALGORITHM_JUNIWARD = 1;

	/** Conservative payload overhead (bytes) added by encryption framing (salt + tag + config byte).
	 *  Mirrors the PC/macOS figure; kept for parity. The live readout uses the exact
	 *  {@link #getEncryptedSteganogramPayloadSize} instead. */
	public static final int PAYLOAD_OVERHEAD_BYTES = 96;

	private static final int BASE_ALGORITHM_CODE = 0;
	private static final double CRC_TIMECOEF = 0.3;
	
	private Map<Integer, AlgorithmBean> availableAlgorithms = new HashMap<Integer, AlgorithmBean>();
	
	private byte[] l0PWHash = null;
	private byte[] l0PWHashV3 = null; // password derivative
	private byte[] l0PWHashB = null; // password hash 512bit (SHA3)
	private byte[] masterKeyIntegrityCheck = null;
	private int purpose = -1;
	private int encryptAlgorithmCode;
	private Integer originalEncryptAlgorithmCode = null;
	private int decryptAlgorithmCode;
	private boolean lastEncZipped = false;
	private boolean lastDecZipped = false;


	/** Encryptor with entered password, chosen algorithm and unicode character allowed (for backwards compatibility - currently always allowed) */
	public Encryptor(char[] password, int algorithmCode, int purpose, boolean unicodeAllowed) throws GeneralSecurityException, UnsupportedEncodingException
	{
		this.purpose = purpose;
		setAvailableAlgorithms();
		encryptAlgorithmCode = algorithmCode;
		generatePBKeys1024Max(password, unicodeAllowed);
		generateL0PasswordHash(password);
	}

	/** Encryptor with entered password, chosen algorithm, unicode character allowed (for backwards compatibility - currently always allowed), and configured for text encryption */
	public Encryptor(char[] password, int algorithmCode, boolean unicodeAllowed) throws GeneralSecurityException, UnsupportedEncodingException
	{
		this(password, algorithmCode, PURPOSE_BASIC, unicodeAllowed);
	}

	/** Encryptor with entered password, chosen algorithm, and configured for text encryption */
	public Encryptor(char[] password, int algorithmCode) throws GeneralSecurityException, UnsupportedEncodingException
	{
		this(password, algorithmCode, PURPOSE_BASIC, false);
	}

	/** Encryptor with entered password, chosen algorithm, and configured for text encryption */
	public Encryptor(char[] password) throws GeneralSecurityException, UnsupportedEncodingException
	{
		this(password, BASE_ALGORITHM_CODE, PURPOSE_BASIC, false);
	}

	public void setTemporaryEncryptionAlgorithm(int algorithmCode)
	{
		this.originalEncryptAlgorithmCode = this.encryptAlgorithmCode;
		this.encryptAlgorithmCode = algorithmCode;
	}

	public void removeTemporaryEncryptionAlgorithm()
	{
		this.encryptAlgorithmCode = this.originalEncryptAlgorithmCode;
		this.originalEncryptAlgorithmCode = null;
	}

	/** Internal no-password constructor - used only by {@link #createSettingsCipher()}. */
	private Encryptor() {}

	/**
	 * Lightweight Encryptor for settings-at-rest (Application Launch Protection).
	 * <p>Populates the algorithm table and fixes AES-256/EAX but carries NO password-derived master-key
	 * state: the key/nonce for the settings blob are derived directly from the caller-supplied SHA3
	 * password hash (see {@link #encryptSettingsBlob}/{@link #decryptSettingsBlob}), so none of the
	 * l0PWHash* material is required. Used only by {@code SettingDataHolder}.
	 */
	public static Encryptor createSettingsCipher()
	{
		Encryptor e = new Encryptor();
		e.purpose = PURPOSE_BASIC;
		e.setAvailableAlgorithms();
		e.encryptAlgorithmCode = BASE_ALGORITHM_CODE; // 0 = AES-256
		e.decryptAlgorithmCode = BASE_ALGORITHM_CODE;
		return e;
	}

    /** Enable Native Code Enc/Dec where available */
    public void enableNativeCodeEngine()
    {
    	Set<Integer> keySet = availableAlgorithms.keySet();
    	Iterator<Integer> keySetIterator = keySet.iterator();
    	EncryptorNC nc = new EncryptorNC();
    	while(keySetIterator.hasNext())
    	{
    		AlgorithmBean abTemp = availableAlgorithms.get(keySetIterator.next());
    		abTemp.nativeCodeAvailable = nc.checkCipher(abTemp.innerCode, abTemp.blockSize/8, abTemp.keySize/8);
    	}
    }    
    
    /** Get Map with Available Algorithms */
    public Map<Integer, AlgorithmBean> getAvailableAlgorithms()
    {
    	return availableAlgorithms;
    }
    
    /** Get Hash of current Key */
    public String getKeyHash()
	{
    	return Helpers.byteArrayToHexString(getSHA3Hash(l0PWHash, 256));
	}
	
    /** Get current Encryption Algorithm Code */
    public int getEncryptAlgorithmCode()
	{
    	return encryptAlgorithmCode;
	}
	
    /** Get current Decryption Algorithm Code */
    public int getDecryptAlgorithmCode()
	{
		return decryptAlgorithmCode;
	}
	
	//+ Other Algorithm Attributes
    public String getEncryptAlgorithmComment()
	{
		String cipher = availableAlgorithms.get(encryptAlgorithmCode).comment;
		return cipher;
	}
	
	public String getDecryptAlgorithmComment()
	{
		String cipher = availableAlgorithms.get(decryptAlgorithmCode).comment;
		return cipher;
	}
	
	public String getEncryptAlgorithmShortComment()
	{
		String cipher = availableAlgorithms.get(encryptAlgorithmCode).shortComment;
		if(isEncNativeCodeAvailable()) cipher += " NC";
		return cipher;
	}
	
	public String getDecryptAlgorithmShortComment()
	{
		String cipher = availableAlgorithms.get(decryptAlgorithmCode).shortComment;
		if(isDecNativeCodeAvailable()) cipher += " NC";
		return cipher;
	}
	//- Other Algorithm Attributes

	/** Encrypt Text (String output) -  Version 3 */
	public synchronized String encryptString(String text, int outputEncoding, int spaceEveryNthChar) throws Exception
	{
		return encryptString(text, outputEncoding, spaceEveryNthChar, true);
	}

	/** Encrypt Text (String output) -  Version 3 */
	public synchronized String encryptString(String text, int outputEncoding, int spaceEveryNthChar, boolean compress) throws Exception
	{
		byte[] outputBytes = encryptStringToBytesVer3(text, compress);

		String output = null;
		switch (outputEncoding)
		{
			case OUTPUT_ENCODING_BASE32EAM:
				output = Base32EAM.encode(outputBytes);
				break;

			case OUTPUT_ENCODING_BASE10NUM:
				output = SSEBase10.encode(outputBytes);
				break;
			case OUTPUT_ENCODING_BASE62:
				output = HybridBase62.encode(outputBytes);
				break;

			default:
				output = new String(SSEBase64.encode(outputBytes)) + "!";
				break;
		}

		if(spaceEveryNthChar > 0)
			output = Helpers.insertTextPeriodically(output, " ", spaceEveryNthChar);

		final int paragraphLength = 500000;
		if(output.length() > paragraphLength * 1.01)
			output = Helpers.insertTextPeriodically(output, "\n", paragraphLength);

		// Verification - little paranoid, but can be useful in case of some hardware failure.
		String testDecryption = decryptString(output);
		if(!text.trim().equals(testDecryption))
			throw new Exception("Unexpected error during encryption process - CODE BTV31.");

		return output;
	}

	/** Encrypt Text (byte[] output) -  Version 3 */
	public synchronized byte[] encryptStringToBytesVer3(String text) throws Exception
	{
		return encryptPayloadVer3(text.trim().getBytes("UTF-8"));
	}

	/** Encrypt Text (byte[] output) -  Version 3 */
	public synchronized byte[] encryptStringToBytesVer3(String text, boolean compress) throws Exception
	{
		byte[] charEnc = text.trim().getBytes("UTF-8");
		if(!compress) {
			lastEncZipped = false;
		}
		return encryptPayloadVer3(charEnc, compress);
	}

	/**
	 * Encrypt a file as a shareable Base62 URL (cross-platform with PC/Mac/iOS).
	 * Forces AES-256 (algorithm 0) for portability, frames the file with a 0xFF
	 * marker + 2-byte little-endian filename length + filename so the decoder can
	 * tell files from text and recover the name, encrypts the framed bytes as a
	 * standard Version-3 payload, Base62-encodes it, and wraps it in the shared
	 * URL form ("https://pteo.paranoiaworks.mobi/#" + base62, a '-' every 50
	 * chars, trailing '~'). Mirrors the desktop Encryptor.encryptFileToBase62Url.
	 */
	public synchronized String encryptFileToBase62Url(String filename, byte[] fileData, boolean compress) throws Exception
	{
		setTemporaryEncryptionAlgorithm(0); // AES-256 for cross-platform URLs
		try {
			byte[] nameBytes = filename.getBytes("UTF-8");
			int nameLen = nameBytes.length;
			byte[] framed = new byte[1 + 2 + nameLen + fileData.length];
			framed[0] = (byte) 0xFF;                    // FILE marker (UTF-8 text never starts with 0xFF)
			framed[1] = (byte) (nameLen & 0xFF);        // length low byte (LE)
			framed[2] = (byte) ((nameLen >> 8) & 0xFF); // length high byte (LE)
			System.arraycopy(nameBytes, 0, framed, 3, nameLen);
			System.arraycopy(fileData, 0, framed, 3 + nameLen, fileData.length);

			byte[] encrypted = encryptPayloadVer3(framed, compress);
			String base62 = HybridBase62.encode(encrypted);

			String raw = "https://pteo.paranoiaworks.mobi/#" + base62;
			StringBuilder sb = new StringBuilder(raw.length() + raw.length() / 50 + 1);
			for (int i = 0; i < raw.length(); i++) {
				sb.append(raw.charAt(i));
				if ((i + 1) % 50 == 0 && (i + 1) < raw.length()) sb.append('-');
			}
			sb.append('~');
			String url = sb.toString();

			// Verification - little paranoid, but can be useful in case of some hardware failure.
			// Decode the produced URL back through the SAME path the recipient uses (decryptToPayload ->
			// decryptPayloadVer3 -> decompressAuto) and confirm the file round-trips. Compression runs
			// BELOW EAX, so the MAC cannot detect a silent (de)compression bug - only a full
			// decode-and-compare against the original can. Mirrors the desktop CODE URLV32 check.
			SteganogramResult check = decryptToPayload(url);
			if(check == null || !check.isFile || !filename.equals(check.filename) || !Arrays.equals(check.fileData, fileData))
				throw new Exception("Unexpected error during URL encryption process - CODE URLV32.");

			return url;
		} finally {
			removeTemporaryEncryptionAlgorithm();
		}
	}

	/** Encrypt raw byte payload - Version 3 (LZMA compress + Argon2+EAX encrypt) */
	private synchronized byte[] encryptPayloadVer3(byte[] data) throws Exception
	{
		return encryptPayloadVer3(data, true);
	}

	private synchronized byte[] encryptPayloadVer3(byte[] data, boolean compress) throws Exception
	{
		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)encryptAlgorithmCode);

		int saltSize = ab.blockSize;
		if(saltSize > 256) saltSize = 256;
		byte[] salt = getRandomBA(saltSize / 8);

		List<byte[]> encParams = deriveParamsArgon2id(salt, null, ab.keySize / 8, ab.blockSize / 8, null, Argon2Params.APP_CODE_TEXT_ENCRYPTOR, 3);

		byte[] outputBytes = null;
		if(compress) {
			outputBytes = compressTextPayload(data); // honours textCompressionCodec; sets lastEncZipped + method
		}
		else {
			outputBytes = data;
			lastEncZipped = false;
			lastTextCompressionMethod = METHOD_NONE;
		}

		String compressionBString = lastEncZipped ? "1" : "0";
		String versionBString = "011"; // version 3
		byte ac = (byte) getEncryptAlgorithmCode();
		String algorithBString = String.format("%4s", Integer.toBinaryString(ac & 0xFF)).replace(' ', '0');
		String configBString = compressionBString + versionBString + algorithBString;
		byte[] configByte = new byte[1];
		configByte[0] = (byte)Integer.valueOf(configBString, 2).intValue();

		outputBytes = encryptEAX(outputBytes, encParams.get(0), encParams.get(1), Helpers.concat(salt, configByte));

		outputBytes = Helpers.concat(salt, outputBytes, configByte);

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);

		return outputBytes;
	}

	/** Decrypt Text */
	public synchronized String decryptString(String text) throws Exception
	{
		text = text.trim().replaceAll("\\s+", "");
		String output = "-1";
		String startSample = text.substring(0, text.length() < 1000 ? text.length() : 1000);
		if(text.endsWith("!") || text.endsWith("~") || startSample.lastIndexOf("-") > -1) // version > 1 + standard output encoding
			output = decryptStringVerX(text, startSample);
		else
			output = decryptStringVerAlt(text);

		return output;
	}

	/**
	 * Decrypt a shareable URL (or raw Base62) Version-3 payload, splitting it into a
	 * file or text result. A file is recognised by the 0xFF marker that
	 * encryptFileToBase62Url writes (followed by a 2-byte LE name length + UTF-8
	 * name). Returns null when the input is not a clean Base62 Version-3 payload, so
	 * the caller can fall back to decryptString() for other encodings/versions.
	 * Throws (wrong password / corrupt data) exactly like decryptString.
	 */
	public synchronized SteganogramResult decryptToPayload(String input) throws Exception
	{
		if(input == null) return null;
		String body = input.trim().replaceAll("\\s+", "");
		int hash = body.lastIndexOf('#');
		if(hash >= 0) body = body.substring(hash + 1);           // strip URL prefix
		if(body.endsWith("~")) body = body.substring(0, body.length() - 1);
		body = body.replace("-", "");                            // strip chunk separators
		if(body.length() == 0 || !body.matches(HybridBase62.getAlphabetRegex()))
			return null;                                         // not Base62 -> let decryptString handle it

		byte[] enc;
		try { enc = HybridBase62.decode(body); }
		catch (Exception e) { return null; }
		if(enc == null || enc.length < 2) return null;

		byte configByte = enc[enc.length - 1];
		int version = 4 * ((configByte >> 6) & 1) + 2 * ((configByte >> 5) & 1) + ((configByte >> 4) & 1);
		if(version != 3) return null;                            // only Version 3 carries the file marker

		byte[] raw = decryptPayloadVer3(enc, configByte);        // throws on wrong password / bad data
		String algComment = getDecryptAlgorithmComment();

		if(raw.length >= 3 && (raw[0] & 0xFF) == 0xFF) {
			int nameLen = (raw[1] & 0xFF) | ((raw[2] & 0xFF) << 8);
			if(3 + nameLen <= raw.length) {
				String filename = new String(raw, 3, nameLen, "UTF-8");
				byte[] fileData = Arrays.copyOfRange(raw, 3 + nameLen, raw.length);
				return SteganogramResult.file(filename, fileData, algComment, null);
			}
		}
		return SteganogramResult.text(new String(raw, "UTF-8"), algComment, null);
	}

	/** Decrypt Text (from String) - Version Alternative */
	private synchronized String decryptStringVerAlt(String text) throws Exception
	{
		DataFormatException versionException = null;

		byte[] input = null;
		if(text.matches("[0-9]+"))
		{
			try {
				input = SSEBase10.decode(text);
				return decryptStringFromBytesVerX(input);
			} catch (DataFormatException e) {
				if(e.getMessage().startsWith("3000::")) versionException = e;
			} catch (Exception e) {
				//swallow
			}
		}

		String textUpperCase = text.toUpperCase();
		if(textUpperCase.matches(Base32EAM.getAlphabetRegex()))
		{
			try {
				input = Base32EAM.decode(textUpperCase);
				return decryptStringFromBytesVerX(input);
			} catch (Exception e) {
				//swallow
			}
		}

		if(text.matches(HybridBase62.getAlphabetRegex()))
		{
			try {
				input = HybridBase62.decode(text);
				return decryptStringFromBytesVerX(input);
			} catch (Exception e) {
				//swallow
			}
		}
		textUpperCase = null;

		if(versionException != null) throw versionException;

		return decryptStringVer1(text);
	}

	/** Decrypt Text (from String) - Version 2+ */
	private synchronized String decryptStringVerX(String text, String startSample) throws Exception
	{
		String base62Candidate = null;
		byte[] input = null;

		int encTextLength = text.length();
		if(startSample.lastIndexOf("#") > -1)
			text = text.substring(text.lastIndexOf("#") + 1, encTextLength);
		else if(startSample.lastIndexOf("=") > -1)
			text = text.substring(text.lastIndexOf("=") + 1, encTextLength);
		else if(startSample.lastIndexOf("/") > -1)
			text = text.substring(text.lastIndexOf("/") + 1, encTextLength);

		//+ Base62
		final int sampleSize = 1000;
		String base62Sample = text.length() > sampleSize ? text.substring(0, sampleSize).replaceAll("-", "") : null;
		if(base62Sample == null || base62Sample.matches(HybridBase62.getAlphabetRegex()))
		{
			String temp62Candidate = text.endsWith("~") ? text.substring(0, text.length() - 1) : text;
			temp62Candidate = temp62Candidate.replaceAll("-", "");
			if(temp62Candidate.matches(HybridBase62.getAlphabetRegex()))
				base62Candidate = temp62Candidate;
		}

		try {
			if(base62Candidate != null) {
				input = HybridBase62.decode(base62Candidate);
				return decryptStringFromBytesVerX(input);
			}
		} catch (Exception e) {
			// N/A
		}
		//-

		if(startSample.lastIndexOf("-") > -1)
			text = text.replaceAll("-", "").replace("~", "]").replace(".", ")");

		input = text.trim().replaceAll("\\s+", "").getBytes("UTF-8");
		if((input[input.length - 1]) == '!') input = Helpers.getSubarray(input, 0, input.length - 1);

		input = SSEBase64.decode(input);
		return decryptStringFromBytesVerX(input);
	}

	/** Decrypt Text (from byte[]) - Versions 2+ */
	private synchronized String decryptStringFromBytesVerX(byte[] input) throws Exception
	{
		byte firstConfigByte = (input[input.length - 1]);
		int version = 4 * ((firstConfigByte >> 6) & 1) + 2 * ((firstConfigByte >> 5) & 1) + ((firstConfigByte >> 4) & 1);

		if(version == 2){
			return decryptStringFromBytesVer2(input, firstConfigByte);
		}
		else if(version == 3){
			return decryptStringFromBytesVer3(input, firstConfigByte);
		}
		else{
			throw new DataFormatException("3000::" + (new Integer(R.string.common_invalid_format_version)).toString() + "::" + version);
		}
	}

	/** Decrypt Text (from byte[]) - Version 3 */
	private synchronized String decryptStringFromBytesVer3(byte[] input, byte configByte) throws Exception
	{
		return new String(decryptPayloadVer3(input, configByte), "UTF-8");
	}

	/** Decrypt raw byte payload - Version 3 */
	private synchronized byte[] decryptPayloadVer3(byte[] input, byte configByte) throws Exception
	{
		int compressed = (configByte >> 7) & 1;
		int algorithmCode = 8 * ((configByte >> 3) & 1) + 4 * ((configByte >> 2) & 1) + 2 * ((configByte >> 1) & 1) + ((configByte >> 0) & 1);

		if(compressed == 1) lastDecZipped = true;
		else lastDecZipped = false;

		decryptAlgorithmCode = algorithmCode;
		AlgorithmBean ab = getAvailableAlgorithms().get(decryptAlgorithmCode);
		if(ab == null) throw new NoSuchAlgorithmException();

		int saltSize = ab.blockSize;
		if(saltSize > 256) saltSize = 256;

		byte[] salt = Helpers.getSubarray(input, 0, saltSize / 8);
		input = Helpers.getSubarray(input, saltSize / 8, input.length - 1 - saltSize / 8);

		List<byte[]> encParams = deriveParamsArgon2id(salt, null, ab.keySize / 8, ab.blockSize / 8, null, Argon2Params.APP_CODE_TEXT_ENCRYPTOR, 3);
		byte[] outputBytes = decompressAuto(decryptEAX(input, encParams.get(0), encParams.get(1), Helpers.concat(salt, new byte[]{configByte})), true);

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);

		return outputBytes;
	}

	/** Decrypt raw byte payload - version dispatch (handles v2 and v3) */
	private synchronized byte[] decryptPayloadVerX(byte[] input) throws Exception
	{
		byte firstConfigByte = (input[input.length - 1]);
		int version = 4 * ((firstConfigByte >> 6) & 1) + 2 * ((firstConfigByte >> 5) & 1) + ((firstConfigByte >> 4) & 1);

		if(version == 2){
			return decryptStringFromBytesVer2(input, firstConfigByte).getBytes("UTF-8");
		}
		else if(version == 3){
			return decryptPayloadVer3(input, firstConfigByte);
		}
		else{
			throw new DataFormatException("3000::" + (new Integer(R.string.common_invalid_format_version)).toString() + "::" + version);
		}
	}
	
	/** Get StegoAlgorithm instance by algorithm code */
	private static StegoAlgorithm getStegoAlgorithm(int algorithmCode) {
		if (algorithmCode == STEGO_ALGORITHM_JUNIWARD) return new JuniwardAlgorithm();
		return new F5Algorithm();
	}

	/** Get stego algorithm name */
	public static String getStegoAlgorithmComment(int algorithmCode) {
		if (algorithmCode == STEGO_ALGORITHM_JUNIWARD) return "J-UNIWARD";
		return "F5";
	}

	/**
	 * Probe the maximum number of <b>encrypted</b> payload bytes the given carrier can hold,
	 * for the live "maximum embeddable size" readout in the steganogram settings dialog.
	 *
	 * <p>Loads the carrier through the SAME scaling path the embed uses
	 * ({@link Helpers#loadToRawImage}), runs one JPEG DCT/quantization pass at the target
	 * quality to capture the quantized coefficients, then applies the algorithm-specific
	 * capacity formula ({@link StegoCapacity}). The {@code imageScale} and {@code quality}
	 * MUST match the eventual {@link #exportSteganogram} call for the value to be exact.
	 *
	 * @param carrier        carrier image
	 * @param imageScale     scale applied before embedding (1.0 = none)
	 * @param quality        JPEG quality
	 * @param stegoAlgorithm {@link #STEGO_ALGORITHM_F5} or {@link #STEGO_ALGORITHM_JUNIWARD}
	 * @return max embeddable encrypted bytes (raw ceiling; no payload overhead subtracted)
	 */
	public static int probeSteganogramCapacity(CryptFileWrapper carrier, double imageScale, int quality, int stegoAlgorithm) throws Exception
	{
		return capacityFromRawImage(Helpers.loadToRawImage(carrier, imageScale), quality, stegoAlgorithm);
	}

	/** Probe capacity for an already-loaded/scaled carrier (lets the caller cache the costly resize). */
	public static int probeSteganogramCapacity(RawImage rawImage, int quality, int stegoAlgorithm) throws Exception
	{
		return capacityFromRawImage(rawImage, quality, stegoAlgorithm);
	}

	private static int capacityFromRawImage(RawImage rawImage, int quality, int stegoAlgorithm) throws Exception
	{
		int[] pixels = rawImage.getPixels();
		int w = rawImage.getWidth(), h = rawImage.getHeight();

		final int[][] grab = new int[1][];
		final int[] grabCount = new int[1];
		JpegEncoder encoder = new JpegEncoder(w, h, quality);
		// Discarding stream: we only need the captured coefficients, not the JPEG bytes.
		java.io.OutputStream nullOut = new java.io.OutputStream() {
			public void write(int b) {}
			public void write(byte[] b, int off, int len) {}
		};
		encoder.encode(pixels, nullOut, (coeff, count) -> {
			grab[0] = coeff;
			grabCount[0] = count;
		});

		if (grab[0] == null) return 0;
		if (stegoAlgorithm == STEGO_ALGORITHM_F5)
			return StegoCapacity.f5MaxBytes(grab[0], grabCount[0]);
		return StegoCapacity.juniwardMaxBytes(grab[0], grabCount[0]);
	}

	/**
	 * Encrypted size (bytes) of a steganogram payload, for the live capacity readout.
	 *
	 * <p>Builds the same framed payload {@link #exportSteganogram} uses (file when
	 * {@code filename != null}, else trimmed UTF-8 text) and runs the exact same encrypt
	 * pipeline, so the value is byte-exact against {@link #probeSteganogramCapacity}. The
	 * encryptor must be initialized (password set). Returns the ciphertext length.
	 */
	public synchronized int getEncryptedSteganogramPayloadSize(String text, String filename, byte[] fileData) throws Exception
	{
		byte[] payload;
		if (filename != null) {
			payload = PayloadHelper.encodeFile(filename, fileData);
		} else {
			payload = text.trim().getBytes("UTF-8");
		}
		// clone to protect `payload` from in-place mutation by cascade CTR layers (matches exportSteganogram)
		return encryptPayloadVer3(payload.clone()).length;
	}

	/** Derive steganographic key based on algorithm - F5 uses scrypt, J-UNIWARD uses Argon2id */
	private byte[] deriveStegoKey(int stegoAlgorithm, int width, int height) throws Exception {
		if (stegoAlgorithm == STEGO_ALGORITHM_JUNIWARD) {
			// Argon2id with "JUNIWARD" + dimensions salt
			byte[] salt = ("JUNIWARD" + width + "x" + height).getBytes("UTF-8");
			Argon2Params ap = Argon2Params.getParametersForTE(3);
			byte[] key = Argon2Provider.Argon2idHash(l0PWHashV3, salt, ap, 64);
			return key;
		} else {
			// F5: scrypt with dimensions salt (backward compatible)
			byte[] salt = (Integer.toString(width) + Integer.toString(height)).getBytes();
			List<byte[]> encParams = deriveParamsScrypt(salt, 512 / 8, salt.length, ScryptParams.APP_CODE_TEXT_ENCRYPTOR, 2, l0PWHashB);
			return (byte[]) encParams.get(0);
		}
	}

	/** Unified steganogram export: text (filename==null) or file (filename!=null)
	 *  Pipeline: PayloadHelper frame → LZMA compress → Argon2+EAX encrypt → stego embed → verify */
	public void exportSteganogram(String text, String filename, byte[] fileData,
			CryptFileWrapper sourceFile, File outputFile, int quality, double imageScale, int stegoAlgorithm) throws Throwable
	{
		byte[] key = null;
		try {
			// 1. Build payload
			byte[] payload;
			if (filename != null) {
				payload = PayloadHelper.encodeFile(filename, fileData);
			} else {
				payload = text.trim().getBytes("UTF-8");
			}

			// 2. Encrypt (LZMA + Argon2+EAX + config byte)
			// NOTE: clone to protect `payload` from in-place mutation by cascade CTR layers
			byte[] encrypted = encryptPayloadVer3(payload.clone());

			// 3. Load carrier image
			RawImage rawImage = Helpers.loadToRawImage(sourceFile, imageScale);
			int[] pixels = rawImage.getPixels();

			// 4. Derive stego key and embed
			key = deriveStegoKey(stegoAlgorithm, rawImage.getWidth(), rawImage.getHeight());
			final StegoAlgorithm algo = getStegoAlgorithm(stegoAlgorithm);

			FileOutputStream jpegOut = new FileOutputStream(outputFile);
			JpegEncoder encoder = new JpegEncoder(rawImage.getWidth(), rawImage.getHeight(), quality);
			byte[] finalKey = key;
			encoder.encode(pixels, jpegOut, (coeff, count, spatialY, yW, yH, quantTable) -> {
				EmbedContext ctx = new EmbedContext(spatialY, yW, yH, quantTable);
				algo.embed(coeff, count, encrypted, finalKey, ctx);
			});
			jpegOut.close();

			rawImage = null;

			// 5. Verify: extract from output → decrypt → compare with original payload
			byte[] testExtracted = importFromSteganogramRaw(new CryptFileWrapper(new CryptFile(outputFile)), stegoAlgorithm);
			byte[] testDecrypted;
			try {
				testDecrypted = decryptPayloadVerX(testExtracted);
			} catch (Exception e) {
				android.util.Log.e("SSE-Stego", "Verification decrypt failed", e);
				throw new Exception("2000:: Verification Failed");
			}
			if (!Arrays.equals(payload, testDecrypted)) {
				android.util.Log.e("SSE-Stego", "Verification mismatch: payload=" + payload.length
						+ " decrypted=" + (testDecrypted == null ? -1 : testDecrypted.length));
				throw new Exception("2000:: Verification Failed");
			}

		} catch (Throwable t) {
			if(outputFile != null && outputFile.exists()) outputFile.delete();
			throw t;
		}
		finally {
			if(key != null) Arrays.fill(key, (byte) 0);
		}
	}

	/** Unified steganogram import: extracts, decrypts, and decodes payload (text or file) */
	public SteganogramResult importSteganogram(CryptFileWrapper inputFile, int stegoAlgorithm) throws Exception
	{
		byte[] extracted = importFromSteganogramRaw(inputFile, stegoAlgorithm);
		byte[] decrypted = decryptPayloadVerX(extracted);

		PayloadHelper.PayloadResult pr = PayloadHelper.decode(decrypted);
		String algComment = getDecryptAlgorithmComment();
		String stegoAlgComment = getStegoAlgorithmComment(stegoAlgorithm);

		if (pr.isFile) {
			return SteganogramResult.file(pr.filename, pr.fileData, algComment, stegoAlgComment);
		} else {
			return SteganogramResult.text(pr.text, algComment, stegoAlgComment);
		}
	}

	/** Auto-detect steganogram algorithm (try J-UNIWARD first, then F5) */
	public SteganogramResult importSteganogramAuto(CryptFileWrapper inputFile) throws Exception
	{
		try {
			return importSteganogram(inputFile, STEGO_ALGORITHM_JUNIWARD);
		} catch (Exception e1) {
			return importSteganogram(inputFile, STEGO_ALGORITHM_F5);
		}
	}

	/** Core steganogram extraction - returns raw embedded bytes */
	private byte[] importFromSteganogramRaw(CryptFileWrapper inputFile, int stegoAlgorithm) throws Exception
	{
		List<Integer> imageDimension = Helpers.getImageDimension(inputFile);

		byte[] key = deriveStegoKey(stegoAlgorithm, imageDimension.get(0), imageDimension.get(1));

		byte[] jpegBytes;
		try (InputStream fis = inputFile.getInputStream();
			 ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
			int nRead;
			byte[] data = new byte[16384];
			while ((nRead = fis.read(data, 0, data.length)) != -1) {
				buffer.write(data, 0, nRead);
			}
			jpegBytes = buffer.toByteArray();
		}
		JpegCoeffReader reader = new JpegCoeffReader();
		JpegCoeffReader.CoeffData coeffData = reader.readCoefficients(jpegBytes);

		StegoAlgorithm algo = getStegoAlgorithm(stegoAlgorithm);
		byte[] extracted = algo.extract(coeffData.coefficients, coeffData.count, key);

		Arrays.fill(key, (byte) 0);

		return extracted;
	}

	/** Encrypt byte array using EAX mode, Argon2 as key derivation function, attach algorithm code and KDF config */
	public byte[] encryptEAXWithAlgCodeAndKdf(byte input[]) throws Exception
	{
		int version = 4;
		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)encryptAlgorithmCode);
		byte[] inputCopy = input.clone();

		//int saltSize = ab.blockSize;
		//if(saltSize > 256) saltSize = 256;
		int saltSize = 256; // fixed salt size
		byte[] salt = getRandomBA(saltSize / 8);

		byte customParamsByte = Argon2Params.getCustomParamsBytePWV(3, 0);
		List<byte[]> encParams = deriveParamsArgon2id(salt, customParamsByte, ab.keySize / 8, ab.blockSize / 8, 64, Argon2Params.APP_CODE_PASSWORD_VAULT, version);

		byte[] algCode = new byte[1];
		algCode[0] = (byte)encryptAlgorithmCode;

		byte[] outputBytes = encryptEAX(inputCopy, encParams.get(0), encParams.get(1), Helpers.concat(new byte[]{(byte)version}, algCode, new byte[]{customParamsByte}, salt), CipherProvider.REVISION_1);

		byte[] encryptedAlgCode = new byte[1];
		encryptedAlgCode[0] = (byte) (algCode[0] ^ encParams.get(3)[0]);
		outputBytes = Helpers.concat(encryptedAlgCode, new byte[]{customParamsByte}, new byte[]{(byte)Argon2Params.saltSizeCode(saltSize)}, salt, outputBytes);

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);
		Arrays.fill(encParams.get(3), (byte) 0);

		// Verification - little paranoid, but can be useful in case of some hardware failure.
		byte[] testDecryption = null;
		try{testDecryption = decryptEAXWithAlgCodeAndKdfV4(outputBytes);}catch(Exception e){}
		if(!Arrays.equals(testDecryption, input))
			throw new Exception("Unexpected error during encryption process - CODE BVV31.");

		return outputBytes;
	}

	/** Decrypt byte array using EAX mode, algorithm code is read from first byte */
	public byte[] decryptEAXWithAlgCodeAndKdfV3(byte input[]) throws Exception
	{
		int version = 3;
		int algorithmCode = input[0];
		decryptAlgorithmCode = algorithmCode;

		byte customParamsByte = input[1];

		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode);

		int saltSize = ab.blockSize;
		if(saltSize > 256) saltSize = 256;

		byte[] salt = Helpers.getSubarray(input, 2, saltSize / 8);
		input = Helpers.getSubarray(input, saltSize / 8 + 2, input.length - 2 - saltSize / 8);

		List<byte[]> encParams = deriveParamsArgon2id(salt, customParamsByte, ab.keySize / 8, ab.blockSize / 8, 64, Argon2Params.APP_CODE_PASSWORD_VAULT, 3);
		byte[] outputBytes = decryptEAX(input, encParams.get(0), encParams.get(1), Helpers.concat(new byte[]{(byte)version}, new byte[]{(byte)decryptAlgorithmCode}, new byte[]{customParamsByte}, salt));

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);

		return outputBytes;
	}

	/** Decrypt byte array using EAX mode */
	public byte[] decryptEAXWithAlgCodeAndKdfV4(byte input[]) throws Exception
	{
		int version = 4;
		byte[] encryptedConfig = new byte[]{input[0]};
		byte customParamsByte = input[1];
		int saltSize = Argon2Params.saltSizeInBits(input[2]);
		byte[] salt = Helpers.getSubarray(input, 3, saltSize / 8);
		List<byte[]> encParams = deriveParamsArgon2id(salt, customParamsByte, 64, Argon2Params.APP_CODE_PASSWORD_VAULT, version, encryptedConfig);

		int algorithmCode = encryptedConfig[0];
		decryptAlgorithmCode = algorithmCode;

		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode);

		input = Helpers.getSubarray(input, saltSize / 8 + 3, input.length - 3 - saltSize / 8);
		byte[] outputBytes = decryptEAX(input, encParams.get(0), encParams.get(1), Helpers.concat(new byte[]{(byte)version}, new byte[]{(byte)decryptAlgorithmCode}, new byte[]{customParamsByte}, salt), CipherProvider.REVISION_1);

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);
		Arrays.fill(encParams.get(3), (byte) 0);

		return outputBytes;
	}

	// --- Application Launch Protection: settings-at-rest encryption -------------------------------
	// The serialized+XZ SettingDataHolder blob is encrypted with AES-256/EAX under a key derived from the
	// launch password. On-disk layout:  0x01 | salt(16) | EAX(ciphertext+tag),  AAD = 0x01 | salt.
	// A plaintext (unprotected) blob is the raw XZ stream and therefore starts with 0xFD (XZ magic), so the
	// two are told apart by the leading byte. KDF = Argon2id(SHA3-512(password), salt) with the deliberately
	// light parameters below (this runs on every settings save, so it must stay fast).

	/** Leading byte of an encrypted settings blob (format version 1). */
	public static final byte SETTINGS_ENC_VERSION = 0x01;
	private static final int SETTINGS_ENC_SALT_LEN = 16; // 128-bit
	// Argon2id parameters for settings-at-rest: t=1, m=10240 KiB, p/h=4 - light on purpose (per-save cost).
	private static final int SETTINGS_ARGON_T = 1;
	private static final int SETTINGS_ARGON_M = 10240;
	private static final int SETTINGS_ARGON_H = 4;

	/** True if the stored settings blob is in the encrypted format (0x01); false for plaintext XZ/legacy. */
	public static boolean isEncryptedSettingsBlob(byte[] blob)
	{
		return blob != null && blob.length > 0 && (blob[0] & 0xFF) == (SETTINGS_ENC_VERSION & 0xFF);
	}

	/**
	 * Encrypt a serialized+XZ settings payload for storage under Application Launch Protection.
	 * @param xzPayload    the plaintext payload (output of {@link #compressObjectLZMA})
	 * @param sha3Password SHA3-512 of the launch password (the session secret) - not modified
	 * @return 0x01 | salt(16) | EAX-AES256(xzPayload)
	 */
	public byte[] encryptSettingsBlob(byte[] xzPayload, byte[] sha3Password) throws Exception
	{
		byte[] salt = getRandomBA(SETTINGS_ENC_SALT_LEN);
		byte[] header = new byte[]{ SETTINGS_ENC_VERSION };
		byte[] aad = Helpers.concat(header, salt);
		List<byte[]> kn = deriveSettingsKeyNonce(sha3Password, salt);
		byte[] ct = encryptEAX(xzPayload, kn.get(0), kn.get(1), aad);
		Arrays.fill(kn.get(0), (byte) 0);
		Arrays.fill(kn.get(1), (byte) 0);
		return Helpers.concat(header, salt, ct);
	}

	/**
	 * Decrypt a settings blob produced by {@link #encryptSettingsBlob}. Throws (EAX tag failure) if the
	 * password is wrong or the data is corrupt.
	 * @return the XZ payload (feed to {@link #decompressObjectLZMA})
	 */
	public byte[] decryptSettingsBlob(byte[] blob, byte[] sha3Password) throws Exception
	{
		if(!isEncryptedSettingsBlob(blob) || blob.length < 1 + SETTINGS_ENC_SALT_LEN + 1)
			throw new IllegalArgumentException("Not an encrypted settings blob");
		byte[] salt = Helpers.getSubarray(blob, 1, SETTINGS_ENC_SALT_LEN);
		byte[] ct = Helpers.getSubarray(blob, 1 + SETTINGS_ENC_SALT_LEN, blob.length - 1 - SETTINGS_ENC_SALT_LEN);
		byte[] aad = Helpers.concat(new byte[]{ SETTINGS_ENC_VERSION }, salt);
		List<byte[]> kn = deriveSettingsKeyNonce(sha3Password, salt);
		byte[] pt = decryptEAX(ct, kn.get(0), kn.get(1), aad);
		Arrays.fill(kn.get(0), (byte) 0);
		Arrays.fill(kn.get(1), (byte) 0);
		return pt;
	}

	/** Derive [AES-256 key(32), EAX nonce(16)] from the SHA3 password hash + salt via Argon2id + HKDF-SHA3-512. */
	private static List<byte[]> deriveSettingsKeyNonce(byte[] sha3Password, byte[] salt) throws Exception
	{
		Argon2Params ap = Argon2Params.createCustomParameters(SETTINGS_ARGON_T, SETTINGS_ARGON_M, SETTINGS_ARGON_H);
		byte[] argon = Argon2Provider.Argon2idHash(sha3Password, salt, ap, 256);

		byte[] key = new byte[32];
		HKDFBytesGenerator h1 = new HKDFBytesGenerator(new SHA3Digest(512));
		h1.init(new HKDFParameters(argon, "sdhEncKeySalt".getBytes("UTF-8"), "sdhEncKeyInfo".getBytes("UTF-8")));
		h1.generateBytes(key, 0, key.length);

		byte[] nonce = new byte[16];
		HKDFBytesGenerator h2 = new HKDFBytesGenerator(new SHA3Digest(512));
		h2.init(new HKDFParameters(argon, "sdhNonceSalt".getBytes("UTF-8"), "sdhNonceInfo".getBytes("UTF-8")));
		h2.generateBytes(nonce, 0, nonce.length);

		Arrays.fill(argon, (byte) 0);

		List<byte[]> out = new ArrayList<byte[]>();
		out.add(key);
		out.add(nonce);
		return out;
	}

	/** Encrypt byte array */
	public byte[] encrypt(byte input[], boolean compress)
    {
        if(compress) return encrypt(zipByteArray(input, false), getEncKey());
        else return encrypt(input, getEncKey());
    }

	/** Decrypt byte array */
	public byte[] decrypt(byte input[], boolean decompress) throws Exception
    {
    	if(decompress) return unzipByteArray(decrypt(input, getDecKey()), false);
    	else return decrypt(input, getDecKey());
    }
	
	/** Decrypt byte array */
	public byte[] decryptUseEncAlg(byte input[], boolean decompress) throws Exception
    {
		this.decryptAlgorithmCode = this.encryptAlgorithmCode;
		if(decompress) return unzipByteArray(decrypt(input, getDecKey()), false);
    	else return decrypt(input, getDecKey());
    }
	
	/** Get SHA256 of Byte Array */
	public static byte[] getSHA256Hash(byte[] data)
    {
    	byte[] hash = new byte[32];
    	SHA256Digest digester = new SHA256Digest();
    	digester.update(data, 0, data.length);
    	digester.doFinal(hash, 0);
    	return hash;
    }
    
	/** Get SHA512 of Byte Array */
    public static byte[] getSHA512Hash(byte[] data)
    {
    	byte[] hash = new byte[64];
    	SHA512Digest digester = new SHA512Digest();
    	digester.update(data, 0, data.length);
    	digester.doFinal(hash, 0);
    	return hash;
    }
    
	/** Get SHA3 of Byte Array */
    public static byte[] getSHA3Hash(byte[] data, int outputSizeBits)
    {
    	byte[] hash = new byte[outputSizeBits / 8];
    	SHA3Digest digester = new SHA3Digest(outputSizeBits);
    	digester.update(data, 0, data.length);
    	digester.doFinal(hash, 0);
    	return hash;
    }
    
	/** Get Skein of Byte Array */
    public static byte[] getSkeinHash(byte[] data, int outputSizeBits)
    {
    	byte[] hash = new byte[outputSizeBits / 8];
    	SkeinDigest digester = new SkeinDigest(SkeinDigest.SKEIN_1024, outputSizeBits);
    	digester.update(data, 0, data.length);
    	digester.doFinal(hash, 0);
    	return hash;
    }

	/** Get BLAKE2b of Byte Array */
	public static byte[] getBlake2Hash(byte[] data, int outputSizeBits)
	{
		byte[] hash = new byte[outputSizeBits / 8];
		Blake2bDigest digester = new Blake2bDigest(outputSizeBits);
		digester.update(data, 0, data.length);
		digester.doFinal(hash, 0);
		return hash;
	}

	/** Encrypt Byte Array using EAX Mode - Execution  */
	private byte[] encryptEAX(byte[] inputText, byte[] key, byte[] nonce, byte[] additionalData) throws IllegalStateException, InvalidCipherTextException
	{
		return encryptEAX(inputText, key, nonce, additionalData, CipherProvider.REVISION_DISABLED);
	}

	/** Encrypt Byte Array using EAX Mode - Execution  */
	private byte[] encryptEAX(byte[] inputText, byte[] key, byte[] nonce, byte[] additionalData, int providerRevision) throws IllegalStateException, InvalidCipherTextException
	{
		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)encryptAlgorithmCode);
		EncryptorPI encryptorPI = new EncryptorPI();
		encryptorPI.setProviderRevision(providerRevision);
		byte[] output = encryptorPI.encryptByteArrayEAX(nonce, key, inputText, additionalData, ab);

		return output;
	}

	/** Decrypt Byte Array using EAX Mode  - Execution  */
	private byte[] decryptEAX(byte[] inputText, byte[] key, byte[] nonce, byte[] additionalData) throws IllegalStateException, InvalidCipherTextException
	{
		return decryptEAX(inputText, key, nonce, additionalData, CipherProvider.REVISION_DISABLED);
	}

	/** Decrypt Byte Array using EAX Mode  - Execution  */
	private byte[] decryptEAX(byte[] inputText, byte[] key, byte[] nonce, byte[] additionalData, int providerRevision) throws IllegalStateException, InvalidCipherTextException
	{
		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode);
		EncryptorPI encryptorPI = new EncryptorPI();
		encryptorPI.setProviderRevision(providerRevision);
		byte[] output = encryptorPI.decryptByteArrayEAX(nonce, key, inputText, additionalData, ab);

		return output;
	}

	/** Compress Byte Array */
	/**
	 * Compress a Version-3 text payload per {@link #textCompressionCodec}, setting {@link #lastEncZipped} and
	 * {@link #lastTextCompressionMethod}. Used for the main text, shareable URLs and steganograms (all route
	 * through {@link #encryptPayloadVer3}). Mirrors the desktop Encryptor.compressTextPayload:
	 *  AUTO = LZMA-if-smaller (ENABLE_KANZI off) or min(LZMA,Kanzi,raw) (on); LZMA/KANZI = force that codec,
	 *  kept only if it shrinks the payload (KANZI falls back to LZMA when the plugin is unavailable).
	 */
	private byte[] compressTextPayload(byte[] data) throws Exception
	{
		final boolean kanziAvail = altCompression != null;
		int codec = textCompressionCodec;

		if(codec == TEXT_CODEC_AUTO) {
			if(StaticApp.ENABLE_KANZI && kanziAvail) return compressTextBest(data); // min(LZMA, Kanzi, raw); sets method
			byte[] r = compressByteArrayLZMA(data, true);                           // LZMA-if-smaller (Kanzi off/absent)
			lastTextCompressionMethod = lastEncZipped ? METHOD_LZMA : METHOD_NONE;
			return r;
		}

		if(codec == TEXT_CODEC_KANZI && kanziAvail) {
			byte[] alt = null;
			try { alt = altCompression.compress(data); }
			catch (Throwable t) { alt = null; } // plugin failed on this input -> fall through to LZMA
			if(alt != null && alt.length < data.length) { lastEncZipped = true; lastTextCompressionMethod = METHOD_KANZI; return alt; }
			if(alt != null) { lastEncZipped = false; lastTextCompressionMethod = METHOD_NONE; return data; } // ran but didn't help -> raw
		}

		// TEXT_CODEC_LZMA, or KANZI when the plugin is unavailable / errored.
		byte[] r = compressByteArrayLZMA(data, true);
		lastTextCompressionMethod = lastEncZipped ? METHOD_LZMA : METHOD_NONE;
		return r;
	}

	/** AUTO (ENABLE_KANZI): keep the smallest of LZMA, Kanzi and the raw input. Sets {@link #lastEncZipped} and
	 *  {@link #lastTextCompressionMethod} to the winner. */
	private byte[] compressTextBest(byte[] data) throws Exception
	{
		byte[] best = data; boolean zipped = false; String method = METHOD_NONE;

		byte[] lzma = compressByteArrayLZMA(data, false); // unconditional LZMA bytes (length compared here)
		if(lzma != null && lzma.length < best.length) { best = lzma; zipped = true; method = METHOD_LZMA; }

		try {
			byte[] kanzi = altCompression.compress(data);
			if(kanzi != null && kanzi.length < best.length) { best = kanzi; zipped = true; method = METHOD_KANZI; }
		} catch (Throwable t) {
			// Kanzi failed on this input — LZMA / raw still stand.
		}

		lastEncZipped = zipped;
		lastTextCompressionMethod = method;
		return best;
	}

	public synchronized byte[] compressByteArrayLZMA(byte[] input)
	{
		return compressByteArrayLZMA(input, false);
	}

	/** Compress Byte Array LZMA
	 *  note: checkLenght (if true - try to compress, but if longer then original return original input )
	 */
	private byte[] compressByteArrayLZMA(byte[] input, boolean checkLenght)
	{
		ByteArrayOutputStream baos = null;;
		try {
			long fileSize;
			boolean eos = false;

			baos = new ByteArrayOutputStream();
			ByteArrayInputStream bais = new ByteArrayInputStream(input);

			SevenZip.Compression.LZMA.Encoder encoder = new SevenZip.Compression.LZMA.Encoder();

			encoder.SetDictionarySize(1048576);
			encoder.SetEndMarkerMode(eos);
			encoder.WriteCoderProperties(baos);

			if (eos)
				fileSize = -1;
			else
				fileSize = input.length;
			for (int i = 0; i < 8; i++)
				baos.write((int)(fileSize >>> (8 * i)) & 0xFF);
			encoder.Code(bais, baos, -1, -1, null);

		} catch (Exception e) {
			e.printStackTrace();
		}

		byte[] compressedData = baos.toByteArray();

		if ((compressedData.length > input.length) && checkLenght)
		{
			lastEncZipped = false;
			return input;
		}

		lastEncZipped = true;
		return compressedData;
	}

	// ===== Kanzi (cross-platform) compression — decode always available, encode selected by textCompressionCodec =====
	// The decode-capable plugin is installed unconditionally below, so any LZMA- or Kanzi-compressed V3
	// payload made by the desktop/Android can be read back here; {@link #textCompressionCodec} is the user's
	// ENCODE codec selection. The codec is NOT stored in the format: decompressAuto sniffs the
	// (already EAX-authenticated) bytes — LZMA marker 0x5D vs a Kanzi config-id blob. The on-disk format
	// is byte-identical to the desktop KanziCompressionPlugin, so PC <-> Android payloads interoperate.
	public static volatile CompressionPlugin altCompression = null;

	/** Text-payload codec selection (the "Compression" setting), applied uniformly to text, shareable URLs and
	 *  steganograms — they all route through {@link #encryptPayloadVer3}. "Disabled" is the caller passing
	 *  {@code compress=false}; these constants pick WHICH codec when {@code compress=true}. Mirrors the desktop
	 *  Encryptor.textCompressionCodec; the on-disk format is byte-identical so PC <-> Android interoperate. */
	public static final int TEXT_CODEC_AUTO  = 0; // best available: LZMA, or min(LZMA, Kanzi, raw) when ENABLE_KANZI
	public static final int TEXT_CODEC_LZMA  = 1; // force LZMA  (kept only if it shrinks the payload)
	public static final int TEXT_CODEC_KANZI = 2; // force Kanzi (kept only if it shrinks the payload; LZMA fallback if absent)
	public static volatile int textCompressionCodec = TEXT_CODEC_AUTO;

	/** Display-only record of which codec produced the bytes of the most recent text-payload compression (set
	 *  by {@link #compressTextPayload}); used by the steganogram capacity readout. Never affects decode. */
	public static final String METHOD_NONE  = "None";
	public static final String METHOD_LZMA  = "LZMA";
	public static final String METHOD_KANZI = "Kanzi";
	public static volatile String lastTextCompressionMethod = METHOD_NONE;

	static {
		try { altCompression = new com.paranoiaworks.sse.compress.KanziCompressionPlugin(); }
		catch (Throwable t) { altCompression = null; } // decode gracefully falls back to LZMA-only
	}

	/** True iff {@code b} looks like an LZMA-alone stream (properties byte 0x5D; lc=3/lp=0/pb=2 on every
	 *  platform). The dictionary-size bytes that follow differ per platform, so only byte 0 is matched. */
	private static boolean isLzmaStream(byte[] b)
	{
		return b != null && b.length >= 1 && (b[0] & 0xFF) == 0x5D;
	}

	/** Decompress an (already EAX-authenticated) payload, auto-detecting LZMA vs the installed Kanzi plugin. */
	private byte[] decompressAuto(byte[] input, boolean checkLength) throws Exception
	{
		if(!lastDecZipped && checkLength) return input;                 // payload was stored uncompressed
		if(isLzmaStream(input)) return decompressByteArrayLZMA(input, false);
		if(altCompression != null) return altCompression.decompress(input);
		return decompressByteArrayLZMA(input, false);                  // no plugin installed: best effort
	}

	/** Decompress Byte Array LZMA */
	public synchronized byte[] decompressByteArrayLZMA(byte[] input)
	{
		return decompressByteArrayLZMA(input, false);
	}

	/** Decompress Byte Array LZMA, if checkLenght is true - only if necessary */
	private byte[] decompressByteArrayLZMA(byte[] compressedData, boolean checkLenght)
	{
		if(!lastDecZipped && checkLenght) return compressedData;

		ByteArrayOutputStream baos = null;
		try {
			baos = new ByteArrayOutputStream();
			ByteArrayInputStream bais = new ByteArrayInputStream(compressedData);

			int propertiesSize = 5;
			byte[] properties = new byte[propertiesSize];
			if (bais.read(properties, 0, propertiesSize) != propertiesSize)
				throw new Exception("input .lzma file is too short");
			SevenZip.Compression.LZMA.Decoder decoder = new SevenZip.Compression.LZMA.Decoder();
			if (!decoder.SetDecoderProperties(properties))
				throw new Exception("Incorrect stream properties");
			long outSize = 0;
			for (int i = 0; i < 8; i++)
			{
				int v = bais.read();
				if (v < 0)
					throw new Exception("Can't read stream size");
				outSize |= ((long)v) << (8 * i);
			}
			if (!decoder.Code(bais, baos, outSize))
				throw new Exception("Error in data stream");

		} catch (Exception e) {
			e.printStackTrace();
		}

		byte[] decompressedData = baos.toByteArray();
		return decompressedData;
	}
    
	/** Compress Byte Array */
	public synchronized byte[] zipByteArray(byte[] input)
	{	
		return zipByteArray(input, false);
	}
	
	/** Compress Byte Array
	 *  note: checkLenght (if true - try to compress, but if longer then original return original input )
	 */
	private byte[] zipByteArray(byte[] input, boolean checkLenght)
	{				
		Deflater compressor = new Deflater();
	    compressor.setLevel(Deflater.BEST_COMPRESSION);    
	    compressor.setInput(input);
	    compressor.finish();
	    
	    ByteArrayOutputStream bos = new ByteArrayOutputStream(input.length);
	    
	    byte[] buf = new byte[4096];
	    while (!compressor.finished()) {
	        int count = compressor.deflate(buf);
	        bos.write(buf, 0, count);
	    }
	    try {
	        bos.close();
	    } catch (IOException e) {
	    	e.printStackTrace();
	    }
	    
	    byte[] compressedData = bos.toByteArray();     
	    
	    if ((compressedData.length > input.length) && checkLenght) 
	    {	
	    	lastEncZipped = false;
	    	return input;
	    }
	    
	    lastEncZipped = true;
	    return compressedData;		
	}
	
	/** Decompress Byte Array */
	public synchronized byte[] unzipByteArray(byte[] input)
	{	
		return unzipByteArray(input, false);
	}
	
	/** Decompress Byte Array, if checkLenght is true - only if necessary */
	private byte[] unzipByteArray(byte[] compressedData, boolean checkLenght)
    {    	
       	if(!lastDecZipped && checkLenght) return compressedData;
    	Inflater decompressor = new Inflater();
        decompressor.setInput(compressedData);

        ByteArrayOutputStream bos = new ByteArrayOutputStream(compressedData.length);

        byte[] buf = new byte[4096];
        try {
			while (!decompressor.finished()) 
			{
				int count = decompressor.inflate(buf);
				if (count > 0) bos.write(buf, 0, count);
					else if (count == 0 && decompressor.finished()) break;
						else throw new DataFormatException("Bad datasize: " + compressedData.length);
			}
			bos.close();		
		} catch (DataFormatException e) {
			e.printStackTrace();
		} catch (IOException e) {
			e.printStackTrace();
		}
        byte[] decompressedData = bos.toByteArray();       
        return decompressedData;
    }
	
    /** Compress Object using XZ LZMA*/
	public static byte[] compressObjectLZMA(Object inputObject) throws IOException
    {
		LZMA2Options options = new LZMA2Options();		
		options.setPreset(LZMA2Options.PRESET_DEFAULT);
		options.setDictSize(262144);				

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		XZOutputStream lzmaOut = new XZOutputStream(baos, options, XZ.CHECK_SHA256);	    
	    
	    ObjectOutputStream oos = new ObjectOutputStream(lzmaOut);
		oos.writeObject(inputObject);			
		oos.close();
		lzmaOut.close();
		
		return baos.toByteArray();
    }
	
    /** Decompress Object using XZ LZMA*/
    public static Object decompressObjectLZMA(byte[] compressedObject) throws Exception
    {	
	    ByteArrayInputStream bais = new ByteArrayInputStream(compressedObject);
	    XZInputStream lzmaIn = new XZInputStream(bais);		
	    ObjectInputStream ois = new ObjectInputStream(lzmaIn);
	    
	    Object object = ois.readObject();
		ois.close();

		return object;
    }
    
    /** Compress Object */ 
	public static byte[] zipObject(Object inputObject, List<String> outputChecksum) throws IOException
    {
    	long processTime = System.currentTimeMillis();
		
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		CheckedOutputStream csumo = new CheckedOutputStream (baos, new CRC32());
	    GZIPOutputStream gzos = new GZIPOutputStream(csumo);
	    ObjectOutputStream oos = new ObjectOutputStream(gzos);

		oos.writeObject(inputObject);			
		oos.flush();
		oos.close();
		
		if(outputChecksum != null) outputChecksum.add(getMD5Hash(Long.toString(csumo.getChecksum().getValue())));
		processTime = System.currentTimeMillis() - processTime;
		return baos.toByteArray();
    }    
   
    /** Decompress Object */
    public static Object unzipObject(byte[] zippedObject, List<String> outputChecksum) throws IOException, ClassNotFoundException
    {
    	long processTime = System.currentTimeMillis();
    	
	    ByteArrayInputStream bais = new ByteArrayInputStream(zippedObject);
	    CheckedInputStream cis = new CheckedInputStream(bais, new CRC32());
	    GZIPInputStream gzis = new GZIPInputStream(cis);
	    ObjectInputStream ois = new ObjectInputStream(gzis);
	    
	    Object object = ois.readObject();
		ois.close();
		
		if(outputChecksum != null) outputChecksum.add(getMD5Hash(Long.toString(cis.getChecksum().getValue())));
		processTime = System.currentTimeMillis() - processTime;
		return object;
    }
	
    // --- Zstandard (ZIP method 93) encode selection (mirrors the desktop engine) ---
    // The zstd config + the size->level/worker selection (zstdLevelForTotal/zstdWorkersForTotal) live in
    // DynamicConfig (the build flag stays StaticApp.ENABLE_ZSTD). Only zstdTotalBytes (the I/O-coupled
    // job-size computation) stays here, feeding DynamicConfig.zstdLevelForTotal/zstdWorkersForTotal.

    /** Total bytes of the job (for the adaptive level): single file -&gt; its length; directory -&gt; its
     *  recursive size; all-to-one -&gt; the sum of the included files. -1 if it cannot be determined. */
    private long zstdTotalBytes(CryptFileWrapper inputFile, ProgressBarToken progressBarToken) {
        try {
            if(inputFile != null && inputFile.isFile()) return inputFile.length();
            if(inputFile != null && inputFile.isDirectory()) return Helpers.getDirectorySizeWrapped(inputFile)[0];
            long sum = 0;
            for(CryptFileWrapper f : progressBarToken.getIncludedFiles()) {
                sum += f.isDirectory() ? Helpers.getDirectorySizeWrapped(f)[0] : f.length();
            }
            return sum;
        } catch (Throwable t) {
            return -1;
        }
    }

	/** True if the file's extension is NOT in {StaticApp.FILES_UNCOMPRESSIBLE} (i.e. worth compressing). */
	private static boolean isCompressible(CryptFileWrapper file) {
		String ext = Helpers.getFileExtWrapped(file);
		if(ext == null || ext.length() == 0) return true;
		return StaticApp.FILES_UNCOMPRESSIBLE.indexOf("|" + ext.toLowerCase() + "|") < 0;
	}

	/** [compressible, incompressible] byte totals for the job - the AUTO directory decision. Mirrors the
	 *  desktop Helpers.getDirectorySize split. Metadata-only walk (length + extension; no content read). */
	private long[] compressibilitySplit(CryptFileWrapper inputFile, ProgressBarToken progressBarToken) {
		long[] split = new long[2];   // [0]=compressible bytes, [1]=incompressible bytes
		try {
			if(inputFile != null && inputFile.isFile()) {
				if(isCompressible(inputFile)) { split[0] += inputFile.length(); } else { split[1] += inputFile.length(); }
			} else if(inputFile != null && inputFile.isDirectory()) {
				addCompressibilitySplit(inputFile, split);
			} else if(progressBarToken.getIncludedFiles() != null) {
				for(CryptFileWrapper f : progressBarToken.getIncludedFiles()) {
					if(f.isDirectory()) { addCompressibilitySplit(f, split); }
					else if(isCompressible(f)) { split[0] += f.length(); }
					else { split[1] += f.length(); }
				}
			}
		} catch (Throwable t) { /* on error leave zeros -> AUTO falls back to STORE */ }
		return split;
	}

	private void addCompressibilitySplit(CryptFileWrapper dir, long[] split) {
		CryptFileWrapper[] files = dir.listFiles();
		if(files == null) return;
		for(CryptFileWrapper f : files) {
			if(f.isDirectory()) { addCompressibilitySplit(f, split); }
			else if(isCompressible(f)) { split[0] += f.length(); }
			else { split[1] += f.length(); }
		}
	}

	/** Compress and Encrypt File/Directory.
	 *  compress: 0=Store(/Disabled) 1=Deflate 2=Auto 3=Zstandard (force the size-tuned zstd level). Mirrors
	 *  the desktop SettingsDialogFE codes and Apple's int compress. With native zstd: would-be-STORE entries
	 *  (Disabled, or Auto that decided incompressible) use zstd LEVEL 1 (no bloat, no STORE second pass);
	 *  Auto-compressible and Zstandard use the adaptive level; an explicit Deflate opts out of zstd.
	 *  Without native zstd: classic Deflate/Store (decoder-first). */
	public synchronized long zipAndEncryptFile(CryptFileWrapper inputFile, int compress, ProgressBarToken progressBarToken) throws Exception
    {
    	long processTime = Calendar.getInstance().getTimeInMillis();
    	boolean nativeCode = isEncNativeCodeAvailable() && NativeBlake3.isNativeCodeAvailable();
		final int origCompress = compress;   // 0=STORE 1=DEFLATE 2=AUTO 3=Zstandard (captured before AUTO resolution)
		
		Handler progressHandler = progressBarToken.getProgressHandler();
    	
        final int BUFFER = 65536;
		
		lastEncZipped = true;
		
		CryptFileWrapper outputFile = null;
		List<CryptFileWrapper> fileList = progressBarToken.getIncludedFiles();
		if(inputFile != null)
		{
			CryptFileWrapper parentFile = inputFile.getParentFile();
			if(progressBarToken.getCustomOutputDirectoryEncrypted() != null) parentFile = progressBarToken.getCustomOutputDirectoryEncrypted();
			CryptFileWrapper existingFile = parentFile.findFile(inputFile.getName() + "." + ENC_FILE_EXTENSION);
			if(existingFile != null && !existingFile.delete()) throw new IOException("ENC File Delete: Failed");		
			outputFile = parentFile.createFile(inputFile.getName() + "." + ENC_FILE_EXTENSION + "." + ENC_FILE_UNFINISHED_EXTENSION);
		}
		else // all to one file
		{
			CryptFileWrapper parentFile = fileList.get(0).getParentFile();
			if(progressBarToken.getCustomOutputDirectoryEncrypted() != null) parentFile = progressBarToken.getCustomOutputDirectoryEncrypted();
			CryptFileWrapper existingFile = parentFile.findFile(progressBarToken.getCustomFileName() + "." + ENC_FILE_EXTENSION);
			if(existingFile != null && !existingFile.delete()) throw new IOException("ENC File Delete: Failed");	
			outputFile = parentFile.createFile(progressBarToken.getCustomFileName() + "." + ENC_FILE_EXTENSION + "." + ENC_FILE_UNFINISHED_EXTENSION);
		}
		
		// Generate key/nonce
		progressHandler.sendMessage(Message.obtain(progressHandler, -1000));
		progressBarToken.setNotificationTextFromResource("common_generatingKey_text", null);
		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)encryptAlgorithmCode);
		byte[] salt = getRandomBA(32);
		byte customParamsByte = Argon2Params.getCustomParamsByteFE(3, 0);
		List<byte[]> encParams = deriveParamsArgon2id(salt, customParamsByte, ab.keySize / 8, ab.blockSize / 8, 32, Argon2Params.APP_CODE_FILE_ENCRYPTOR, 3);
		checkThreadInterruption(progressBarToken);
		
		// FileOutputStream
		OutputStream fileOutputStream = outputFile.getOutputStream();
		progressHandler.sendMessage(Message.obtain(progressHandler, 
				FileEncActivity.FEA_PROGRESSHANDLER_SET_OUTPUTFILEPATH, outputFile));		
		
		// CipherOutputStream		
		OutputStream cipherOutputStream = null;
		if(nativeCode) {
			cipherOutputStream = new CipherOutputStreamCTRNCV4(new BufferedOutputStream(fileOutputStream, BUFFER), encParams.get(1), encParams.get(0), encParams.get(2), ab);
		}
		else {
			cipherOutputStream = new CipherOutputStreamCTRPIV4(new BufferedOutputStream(fileOutputStream, BUFFER), encParams.get(1), encParams.get(0), encParams.get(2), ab);
		}
		
		// AUTO (2): resolve to compress(1) vs store(0) by content - single file by extension; dir/all-to-one
		// by the compressible-vs-incompressible byte ratio (mirrors desktop/Apple). 0/1/3 pass through.
		if(compress == 2) {
			if(inputFile != null && inputFile.isFile()) {
				compress = isCompressible(inputFile) ? 1 : 0;
			} else {
				long[] split = compressibilitySplit(inputFile, progressBarToken);
				compress = (split[1] / 20) < split[0] ? 1 : 0;
			}
		}

		// ZipOutputStream
		ZipArchiveOutputStream zipOutputStream = new ZipArchiveOutputStream(cipherOutputStream);
		// Method selection (compress already resolved 0/1 for AUTO; origCompress is the raw 0/1/2/3 choice).
		// With native zstd (and not an explicit Deflate): NEVER STORE - a would-be-STORE entry (Disabled, or
		// Auto that decided incompressible) uses zstd LEVEL 1 (fast single pass, no STORE second read-for-CRC,
		// no bloat on random); Auto-compressible and Zstandard use the adaptive level (job-size tiers, RAM-
		// capped). Explicit Deflate (origCompress==1) opts out of zstd. Without native zstd: classic
		// DEFLATE/STORE (decoder-first). Decode auto-detects the method (ZipArchiveInputStream).
		// Method from the 0/1/2/3 choice (origCompress; `compress` already resolved 0/1 for AUTO): Disabled(0) ->
		// STORE always; Deflate(1) -> DEFLATE; Zstandard(3) -> zstd when the native encoder is present (else an
		// honest DEFLATE fallback); Auto(2) -> zstd when ENABLE_ZSTD+native (L1 incompressible / adaptive
		// compressible), otherwise classic STORE/DEFLATE by compressibility. Mirrors the desktop/Mac engine.
		// Decode auto-detects the method (ZipArchiveInputStream).
		boolean useZstd = (origCompress == 3 && NativeZstd.isNativeCodeAvailable())
		               || (origCompress == 2 && DynamicConfig.isZstdEncodeAvailable());
		if(origCompress == 0) {
			zipOutputStream.setMethod(ZipArchiveOutputStream.STORED);
			compress = 0;
		}
		else if(useZstd) {
			boolean compressible = (compress == 1) || (origCompress == 3);   // Auto-compressible, or forced Zstandard
			zipOutputStream.setMethod(ZipArchiveOutputStream.ZSTD);
			long zstdTotal = zstdTotalBytes(inputFile, progressBarToken);
			zipOutputStream.setZstdLevel(compressible ? DynamicConfig.zstdLevelForTotal(zstdTotal) : 1);
			zipOutputStream.setZstdWorkers(compressible ? DynamicConfig.zstdWorkersForTotal(zstdTotal) : 0);
			compress = 1;   // entries take the stream's ZSTD method (skip STORED); the level already chose L1 vs adaptive
		}
		else if(compress == 1 || origCompress == 3) {   // Deflate, Auto-compressible (non-zstd), or Zstandard w/o native
			zipOutputStream.setMethod(ZipArchiveOutputStream.DEFLATED);
			compress = 1;
		}
		else {
			zipOutputStream.setMethod(ZipArchiveOutputStream.STORED);
			compress = 0;
		}
		zipOutputStream.setUseZip64(Zip64Mode.AsNeeded);
				
		// Write File Header		
		byte[] header = Helpers.concat(
				(SSE_FILEHEADER_PREFIX + "FE").getBytes("UTF-8"),
				new byte[]{(byte) 4}, // version
				new byte[]{(byte) encryptAlgorithmCode}, // algorithm
				new byte[]{customParamsByte} // KDF config
				);
		fileOutputStream.write(header);
		((WithMAC)cipherOutputStream).addToMAC(header);
		
		// Write Salt
		fileOutputStream.write(salt);
		((WithMAC)cipherOutputStream).addToMAC(salt);
		
		// Write Encrypted Header
		byte[] checkcode = getRandomString(32, "0123456789abcdefghijklmnopqrstuvwxyz").getBytes("UTF-8");
		cipherOutputStream.write(checkcode); // checkcode (32B)
		
		if(inputFile != null && inputFile.isFile()) 
		{
			progressBarToken.setRenderPhase(2);
			progressHandler.sendMessage(Message.obtain(progressHandler, -1011, getEncryptAlgorithmShortComment()));
	        progressHandler.sendMessage(Message.obtain(progressHandler, 0));
	        progressBarToken.setNotificationTextFromResource("common_encrypting_text", getEncryptAlgorithmComment());
			progressBarToken.setNotificationProgress(0);
			zipSingleFile(inputFile, zipOutputStream, BUFFER, compress == 1, progressBarToken);
		}
		else if(inputFile != null && inputFile.isDirectory()) 
		{
			long sizeCounter = this.zipDirInit(inputFile, zipOutputStream, BUFFER, compress == 1, progressBarToken);
		}
		else // all to one file
		{
			this.zipDirInit(inputFile, zipOutputStream, BUFFER, compress == 1, progressBarToken);
		}
		
		//zipOutputStream.flush();
		zipOutputStream.finish();
		((PWCipherOutputStream)cipherOutputStream).doFinal(); // last buffer
		byte[] mac = ((WithMAC)cipherOutputStream).getMAC();
		fileOutputStream.write(mac); // write MAC
		
		cipherOutputStream.flush();
		fileOutputStream.flush();
		zipOutputStream.close();
		fileOutputStream.close();

		//+ Header verification - little paranoid, but can be useful in case of some hardware failure.
		try {
			unzipAndDecryptFileV3Plus(outputFile, null, 4, true);
		} catch (Exception e) {
			throw new Exception("Unexpected error during encryption process - CODE BFV31.");
		}
		//-

		// Rename Output File tmp to final name 
		if(inputFile != null)
		{
			outputFile.renameTo(inputFile.getName() + "." + ENC_FILE_EXTENSION);
		}
		else
		{
			outputFile.renameTo(progressBarToken.getCustomFileName() + "." + ENC_FILE_EXTENSION);
		}

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);
		Arrays.fill(encParams.get(2), (byte) 0);

		processTime = Calendar.getInstance().getTimeInMillis() - processTime;
		
		return processTime;
    }
   
	/** Extension of zipAndEncryptFile Method */
	private long zipSingleFile(CryptFileWrapper inputFile, ZipArchiveOutputStream zos, final int BUFFER, boolean compress, ProgressBarToken progressBarToken) throws IOException, InterruptedException
	{
		Handler progressHandler = progressBarToken.getProgressHandler();
		byte data[] = new byte[BUFFER];
		ProgressMessage hm = new ProgressMessage();
        if(compress)hm.setFullSize(inputFile.length());
        else hm.setFullSize((long)((CRC_TIMECOEF + 1) * inputFile.length()));
        
		ZipArchiveEntry entry = new ZipArchiveEntry(inputFile.getName());         
		if(!compress) // STORED ONLY
		{
			entry.setCompressedSize(inputFile.length());
            entry.setCrc(getCRC32(inputFile, progressBarToken, hm));
		}
        entry.setSize(inputFile.length());
		entry.setTime(inputFile.lastModified());
		
		InputStream in = inputFile.getInputStream();
		BufferedInputStream origin = new BufferedInputStream(in, BUFFER);		
		zos.putArchiveEntry(entry);

		int count;
		while((count = origin.read(data, 0, BUFFER)) != -1) {
			zos.write(data, 0, count);
			
			hm.setProgressAbs(hm.getProgressAbs() + count);
			if(!hm.isRelSameAsLast()) {
				progressHandler.sendMessage(Message.obtain(progressHandler, -1100, hm));
				progressBarToken.setNotificationProgress((int)hm.getProgressRel());
			}
			checkThreadInterruption(progressBarToken);
		}
		origin.close();
		zos.closeArchiveEntry();
		return hm.getProgressAbs();
	}
	
	/** Extension of zipAndEncryptFile Method */
    private long zipDirInit(CryptFileWrapper dir, ZipArchiveOutputStream zos, final int BUFFER, boolean compress, ProgressBarToken progressBarToken) throws IOException, InterruptedException, DataFormatException
    {
    	String originalPath = null;
    	CryptFileWrapper firstItem = null;
    	if(dir != null)	
    		originalPath = Helpers.replaceLast(dir.getUniqueIdentifier(), dir.getName(), "");
    	else // all to one file
    	{
    		firstItem = progressBarToken.getIncludedFiles().get(0);
    		originalPath = Helpers.replaceLast(firstItem.getUniqueIdentifier(), firstItem.getName(), "");
    	}
    		
    	Handler progressHandler = progressBarToken.getProgressHandler();
    	
    	ProgressMessage hm = new ProgressMessage();	   	
    	long[] directoryStats = null;
    	if(dir != null)
    	{
    		directoryStats = Helpers.getDirectorySizeWithInterruptionCheckWrapped(dir, hm,  progressBarToken);
	    	dir.setCachedDirectoryStats(directoryStats);
    	}
    	else // all to one file
    	{
    		directoryStats = Helpers.getDirectoriesSizeWithInterruptionCheckWrapped(progressBarToken.getIncludedFiles(), hm, progressBarToken);
    	}

		progressBarToken.setRenderPhase(2);
    	progressHandler.sendMessage(Message.obtain(progressHandler, -1011, getEncryptAlgorithmShortComment()));
        progressHandler.sendMessage(Message.obtain(progressHandler, 0));
		progressBarToken.setNotificationTextFromResource("common_encrypting_text", getEncryptAlgorithmComment());
		progressBarToken.setNotificationProgress(0);
    	
        hm = new ProgressMessage();
        if(compress)hm.setFullSize(directoryStats[0]);
        else hm.setFullSize((long)((CRC_TIMECOEF + 1) * directoryStats[0]));
    	if(hm.getFullSize() == 0) throw new DataFormatException("Selected Folder size is 0");
    	hm.setProgressAbs(0);
    	return zipDir(dir, zos, BUFFER, originalPath, compress, hm, progressBarToken);
    }
    
    /** Extension of zipAndEncryptFile Method */
    private long zipDir(CryptFileWrapper dir, ZipArchiveOutputStream zos, final int BUFFER, String originalPath, boolean compress, ProgressMessage hm, ProgressBarToken progressBarToken) throws IOException, InterruptedException 
	{ 
    	Handler progressHandler = progressBarToken.getProgressHandler();
    	CryptFileWrapper[] dirList = null;
    	if(dir != null)
    	{	
    		dirList = dir.listFiles();
    	}
    	else // all to one file
    	{
    		dirList = progressBarToken.getIncludedFiles().toArray(new CryptFileWrapper[progressBarToken.getIncludedFiles().size()]);
    	}
		byte[] readBuffer = new byte[BUFFER]; 
		int bytesIn = 0; 
		
		for(int i = 0; i < dirList.length; i++)
		{ 
			CryptFileWrapper f = dirList[i];
			
			String tempPath = null;
			if(progressBarToken.getCustomFileName() == null)
			{
				tempPath = f.getUniqueIdentifier().substring(originalPath.length(), f.getUniqueIdentifier().length());
			}
			else  // all to one file
			{
				tempPath = progressBarToken.getCustomFileName() + Helpers.UNIX_FILE_SEPARATOR + f.getUniqueIdentifier().substring(originalPath.length(), f.getUniqueIdentifier().length());
			}
			
			ZipArchiveEntry anEntry = null;
			
			if(f.isDirectory()) 
	        { 
				anEntry = new ZipArchiveEntry(tempPath + File.separator);
				if(!compress) // STORED ONLY
				{
					anEntry.setSize(0);				
					anEntry.setCrc(0);
				}
				anEntry.setTime(f.lastModified());			
				zos.putArchiveEntry(anEntry);
				zos.closeArchiveEntry();
				zipDir(f, zos, BUFFER, originalPath, compress, hm, progressBarToken);
	            continue; 
	        }
			anEntry = new ZipArchiveEntry(tempPath);
			
			anEntry.setSize(f.length()); // needed for unziped size
			anEntry.setTime(f.lastModified());
			if(!compress) // STORED ONLY
			{
				anEntry.setCompressedSize(f.length());;
				anEntry.setCrc(getCRC32(f, progressBarToken, hm));
			}
	        zos.putArchiveEntry(anEntry); 
			
			InputStream fis = f.getInputStream();
			BufferedInputStream origin = new BufferedInputStream(fis, BUFFER);	


	        while((bytesIn = origin.read(readBuffer)) != -1) 
	        {        	
	        	zos.write(readBuffer, 0, bytesIn);
	        	hm.setProgressAbs(hm.getProgressAbs() + bytesIn);
	        	
	        	if(!hm.isRelSameAsLast()) {
	        		progressHandler.sendMessage(Message.obtain(progressHandler, -1100, hm));
	        		progressBarToken.setNotificationProgress((int)hm.getProgressRel());
	        	}
	        	checkThreadInterruption(progressBarToken);
	        } 
	        zos.closeArchiveEntry();
	        origin.close();
	        fis.close();
	    }
		return hm.getProgressAbs();
	}
    
    /** Decompress and Decrypt File/Directory */
    public synchronized long unzipAndDecryptFile(CryptFileWrapper inputFile, ProgressBarToken progressBarToken) throws Exception
    {
    	int version = -1;
    	
    	byte preambleBuffer[] = new byte[SSE_FILEHEADER_SIZE];
    	    	
    	InputStream fileInputStream = null;
        String preamble = null;

		try {
	    	fileInputStream = inputFile.getInputStream();
	        fileInputStream.read(preambleBuffer);
	        preamble = new String(preambleBuffer, "UTF-8");
		} catch (Exception e) {
			// swallow
		} finally {
			try {
				fileInputStream.close();
			} catch (Exception e) {
				// swallow
			}
		}
		
		if(preamble == null || preamble.length() < 5)
			throw new DataFormatException((new Integer(R.string.common_invalid_format_version)).toString() + "::" + "?");
        
        if(!preamble.substring(0, 5).equals(SSE_FILEHEADER_PREFIX + "FE"))
        	version = 1;
        else version = preambleBuffer[5];
        
        if(version == 1 || version == 2)
        	return unzipAndDecryptFileV2(inputFile, progressBarToken, version);
        else if (version == 3 || version == 4)
        	return unzipAndDecryptFileV3Plus(inputFile, progressBarToken, version, false);
        else
        	throw new DataFormatException((new Integer(R.string.common_invalid_format_version)).toString() + "::" + version);
    }
    
    /** Decompress and Decrypt File V3 */
    public synchronized long unzipAndDecryptFileV3Plus(CryptFileWrapper inputFile, ProgressBarToken progressBarToken, int formatVersionCode, boolean onlyPasswordCheck) throws Exception
    {
    	long processTime = Calendar.getInstance().getTimeInMillis();
    	
    	Handler progressHandler = null;
		if(!onlyPasswordCheck)
			progressHandler = progressBarToken.getProgressHandler();

		if(progressHandler != null) progressHandler.sendMessage(Message.obtain(progressHandler, 0));
        
        ProgressMessage hm = new ProgressMessage();
    	hm.setProgressAbs(0);
    	
		long tempSizeCounter = 0;
		int fileCounter = 0;
		int dirCounter = 0;
		boolean onlyOneFileArchive = false;
		List<String> integrityErrorList = new ArrayList<String>();
		String macError = null;
    	
    	final int BUFFER = 65536;
		byte buffer[] = new byte[BUFFER];
    	final int CHECKCODE_SIZE = 32;
    	final int SALT_SIZE = 32;
		byte preambleBuffer[] = new byte[SSE_FILEHEADER_SIZE];
		byte checkCode[] = new byte[CHECKCODE_SIZE];
		byte checkCodeEnd[] = new byte[CHECKCODE_SIZE];
		byte salt[] = new byte[SALT_SIZE];

        hm.setFullSize(inputFile.length());
					    
        // FileInputStream
        InputStream fileInputStream = inputFile.getInputStream();
        fileInputStream.read(preambleBuffer);
        
        BufferedInputStream cipherInputStream = null;
        WithMAC macStream = null;

        int algorithmCode = preambleBuffer[6];
		decryptAlgorithmCode = algorithmCode;
			
		// Generate key/nonce
		if(progressHandler != null) {
			progressHandler.sendMessage(Message.obtain(progressHandler, -1000));
			progressBarToken.setNotificationTextFromResource("common_generatingKey_text", null);
		}
		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode); 
		fileInputStream.read(salt);
		byte customParamsByte = preambleBuffer[7];
		List<byte[]> encParams = null;
		if(formatVersionCode == 3)
			encParams = deriveParamsArgon2id(salt, customParamsByte, ab.keySize / 8, ab.blockSize / 8, 64, Argon2Params.APP_CODE_FILE_ENCRYPTOR, 3);
		else
			encParams = deriveParamsArgon2id(salt, customParamsByte, ab.keySize / 8, ab.blockSize / 8, 32, Argon2Params.APP_CODE_FILE_ENCRYPTOR, 3);

		if(progressHandler != null) {
			progressBarToken.setRenderPhase(4);
			progressHandler.sendMessage(Message.obtain(progressHandler, -1004, getDecryptAlgorithmShortComment()));
			progressBarToken.setNotificationTextFromResource("common_decrypting_text", getDecryptAlgorithmComment());
			progressBarToken.setNotificationProgress(0);
		}
	    
    	// CheckCodeParserInputStream
    	CheckCodeParserInputStream checkCodeParserInputStream = new CheckCodeParserInputStream(
    			fileInputStream, inputFile.length() - SSE_FILEHEADER_SIZE - SALT_SIZE, false);
			
		// CipherInputStream
		boolean nativeCode = isDecNativeCodeAvailable() && NativeBlake3.isNativeCodeAvailable();
		int parallelization = nativeCode ? DynamicConfig.getCTRParallelizationNC() : DynamicConfig.getCTRParallelizationPI();
		if (nativeCode) {
			if(formatVersionCode == 3) {
				macStream = new CipherInputStreamCTRNCV3(checkCodeParserInputStream, encParams.get(1), encParams.get(0), encParams.get(2), ab);
				cipherInputStream = new BufferedInputStream((CipherInputStreamCTRNCV3)macStream, BUFFER * 16 * parallelization);
			}
			else {
				macStream = new CipherInputStreamCTRNCV4(checkCodeParserInputStream, encParams.get(1), encParams.get(0), encParams.get(2), ab);
				cipherInputStream = new BufferedInputStream((CipherInputStreamCTRNCV4) macStream, BUFFER * 16 * parallelization);
			}
		}
		else {
			if(formatVersionCode == 3) {
				macStream = new CipherInputStreamCTRPIV3(checkCodeParserInputStream, encParams.get(1), encParams.get(0), encParams.get(2), ab);
				cipherInputStream = new BufferedInputStream((CipherInputStreamCTRPIV3)macStream, BUFFER * 16 * parallelization);
			} else {
				macStream = new CipherInputStreamCTRPIV4(checkCodeParserInputStream, encParams.get(1), encParams.get(0), encParams.get(2), ab);
				cipherInputStream = new BufferedInputStream((CipherInputStreamCTRPIV4) macStream, BUFFER * 16 * parallelization);
			}
		}
		
		// MAC
		macStream.addToMAC(preambleBuffer);
		macStream.addToMAC(salt);
	    	
	   	cipherInputStream.read(checkCode);
	   	if(Helpers.regexGetCountOf(checkCode, "[^a-z0-9]") > 0) 
	   	{
	    	fileInputStream.close();
			((PWCipherInputStream)macStream).shutDownThreadExecutor();
	    	throw new DataFormatException((new Integer(R.string.common_error_invalid_password_file_text)).toString());
	    }
	   	else if(onlyPasswordCheck) {
			fileInputStream.close();
			((PWCipherInputStream)macStream).shutDownThreadExecutor();
			processTime = Calendar.getInstance().getTimeInMillis() - processTime;
			return processTime;
		}
	    
    	// ZipArchiveInputStream
    	ZipArchiveInputStream zipArchiveInputStream = new ZipArchiveInputStream(cipherInputStream);
	    
    	CryptFileWrapper parentDir = null;
    	if(progressBarToken.getCustomOutputDirectoryDecrypted() != null) parentDir = progressBarToken.getCustomOutputDirectoryDecrypted();
    	else parentDir = inputFile.getParentFile();
    	
		ZipArchiveEntry ze = zipArchiveInputStream.getNextZipEntry();
		String postFix = "";
		String firstDirName = "";
		CryptFileWrapper outputMainFile;
		if(ze.getName().indexOf(File.separator) > -1)  // directory/file archive
		{
			firstDirName = Helpers.getFirstDirFromFilepath(ze.getName());
			postFix = getFilePostfix(firstDirName, parentDir, true);
			String finalDirName = firstDirName + (postFix == null ? "" : postFix);
			outputMainFile = parentDir.createDirectory(finalDirName);
			if(outputMainFile == null) 
			{
				fileInputStream.close();
				throw new IllegalStateException("Could not create directory: " + finalDirName);
			}
			progressHandler.sendMessage(Message.obtain(progressHandler, FileEncActivity.FEA_PROGRESSHANDLER_SET_OUTPUTFILEPATH, outputMainFile));			
		}
		else
		{
			postFix = getFilePostfix(ze.getName(), parentDir, false);
			String newName = (postFix == null ? ze.getName() : Helpers.replaceLastDot(ze.getName(), postFix));
			outputMainFile = parentDir.createFile(newName);
			progressBarToken.getProgressHandler().sendMessage(Message.obtain(progressBarToken.getProgressHandler(), 
					FileEncActivity.FEA_PROGRESSHANDLER_SET_OUTPUTFILEPATH, outputMainFile));
			onlyOneFileArchive = true;
		}

		while (ze != null) 
		{
			CryptFileWrapper newFile = null;
			
			if(onlyOneFileArchive)
			{
				// Single-file-archive mode: the main entry writes to
				// outputMainFile, but if a SUBSEQUENT entry has a separator in
				// its name — in practice the AppleDouble sidecar
				// "__MACOSX/._<file>" that a macOS encrypt with
				// preserveMacMetadata=true emits — write it to its OWN path
				// under parentDir so it doesn't share (and silently overwrite)
				// the main file's data. Without this the sidecar's content
				// clobbers the main file. Android has no macOS sidecar-detection
				// branch, so the sidecar is written at its own path rather than
				// applied as xattrs — but at least the main file is preserved.
				String entryName = ze.getName();
				if(entryName != null && entryName.indexOf(File.separator) > -1)
				{
					if(entryName.endsWith(File.separator)) // directory
					{
						parentDir.createDirectories(entryName);
						ze = zipArchiveInputStream.getNextZipEntry();
						++dirCounter;
						continue;
					}
					newFile = parentDir.createDirectories(entryName.substring(0, entryName.lastIndexOf(File.separator)));
					newFile = newFile.createFile(entryName.substring(entryName.lastIndexOf(File.separator) + 1, entryName.length()));
				}
				else
				{
					newFile = outputMainFile;
				}
			}
			else
			{				
				String fileName = ze.getName().replaceFirst(Pattern.quote(firstDirName + File.separator), "");
								
				if(fileName.endsWith(File.separator)) // directory
				{
					//SSElog.d("DIR", fileName);
					outputMainFile.createDirectories(fileName);
					ze = zipArchiveInputStream.getNextZipEntry();
					++dirCounter;
					continue;				
				}
				//SSElog.d("File", fileName);
				if(fileName.indexOf(File.separator) > -1)
				{
					newFile = outputMainFile.createDirectories(fileName.substring(0, fileName.lastIndexOf(File.separator)));
					newFile = newFile.createFile(fileName.substring(fileName.lastIndexOf(File.separator) + 1, fileName.length()));
				}
				else
				{
					newFile = outputMainFile.createFile(fileName);
				}
							
			}
			++fileCounter;

			BufferedOutputStream os = new BufferedOutputStream(newFile.getOutputStream(), BUFFER);

			CRC32 crc = new CRC32();
			crc.reset();
			int bytesIn;

			try {
				while ((bytesIn = zipArchiveInputStream.read(buffer)) > 0)
				{
					os.write(buffer, 0, bytesIn);
					crc.update(buffer, 0, bytesIn);
					long size = zipArchiveInputStream.getBytesRead();

					if (size - tempSizeCounter > BUFFER)
					{
						hm.setProgressAbs(size);
						if(!hm.isRelSameAsLast()) {
							progressHandler.sendMessage(Message.obtain(progressHandler, -1100, hm));
							progressBarToken.setNotificationProgress((int)hm.getProgressRel());
						}
						checkThreadInterruption(newFile, progressBarToken); // check and prepare path for wiping
						tempSizeCounter = size;
					}
				}
			} catch (IOException e) {
				os.flush();
				os.close();
				if(e.getMessage().equals("canceled")) throw new ExtendedInterruptedException(progressBarToken.getStringResourceByName("common_canceledByUser"), newFile);
				else throw new ExtendedInterruptedException(e.getLocalizedMessage(), newFile);
			}

			os.flush();
			os.close();
			ZipArchiveEntry zeLast = ze;
			ze = zipArchiveInputStream.getNextZipEntry();
			//System.out.println("\nCRC: " + crc.getValue() + " : " + zeLast.getCrc());
			if(zeLast.getTime() > -1) newFile.setLastModified(zeLast.getTime());
			if(crc.getValue() != zeLast.getCrc()) 
			{
				integrityErrorList.add(zeLast.getName());
				//progressHandler.sendMessage(Message.obtain(progressHandler, -1112, zeLast.getName()));
			}
			zeLast = null;
		}
		
		// MAC
		byte[] mac = macStream.getMAC();
		checkCodeEnd = checkCodeParserInputStream.getCheckCode();
		
		hm.set100();
		zipArchiveInputStream.close();
		cipherInputStream.close();
		((PWCipherInputStream)macStream).close();
		fileInputStream.close();
		
		
		//SSElog.d("checkCode", "" + new String(checkCode) + " : " + new String(checkCodeEnd));
    	if(!Arrays.equals(mac, checkCodeEnd)) {
    		macError = progressBarToken.getStringResourceByName("common_error_invalid_mac_file");
    	}
		
		if(integrityErrorList.size() > 0 || macError != null)
		{
			StringBuffer exceptionText = new StringBuffer();
			
			if(integrityErrorList.size() > 0)
			{
				exceptionText.append("<b>" + progressBarToken.getStringResourceByName("fe_integrity_error") + "</b><br/>");
				for(int i = 0; i < integrityErrorList.size(); ++i)
				{
					exceptionText.append("- " + integrityErrorList.get(i) + "<br/>");
				}
			}
			
			if(macError != null) exceptionText.append("<br/>" + macError  + "<br/>");			
			
			throw new EncryptorException(exceptionText.toString());
		}

		Arrays.fill(encParams.get(0), (byte) 0);
		Arrays.fill(encParams.get(1), (byte) 0);
		Arrays.fill(encParams.get(2), (byte) 0);

		processTime = Calendar.getInstance().getTimeInMillis() - processTime;
		return processTime;
    }

	/** Generate Level 0 Password Hash (will be used for Argon2id/scrypt key derivation) */
	private void generateL0PasswordHash(char[] pw) throws GeneralSecurityException, UnsupportedEncodingException
	{
		pw = convertToCodePoints(pw);
		byte[] pwb = Helpers.toBytes(pw, false);

		l0PWHash = getSkeinHash(pwb, 1024);
		l0PWHashB = getSHA3Hash(pwb, 512);

		// V3+
		l0PWHashV3 = new byte[256];
		HKDFParameters params = null;
		HKDFBytesGenerator hkdf = null;

		switch (purpose)
		{
			case PURPOSE_TEXT_ENCRYPTION:
				params = new HKDFParameters(pwb, "memorySaltTE".getBytes("UTF-8"), "memoryInfoTE".getBytes("UTF-8"));
				hkdf = new HKDFBytesGenerator(new SHA3Digest(512));
				break;

			case PURPOSE_FILE_ENCRYPTION:
				params = new HKDFParameters(pwb, "memorySalt".getBytes("UTF-8"), "memoryInfo".getBytes("UTF-8"));
				hkdf = new HKDFBytesGenerator(new SkeinDigest(SkeinDigest.SKEIN_1024, 1024));
				break;

			case PURPOSE_PASSWORD_VAULT:
				params = new HKDFParameters(pwb, "memorySaltPWV".getBytes("UTF-8"), "memoryInfoPWV".getBytes("UTF-8"));
				hkdf = new HKDFBytesGenerator(new SkeinDigest(SkeinDigest.SKEIN_1024, 1024));
				break;

			default:
				break;
		}

		if(purpose > -1) {
			hkdf.init(params);
			hkdf.generateBytes(l0PWHashV3, 0, l0PWHashV3.length);
		}
		else l0PWHashV3 = null;

		if(l0PWHashV3 != null && l0PWHashB != null) masterKeyIntegrityCheck = getBlake2Hash(Helpers.concat(l0PWHashV3, l0PWHashB), 512);

		Arrays.fill(pw, '\u0000');
		Arrays.fill(pwb, (byte) 0);
	}

	public void wipeMasterKeys()
	{
		if(l0PWHash != null) Arrays.fill(l0PWHash, (byte) 0);
		l0PWHash = null;
		if(l0PWHashV3 != null) Arrays.fill(l0PWHashV3, (byte) 0);
		l0PWHashV3 = null;
		if(l0PWHashB != null) Arrays.fill(l0PWHashB, (byte) 0);
		l0PWHashB = null;
	}
    
    /** Generate Key/nonce from l0PWHash using scrypt - return List object where: index 0 = key; index 1 = nonce */
    private List<byte[]> deriveParamsScrypt(byte[] salt, int keyLength, int nonceLength, Integer applicationCode, Integer formatVersion, byte[] customPassword) throws GeneralSecurityException
    {
		if(l0PWHash == null || l0PWHashV3 == null || l0PWHashB == null) throw new Error("MKE Error: Master Key is NULL");

    	ScryptParams sp = null;
    	if(applicationCode == null || formatVersion == null)
    		sp = ScryptParams.getDefaultParameters();
    	else
    		sp = ScryptParams.getParameters(applicationCode, formatVersion);
    	
    	int dkLen = keyLength + nonceLength;   	
    	
    	byte[] output = null;
		
    	if(customPassword == null)
    		output = SCrypt.scrypt(l0PWHash, salt, sp.getN(), sp.getR(), sp.getP(), dkLen);
    	else
    		output = SCrypt.scrypt(customPassword, salt, sp.getN(), sp.getR(), sp.getP(), dkLen);
    	
    	List<byte[]> outputValues = new ArrayList<byte[]> ();
    	outputValues.add(Helpers.getSubarray(output, 0, keyLength));
    	outputValues.add(Helpers.getSubarray(output, keyLength, nonceLength));
    	
    	return outputValues;
    }

	/** Generate key/nonce/MAC key from l0PWHash using Argon2id */
	private List<byte[]> deriveParamsArgon2id(byte[] salt, Byte customParamsByte, Integer macKeyLength, Integer applicationCode, Integer formatVersion, byte[] encryptedConfig) throws GeneralSecurityException, UnsupportedEncodingException
	{
		return deriveParamsArgon2id(salt, customParamsByte, null, null, macKeyLength, applicationCode, formatVersion, encryptedConfig);
	}

	/** Generate key/nonce/MAC key from l0PWHash using Argon2id */
	private List<byte[]> deriveParamsArgon2id(byte[] salt, Byte customParamsByte, int keyLength, int nonceLength, Integer macKeyLength, Integer applicationCode, Integer formatVersion) throws GeneralSecurityException, UnsupportedEncodingException
	{
		return deriveParamsArgon2id(salt, customParamsByte, keyLength, nonceLength, macKeyLength, applicationCode, formatVersion, null);
	}

	/** Generate key/nonce/MAC key from l0PWHash using Argon2id - return List object where: index 0 = key; index 1 = nonce; index 2 = MAC key; index 3 = XOR Key */
	private List<byte[]> deriveParamsArgon2id(byte[] salt, Byte customParamsByte, Integer keyLength, Integer nonceLength, Integer macKeyLength, Integer applicationCode, Integer formatVersion, byte[] encryptedConfig) throws GeneralSecurityException, UnsupportedEncodingException
	{
		if(l0PWHash == null || l0PWHashV3 == null || l0PWHashB == null) throw new Error("MKE Error: Master Key is NULL");

		byte[] masterKeyVerification = getBlake2Hash(Helpers.concat(l0PWHashV3, l0PWHashB), 512);
		if(masterKeyIntegrityCheck == null || !Helpers.isEqualTimeConstant(masterKeyIntegrityCheck, masterKeyVerification))
			throw new Error("MKE Error: Master Key verification failed.");

		Argon2Params ap = Argon2Params.getParameters(applicationCode, formatVersion, customParamsByte);

		byte[] argonOutput = Argon2Provider.Argon2idHash(l0PWHashV3, salt, ap, 256);

		// XOR Key
		byte[] xorKey = new byte[5];
		HKDFParameters params = new HKDFParameters(argonOutput, "xorKeySalt".getBytes("UTF-8"), "xorKeyInfo".getBytes("UTF-8"));
		HKDFBytesGenerator hkdf = new HKDFBytesGenerator(new SHA3Digest(512));
		hkdf.init(params);
		hkdf.generateBytes(xorKey, 0, xorKey.length);

		if(encryptedConfig != null)
		{
			if(keyLength != null || nonceLength != null) throw  new IllegalStateException("Too many parameters");
			if(applicationCode == Argon2Params.APP_CODE_PASSWORD_VAULT)
			{
				if(formatVersion == 4)
				{
					encryptedConfig[0] = (byte)(encryptedConfig[0] ^ xorKey[0]);
					int algorithm = encryptedConfig[0];
					AlgorithmBean ab = getAvailableAlgorithms().get(algorithm);
					keyLength = ab.keySize / 8;
					nonceLength = ab.blockSize / 8;
				}
			}
		}

		// Key
		byte[] encKey = new byte[keyLength];
		params = new HKDFParameters(argonOutput, "encKeySalt".getBytes("UTF-8"), "encKeyInfo".getBytes("UTF-8"));
		hkdf = new HKDFBytesGenerator(new SHA3Digest(512));
		hkdf.init(params);
		hkdf.generateBytes(encKey, 0, encKey.length);

		// Mac Key
		byte[] authKey = null;
		if(macKeyLength != null) {
			authKey = new byte[macKeyLength];
			params = new HKDFParameters(argonOutput, "authKeySalt".getBytes("UTF-8"), "authKeyInfo".getBytes("UTF-8"));
			hkdf = new HKDFBytesGenerator(new SHA3Digest(512));
			hkdf.init(params);
			hkdf.generateBytes(authKey, 0, authKey.length);
		}

		// nonce
		byte[] nonce = new byte[nonceLength];
		params = new HKDFParameters(argonOutput, "nonceSalt".getBytes("UTF-8"), "nonceInfo".getBytes("UTF-8"));
		hkdf = new HKDFBytesGenerator(new SHA3Digest(512));
		hkdf.init(params);
		hkdf.generateBytes(nonce, 0, nonce.length);


		List<byte[]> outputValues = new ArrayList<byte[]> ();
		outputValues.add(encKey);
		outputValues.add(nonce);
		outputValues.add(authKey);
		outputValues.add(xorKey);

		return outputValues;
	}

	//+ private attributes getters		
	private boolean isEncNativeCodeAvailable()
	{
		return availableAlgorithms.get(encryptAlgorithmCode).nativeCodeAvailable;
	}
	
	private boolean isDecNativeCodeAvailable()
	{
		return availableAlgorithms.get(decryptAlgorithmCode).nativeCodeAvailable;
	}
	//- private attributes getters
		
	
	/** Get Random String from given CharSet */
	public static String getRandomString(int length, String charSet)
	{	
		StringBuffer sBuffer = new StringBuffer(length);
		byte[] randomBytesBuffer = getRandomBA(length);		
		
		for(int i = 0; i < length; ++i) {
			sBuffer.append(Helpers.getCharFromChosenCharset(charSet, randomBytesBuffer[i]));
		}
		
		return sBuffer.toString();
	}
	
	/** Get Random bytes using ThreadedSeedGenerator (64 bytes max) */
	public static byte[] getRandomBA(int sizeInBytes)
	{	
		ThreadedSeedGenerator tsg = new ThreadedSeedGenerator();
		byte[] tsgOutput = tsg.generateSeed(64, true);
		byte[] timeOutput = String.valueOf(System.currentTimeMillis()).getBytes();
		byte[] seed1 = getSHA3Hash(Helpers.concat(tsgOutput, timeOutput, SecureRandom.getSeed(sizeInBytes)), 512);
		byte[] output = null;
		
		try {
			SecureRandom rand = new SecureRandom();
			rand.setSeed(seed1);
			byte[]randomNum = new byte[64];
			rand.nextBytes(randomNum);
			
			byte[] seed2 = ExtendedEntropyProvider.getSystemStateDataDigested();
			
			output = getSkeinHash(Helpers.concat(randomNum, seed2), sizeInBytes * 8);
			
		} catch (Exception e1) {
			e1.printStackTrace();
		}  

		return output;
	}

	
	/** Fill availableAlgorithms Map with Available Algorithms */
	private void setAvailableAlgorithms()
	{
		List<AlgorithmBean> algorithms = algorithmsCodeBook();
		for (int i = 0; i < algorithms.size(); ++i)
		{
			AlgorithmBean ab = algorithms.get(i);
			availableAlgorithms.put(ab.innerCode, ab);
		}
	}
	
	/** Get proper File Name for File Encryptor output files */
	private static String getFilePostfix(String origName, CryptFileWrapper parentDir, boolean directory)
	{
		String postFix = null;
		if(directory)
		{
			if(parentDir.existsChild(origName))
			{
				for(int i = 1; i < 1000; ++i)
				{
					String tempPF = "_(" + i + ")";
					String tempName = origName + tempPF;
					if(parentDir.existsChild(tempName)) continue;
					postFix = tempPF;
					break;
				}			
			}
		} 
		else 
		{
			if(parentDir.existsChild(origName))
			{
				for(int i = 1; i < 1000; ++i)
				{
					String tempPF = "_(" + i + ").";
					String tempName = Helpers.replaceLastDot(origName, tempPF);
					if(parentDir.existsChild(tempName)) continue;
					postFix = tempPF;
					break;
				}			
			}
		}
		return postFix;
	}

	/** Convert text to "char + unicode int representation string" */
	public static char[] convertToCodePoints(char[] text)
	{
		int size = 0;

		for (int i = 0; i < text.length; ++i)
		{
			int unicode = Character.codePointAt(text, i);
			if(unicode > 126 || unicode < 32)
			{
				size += Helpers.getNumberOfDigits(unicode);
			}
			else
			{
				++size;
			}
			unicode = 0;
		}

		char[] codePointsText = new char[size];
		int counter = 0;

		for (int i = 0; i < text.length; ++i)
		{
			int unicode = Character.codePointAt(text, i);
			if(unicode > 126 || unicode < 32)
			{
				char[] currentPoints = Helpers.intToChars(unicode);
				for(int j = 0; j < currentPoints.length; ++j)
				{
					codePointsText[counter + j] = currentPoints[j];
				}
				counter += currentPoints.length;
				Arrays.fill(currentPoints, '\u0000');
			}
			else
			{
				codePointsText[counter] = text[i];
				++counter;
			}
			unicode = 0;
		}

		return codePointsText;
	}
    
    /** Get CRC32 of a file */
    public long getCRC32(File file) throws IOException
    {
    	final int BUFFER = 131072;
    	CRC32 crc = new CRC32();     
		byte[] crcBuffer = new byte[BUFFER];
		int crcRead;
		BufferedInputStream crcBis = new BufferedInputStream(new FileInputStream(file), BUFFER);
		crc.reset();
		while ((crcRead = crcBis.read(crcBuffer)) != -1) {
			crc.update(crcBuffer, 0, crcRead);
		}
		crcBis.close();
		return crc.getValue();	
    }
    
    /** Get CRC32 of a file */
    private long getCRC32(CryptFileWrapper file, ProgressBarToken progressBarToken, ProgressMessage hm) throws IOException, InterruptedException
    {    	
    	Handler progressHandler = progressBarToken.getProgressHandler();
    	final int BUFFER = 131072;
    	CRC32 crc = new CRC32();     
		byte[] crcBuffer = new byte[BUFFER];
		int crcRead;
		BufferedInputStream crcBis = new BufferedInputStream(file.getInputStream(), BUFFER);
		crc.reset();
		while ((crcRead = crcBis.read(crcBuffer)) != -1) {
			crc.update(crcBuffer, 0, crcRead);
			
			hm.setProgressAbs(hm.getProgressAbs() + (long)(CRC_TIMECOEF * crcRead));
			if(!hm.isRelSameAsLast()) {
				progressHandler.sendMessage(Message.obtain(progressHandler, -1100, hm));
				progressBarToken.setNotificationProgress((int)hm.getProgressRel());
			}
			checkThreadInterruption(progressBarToken);
		}
		crcBis.close();
		return crc.getValue();	
    }
	
    private void checkThreadInterruption(ProgressBarToken progressBarToken) throws InterruptedException
    {
    	if (Thread.interrupted() || progressBarToken.isInterrupted()) throw new ExtendedInterruptedException(progressBarToken.getStringResourceByName("common_canceledByUser"));
    }
    
    private void checkThreadInterruption(CryptFileWrapper wipeFile, ProgressBarToken progressBarToken) throws InterruptedException
    {
    	if (Thread.interrupted() || progressBarToken.isInterrupted()) throw new ExtendedInterruptedException(progressBarToken.getStringResourceByName("common_canceledByUser"), wipeFile);
    }

    public static AlgorithmBean getAlgorithmBean(int code)
	{
		return ((Map<Integer, AlgorithmBean>)getAlgorithmsCodeBooks()[1]).get(code);
	}

	private static List<AlgorithmBean> algorithmsCodeBook()
	{
		return (List<AlgorithmBean>)(getAlgorithmsCodeBooks()[0]);
	}
    
	private static Object[] getAlgorithmsCodeBooks()
	{
		List<AlgorithmBean> algorithms = new ArrayList<AlgorithmBean>();
		Map<Integer, AlgorithmBean> algorithmMap = new HashMap<Integer, AlgorithmBean>();
		Object[] books = new Object[2];
		books[0] = algorithms;
		books[1] = algorithmMap;
		
		AlgorithmBean aes256 = new AlgorithmBean();
		aes256.code = ("AES-256");
		aes256.innerCode = 0;
		aes256.keySize = 256;
		aes256.blockSize = 128;
		aes256.shortComment = "AES-256";
		aes256.comment = "AES (256 bit)";
		algorithms.add(aes256);
		algorithmMap.put(aes256.innerCode, aes256);
		
		AlgorithmBean rc6256 = new AlgorithmBean();
		rc6256.code = ("RC6-256");
		rc6256.innerCode = 1;
		rc6256.keySize = 256;
		rc6256.blockSize = 128;
		rc6256.shortComment = "RC6-256";
		rc6256.comment = "RC6 (256 bit)";
		algorithms.add(rc6256);
		algorithmMap.put(rc6256.innerCode, rc6256);
		
		AlgorithmBean serpent256 = new AlgorithmBean();
		serpent256.code = ("Serpent-256");
		serpent256.innerCode = 2;
		serpent256.keySize = 256;
		serpent256.blockSize = 128;
		serpent256.shortComment = "SERPENT-256";
		serpent256.comment = "Serpent (256 bit)";
		algorithms.add(serpent256);
		algorithmMap.put(serpent256.innerCode, serpent256);
		
		AlgorithmBean bf256 = new AlgorithmBean();
		bf256.code = ("BLOWFISH-256");
		bf256.innerCode = 3;
		bf256.keySize = 256;
		bf256.blockSize = 64;
		bf256.shortComment = "BLOWFISH-256";
		bf256.comment = "Blowfish (256 bit)";
		algorithms.add(bf256);
		algorithmMap.put(bf256.innerCode, bf256);
		
		AlgorithmBean tf256 = new AlgorithmBean();
		tf256.code = ("TWOFISH-256");
		tf256.innerCode = 4;
		tf256.keySize = 256;
		tf256.blockSize = 128;
		tf256.shortComment = "TWOFISH-256";
		tf256.comment = "Twofish (256 bit)";
		algorithms.add(tf256);
		algorithmMap.put(tf256.innerCode, tf256);
		
		AlgorithmBean gost256 = new AlgorithmBean();
		gost256.code = ("GOST28147-256");
		gost256.innerCode = 5;
		gost256.keySize = 256;
		gost256.blockSize = 64;
		gost256.shortComment = "GOST-256";
		gost256.comment = "GOST28147 (256 bit)";
		algorithms.add(gost256);
		algorithmMap.put(gost256.innerCode, gost256);
		
		AlgorithmBean bf448 = new AlgorithmBean();
		bf448.code = ("BLOWFISH-448");
		bf448.innerCode = 6;
		bf448.keySize = 448;
		bf448.blockSize = 64;
		bf448.shortComment = "BLOWFISH-448";
		bf448.comment = "Blowfish (448 bit)";
		algorithms.add(bf448);
		algorithmMap.put(bf448.innerCode, bf448);
		
		AlgorithmBean threefish1024 = new AlgorithmBean();
		threefish1024.code = ("THREEFISH-1024");
		threefish1024.innerCode = 7;
		threefish1024.keySize = 1024;
		threefish1024.blockSize = 1024;
		threefish1024.tweakSize = 128;
		threefish1024.shortComment = "THREEFISH-1024";
		threefish1024.comment = "Threefish (1024 bit)";
		algorithms.add(threefish1024);
		algorithmMap.put(threefish1024.innerCode, threefish1024);
		
		AlgorithmBean shacal2 = new AlgorithmBean();
		shacal2.code = ("SHACAL2-512");
		shacal2.innerCode = 8;
		shacal2.keySize = 512;
		shacal2.blockSize = 256;
		shacal2.shortComment = "SHACAL2-512";
		shacal2.comment = "SHACAL-2 (512 bit)";
		algorithms.add(shacal2);
		algorithmMap.put(shacal2.innerCode, shacal2);

		AlgorithmBean c4 = new AlgorithmBean();
		c4.code = ("C4-2048");
		c4.innerCode = 9;
		c4.keySize = 2048;
		c4.blockSize = 1536; // nonce size
		c4.shortComment = "C4-2048";
		c4.comment = "Paranoia C4 (2048 bit)";
		c4.nestedAlgs = new int[]{7, 2, 0, 8};
		c4.keySplit = new int[]{128, 32, 32, 64};
		c4.nonceSplit = new int[]{128, 16, 16, 32};
		algorithms.add(c4);
		algorithmMap.put(c4.innerCode, c4);
		
		return books;
	}
		
    public static class AlgorithmBean 
    {    
        private String code;
        private int innerCode;
        private int keySize;
        private int blockSize;
        private int tweakSize = 0;
        private String shortComment = "";
        private String comment = "";
        private boolean nativeCodeAvailable = false;
        private int[] nestedAlgs = null;
		private int[] keySplit = null;
		private int[] nonceSplit = null;
		       
        public String getStringCode() {
			return code;
		}
        
        public int getInnerCode() {
			return innerCode;
		}
        
        public int getBlockSize() {
			return blockSize;
		}

		public int getBlockSizeInBytes() {
			return blockSize / 8;
		}
        
        public int getKeySize() {
			return keySize;
		}
        
        public int getTweakSize() {
			return tweakSize;
		}
        
        public boolean isNativeCodeAvailable() {
			return nativeCodeAvailable;
		}
		
        public String getComment() {
			return comment;
		}
        
        public String getShortComment() {
			return shortComment;
		}

		public int[] getNestedAlgs() {
			return nestedAlgs;
		}

		public int[] getKeySplit() {
			return keySplit;
		}

		public int[] getNonceSplit() {
			return nonceSplit;
		}
	}
    
    
	/**
	* Used for backwards compatibility with format versions 1
	*
	*      !---------- OBSOLETE METHODS ----------!
	*/ 
    
	public static final String SSE_VERSION = "10";
	private static final int TEXT_HEADERSIZE = 8;
	private static final int BASE_ALGORITHM_CODE_OFFSET = 25;  //+25 zipped
	private static final String MODE_CODES = "tcabnqmjsldriovwupkhxyezfgTCABNQMJSLDRIOVWUPKHXYEZFG"; // last 2char reserve
	private Map<String, byte[]> keysVault = new HashMap<String, byte[]>();

	/** Decrypt Text (from byte[]) - OBSOLETE Version 2 */
	private synchronized String decryptStringFromBytesVer2(byte[] input, byte configByte) throws Exception
	{
		String output = "-1";

		int compressed = (configByte >> 7) & 1;
		int algorithmCode = 8 * ((configByte >> 3) & 1) + 4 * ((configByte >> 2) & 1) + 2 * ((configByte >> 1) & 1) + ((configByte >> 0) & 1);

		if(compressed == 1) lastDecZipped = true;
		else lastDecZipped = false;

		decryptAlgorithmCode = algorithmCode;
		AlgorithmBean ab = getAvailableAlgorithms().get(decryptAlgorithmCode);
		if(ab == null) throw new NoSuchAlgorithmException();

		int saltSize = ab.blockSize;
		if(saltSize > 256) saltSize = 256;

		byte[] salt = Helpers.getSubarray(input, 0, saltSize / 8);
		input = Helpers.getSubarray(input, saltSize / 8, input.length - 1 - saltSize / 8);

		List<byte[]> encParams = deriveParamsScrypt(salt, ab.keySize / 8, salt.length, ScryptParams.APP_CODE_TEXT_ENCRYPTOR, 2, null);
		byte[] outputBytes = unzipByteArray(decryptEAX(input, encParams.get(0), encParams.get(1), null), true);

		output = new String(outputBytes, "UTF-8");

		return output;
	}

	/** Decrypt Text - OBSOLETE Version 1 */
	private synchronized String decryptStringVer1(String text) throws Exception
	{
		String output = "-1";
		byte[] input = text.trim().replaceAll("!", "-").getBytes();
		setDecryptAlgorithmCodefromOneCharCode((input[input.length - 1]));
		input = Helpers.getSubarray(input, 0, input.length - 1);
		Base64 base = new Base64(true);
	    byte[] encrypted = base.decode(input);
	    byte[] bOutput = unzipByteArray(decrypt(encrypted, getDecKey()), true);
	    if (checkMessageIntegrity(bOutput))
	    {
	    	bOutput = Helpers.getSubarray(bOutput, TEXT_HEADERSIZE, bOutput.length - TEXT_HEADERSIZE);
	    	output = new String(bOutput, "UTF-8");
	    }
	    else throw new DataFormatException("Incorrect checksum");
	    return output;
	}

	/** Decrypt byte array using EAX mode, scrypt as key derivation function, algorithm code is read from first byte - OBSOLETE Version 2 */
	public byte[] decryptEAXWithAlgCode(byte input[]) throws Exception
	{
		int algorithmCode = input[0];
		decryptAlgorithmCode = algorithmCode;

		AlgorithmBean ab = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode);

		int saltSize = ab.blockSize;
		if(saltSize > 256) saltSize = 256;

		byte[] salt = Helpers.getSubarray(input, 1, saltSize / 8);
		input = Helpers.getSubarray(input, saltSize / 8 + 1, input.length - 1 - saltSize / 8);

		List<byte[]> encParams = deriveParamsScrypt(salt, ab.keySize / 8, salt.length, ScryptParams.APP_CODE_PASSWORD_VAULT, 2, null);
		byte[] outputBytes = decryptEAX(input, encParams.get(0), encParams.get(1), null);

		return outputBytes;
	}
    
	/** Verify checksum - OBSOLETE Version 1 */
	private static boolean checkMessageIntegrity (byte[] bOutput)
	{	
	    boolean t = false;
		byte[] checksumOrg = Helpers.getSubarray(bOutput, 0, TEXT_HEADERSIZE);
	    byte[] checksumCur = getShortHash(Helpers.getSubarray(bOutput, TEXT_HEADERSIZE, bOutput.length - TEXT_HEADERSIZE));
	    if ((checksumOrg[1] == checksumCur[0]) && (checksumOrg[3] == checksumCur[2]))
	    	t = true;
	    return t;
	}
	
	/** Encrypt byte array and attach provided crc - OBSOLETE Version 1 */
	@Deprecated
	public byte[] encryptWithCRC(byte input[], String crc)
    {
		byte[] innerHeader = new byte[64];
		byte[] toEncrypt = new byte[input.length + innerHeader.length];
		innerHeader = Helpers.concat(getRandomBA(32), crc.getBytes());
		toEncrypt = Helpers.concat(innerHeader, input);
		innerHeader = null; input = null;		
		byte[] encOutput = encrypt(toEncrypt, getEncKey());		
		toEncrypt = null;		
		byte[] output = Helpers.concat(getOneCharCode(encryptAlgorithmCode, true).getBytes(), encOutput);   	
    	   	
    	return output;
    }
	
	/** Decrypt byte array and return crc in List - OBSOLETE Version 1 */
	public byte[] decryptWithCRC(byte input[], List<String> crc) throws Exception
    {
    	setDecryptAlgorithmCodefromOneCharCode(input[0]);
    	
    	byte[] decOutput = decrypt(Helpers.getSubarray(input, 1, input.length - 1), getDecKey());
    	input = null;
    	crc.add(new String(Helpers.getSubarray(decOutput, 32, 32)));
    	
    	return Helpers.getSubarray(decOutput, 64, decOutput.length - 64);
    }
	
    /** Generate password-base Keys (128, 256, 448, 512, 1024 bits) - OBSOLETE Version 1 */
    private void generatePBKeys1024Max(char[] pw, boolean unicodeAllowed) throws NoSuchAlgorithmException, InvalidKeySpecException
	{
		if(unicodeAllowed) pw = convertToCodePoints(pw);
		byte[] pwb = Helpers.toBytes(pw, true);

		byte[] shaL1 = getSHA512Hash(pwb);
		byte[] skein1024 = getSkeinHash(pwb, 1024);
		byte[] shaSalt = getSHA256Hash(Helpers.getSubarray(shaL1, 0, 8));
		byte[] shaIV = getSHA256Hash(Helpers.getSubarray(shaL1, 8, 8));

		PKCS12ParametersGenerator pGen = new PKCS12ParametersGenerator(new SHA1Digest());
		char[] passwordChars = pw;
		final byte[] pkcs12PasswordBytes = PBEParametersGenerator.PKCS12PasswordToBytes(passwordChars);
		pGen.init(pkcs12PasswordBytes, shaSalt, 600);
		CBCBlockCipher aesCBC = new CBCBlockCipher(new AESEngine());
		ParametersWithIV aesCBCParams = (ParametersWithIV) pGen.generateDerivedParameters(256, 128);
		aesCBC.init(false, aesCBCParams);
		byte[] key = ((KeyParameter)aesCBCParams.getParameters()).getKey();

		byte[] k01 = Helpers.getSubarray(key, 0, 16);
		byte[] k02 = Helpers.getSubarray(key, 16, 16);
		keysVault.put("KS256", key);
		keysVault.put("KS128", Helpers.xorit(k01, k02));

		byte[] k31 = Helpers.getSubarray(shaL1, 40, 24);
		byte[] k32 = Helpers.concat(key, k31);
		keysVault.put("KS448", k32);

		byte[] skein1024key = getSkeinHash(key, 1024);
		byte[] key1024 = Helpers.xorit(skein1024, skein1024key);
		byte[] key512 = getSkeinHash(key1024, 512);
		keysVault.put("KS512", key512);
		keysVault.put("KS1024", key1024);


		String forIV = new String(getMD5Hash(shaIV));
		PKCS12ParametersGenerator pGenIV = new PKCS12ParametersGenerator(new SHA1Digest());
		char[] ivChars = forIV.toCharArray();
		final byte[] pkcs12IVBytes = PBEParametersGenerator.PKCS12PasswordToBytes(ivChars);
		pGenIV.init(pkcs12IVBytes, getMD5Hash(shaSalt).getBytes(), 100);
		CBCBlockCipher aesCBC2 = new CBCBlockCipher(new AESEngine());
		ParametersWithIV aesCBCParams2 = (ParametersWithIV) pGenIV.generateDerivedParameters(256, 128);
		aesCBC2.init(false, aesCBCParams2);
		byte[] keyIV = ((KeyParameter)aesCBCParams2.getParameters()).getKey();

		byte[] k11 = Helpers.getSubarray(keyIV, 0, 16);
		byte[] k12 = Helpers.getSubarray(keyIV, 16, 16);
		byte[] ivTemp = Helpers.xorit(k11, k12);
		byte[] k21 = Helpers.getSubarray(ivTemp, 0, 8);
		byte[] k22 = Helpers.getSubarray(ivTemp, 8, 8);
		keysVault.put("IS128", ivTemp);
		keysVault.put("IS64", Helpers.xorit(k21, k22));
		keysVault.put("IS256", getSkeinHash(ivTemp, 256));
		keysVault.put("IS512", getSkeinHash(ivTemp, 512));
		keysVault.put("IS1024", getSkeinHash(ivTemp, 1024));

		if(unicodeAllowed) Arrays.fill(pw, '\u0000');
		Arrays.fill(pwb, (byte) 0);
	}
    
    /** Decompress and Decrypt File V2 and V1  - OBSOLETE Version 1 & 2 */
    public synchronized long unzipAndDecryptFileV2(CryptFileWrapper inputFile, ProgressBarToken progressBarToken, int formatVersionCode) throws Exception
    {
    	long processTime = Calendar.getInstance().getTimeInMillis();
    	
    	Handler progressHandler = progressBarToken.getProgressHandler();
        progressHandler.sendMessage(Message.obtain(progressHandler, 0));
        
        ProgressMessage hm = new ProgressMessage();
    	hm.setProgressAbs(0);
    	
		long tempSizeCounter = 0;
		int fileCounter = 0;
		int dirCounter = 0;
		boolean onlyOneFileArchive = false;
		List<String> integrityErrorList = new ArrayList<String>();
    	
    	final int BUFFER = 65536;
		byte buffer[] = new byte[BUFFER];
    	final int CHECKCODE_SIZE = 32;
    	final int SALT_SIZE = 32;
		byte preambleBuffer[] = new byte[SSE_FILEHEADER_SIZE];
		byte checkCode[] = new byte[CHECKCODE_SIZE];
		byte checkCodeEnd[] = new byte[CHECKCODE_SIZE];
		byte randomPrefix[] = new byte[CHECKCODE_SIZE];
		byte salt[] = new byte[SALT_SIZE];

        hm.setFullSize(inputFile.length());
					    
        // FileInputStream
        InputStream fileInputStream = inputFile.getInputStream();
        fileInputStream.read(preambleBuffer);
        String preamble = new String(preambleBuffer);
        
        BufferedInputStream cipherInputStream = null;
        if(formatVersionCode < 2) // version 1
        {    	
			String codingMethod = preamble.substring(5, 6);	  
			setDecryptAlgorithmCodefromOneCharCode((byte)codingMethod.charAt(0));

			progressBarToken.setRenderPhase(4);
			progressHandler.sendMessage(Message.obtain(progressHandler, -1004, getDecryptAlgorithmShortComment()));
			progressBarToken.setNotificationTextFromResource("common_decrypting_text", getDecryptAlgorithmComment());
			progressBarToken.setNotificationProgress(0);
	    	
	    	// CipherInputStream
			boolean nativeCode = isDecNativeCodeAvailable();
			if (nativeCode)
				cipherInputStream = new BufferedInputStream(new CipherInputStreamNC(fileInputStream, getDecIVBytes(), getDecKey(), getDecryptAlgorithmCode()), BUFFER * 2);
			else
				cipherInputStream = new BufferedInputStream(new CipherInputStreamPI(fileInputStream, getDecIVBytes(), getDecKey(), getDecryptAlgorithmCode()), BUFFER * 2);
	    	
	    	cipherInputStream.read(randomPrefix); // remove random prefix
	    	cipherInputStream.read(checkCode);
	    	if(Helpers.regexGetCountOf(checkCode, "[^a-z0-9]") > 0)
	    	{
	    		fileInputStream.close();
	    		throw new DataFormatException((new Integer(R.string.common_error_invalid_password_file_text)).toString());
	    	}
        }
        else // version 2
        {
        	int algorithmCode = preambleBuffer[6];
			decryptAlgorithmCode = algorithmCode;
			
			// Generate Key/IV
			progressHandler.sendMessage(Message.obtain(progressHandler, -1000));
			progressBarToken.setNotificationTextFromResource("common_generatingKey_text", null);
			AlgorithmBean ab = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode); 
			fileInputStream.read(salt);
			List<byte[]> encParams = deriveParamsScrypt(salt, ab.keySize / 8, ab.blockSize / 8, ScryptParams.APP_CODE_FILE_ENCRYPTOR, 2, null);

			progressBarToken.setRenderPhase(4);
			progressHandler.sendMessage(Message.obtain(progressHandler, -1004, getDecryptAlgorithmShortComment()));
			progressBarToken.setNotificationTextFromResource("common_decrypting_text", getDecryptAlgorithmComment());
			progressBarToken.setNotificationProgress(0);
			
			// CipherInputStream
			boolean nativeCode = isDecNativeCodeAvailable();
			if (nativeCode)
				cipherInputStream = new BufferedInputStream(new CipherInputStreamNC(fileInputStream, encParams.get(1), encParams.get(0), getDecryptAlgorithmCode()), BUFFER * 2);
			else
				cipherInputStream = new BufferedInputStream(new CipherInputStreamPI(fileInputStream, encParams.get(1), encParams.get(0), getDecryptAlgorithmCode()), BUFFER * 2);
	    	
	    	cipherInputStream.read(checkCode);
	    	if(Helpers.regexGetCountOf(checkCode, "[^a-z0-9]") > 0) 
	    	{
	    		fileInputStream.close();
	    		throw new DataFormatException((new Integer(R.string.common_error_invalid_password_file_text)).toString());
	    	}
        }
	    
    	// CheckCodeParserInputStream
    	CheckCodeParserInputStream checkCodeParserInputStream = new CheckCodeParserInputStream(
    			cipherInputStream, inputFile.length() - SSE_FILEHEADER_SIZE - (2 * CHECKCODE_SIZE), true);
	    
    	// ZipArchiveInputStream
    	ZipArchiveInputStream zipArchiveInputStream = new ZipArchiveInputStream(checkCodeParserInputStream);
	    
    	CryptFileWrapper parentDir = null;
    	if(progressBarToken.getCustomOutputDirectoryDecrypted() != null) parentDir = progressBarToken.getCustomOutputDirectoryDecrypted();
    	else parentDir = inputFile.getParentFile();
    	
		ZipArchiveEntry ze = zipArchiveInputStream.getNextZipEntry();
		String postFix = "";
		String firstDirName = "";
		CryptFileWrapper outputMainFile;
		if(ze.getName().indexOf(File.separator) > -1)  // directory/file archive
		{
			firstDirName = Helpers.getFirstDirFromFilepath(ze.getName());
			postFix = getFilePostfix(firstDirName, parentDir, true);
			String finalDirName = firstDirName + (postFix == null ? "" : postFix);
			outputMainFile = parentDir.createDirectory(finalDirName);
			if(outputMainFile == null) 
			{
				fileInputStream.close();
				throw new IllegalStateException("Could not create directory: " + finalDirName);
			}
			progressHandler.sendMessage(Message.obtain(progressHandler, FileEncActivity.FEA_PROGRESSHANDLER_SET_OUTPUTFILEPATH, outputMainFile));			
		}
		else
		{
			postFix = getFilePostfix(ze.getName(), parentDir, false);
			String newName = (postFix == null ? ze.getName() : Helpers.replaceLastDot(ze.getName(), postFix));
			outputMainFile = parentDir.createFile(newName);
			progressBarToken.getProgressHandler().sendMessage(Message.obtain(progressBarToken.getProgressHandler(), 
					FileEncActivity.FEA_PROGRESSHANDLER_SET_OUTPUTFILEPATH, outputMainFile));
			onlyOneFileArchive = true;
		}

		while (ze != null) 
		{
			CryptFileWrapper newFile = null;
			
			if(onlyOneFileArchive)
			{
				// Single-file-archive mode: the main entry writes to
				// outputMainFile, but if a SUBSEQUENT entry has a separator in
				// its name — in practice the AppleDouble sidecar
				// "__MACOSX/._<file>" that a macOS encrypt with
				// preserveMacMetadata=true emits — write it to its OWN path
				// under parentDir so it doesn't share (and silently overwrite)
				// the main file's data. Without this the sidecar's content
				// clobbers the main file. Android has no macOS sidecar-detection
				// branch, so the sidecar is written at its own path rather than
				// applied as xattrs — but at least the main file is preserved.
				String entryName = ze.getName();
				if(entryName != null && entryName.indexOf(File.separator) > -1)
				{
					if(entryName.endsWith(File.separator)) // directory
					{
						parentDir.createDirectories(entryName);
						ze = zipArchiveInputStream.getNextZipEntry();
						++dirCounter;
						continue;
					}
					newFile = parentDir.createDirectories(entryName.substring(0, entryName.lastIndexOf(File.separator)));
					newFile = newFile.createFile(entryName.substring(entryName.lastIndexOf(File.separator) + 1, entryName.length()));
				}
				else
				{
					newFile = outputMainFile;
				}
			}
			else
			{				
				String fileName = ze.getName().replaceFirst(Pattern.quote(firstDirName + File.separator), "");
								
				if(fileName.endsWith(File.separator)) // directory
				{
					//SSElog.d("DIR", fileName);
					outputMainFile.createDirectories(fileName);
					ze = zipArchiveInputStream.getNextZipEntry();
					++dirCounter;
					continue;				
				}
				//SSElog.d("File", fileName);
				if(fileName.indexOf(File.separator) > -1)
				{
					newFile = outputMainFile.createDirectories(fileName.substring(0, fileName.lastIndexOf(File.separator)));
					newFile = newFile.createFile(fileName.substring(fileName.lastIndexOf(File.separator) + 1, fileName.length()));
				}
				else
				{
					newFile = outputMainFile.createFile(fileName);
				}
							
			}
			++fileCounter;

			BufferedOutputStream os = new BufferedOutputStream(newFile.getOutputStream(), BUFFER);

			CRC32 crc = new CRC32();
			crc.reset();
			int bytesIn;
			while ((bytesIn = zipArchiveInputStream.read(buffer)) > 0)
			{
				os.write(buffer, 0, bytesIn);
				crc.update(buffer, 0, bytesIn);
				long size = zipArchiveInputStream.getBytesRead();
				
	            if (size - tempSizeCounter > BUFFER)
	            {
	            	hm.setProgressAbs(size);
	            	if(!hm.isRelSameAsLast()) {
	            		progressHandler.sendMessage(Message.obtain(progressHandler, -1100, hm));
						progressBarToken.setNotificationProgress((int)hm.getProgressRel());
	            	}
		        	checkThreadInterruption(newFile, progressBarToken); // check and prepare path for wiping
		        	tempSizeCounter = size;
	            }
			}

			os.flush();
			os.close();
			ZipArchiveEntry zeLast = ze;
			ze = zipArchiveInputStream.getNextZipEntry();
			//System.out.println("\nCRC: " + crc.getValue() + " : " + zeLast.getCrc());
			if(zeLast.getTime() > -1) newFile.setLastModified(zeLast.getTime());
			if(crc.getValue() != zeLast.getCrc()) 
			{
				integrityErrorList.add(zeLast.getName());
				//progressHandler.sendMessage(Message.obtain(progressHandler, -1112, zeLast.getName()));
			}
			zeLast = null;
		}
		
		checkCodeEnd = checkCodeParserInputStream.getCheckCode();
		
		hm.set100();
		zipArchiveInputStream.close();
		cipherInputStream.close();
		fileInputStream.close();
		
		if(integrityErrorList.size() > 0)
		{
			StringBuffer exceptionText = new StringBuffer();
			exceptionText.append("<b>" + progressBarToken.getStringResourceByName("fe_integrity_error") + "</b><br/>");
			for(int i = 0; i < integrityErrorList.size(); ++i)
			{
				exceptionText.append("- " + integrityErrorList.get(i) + "<br/>");
			}
			throw new EncryptorException(exceptionText.toString());
		}
		
		//SSElog.d("checkCode", "" + new String(checkCode) + " : " + new String(checkCodeEnd));
    	if(!(new String(checkCode).equals(new String(checkCodeEnd))))
    		throw new DataFormatException((new Integer(R.string.common_error_invalid_checksum_file_text)).toString());
		
		processTime = Calendar.getInstance().getTimeInMillis() - processTime;
		return processTime;
    }
    
	/** Convert "Algorithm OneCharCode" (used in the "sse" encrypted texts and files) to Algorithm Code and set it as current - OBSOLETE Version 1 */
	private void setDecryptAlgorithmCodefromOneCharCode(byte ch) throws NoSuchAlgorithmException
	{
		int c = MODE_CODES.indexOf(ch);
		if (c >= BASE_ALGORITHM_CODE_OFFSET)
		{
			lastDecZipped = true;
			decryptAlgorithmCode = c - BASE_ALGORITHM_CODE_OFFSET;
		}
		else 
		{
			lastDecZipped = false;
			decryptAlgorithmCode = c;
		}
		
		AlgorithmBean testAb = getAvailableAlgorithms().get((Integer)decryptAlgorithmCode);
		if(testAb == null) throw new NoSuchAlgorithmException();	
	}
	
	/** Get MD5 of text in String - OBSOLETE Version 1 */
	public static String getMD5Hash (String text)
	{
		return getMD5Hash(text.getBytes());
	}
	
	/** Get MD5 of Byte Array - OBSOLETE Version 1 */
	public static String getMD5Hash (byte[] text)
	{
		MessageDigest m = null;
		try {
			m = MessageDigest.getInstance("MD5");
		} catch (NoSuchAlgorithmException e) {
			e.printStackTrace();
		}
	    m.update(text, 0, text.length);
	    String hash = new BigInteger(1, m.digest()).toString(16);
		while (hash.length() < 32) hash = "0" + hash;
		return hash.toLowerCase();
	}
    
	/** Get Short (4B) hash of Byte Array - OBSOLETE Version 1 */
	public static byte[] getShortHash (byte[] data)
	{
		int pieceSize = 4;
		String md5s = getMD5Hash(data).toUpperCase();
		byte[] md5bin = new byte[16];
		List<byte[]> hashPiece = new ArrayList<byte[]>();
		
		for(int i = 0; i < md5s.length(); i += 2)
		{
			md5bin[i / 2] = Integer.valueOf(md5s.substring(i, i + 2), 16).byteValue();
		}
				
		for(int i = 0; i < md5bin.length; i += pieceSize)
		{
			byte[] temp = new byte[pieceSize];
				for(int j = 0; j < pieceSize; ++j)
				{
					temp[j] = md5bin[j + i];
				}
			hashPiece.add(temp);
		}
		
		byte[] outputBytes = hashPiece.get(0);
		for (int i = 1; i < hashPiece.size(); ++i)
		{
			outputBytes = Helpers.xorit(outputBytes, hashPiece.get(i));
		}
		
		return outputBytes;
	}

	//** OBSOLETE Version 1 */
	private byte[] decrypt(byte[] inputText, byte[] key) throws Exception
	{
		byte[] output = null;

		try {
			int length = 0;
			int bytesProcessed;

			BufferedBlockCipher cipher = CipherProvider.getBufferedBlockCipher(false, getDecIVBytes(), key, getDecryptAlgorithmCode());
			byte[] buffer = new byte[cipher.getOutputSize(inputText.length)];
			bytesProcessed = cipher.processBytes(inputText, 0, inputText.length, buffer, 0);
			length += bytesProcessed;
			bytesProcessed = cipher.doFinal(buffer, length);
			length += bytesProcessed;

			output = new byte[length];
			System.arraycopy(buffer, 0, output, 0, length);

		} catch (Exception e) {
			throw e;
		}

		return output;
	}

	//** OBSOLETE Version 1 */
	private byte[] encrypt(byte[] inputText, byte[] key)
	{
		byte[] output = null;

		try {
			int bytesProcessed;

			BufferedBlockCipher cipher = CipherProvider.getBufferedBlockCipher(true, getEncIVBytes(), key, getEncryptAlgorithmCode());
			output = new byte[cipher.getOutputSize(inputText.length)];
			bytesProcessed = cipher.processBytes(inputText, 0, inputText.length, output, 0);
			bytesProcessed = cipher.doFinal(output, bytesProcessed);
		} catch (Exception e) {
			e.printStackTrace();
		}

		return output;
	}
	
	/** OBSOLETE Version 1 */
	private String getOneCharCode(int ac, boolean zipped)
	{
		int tempEAC = ac;
		if(zipped) tempEAC += BASE_ALGORITHM_CODE_OFFSET;
		return Character.toString(MODE_CODES.charAt(tempEAC));
	}
	
	/** OBSOLETE Version 1 */
	private byte[] getEncKey()
	{
		int size = availableAlgorithms.get(encryptAlgorithmCode).keySize;
		String kCode = "KS" + Integer.toString(size);
		byte[] key = keysVault.get(kCode);
		return key;
	}
	
	/** OBSOLETE Version 1 */
	private byte[] getDecKey()
	{
		int size = availableAlgorithms.get(decryptAlgorithmCode).keySize;
		String kCode = "KS" + Integer.toString(size);
		byte[] key = keysVault.get(kCode);
		return key;
	}
	
	/** OBSOLETE Version 1 */
	private byte[] getEncIVBytes()
	{
		int size = availableAlgorithms.get(encryptAlgorithmCode).blockSize;
		String ivCode = "IS" + Integer.toString(size);
		byte[] iv = keysVault.get(ivCode);
		return iv;
	}
	
	/** OBSOLETE Version 1 */
	private byte[] getDecIVBytes()
	{
		int size = availableAlgorithms.get(decryptAlgorithmCode).blockSize;
		String ivCode = "IS" + Integer.toString(size);
		byte[] iv = keysVault.get(ivCode);
		return iv;
	}

	/** Steganogram import result — distinguishes text from file payloads */
	public static class SteganogramResult {
		public final boolean isFile;
		public final String text;              // non-null if text
		public final String filename;          // non-null if file
		public final byte[] fileData;          // non-null if file (decrypted + decompressed)
		public final String algorithmComment;  // encryption algorithm name (e.g. "AES-256")
		public final String stegoAlgorithmComment;  // stego algorithm name ("F5" or "J-UNIWARD")

		private SteganogramResult(boolean isFile, String text, String filename, byte[] fileData,
				String algorithmComment, String stegoAlgorithmComment) {
			this.isFile = isFile;
			this.text = text;
			this.filename = filename;
			this.fileData = fileData;
			this.algorithmComment = algorithmComment;
			this.stegoAlgorithmComment = stegoAlgorithmComment;
		}

		public static SteganogramResult text(String text, String algorithmComment, String stegoAlgorithmComment) {
			return new SteganogramResult(false, text, null, null, algorithmComment, stegoAlgorithmComment);
		}

		public static SteganogramResult file(String filename, byte[] fileData, String algorithmComment, String stegoAlgorithmComment) {
			return new SteganogramResult(true, null, filename, fileData, algorithmComment, stegoAlgorithmComment);
		}
	}
}
