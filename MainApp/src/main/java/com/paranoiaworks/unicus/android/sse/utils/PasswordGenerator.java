package com.paranoiaworks.unicus.android.sse.utils;

import com.paranoiaworks.unicus.android.sse.misc.ExtendedEntropyProvider;

import java.nio.CharBuffer;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import sse.org.bouncycastle.crypto.digests.SHA3Digest;
import sse.org.bouncycastle.crypto.digests.SkeinDigest;
import sse.org.bouncycastle.crypto.prng.ThreadedSeedGenerator;

/**
 * Password Generator
 *
 * @author Paranoia Works
 * @version 1.1.0
 */
public class PasswordGenerator {

	private char[] charSet;
	private byte[] externalEntropy;
	private boolean customCharSet = false;

	// Pool-based entropy delivery for rejection sampling
	private SecureRandom poolRandom;
	private byte[] poolBuffer;
	private int poolIndex;
	private static final int POOL_BUFFER_SIZE = 256;

	private String lowerAlphaChars;
	private String upperAlphaChars;
	private String numberChars;
	private String specCharChars;
	private List<String> charSetList = new ArrayList<String>();


	public PasswordGenerator(boolean lowerAlpha, boolean upperAlpha, boolean number, boolean specChar, boolean removeMisspelling)
	{
		if(removeMisspelling)
		{
			// 0O'`1l|I
			this.lowerAlphaChars = "abcdefghijkmnopqrstuvwxyz";
			this.upperAlphaChars = "ABCDEFGHJKLMNPQRSTUVWXYZ";
			this.numberChars = "23456789";
			this.specCharChars = "!\"#$%&()*+,-./:;<=>?@[\\]^_{}~";
		}
		else
		{
			this.lowerAlphaChars = "abcdefghijklmnopqrstuvwxyz";
			this.upperAlphaChars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
			this.numberChars = "0123456789";
			this.specCharChars = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~";
		}

		String standardCharSet = "";

		if(lowerAlpha) {
			standardCharSet += lowerAlphaChars;
			charSetList.add(lowerAlphaChars);
		}
		if(upperAlpha) {
			standardCharSet += upperAlphaChars;
			charSetList.add(upperAlphaChars);
		}
		if(number) {
			standardCharSet += numberChars;
			charSetList.add(numberChars);
		}
		if(specChar) {
			standardCharSet += specCharChars;
			charSetList.add(specCharChars);
		}

		charSet = standardCharSet.toCharArray();
	}

	public PasswordGenerator(char[] customCharset)
	{
		charSet = customCharset;
		if(charSet.length < 1) charSet = new char[]{'?', '!'};
		customCharSet = true;
	}

	public byte[] getExternalEntropy() {
		return externalEntropy;
	}

	public void setExternalEntropy(byte[] externalEntropy) {
		this.externalEntropy = externalEntropy;
	}

	public char[] getNewPassword(int length)
	{
		if(length < 4) length = 4;
		if(length > 128) length = 128;

		initEntropyPool(length);

		shuffleArrayPooled(charSet);

		// Build password via rejection sampling — no modulo bias
		char[] password = new char[length];
		for(int i = 0; i < length; ++i)
		{
			Character ch = null;
			while(ch == null)
			{
				ch = getCharUnbiased(charSet, getPoolByte());
			}
			password[i] = ch;
		}

		if(!customCharSet) balancePassword(password);

		// Wipe pool state
		if(poolBuffer != null) Arrays.fill(poolBuffer, (byte) 0);
		poolRandom = null;

		return password;
	}

	// ── Pool-based entropy delivery ──────────────────────────────────────────

	/**
	 * Initializes the entropy pool using multi-source entropy mixing:
	 * ThreadedSeedGenerator + system state + OS entropy, mixed via SHA3-512,
	 * used to seed a SecureRandom CSPRNG for on-demand byte delivery.
	 */
	private void initEntropyPool(int passwordLength)
	{
		int seedLength = Math.max(passwordLength, 64) * 2;
		ThreadedSeedGenerator tsg = new ThreadedSeedGenerator();
		byte[] tsgOutput = tsg.generateSeed(seedLength, true);
		byte[] systemOutput = ExtendedEntropyProvider.getSystemStateDataDigested();

		byte[] seed = getSHA3Hash(Helpers.concat(tsgOutput, systemOutput, SecureRandom.getSeed(passwordLength)), 512);

		poolRandom = new SecureRandom();
		poolRandom.setSeed(seed);

		// Additional whitening pass through Skein-1024
		byte[] warmup = new byte[seedLength];
		poolRandom.nextBytes(warmup);
		byte[] whitened = getSkeinHash(warmup, 512);
		poolRandom.setSeed(whitened);

		// XOR external entropy into the pool if available
		if(externalEntropy != null)
		{
			poolRandom.setSeed(getSHA3Hash(externalEntropy, 256));
		}

		// Pre-fill buffer
		poolBuffer = new byte[POOL_BUFFER_SIZE];
		poolRandom.nextBytes(poolBuffer);
		poolIndex = 0;
	}

	/** Returns the next random byte from the pool, refilling when exhausted. */
	private byte getPoolByte()
	{
		if(poolBuffer == null || poolIndex >= poolBuffer.length)
		{
			poolBuffer = new byte[POOL_BUFFER_SIZE];
			poolRandom.nextBytes(poolBuffer);
			poolIndex = 0;
		}
		return poolBuffer[poolIndex++];
	}

	// ── Rejection-sampling character selection ───────────────────────────────

	/**
	 * Maps a single random byte to a character using rejection sampling,
	 * eliminating modulo bias entirely.
	 *
	 * For a charset of length N, valid byte values are 0..(256 - 256%N - 1).
	 * Bytes in the tail are rejected and the caller retries with a new byte.
	 *
	 * @return the selected character, or null if the byte was rejected
	 */
	private static Character getCharUnbiased(char[] charSet, byte randomByte)
	{
		int byteValue = randomByte & 0xFF;
		int N = charSet.length;
		int limit = 256 - (256 % N);
		if(byteValue >= limit) return null;
		return charSet[byteValue % N];
	}

	// ── Bias-free Fisher-Yates shuffle ───────────────────────────────────────

	/**
	 * Shuffles the array in-place using Fisher-Yates with rejection sampling
	 * per swap, ensuring unbiased index selection at every position.
	 */
	private void shuffleArrayPooled(char[] ar)
	{
		for (int i = ar.length - 1; i > 0; i--)
		{
			int range = i + 1;
			int limit = 256 - (256 % range);
			int byteVal;
			do {
				byteVal = getPoolByte() & 0xFF;
			} while (byteVal >= limit);
			int j = byteVal % range;
			char temp = ar[j];
			ar[j] = ar[i];
			ar[i] = temp;
		}
	}

	// ── Password balancing ───────────────────────────────────────────────────

	/**
	 * Ensures at least one character from every active charset class is present.
	 *
	 * Finds the class with the highest count (donor), replaces one of its
	 * characters with a freshly sampled unbiased character from a missing class.
	 * Repeats until all classes are represented, then shuffles.
	 */
	private void balancePassword(char[] password)
	{
		boolean changed = true;
		while(changed)
		{
			changed = false;

			// Find class with highest representation (donor)
			int maxIndex = -1;
			int maxCount = 0;
			for(int i = 0; i < charSetList.size(); ++i)
			{
				int count = Helpers.regexGetCountOf(password, "[" + Pattern.quote(charSetList.get(i)) + "]");
				if(count > maxCount)
				{
					maxCount = count;
					maxIndex = i;
				}
			}

			// Find any class with zero representation and substitute
			for(int i = 0; i < charSetList.size(); ++i)
			{
				int count = Helpers.regexGetCountOf(password, "[" + Pattern.quote(charSetList.get(i)) + "]");
				if(count == 0)
				{
					// Draw a fresh unbiased character from the missing class
					char[] missingSet = charSetList.get(i).toCharArray();
					Character replacement = null;
					while(replacement == null)
					{
						replacement = getCharUnbiased(missingSet, getPoolByte());
					}

					// Replace the first donor-class character
					String donorClass = charSetList.get(maxIndex);
					int replacementIndex = Helpers.indexOf(Pattern.compile("[" + Pattern.quote(donorClass) + "]"), CharBuffer.wrap(password));
					if(replacementIndex > -1) password[replacementIndex] = replacement;
					changed = true;
					break;
				}
			}
		}
		shuffleArrayPooled(password);
	}

	// ── Utility methods ──────────────────────────────────────────────────────

	public static char[] removeDuplicateChars(char[] input)
	{
		int noUniqueChars = input.length;
		for (int i = 0; i < noUniqueChars; i++)
		{
			for (int j = i+1; j < noUniqueChars; j++)
			{
				if(input[i] == input[j])
				{
					input[j] = input[noUniqueChars - 1];
					noUniqueChars--;
					j--;
				}
			}
		}

		char[] output = Arrays.copyOf(input, noUniqueChars);
		Arrays.fill(input, '\u0000');
		return output;
	}

	public static byte[] getSHA3Hash(byte[] data, int bits)
	{
		byte[] hash = new byte[bits / 8];
		SHA3Digest digester = new SHA3Digest(bits);
		digester.update(data, 0, data.length);
		digester.doFinal(hash, 0);
		return hash;
	}

    public static byte[] getSkeinHash(byte[] data, int outputSizeBits)
    {
    	byte[] hash = new byte[outputSizeBits / 8];
    	SkeinDigest digester = new SkeinDigest(SkeinDigest.SKEIN_1024, outputSizeBits);
    	digester.update(data, 0, data.length);
    	digester.doFinal(hash, 0);
    	return hash;
    }
}
