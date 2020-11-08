package com.paranoiaworks.unicus.android.sse.nativecode;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.InvalidParameterException;
import java.util.concurrent.CyclicBarrier;

import com.paranoiaworks.unicus.android.sse.misc.CounterCTR;
import com.paranoiaworks.unicus.android.sse.misc.PWCipherOutputStream;
import com.paranoiaworks.unicus.android.sse.misc.WithMAC;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import ove.crypto.digest.Blake2b;

/**
 * Cipher OuputStream for CTR mode - Native Code
 * 
 * @author Paranoia Works
 * @version 1.0.0
 */
public class CipherOutputStreamCTRNC extends PWCipherOutputStream implements WithMAC {	

	private EncryptorNC encryptorNC;
	
	final int BUFFER_SIZE = 524288;
	private int blocksInBuffer = -1;
	private ByteBuffer writeBuffer = null;
	private int bufferedBytesCounter = 0;
	private CounterCTR ctrCounter = null;
	
	private Blake2b blake2bMac = null;
	
	private CyclicBarrier barrier = new CyclicBarrier(2);
	private byte[] macTempData = null;
	
	public CipherOutputStreamCTRNC(final OutputStream out, byte[] nonce, byte[] key, byte[] macKey, int algorithmCode) {
        super(out, nonce, key, macKey, algorithmCode);
        this.encryptorNC = new EncryptorNC();
        writeBuffer = ByteBuffer.allocate(BUFFER_SIZE);
        ctrCounter = new CounterCTR(nonce);
        blocksInBuffer = BUFFER_SIZE / nonce.length;
        blake2bMac = Blake2b.Mac.newInstance(macKey, 32);
        addToMAC(nonce);
    }
	
	@Override
	public void write(int b) throws IOException {
		byte [] singleByte = {(byte) b};
		write(singleByte, 0, 1);
	}
	
	@Override
	public void write(byte[] b) throws IOException {
		write(b, 0, b.length);
	}
	
    @Override
	public void write(byte[] b, int off, int len) throws IOException {
    	if(len < 1) return;
    	
    	if(getBufferFreeSpace() <= len) // write to stream
    	{
    		writeBuffer.put(b, off, getBufferFreeSpace());
    		
    		byte[] writeBufferData = writeBuffer.array();		
    		
    		if(macTempData != null) {
	    		new Thread (new Runnable() 
				{
					public void run() 
					{
						addToMAC(macTempData);
		    			try {
							barrier.await();
						} catch (Exception e) {
							e.printStackTrace();
						} 
					}
				}).start();
			}
    		
    		boolean ok = encryptorNC.encryptByteArrayCTR(ctrCounter.getCounter(), key, writeBufferData, algorithmCode);
    		
    		if(!ok) throw new IOException("Unexpected Error COSNC");
    		out.write(writeBufferData, 0, BUFFER_SIZE);
    		
    		if(macTempData != null) {
    			try {
					barrier.await();
				} catch (Exception e) {
					throw new IOException("canceled");
				} 
    		}
    		
    		barrier.reset();
    		
    		macTempData = getByteArrayCopy(writeBufferData);    		 		
    		
    		writeBuffer.clear();
    		
    		ctrCounter.add(blocksInBuffer);
    		
    		if(len - getBufferFreeSpace() != 0) {
	    		writeBuffer.put(Helpers.getSubarray(b, off + getBufferFreeSpace(), len - getBufferFreeSpace()));
	    		bufferedBytesCounter = len - getBufferFreeSpace();
    		} else {
    			bufferedBytesCounter = 0;
    		}
    	}
    	else // put data to buffer
    	{
    		writeBuffer.put(b, off, len);
    		countBufferedBytes(len);
    	} 
    }
    
    public void doFinal() throws IOException, InvalidParameterException
    {  	
    	if(macTempData != null) {
    		addToMAC(macTempData);
    	}
    	
    	byte[] data = Helpers.getSubarray(writeBuffer.array(), 0, bufferedBytesCounter);
    	
    	boolean ok  = encryptorNC.encryptByteArrayCTR(ctrCounter.getCounter(), key, data, algorithmCode);
    	if(!ok) throw new InvalidParameterException("Unexpected Error COSNC LB");
    	out.write(data, 0, data.length);
    	addToMAC(data);
    	
		flush();
    }
    
	public void addToMAC(final byte[] data)
	{
		blake2bMac.update(data, 0, data.length);
	}
	
	public byte[] getMAC()
	{
		byte[] mac = blake2bMac.digest();
		
		return mac;
	}
    
    private void countBufferedBytes(long count) {
        if (count > 0) {
        	bufferedBytesCounter += count;
        }
    }
    
    protected int getBufferFreeSpace(){
    	return BUFFER_SIZE - bufferedBytesCounter;
    }
    
	private static byte[] getByteArrayCopy(byte[] data)
	{
		byte[] dataCopy = new byte[data.length];
		System.arraycopy(data, 0, dataCopy, 0, data.length);
		return dataCopy;
	}
}
