package com.paranoiaworks.unicus.android.sse.misc;

import com.paranoiaworks.unicus.android.sse.utils.CipherProvider;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CyclicBarrier;

import ove.crypto.digest.Blake2b;
import sse.org.bouncycastle.crypto.BufferedBlockCipher;

/**
 * Cipher InputStream for CTR mode - Platform Independent
 * 
 * @author Paranoia Works
 * @version 1.0.1
 */
public class CipherInputStreamCTRPI extends PWCipherInputStream implements WithMAC {

	private CounterCTR ctrCounter = null;
	private int blockSize = -1;
	
	private Blake2b blake2bMac = null;
	
	private CyclicBarrier barrier = new CyclicBarrier(2);
	
	public CipherInputStreamCTRPI(final InputStream in, byte[] nonce, byte[] key, byte[] macKey, int algorithmCode) {
        super(in, nonce, key, macKey, algorithmCode);
        ctrCounter = new CounterCTR(nonce);
        blockSize = nonce.length;
        blake2bMac = Blake2b.Mac.newInstance(macKey, 32);
        addToMAC(nonce);
    }
	
    @Override
    public int read(byte[] b) throws IOException {
        return read(b, 0, b.length);
    }
    
    @Override
    public int read(byte[] b, int off, int len) throws IOException
    {
    	if(b.length % blockSize != 0) throw new IOException("Bad data size CISPI");
    	
    	byte[] inputBuffer = new byte[b.length];
    	final int r = in.read(inputBuffer, off, len);
    	final int length = b.length;
    	
    	final byte[] copyForMac = getByteArrayCopy(inputBuffer);
    	
		new Thread (new Runnable() 
		{
			public void run() 
			{
				if(length == r) {
		    		addToMAC(copyForMac);
		    	}
		    	else if(r > 0) {
		    		addToMAC(Helpers.getSubarray(copyForMac, 0, r));
		    	}
    			try {
					barrier.await();
				} catch (Exception e) {
					e.printStackTrace();
				} 
			}
		}).start();
    	
    	BufferedBlockCipher cipher = CipherProvider.getCTRCipherBuffered(false, ctrCounter.getCounter(), key, algorithmCode);
    	
    	int bytesProcessed = cipher.processBytes(inputBuffer, 0, inputBuffer.length, b, 0);
    	try {
			cipher.doFinal(b, bytesProcessed);
		} catch (Exception e) {
			throw new IOException("DoFinal Failed CISPI");
		}
    	
		try {
			barrier.await();
		} catch (Exception e) {
			throw new IOException("canceled");
		}	
		
		barrier.reset();
    	
		ctrCounter.add(length / blockSize);

        return r;
    }
    
	public void addToMAC(final byte[] data)
	{
		blake2bMac.update(data, 0, data.length);
	}
	
	public byte[] getMAC()
	{
		readRestOfFile();
		byte[] mac = blake2bMac.digest();
		
		return mac;
	}
	
	private void readRestOfFile()
	{
		byte[] readBuffer = new byte[131072]; 
		int bytesIn = 0; 
		
		try {
			while((bytesIn = in.read(readBuffer)) != -1) 
			{        	
				addToMAC(getSubarray(readBuffer, 0, bytesIn));
			}

		} catch (IOException e) {
			e.printStackTrace();
		} 
	}
	
	private static byte[] getSubarray(byte[] array, int offset, int length) 
	{
		byte[] result = new byte[length];
		System.arraycopy(array, offset, result, 0, length);
		return result;
	}
	
	private static byte[] getByteArrayCopy(byte[] data)
	{
		byte[] dataCopy = new byte[data.length];
		System.arraycopy(data, 0, dataCopy, 0, data.length);
		return dataCopy;
	}
	
}
