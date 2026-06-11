package com.paranoiaworks.unicus.android.sse.misc;

import com.paranoiaworks.unicus.android.sse.config.DynamicConfig;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.InvalidParameterException;
import java.util.concurrent.CyclicBarrier;

import sse.org.bouncycastle.crypto.digests.Blake3Digest;
import sse.org.bouncycastle.crypto.params.Blake3Parameters;

/**
 * Cipher OuputStream for CTR mode - Platform Independent
 * 
 * @author Paranoia Works
 * @version 1.0.1
 */
public class CipherOutputStreamCTRPIV4 extends PWCipherOutputStream implements WithMAC {

	private EncryptorPI encryptorPI;

	final int BUFFER_SIZE_BASE = 1048576;
	private int blocksInBuffer[];
	private ByteBuffer writeBuffer = null;
	private int bufferedBytesCounter = 0;
	private CounterCTR ctrCounters[] = null;
	private Encryptor.AlgorithmBean algorithmBean = null;
	private int parallelization;
	private int bufferSize;
	
	private Blake3Digest blake3Mac = null;
	
	private CyclicBarrier barrier = new CyclicBarrier(2);
	private byte[] macTempData = null;
	
	public CipherOutputStreamCTRPIV4(final OutputStream out, byte[] nonce, byte[] key, byte[] macKey, Encryptor.AlgorithmBean algorithmBean) {
        super(out, nonce, key, macKey, algorithmBean.getInnerCode());
		this.parallelization = DynamicConfig.getCTRParallelizationPI();
		this.encryptorPI = new EncryptorPI(parallelization);
		this.algorithmBean = algorithmBean;
		this.bufferSize = BUFFER_SIZE_BASE * parallelization;
        writeBuffer = ByteBuffer.allocate(bufferSize);
		blake3Mac = new Blake3Digest();
		blake3Mac.init(Blake3Parameters.key(macKey));
        addToMAC(nonce);

		if(algorithmBean.getNestedAlgs() == null) {
			ctrCounters = new CounterCTR[1];
			ctrCounters[0] = new CounterCTR(nonce);
			blocksInBuffer = new int[1];
			blocksInBuffer[0] = bufferSize / nonce.length;
		}
		else {
			ctrCounters = new CounterCTR[algorithmBean.getNestedAlgs().length];
			blocksInBuffer = new int[algorithmBean.getNestedAlgs().length];
			int nonceOffset = 0;
			for(int i = 0; i < ctrCounters.length; ++i) {
				int[] nonceSplit = algorithmBean.getNonceSplit();
				int nonceLength = nonceSplit[i];
				byte[] nonceTemp = Helpers.getSubarray(nonce, nonceOffset, nonceLength);
				ctrCounters[i] = new CounterCTR(nonceTemp);
				blocksInBuffer[i] = bufferSize / nonceTemp.length;
				nonceOffset += nonceLength;
			}
		}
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
    		
    		byte[] output = encryptorPI.encryptByteArrayCTR(ctrCounters, key, algorithmBean.getKeySplit(), writeBufferData,
					algorithmBean.getNestedAlgs() == null ? new int[] {algorithmBean.getInnerCode()} : algorithmBean.getNestedAlgs());
    		
    		out.write(output, 0, bufferSize);
    		
    		if(macTempData != null) {
    			try {
					barrier.await();
				} catch (Exception e) {
					throw new IOException("canceled");
				} 
    		}
    		
    		barrier.reset();
    		
    		macTempData = getByteArrayCopy(output);    		 		
    		
    		writeBuffer.clear();

			for(int i = 0; i < ctrCounters.length; ++i) ctrCounters[i].add(blocksInBuffer[i]);
    		
    		int consumedIntoBuffer = getBufferFreeSpace();   // bytes the just-flushed buffer took from this call
    		bufferedBytesCounter = 0;
    		int remainderLen = len - consumedIntoBuffer;
    		// Re-enter write() for any remainder that didn't fit in the just-flushed buffer, so a single
    		// write larger than ~2*bufferSize (e.g. a high zstd level finish() tail) is chunked instead of
    		// overflowing writeBuffer (was: put the whole remainder -> BufferOverflowException).
    		if(remainderLen > 0) write(b, off + consumedIntoBuffer, remainderLen);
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
    	
    	byte[] output = encryptorPI.encryptByteArrayCTR(ctrCounters, key, algorithmBean.getKeySplit(), data,
				algorithmBean.getNestedAlgs() == null ? new int[] {algorithmBean.getInnerCode()} : algorithmBean.getNestedAlgs());
    	out.write(output, 0, data.length);
    	addToMAC(output);
    	
		flush();
		encryptorPI.shutDownThreadExecutor();
    }
    
	public void addToMAC(final byte[] data)
	{
		blake3Mac.update(data, 0, data.length);
	}
	
	public byte[] getMAC()
	{
		byte[] mac = new byte[32];
		blake3Mac.doFinal(mac, 0);
		
		return mac;
	}
    
    private void countBufferedBytes(long count) {
        if (count > 0) {
        	bufferedBytesCounter += count;
        }
    }
    
    protected int getBufferFreeSpace(){
    	return bufferSize - bufferedBytesCounter;
    }
    
	private static byte[] getByteArrayCopy(byte[] data)
	{
		byte[] dataCopy = new byte[data.length];
		System.arraycopy(data, 0, dataCopy, 0, data.length);
		return dataCopy;
	}
}
