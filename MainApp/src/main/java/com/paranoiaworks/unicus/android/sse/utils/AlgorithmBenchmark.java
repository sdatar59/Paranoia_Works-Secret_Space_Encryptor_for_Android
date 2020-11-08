package com.paranoiaworks.unicus.android.sse.utils;

import java.security.GeneralSecurityException;
import java.util.Random;

import android.os.Handler;
import android.os.Message;

import com.paranoiaworks.unicus.android.sse.nativecode.EncryptorNC;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor.AlgorithmBean;

/**
 * Simple Benchmark for comparing algorithms speed
 * note: Small Chunks (firstTestEnc) - more Garbage Collector interventions
 * 
 * @author Paranoia Works
 * @version 1.1.2
 */
public class AlgorithmBenchmark {
	
	public final static int BENCHMARK_SHOW_DIALOG = -10001;
	public final static int BENCHMARK_COMPLETED = -10002;
	public static final int BENCHMARK_APPEND_TEXT = -10003;
	public static final int BENCHMARK_APPEND_TEXT_RESOURCE = -10004;
	public static final int BENCHMARK_FLUSH_BUFFER = -10005;
	
	public static final int NATIVE_CODE_OFFSET = 100;
	
	private final int FIRST_TEST_ITERATIONS = 20;
	private final int SECOND_TEST_ITERATIONS = 2;
	
	private final int FIRST_TEST_FILE_SIZE = 15360;
	private final int SECOND_TEST_FILE_SIZE = 1048576;
	
	private AlgorithmBean ab;
	private Encryptor encryptor;
	private EncryptorNC encryptorNC;
	private Handler handler;
	private int multiplicatorFirst = 1;
	private int multiplicatorSecond = 1;
	private boolean nativeCode = false;
	private byte[] iv;
	private byte[] key;
	
	private byte[] resultEnc = null;
	
	private long overAllScore = 0;
	
	private long firstTestEnc = -1;
	private long secondTestEnc = -1;
	
	private double firstTestEncRes;
	private double secondTestEncRes;
	
	public AlgorithmBenchmark(int algorithmCode)
	{
		this(algorithmCode, null);
	}
	
	public AlgorithmBenchmark(int algorithmCode, Handler handler)
	{
		try {
			if(algorithmCode >= NATIVE_CODE_OFFSET) { // native code
				this.encryptor = new Encryptor("AlgorithmBenchmarkPassword".toCharArray(), algorithmCode - NATIVE_CODE_OFFSET);
				this.ab = encryptor.getAvailableAlgorithms().get(algorithmCode - NATIVE_CODE_OFFSET);
				this.encryptorNC = new EncryptorNC();
				this.nativeCode = true;
				this.iv = getPseudoRandomBytes(ab.getBlockSize() / 8);
				this.key = getPseudoRandomBytes(ab.getKeySize() / 8);
			}
			else {
				this.encryptor = new Encryptor("AlgorithmBenchmarkPassword".toCharArray(), algorithmCode);
			}
			
			this.handler = handler;
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	public void startBenchmark()
	{
		try {
			go();
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	private synchronized void go() throws InterruptedException
	{
		HowLong.start_reset();
		if(handler != null)
		{
			handler.sendMessage(Message.obtain(handler, BENCHMARK_SHOW_DIALOG));
			appentText("<u><b>");
			appentText("ou_benchmark_benchmark" , true);
			appentText(": " + encryptor.getEncryptAlgorithmComment());
			if(nativeCode) {
				appentText(" ");
				appentText("ou_benchmark_nc", true);
			}
			appentText("</b></u><br/>...<br/>");
		}
		
		appentText("common_initialization_text", true);appentText(": "); flushBuffer();
		byte[] initBytesFirstTest = getPseudoRandomBytes(FIRST_TEST_FILE_SIZE);
		byte[] initBytesSecondTest = getPseudoRandomBytes(SECOND_TEST_FILE_SIZE);
		
		Thread.sleep(300);
		while(true)
		{
			HowLong.start_reset();
			resultEnc = initBytesFirstTest;
			for(int i = 0; i < FIRST_TEST_ITERATIONS * multiplicatorFirst; ++i)
			{
				resultEnc = encryptor.encrypt(resultEnc, false);
			}
			if(HowLong.getDuration() > 2000) {
				if(HowLong.getDuration() < 4000) multiplicatorFirst *= 2;
				break;
			}
			multiplicatorFirst *= 3;
		}
		while(true)
        {
    		HowLong.start_reset();
    		resultEnc = initBytesSecondTest;
    		for(int i = 0; i < SECOND_TEST_ITERATIONS * multiplicatorSecond; ++i)
    		{
    			resultEnc = encryptor.encrypt(resultEnc, false);
    		}
    		if(HowLong.getDuration() > 2500) {
				if(HowLong.getDuration() < 5000) multiplicatorSecond *= 2;
    			break;
			}
			multiplicatorSecond *= 3;
        }
        appentText("<b>OK</b><br/>"); flushBuffer();
		
        // Start Small chunks
        appentText("ou_benchmark_smallChunks", true); appentText(": "); flushBuffer();
        Thread.sleep(500);
		HowLong.start_reset();
		resultEnc = initBytesFirstTest;
		for(int i = 0; i < FIRST_TEST_ITERATIONS * multiplicatorFirst; ++i)
		{
			if(nativeCode)
				resultEnc = encryptorNC.encryptByteArrayWithPadding(iv, key, resultEnc, ab.getInnerCode());
			else
				resultEnc = encryptor.encrypt(resultEnc, false);
		}
		firstTestEnc = HowLong.getDuration();
		timeToSpeed();
		appentText("<b>" + numSpeedToString(firstTestEncRes) + "</b><br/>"); flushBuffer();

		// Start large chunks
		appentText("ou_benchmark_largeChunks", true); appentText(": "); flushBuffer();
		Thread.sleep(500);
		HowLong.start_reset();
		resultEnc = initBytesSecondTest;
		for(int i = 0; i < SECOND_TEST_ITERATIONS * multiplicatorSecond; ++i)
		{
			if(nativeCode)
				resultEnc = encryptorNC.encryptByteArrayWithPadding(iv, key, resultEnc, ab.getInnerCode());
			else
				resultEnc = encryptor.encrypt(resultEnc, false);
		}
		secondTestEnc = HowLong.getDuration();

		timeToSpeed();
		appentText("<b>" + numSpeedToString(secondTestEncRes) + "</b><br/>"); flushBuffer();
		appentText("...<br/><b>");
		appentText("ou_benchmark_overallScore_text", true);
		appentText(": " + overAllScore);
		appentText(" ");
		appentText("ou_benchmark_points_text", true);
		appentText("</b><<br/>");
		appentText("ou_benchmark_io_notincluded", true);
		appentText("<br/>"); flushBuffer();

		if(handler != null)
			handler.sendMessage(Message.obtain(handler, BENCHMARK_COMPLETED));
	}
	
	private byte[] getPseudoRandomBytes(int size)
	{
		byte[] bytes = new byte[size];
		Random rand = new Random(0);
		rand.nextBytes(bytes);
		return bytes;
	}
	
	private void timeToSpeed()
	{
		if(firstTestEnc > -1) firstTestEncRes = ((1.0 * FIRST_TEST_FILE_SIZE * FIRST_TEST_ITERATIONS * multiplicatorFirst) / firstTestEnc * 1000);
		if(secondTestEnc > -1) secondTestEncRes = ((1.0 * SECOND_TEST_FILE_SIZE * SECOND_TEST_ITERATIONS * multiplicatorSecond) / secondTestEnc * 1000);
		overAllScore = (long)((firstTestEncRes + secondTestEncRes ) / 2 / 1024);
	}
	
	private void appentText(String text)
	{
		appentText(text, false);
	}
	
	private void appentText(String text, boolean fromRes)
	{
		if(handler != null) 
		{
			if(fromRes)handler.sendMessage(Message.obtain(handler, BENCHMARK_APPEND_TEXT_RESOURCE , text));
			else handler.sendMessage(Message.obtain(handler, BENCHMARK_APPEND_TEXT , text));
		}		
	}
	
	private void flushBuffer()
	{
		if(handler != null)handler.sendMessage(Message.obtain(handler, BENCHMARK_FLUSH_BUFFER)); 
	}
	
	private String numSpeedToString(double speed)
	{
		return Helpers.getFormatedFileSize((long)speed) + "/s";	
	}
}
