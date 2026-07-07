package com.paranoiaworks.unicus.android.sse.utils;

import com.paranoiaworks.unicus.android.sse.misc.ExtendedEntropyProvider;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import sse.org.bouncycastle.crypto.digests.SHA3Digest;
import sse.org.bouncycastle.crypto.digests.SHAKEDigest;
import sse.org.bouncycastle.crypto.digests.SkeinDigest;
import sse.org.bouncycastle.crypto.prng.ThreadedSeedGenerator;

/**
 * Password Generator
 *
 * Randomness: every pool byte is the XOR of two independent streams -
 * (A) the platform CSPRNG (self-seeded by the OS, never re-seeded, so its
 * built-in seeding stays intact on every provider) and (B) a SHAKE-256 XOF
 * squeezed from a SHA3-512 accumulator over independent sources
 * (ThreadedSeedGenerator thread-timing jitter, system state, OS seed bytes,
 * caller-collected sensor entropy). The output is at least as unpredictable
 * as the stronger of the two streams.
 *
 * Uniformity: characters are chosen by rejection sampling (no modulo bias),
 * and the at-least-one-of-each-class guarantee is achieved by whole-password
 * rejection sampling - i.e. uniformly over the exact set of allowed passwords.
 *
 * @author Paranoia Works
 */
public class PasswordGenerator {

	private char[] charSet;
	private byte[] externalEntropy;
	private boolean customCharSet = false;

	// Dual-stream pool: platform CSPRNG (A) XOR SHAKE-256 (B)
	private SecureRandom poolRandomA;
	private SHAKEDigest poolStreamB;
	private byte[] poolBuffer;
	private byte[] poolMask;
	private int poolIndex;
	private static final int POOL_BUFFER_SIZE = 256;

	/** Whole-password rejection attempts before falling back to repair balancing. */
	private static final int UNIFORM_ATTEMPTS_MAX = 2000;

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

		char[] password = new char[length];
		boolean classesRequired = !customCharSet && charSetList.size() > 1 && length >= charSetList.size();

		// Whole-password rejection sampling: uniform over the exact set of
		// passwords containing at least one character of every active class.
		boolean satisfied = false;
		for(int attempt = 0; attempt < (classesRequired ? UNIFORM_ATTEMPTS_MAX : 1); ++attempt)
		{
			fillPasswordUnbiased(password);
			if(!classesRequired || allClassesPresent(password)) {
				satisfied = true;
				break;
			}
		}

		// Fallback for pathological settings only (practically unreachable with
		// the dialog's 4..99 length range): repair by substitution + shuffle.
		if(!satisfied)
		{
			repairMissingClasses(password);
			shuffleArrayPooled(password);
		}

		// Wipe pool state
		if(poolBuffer != null) Arrays.fill(poolBuffer, (byte) 0);
		if(poolMask != null) Arrays.fill(poolMask, (byte) 0);
		poolRandomA = null;
		if(poolStreamB != null) poolStreamB.reset();
		poolStreamB = null;

		return password;
	}

	// ── Pool-based entropy delivery ──────────────────────────────────────────

	/**
	 * Initializes the dual-stream entropy pool.
	 * Stream A: platform CSPRNG, self-seeded by the OS and never re-seeded
	 * (setSeed semantics are provider-dependent and could otherwise narrow
	 * the state to the supplied seed on some providers).
	 * Stream B: SHAKE-256 squeezed from SHA3-512-mixed independent sources:
	 * ThreadedSeedGenerator + system state + OS seed bytes + external entropy.
	 */
	private void initEntropyPool(int passwordLength)
	{
		int seedLength = Math.max(passwordLength, 64) * 2;
		ThreadedSeedGenerator tsg = new ThreadedSeedGenerator();

		SHA3Digest accumulator = new SHA3Digest(512);
		absorb(accumulator, tsg.generateSeed(seedLength, true));
		absorb(accumulator, ExtendedEntropyProvider.getSystemStateDataDigested());
		absorb(accumulator, SecureRandom.getSeed(32));
		absorb(accumulator, longToBytes(System.nanoTime()));
		if(externalEntropy != null) absorb(accumulator, externalEntropy);

		byte[] seed = new byte[64];
		accumulator.doFinal(seed, 0);

		poolRandomA = new SecureRandom();
		poolStreamB = new SHAKEDigest(256);
		poolStreamB.update(seed, 0, seed.length);
		Arrays.fill(seed, (byte) 0);

		// Pre-fill buffer
		poolBuffer = new byte[POOL_BUFFER_SIZE];
		poolMask = new byte[POOL_BUFFER_SIZE];
		refillPool();
	}

	private void refillPool()
	{
		poolRandomA.nextBytes(poolBuffer);
		poolStreamB.doOutput(poolMask, 0, poolMask.length);
		for(int i = 0; i < poolBuffer.length; ++i) poolBuffer[i] ^= poolMask[i];
		poolIndex = 0;
	}

	/** Returns the next A-XOR-B pool byte, refilling when exhausted. */
	private byte getPoolByte()
	{
		if(poolIndex >= poolBuffer.length) refillPool();
		return poolBuffer[poolIndex++];
	}

	// ── Rejection-sampling character selection ───────────────────────────────

	/** Fills the array with unbiased uniform draws from the charset. */
	private void fillPasswordUnbiased(char[] password)
	{
		for(int i = 0; i < password.length; ++i)
		{
			Character ch = null;
			while(ch == null)
			{
				ch = getCharUnbiased(charSet, getPoolByte());
			}
			password[i] = ch;
		}
	}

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

	// ── Character-class coverage ─────────────────────────────────────────────

	/** Occurrences of characters from each active class. */
	private int[] countByClass(char[] password)
	{
		int[] counts = new int[charSetList.size()];
		for(char c : password)
		{
			for(int i = 0; i < charSetList.size(); ++i)
			{
				if(charSetList.get(i).indexOf(c) >= 0) {
					counts[i]++;
					break;
				}
			}
		}
		return counts;
	}

	private boolean allClassesPresent(char[] password)
	{
		int[] counts = countByClass(password);
		for(int count : counts)
			if(count == 0) return false;
		return true;
	}

	/**
	 * Fallback only: replaces characters of the most represented class with
	 * fresh unbiased draws from missing classes until every class is present.
	 */
	private void repairMissingClasses(char[] password)
	{
		for(int guard = 0; guard < password.length * 4; ++guard)
		{
			int[] counts = countByClass(password);

			int missing = -1;
			for(int i = 0; i < counts.length; ++i)
				if(counts[i] == 0) { missing = i; break; }
			if(missing < 0) return;

			int donor = -1, maxCount = 1;
			for(int i = 0; i < counts.length; ++i)
				if(counts[i] > maxCount) { maxCount = counts[i]; donor = i; }
			if(donor < 0) return;

			String donorClass = charSetList.get(donor);
			char[] missingSet = charSetList.get(missing).toCharArray();
			for(int i = 0; i < password.length; ++i)
			{
				if(donorClass.indexOf(password[i]) >= 0)
				{
					Character replacement = null;
					while(replacement == null)
					{
						replacement = getCharUnbiased(missingSet, getPoolByte());
					}
					password[i] = replacement;
					break;
				}
			}
		}
	}

	// ── Utility methods ──────────────────────────────────────────────────────

	private static void absorb(SHA3Digest digest, byte[] data)
	{
		if(data == null) return;
		digest.update(data, 0, data.length);
	}

	private static byte[] longToBytes(long v)
	{
		byte[] out = new byte[8];
		for (int i = 7; i >= 0; i--) {
			out[i] = (byte)(v & 0xFF);
			v >>= 8;
		}
		return out;
	}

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
