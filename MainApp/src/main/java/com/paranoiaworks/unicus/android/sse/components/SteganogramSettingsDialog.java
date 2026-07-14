package com.paranoiaworks.unicus.android.sse.components;

import java.util.ArrayList;
import java.util.List;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.SeekBar.OnSeekBarChangeListener;
import android.widget.TextView;

import com.paranoiaworks.unicus.android.sse.CryptActivity;
import com.paranoiaworks.unicus.android.sse.R;
import com.paranoiaworks.unicus.android.sse.StaticApp;
import com.paranoiaworks.unicus.android.sse.dao.ActivityMessage;
import com.paranoiaworks.unicus.android.sse.misc.CryptFile;
import com.paranoiaworks.unicus.android.sse.misc.CryptFileWrapper;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

/** Steganogram Parameters Settings Dialog
 * 
 * @author Paranoia Works
 */ 
public class SteganogramSettingsDialog extends SecureDialog {
	
	private Activity context;
	private int carrierImageOriginalWidth = -1;
	private int carrierImageOriginalHeight = -1;
	private double carrierImageAspectRatio = -1;
	private int outputImageWidth = -1;
	private int outputImageHeight = -1;
	private boolean blockOnChangedListener = false;
	private int parentMessage = -1;
	
	private SeekBar qualitySB;
	private TextView qualityTV;
	private TextView memoryWarningTV;
	private Button cancelButton;
	private Button continueButton;
	private ImageView thumbnailIV;
	private EditText outputImageWidthET;
	private EditText outputImageHeightET;
	private EditText outputImagePercET;
	private LinearLayout memoryWarningontainer;
	private CryptFileWrapper carrierImage;

	// --- "Maximum embeddable size" live readout (ported from the PC SteganogramDetailEditor) ---
	private TextView capacityTV;
	private LinearLayout capacityContainer;
	private int stegoAlgorithm = -1;                 // <0 => capacity readout disabled
	private Encryptor stegoEncryptor;                // keyed encryptor used to size the payload
	private CryptFileWrapper payloadFile;            // FE: file being hidden (null for TE)
	private String payloadText;                      // TE: text being hidden (null for FE)
	private volatile int encryptedPayloadSize = -1;  // cached; -1 = unknown
	private volatile boolean payloadSizeComputed = false;
	private volatile String payloadCompressionMethod = null; // codec that produced encryptedPayloadSize (display only)
	private final Handler uiHandler = new Handler(Looper.getMainLooper());
	private Runnable pendingCapacityRunnable;
	private int capacityGen = 0;                      // guards against stale async results
	// Animated "working" indicator while the readout (re)computes: an hourglass tipped back and forth.
	private static final String[] CAPACITY_SPINNER_FRAMES = {"⏳", "⌛"}; // ⏳ ⌛
	private Runnable capacitySpinner;
	private int spinnerFrame = 0;


	public SteganogramSettingsDialog(View v, CryptFileWrapper carrierImage, int parentMessage) throws Exception
	{
		this(getActivityFromContext(v.getContext()), carrierImage, parentMessage);
	}

	public SteganogramSettingsDialog(Activity context, CryptFileWrapper carrierImage, int parentMessage) throws Exception
	{
		super(context, R.style.Dialog_CustomAlert); // dialog theme used by the app's other custom dialogs
		System.gc();
		this.context = context;
		this.carrierImage = carrierImage;
		this.parentMessage = parentMessage;
		this.init();
	}

	/** Full constructor with the live "maximum embeddable size" readout enabled.
	 *  Pass {@code payloadFile} (File Encryptor) or {@code payloadText} (Text Encryptor) — the other null —
	 *  together with the keyed {@code stegoEncryptor} so the dialog can size the payload and gate "Continue". */
	public SteganogramSettingsDialog(Activity context, CryptFileWrapper carrierImage, int parentMessage,
			int stegoAlgorithm, Encryptor stegoEncryptor, CryptFileWrapper payloadFile, String payloadText) throws Exception
	{
		super(context, R.style.Dialog_CustomAlert); // dialog theme used by the app's other custom dialogs
		System.gc();
		this.context = context;
		this.carrierImage = carrierImage;
		this.parentMessage = parentMessage;
		this.stegoAlgorithm = stegoAlgorithm;
		this.stegoEncryptor = stegoEncryptor;
		this.payloadFile = payloadFile;
		this.payloadText = payloadText;
		this.init();
	}
	
	private void init() throws Exception
	{		
		this.setContentView(R.layout.lc_steganogram_settings_dialog);
		this.setTitle(context.getResources().getString(R.string.common_steganogramParameters));
		this.setCancelable(false);
		this.setCanceledOnTouchOutside(false);
		
		qualitySB = (SeekBar)this.findViewById(R.id.SSD_qualitySB);
		qualityTV = (TextView)this.findViewById(R.id.SSD_qualityTV);
		memoryWarningTV = (TextView)this.findViewById(R.id.SSD_memoryWarningTV);
		thumbnailIV = (ImageView)this.findViewById(R.id.SSD_thumbnailIV);
		cancelButton = (Button)this.findViewById(R.id.SSD_cancelButton);
		continueButton = (Button)this.findViewById(R.id.SSD_continueButton);
		outputImageWidthET = (EditText)this.findViewById(R.id.SSD_outputImageWidth);
		outputImageHeightET = (EditText)this.findViewById(R.id.SSD_outputImageHeight);
		outputImagePercET = (EditText)this.findViewById(R.id.SSD_outputImagePerc);
		memoryWarningontainer = (LinearLayout)this.findViewById(R.id.SSD_memoryWarningContainer);
		capacityTV = (TextView)this.findViewById(R.id.SSD_capacityTV);
		capacityContainer = (LinearLayout)this.findViewById(R.id.SSD_capacityContainer);

		List<Integer> imageDimension = Helpers.getImageDimension(carrierImage);
		
		carrierImageOriginalWidth = imageDimension.get(0);
		carrierImageOriginalHeight = imageDimension.get(1);
		carrierImageAspectRatio = carrierImageOriginalWidth /(double)carrierImageOriginalHeight;
		
		int thumbnailSizeHeight = ((CryptActivity)context).dpToPx(150);
		Bitmap thumbnail = Helpers.getDownscaledBitmap(carrierImage, (int)(thumbnailSizeHeight * carrierImageAspectRatio), thumbnailSizeHeight);
		thumbnailIV.setImageBitmap(thumbnail);
		
		setInitialSizes();
		renderOutputSizes(true);

		if (stegoAlgorithm < 0) {
			capacityContainer.setVisibility(LinearLayout.GONE);
		} else {
			scheduleCapacityRecompute();
		}

		qualityTV.setText(context.getResources().getString(R.string.common_jpegQuality) + " (" + getJpegQuality() + ")");

		qualitySB.setOnSeekBarChangeListener(new OnSeekBarChangeListener(){
			@Override
			public void onProgressChanged(SeekBar arg0, int arg1, boolean arg2) {
				qualityTV.setText(context.getResources().getString(R.string.common_jpegQuality) + " (" + getJpegQuality() + ")");
			}

			@Override
			public void onStartTrackingTouch(SeekBar seekBar) {
			}

			@Override
			public void onStopTrackingTouch(SeekBar seekBar) {
				scheduleCapacityRecompute();
			}
		});
		
		outputImageWidthET.addTextChangedListener((new TextWatcher()
    	{
            public void  afterTextChanged (Editable s) {
            	if(blockOnChangedListener) return;
    			renderOutputSizes(false);
            }
            public void  beforeTextChanged (CharSequence s, int start, int count, int after) {

            }
            public void onTextChanged (CharSequence s, int start, int before, int count) {
            	if(blockOnChangedListener) return;
            	String temp = outputImageWidthET.getText().toString();
            	if(temp.trim().length() < 1) return;
            	outputImageWidth = Integer.parseInt(temp);
            	if(outputImageWidth > carrierImageOriginalWidth) setOutputSizesToMax();
    			outputImageHeight = (int)Math.round(outputImageWidth / carrierImageAspectRatio);
            }
    	}));
		
		outputImageHeightET.addTextChangedListener((new TextWatcher()
    	{
            public void  afterTextChanged (Editable s) {
            	if(blockOnChangedListener) return;
    			renderOutputSizes(false);
            }
            public void  beforeTextChanged (CharSequence s, int start, int count, int after) {

            }
            public void onTextChanged (CharSequence s, int start, int before, int count) {
            	if(blockOnChangedListener) return;
            	String temp = outputImageHeightET.getText().toString();
            	if(temp.trim().length() < 1) return;
            	outputImageHeight = Integer.parseInt(temp);
            	if(outputImageHeight > carrierImageOriginalHeight) setOutputSizesToMax();
    			outputImageWidth = (int)Math.round(outputImageHeight * carrierImageAspectRatio);
            }
    	}));
		
		outputImagePercET.addTextChangedListener((new TextWatcher()
    	{
            public void  afterTextChanged (Editable s) {
            	if(blockOnChangedListener) return;
    			renderOutputSizes(false);
            }
            public void  beforeTextChanged (CharSequence s, int start, int count, int after) {

            }
            public void onTextChanged (CharSequence s, int start, int before, int count) {
            	if(blockOnChangedListener) return;
            	String temp = outputImagePercET.getText().toString();
            	if(temp.trim().length() < 1) return;
            	int perc = Integer.parseInt(temp);
            	if(perc > 100) {
            		setOutputSizesToMax();
            		perc = 100;
            	}
            	outputImageWidth = (int)Math.round(carrierImageOriginalWidth * (perc / (double)100));
    			outputImageHeight = (int)Math.round(carrierImageOriginalHeight * (perc / (double)100));
            }
    	}));
		
		cancelButton.setOnClickListener(new android.view.View.OnClickListener() 
	    {
		    @Override
		    public void onClick(View v) 
		    {
		    	cancel();
		    }
	    });
		
		continueButton.setOnClickListener(new android.view.View.OnClickListener() 
	    {
		    @Override
		    public void onClick(View v) 
		    {
				CryptActivity ca = (CryptActivity)context;
				
				if(outputImageWidth < 1 || outputImageHeight < 1) {
					setInitialSizes();
					renderOutputSizes(true);
					return;
				}
				
				double scale = 1;
				if(carrierImageOriginalWidth > carrierImageOriginalHeight) 
					scale = outputImageWidth / (double)carrierImageOriginalWidth;
				else
					scale = outputImageHeight / (double)carrierImageOriginalHeight;
				
				List<Object> parameters = new ArrayList<Object>();
				parameters.add(carrierImage);
				parameters.add(scale);
				parameters.add(getJpegQuality());
				
        		ActivityMessage am = new ActivityMessage(parentMessage, null, parameters, null);
        		ca.setMessage(am);
				cancel();
				return;
		    }
	    });
		
		outputImageWidthET.setSelection(outputImageWidthET.getText().length());
	}
	
	private void setInitialSizes() {
		int longerSide = 1000;
		
		while(true) 
		{
			if(carrierImageOriginalWidth >= carrierImageOriginalHeight) {
				outputImageWidth = longerSide;
				if(outputImageWidth > carrierImageOriginalWidth) outputImageWidth = carrierImageOriginalWidth;
				outputImageHeight = (int)Math.round(outputImageWidth / carrierImageAspectRatio);
			}
			else {
				outputImageHeight = longerSide;
				if(outputImageHeight > carrierImageOriginalHeight) outputImageHeight = carrierImageOriginalHeight;
				outputImageWidth = (int)Math.round(outputImageHeight * carrierImageAspectRatio);
			}
			
			int memoryTest = (int)Math.round(outputImageHeight * outputImageWidth * 4 * 7.5);
			if(memoryTest > Helpers.getMaxFreeMemory()) 
				longerSide /= 2;
			else break;
		}
	}
	
	private void renderOutputSizes(boolean ignorefocus) {
		blockOnChangedListener = true;
		
		if(!outputImageWidthET.isFocused() || ignorefocus) outputImageWidthET.setText(Integer.toString(outputImageWidth));
		if(!outputImageHeightET.isFocused() || ignorefocus) outputImageHeightET.setText(Integer.toString(outputImageHeight));
		if(!outputImagePercET.isFocused() || ignorefocus) outputImagePercET.setText(Integer.toString((int)Math.round((outputImageWidth / (double)carrierImageOriginalWidth * 100))));
		
		boolean memoryWarning = false;
		boolean longProcessiogWarning = false;
		
		int memoryTest = (int)Math.round(outputImageHeight * outputImageWidth * 4 * 7.5);
		if(memoryTest > Helpers.getMaxFreeMemory()) memoryWarning = true;
		if(outputImageHeight * outputImageWidth > 3000000) longProcessiogWarning = true;
		
		StringBuffer warnings = new StringBuffer();
		
		if(memoryWarning) warnings.append("<font color='#FF0000'>" + context.getResources().getString(R.string.common_insufficientMemoryMaybe) + "</font><br/><br/>");
		if(longProcessiogWarning) warnings.append(context.getResources().getString(R.string.me_steganogramLongTimeWarning) + "<br/><br/>");
		warnings.append(context.getResources().getString(R.string.me_steganogramInsufficientMemoryWhatToDo));
		
		memoryWarningTV.setText(Html.fromHtml(warnings.toString()));
		
		if(memoryWarning || longProcessiogWarning)
			memoryWarningontainer.setVisibility(LinearLayout.VISIBLE);
		else
			memoryWarningontainer.setVisibility(LinearLayout.GONE);

		blockOnChangedListener = false;

		scheduleCapacityRecompute();
	}
	
	private void setOutputSizesToMax() {
		blockOnChangedListener = true; 
		outputImageWidth = carrierImageOriginalWidth;
		outputImageHeight = carrierImageOriginalHeight;
		outputImageWidthET.setText(Integer.toString(outputImageWidth));
		outputImageHeightET.setText(Integer.toString(outputImageHeight));
		outputImagePercET.setText(Integer.toString((int)Math.round((outputImageWidth / (double)carrierImageOriginalWidth * 100))));
		blockOnChangedListener = false;
	}
	
	private int getJpegQuality()
	{
		return qualitySB.getProgress() + 50;
	}

	// ---- "Maximum embeddable size" live readout (ported from PC SteganogramDetailEditor) ----------

	/** Debounced trigger: recompute the readout shortly after the user stops changing quality/dimensions. */
	private void scheduleCapacityRecompute() {
		if (stegoAlgorithm < 0 || capacityTV == null) return;
		if (pendingCapacityRunnable != null) uiHandler.removeCallbacks(pendingCapacityRunnable);
		final int gen = ++capacityGen;
		capacityTV.setTextColor(0xFF888888);
		startCapacitySpinner(context.getResources().getString(R.string.ssd_capacityLabel));
		if (continueButton != null) continueButton.setEnabled(true); // don't trap the user while (re)computing
		pendingCapacityRunnable = new Runnable() {
			public void run() { runCapacityComputation(gen); }
		};
		uiHandler.postDelayed(pendingCapacityRunnable, 350);
	}

	/** Start tipping the hourglass (⏳ ⌛) next to the label to signal that the readout is being computed. */
	private void startCapacitySpinner(final String label) {
		stopCapacitySpinner();
		spinnerFrame = 0;
		capacitySpinner = new Runnable() {
			public void run() {
				capacityTV.setText(label + ": " + CAPACITY_SPINNER_FRAMES[spinnerFrame % CAPACITY_SPINNER_FRAMES.length]);
				spinnerFrame++;
				uiHandler.postDelayed(this, 450);
			}
		};
		uiHandler.post(capacitySpinner);
	}

	/** Stop the hourglass animation (called when the result arrives or the dialog goes away). */
	private void stopCapacitySpinner() {
		if (capacitySpinner != null) {
			uiHandler.removeCallbacks(capacitySpinner);
			capacitySpinner = null;
		}
	}

	/** Snapshot inputs on the UI thread, then probe capacity (and, once, the payload size) off-thread. */
	private void runCapacityComputation(final int gen) {
		if (outputImageWidth < 1 || outputImageHeight < 1) return;
		final double scale;
		if (carrierImageOriginalWidth > carrierImageOriginalHeight)
			scale = outputImageWidth / (double) carrierImageOriginalWidth;
		else
			scale = outputImageHeight / (double) carrierImageOriginalHeight;
		final int quality = getJpegQuality();

		new Thread(new Runnable() {
			public void run() {
				int capacity;
				try {
					capacity = Encryptor.probeSteganogramCapacity(carrierImage, scale, quality, stegoAlgorithm);
				} catch (Throwable t) {
					capacity = -2; // probe failed (e.g. OOM / unreadable) -> show dash
				}

				if (!payloadSizeComputed) {
					try {
						if (stegoEncryptor != null && payloadFile != null)
							encryptedPayloadSize = stegoEncryptor.getEncryptedSteganogramPayloadSize(null, payloadFile.getName(), readAllBytes(payloadFile));
						else if (stegoEncryptor != null && payloadText != null)
							encryptedPayloadSize = stegoEncryptor.getEncryptedSteganogramPayloadSize(payloadText, null, null);
						payloadCompressionMethod = Encryptor.lastTextCompressionMethod; // winner, captured right after sizing
					} catch (Throwable t) {
						encryptedPayloadSize = -1;
						payloadCompressionMethod = null;
					}
					payloadSizeComputed = true;
				}

				final int fCapacity = capacity;
				final int fPayload = encryptedPayloadSize;
				uiHandler.post(new Runnable() {
					public void run() {
						if (gen != capacityGen) return; // a newer request superseded this one
						updateCapacityReadout(fCapacity, fPayload);
					}
				});
			}
		}).start();
	}

	/** Render the readout and gate "Continue": green when the data fits, red (and disabled) when it does not. */
	private void updateCapacityReadout(int capacityBytes, int payloadBytes) {
		stopCapacitySpinner();
		String label = context.getResources().getString(R.string.ssd_capacityLabel);

		if (capacityBytes == -2) { // probe failed
			capacityTV.setTextColor(0xFF888888);
			capacityTV.setText(label + ": —");
			continueButton.setEnabled(true);
			return;
		}

		String capStr = Helpers.bidiWrap(humanReadableSize(capacityBytes));

		if (payloadBytes < 0) { // payload size unknown -> show capacity only, do not gate
			capacityTV.setTextColor(0xFF888888);
			capacityTV.setText(Html.fromHtml(label + ": <b>" + capStr + "</b>"));
			continueButton.setEnabled(true);
			return;
		}

		boolean fits = payloadBytes <= capacityBytes;
		String dataLabel = context.getResources().getString(R.string.ssd_capacityDataLabel);
		String payStr = humanReadableSize(payloadBytes);
		// Show the winning compression method beside the payload size (for Auto, the smallest of LZMA/Kanzi).
		String m = payloadCompressionMethod;
		if (Encryptor.METHOD_LZMA.equals(m) || Encryptor.METHOD_KANZI.equals(m)) payStr += " (" + m + ")";
		payStr = Helpers.bidiWrap(payStr);
		StringBuilder sb = new StringBuilder();
		sb.append(label).append(": <b>").append(capStr).append("</b>");
		sb.append("&#160;&#8226;&#160;").append(dataLabel).append(": ").append(payStr);
		if (!fits) sb.append(" (").append(context.getResources().getString(R.string.ssd_capacityTooLarge)).append(")");

		capacityTV.setTextColor(fits ? 0xFF2E7D32 : 0xFFD32F2F);
		capacityTV.setText(Html.fromHtml(sb.toString()));
		continueButton.setEnabled(fits);
	}

	private static byte[] readAllBytes(CryptFileWrapper file) throws Exception {
		java.io.InputStream is = null;
		try {
			is = file.getInputStream();
			java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int len;
			while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
			return bos.toByteArray();
		} finally {
			if (is != null) try { is.close(); } catch (Exception ignore) {}
		}
	}

	static String humanReadableSize(long bytes) {
		if (bytes < 1024) return bytes + " B";
		int exp = (int) (Math.log(bytes) / Math.log(1024));
		if (exp > 4) exp = 4;
		char unit = "KMGT".charAt(exp - 1);
		return String.format(java.util.Locale.US, "%.1f %sB", bytes / Math.pow(1024, exp), unit);
	}

	@Override
	public void dismiss() {
		if (pendingCapacityRunnable != null) uiHandler.removeCallbacks(pendingCapacityRunnable);
		stopCapacitySpinner();
		capacityGen++; // invalidate any in-flight async post
		super.dismiss();
	}

    @Override
    protected void onStart() {
        super.onStart();
        // Width is pinned by the SSD_widthExpander strut in the layout (a wide, 0-height spacer) — the only
        // approach that reliably holds the width on this app's content-sized dialog window. Here we only
        // anchor to the top so the live readout's height changes grow downward instead of re-centering the
        // dialog vertically.
        getWindow().setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SEARCH) {           
            return true;
        } else return super.onKeyDown(keyCode, event);
    }
}