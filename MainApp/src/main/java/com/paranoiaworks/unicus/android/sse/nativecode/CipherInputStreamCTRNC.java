package com.paranoiaworks.unicus.android.sse.nativecode;

import com.paranoiaworks.unicus.android.sse.misc.CounterCTR;
import com.paranoiaworks.unicus.android.sse.misc.PWCipherInputStream;
import com.paranoiaworks.unicus.android.sse.misc.WithMAC;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CyclicBarrier;

import ove.crypto.digest.Blake2b;

/**
 * Cipher InputStream for CTR mode - Native Code
 * 
 * @author Paranoia Works
 * @version 1.0.1
 */
public class CipherInputStreamCTRNC extends PWCipherInputStream implements WithMAC {

	private EncryptorNC encryptorNC;
	private CounterCTR ctrCounter = null;
	private int blockSize = -1;
	
	private Blake2b blake2bMac = null;
	
	private CyclicBarrier barrier = new CyclicBarrier(2);
	
	public CipherInputStreamCTRNC(final InputStream in, byte[] nonce, byte[] key, byte[] macKey, int algorithmCode) {
        super(in, nonce, key, macKey, algorithmCode);
        this.encryptorNC = new EncryptorNC();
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
    	if(b.length % blockSize != 0) throw new IOException("Bad data size CISNC");
    	
    	boolean ok = false;
    	final int r = in.read(b, off, len);
    	final int length = b.length;
    	
    	final byte[] copyForMac = getByteArrayCopy(b);
    	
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
    	
		ok = encryptorNC.decryptByteArrayCTR(ctrCounter.getCounter(), key, b, algorithmCode);

		try {
			barrier.await();
		} catch (Exception e) {
			throw new IOException("canceled");
		}	
		
		barrier.reset();
    	
    	if(!ok) throw new IOException("Unexpected Error CISNC");
    	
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
