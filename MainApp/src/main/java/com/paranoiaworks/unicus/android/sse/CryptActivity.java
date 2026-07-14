package com.paranoiaworks.unicus.android.sse;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager.LayoutParams;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.paranoiaworks.unicus.android.sse.dao.ActivityMessage;
import com.paranoiaworks.unicus.android.sse.dao.ApplicationStatusBean;
import com.paranoiaworks.unicus.android.sse.dao.PasswordAttributes;
import com.paranoiaworks.unicus.android.sse.dao.SettingDataHolder;
import com.paranoiaworks.unicus.android.sse.utils.ComponentProvider;
import com.paranoiaworks.unicus.android.sse.utils.DBHelper;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import java.security.MessageDigest;

/**
 * Base parent class for other activities
 *
 * @author Paranoia Works
 */
public abstract class CryptActivity extends Activity {

	Encryptor encryptor;
	PasswordAttributes passwordAttributes;
	private ActivityMessage message;
	private boolean noCustomTitle = false;
	private boolean forcedNoCustomTitle = false;
	private boolean useEmbeddedTitle = false;
	private String activitySettingId;
	private boolean buttonsLock = false;
	protected DBHelper dbHelper;
	protected SettingDataHolder settingDataHolder;
	
	private View titleWrapper;
	private TextView title;
	private TextView titleRight;
	
	private long lastClickTime = 0;
	private long screenLockTime = 0;
	private int screenLockDelay = 0;
	
	public ApplicationStatusBean asb;
	
	private int running = 0;

	private static Object[] temporaryObjectStorage = null;
	
	public static final int COMMON_MESSAGE_SET_ENCRYPTOR = -101;
	public static final int COMMON_MESSAGE_CONFIRM_EXIT = -102;
	public static final int RESTART_PASSWORDVAULTACTIVITY = 8001;
	public static final int EXIT_CASCADE = 8888;

	public static final String LANGUAGE_PREFS_NAME = "sse_language";
	public static final String LANGUAGE_PREFS_KEY = "app_language";

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(applyLanguageContext(newBase));
	}

	public static Context applyLanguageContext(Context context) {
		SharedPreferences prefs = context.getSharedPreferences(LANGUAGE_PREFS_NAME, Context.MODE_PRIVATE);
		String langCode = prefs.getString(LANGUAGE_PREFS_KEY, "system");
		if (langCode == null || langCode.equals("system")) return context;

		java.util.Locale locale;
		if (langCode.contains("-")) {
			String[] parts = langCode.split("-");
			locale = new java.util.Locale(parts[0], parts[1]);
		} else {
			locale = new java.util.Locale(langCode);
		}

		java.util.Locale.setDefault(locale);
		Configuration config = new Configuration(context.getResources().getConfiguration());
		config.setLocale(locale);
		return context.createConfigurationContext(config);
	}

    /** Subclasses with a NoTitleBar theme (e.g. the translucent autofill unlock activity) must call
     *  this BEFORE super.onCreate() - on API &lt; 35 combining FEATURE_CUSTOM_TITLE with a windowNoTitle
     *  theme throws "You cannot combine custom titles with other title features" once the decor view
     *  gets installed (e.g. by the autofill framework's activity-transition options). */
    protected void forceNoCustomTitle() {
    	forcedNoCustomTitle = true;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
    	super.onCreate(savedInstanceState);

		dbHelper = DBHelper.initDB(this.getApplicationContext());
    	settingDataHolder = SettingDataHolder.getInstance(dbHelper);
    	
		if(asb == null) asb = dbHelper.getAppStatus();
    	
    	if(activitySettingId != null) // resolve activity preferences
    	{
    		noCustomTitle = settingDataHolder.getItemAsBoolean(activitySettingId, "SI_HideTitleBar");
    	}
    	if(forcedNoCustomTitle) noCustomTitle = true;
    	
    	boolean preventScreenshots = settingDataHolder.getItemAsBoolean("SC_Common", "SI_PreventScreenshots");
    	if(preventScreenshots) getWindow().setFlags(LayoutParams.FLAG_SECURE, LayoutParams.FLAG_SECURE);
    	
    	// On API 35+ FEATURE_CUSTOM_TITLE renders behind the status bar;
    	// fall back to FEATURE_NO_TITLE and embed the title into the content layout
    	useEmbeddedTitle = !noCustomTitle && Build.VERSION.SDK_INT >= 35;

    	if(noCustomTitle || useEmbeddedTitle) requestWindowFeature(Window.FEATURE_NO_TITLE);
    	else requestWindowFeature(Window.FEATURE_CUSTOM_TITLE);
    }
    
    @Override
    public void setContentView(int layoutResId) {
    	if (useEmbeddedTitle) {
    		// API 35+ edge-to-edge: embed title bar into content layout since
    		// FEATURE_CUSTOM_TITLE renders behind the status bar
    		LinearLayout wrapper = new LinearLayout(this);
    		wrapper.setOrientation(LinearLayout.VERTICAL);

    		// Inflate title bar and style it like the system title container
    		View titleView = getLayoutInflater().inflate(R.layout.lu_application_title, wrapper, false);
    		titleView.setBackgroundResource(R.drawable.d_application_title_background);
    		int padLR = dpToPx(8);
    		titleView.setPadding(padLR, titleView.getPaddingTop(), padLR, titleView.getPaddingBottom());
    		wrapper.addView(titleView, new LinearLayout.LayoutParams(
    			ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(25)));

    		// Inflate original content layout
    		View contentView = getLayoutInflater().inflate(layoutResId, wrapper, false);
    		wrapper.addView(contentView, new LinearLayout.LayoutParams(
    			ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));

    		super.setContentView(wrapper);

    		titleWrapper = titleView;
    		title = (TextView) titleView.findViewById(R.id.title);
    		titleRight = (TextView) titleView.findViewById(R.id.app_title_right);
    		applyEdgeToEdgeInsets();
    		return;
    	}

    	/* TODO for more complex solution of titlebar
    	LinearLayout masterLayout = (LinearLayout)getLayoutInflater().inflate(R.layout.l_cryptactivity_master, null);
    	View currentLayout = (View)getLayoutInflater().inflate(layoutResId, masterLayout);
    	titleFull = (View)masterLayout.findViewById(R.id.app_title);
    	titleLeft = (TextView)masterLayout.findViewById(R.id.app_title_left);
    	titleRight = (TextView)masterLayout.findViewById(R.id.app_title_right);
    	super.setContentView(masterLayout);
    	*/

    	// Custom Title Bar (API < 35)
    	super.setContentView(layoutResId);
    	if(noCustomTitle) {
    		applyEdgeToEdgeInsets();
    		return;
    	}
    	getWindow().setFeatureInt(Window.FEATURE_CUSTOM_TITLE, R.layout.lu_application_title);
    	titleWrapper = (View)findViewById(R.id.app_title);
    	title = (TextView)findViewById(R.id.title);
    	titleRight = (TextView)findViewById(R.id.app_title_right);
    }

    /**
     * Adjusts padding on the content root so that UI elements are not
     * drawn behind system bars on API 35+ where edge-to-edge is mandatory.
     */
    private void applyEdgeToEdgeInsets() {
    	if (Build.VERSION.SDK_INT < 35) return;

    	View contentRoot = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
    	if (contentRoot == null) return;

    	final int origLeft   = contentRoot.getPaddingLeft();
    	final int origTop    = contentRoot.getPaddingTop();
    	final int origRight  = contentRoot.getPaddingRight();
    	final int origBottom = contentRoot.getPaddingBottom();

    	// Activities that resize for the soft keyboard (adjustResize) must also pad
    	// for the IME inset under mandatory edge-to-edge (API 35+); otherwise the
    	// keyboard is drawn over the bottom of the content - e.g. the Password Vault
    	// editor button bar (Move to / Delete / Save). adjustPan activities pan the
    	// window themselves and are left untouched.
    	final boolean resizeForIme =
    		(getWindow().getAttributes().softInputMode & LayoutParams.SOFT_INPUT_MASK_ADJUST)
    			== LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

    	ViewCompat.setOnApplyWindowInsetsListener(contentRoot, (v, windowInsets) -> {
    		Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
    		int bottom = insets.bottom;
    		if (resizeForIme) {
    			int imeBottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
    			if (imeBottom > bottom) bottom = imeBottom;
    		}
    		v.setPadding(
    			origLeft   + insets.left,
    			origTop    + insets.top,
    			origRight  + insets.right,
    			origBottom + bottom
    		);
    		return windowInsets;
    	});
    }
    
	/**+ Activity Direct Messaging */
    public ActivityMessage getMessage() {
		return message;
	}

	public void setMessage(ActivityMessage message) {
		this.message = message;
		processMessage();
	}
	
	public void resetMessage() {
		this.message = null;
	}
	
	abstract void processMessage();
	//- Activity Direct Messaging
    
	
	/**+ TitleBar regarding methods */
	@Override
    public void setTitle(CharSequence text) {
    	if(title != null) title.setText(text);
    	super.setTitle(text);
    }
    
    @Override
    public void setTitle(int resid) {
    	if(title != null) title.setText(getResources().getString(resid));
    	super.setTitle(resid);
    }
    
    public void setTitleRight(CharSequence text) {
    	if(titleRight != null) titleRight.setText(text);
    }
    
    public void setTitleRightTag(Object tag) {
    	if(titleRight != null) titleRight.setTag(tag);
    }
    
    public Object getTitleRightTag() {
    	return titleRight.getTag();
    }
    
    public void resolveActivityPreferences(String activitySettingId) {
    	this.activitySettingId = activitySettingId;
    }
    //- TitleBar regarding methods
    
	/** Get SettingDataHolder */
	public SettingDataHolder getSettingDataHolder()
    {
    	return settingDataHolder;
    }
    
    /** Convert DP to PX */
    public int dpToPx(float dp)
    {
    	float scale = this.getResources().getDisplayMetrics().density;
    	return (int)(dp * scale + 0.5f);
    }
    
    /** Convert PX to DP */
    public float pxToDp(int px)
    {
    	float scale = this.getResources().getDisplayMetrics().density;
    	return ((float)px - 0.5f) / scale;
    }
    
	/** Get String Resource dynamically by Identifier */
	public String getStringResource(String name)
    {
    	String resText = null;
    	int resID = getStringResID(name);
    	if(resID == 0) resText = name;
    	else resText = getResources().getString(resID);
    	
    	return resText;
    }
    
    private int getStringResID(String name)
    {
    	return getResources().getIdentifier(name, "string", this.getPackageName());
    }
	
    /** Disable "Search button" */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SEARCH) {            
            return true;
        } else return super.onKeyDown(keyCode, event);
    }
    
    /** Button Lock Flag */
    void activateButtonsLock()
	{
		buttonsLock = true;
	}
	
	void deactivateButtonsLock()
	{
		buttonsLock = false;
	}
	
	boolean isButtonsLockActivated()
	{
		return buttonsLock;
	}
	
    /** Tablet or Not */
    public boolean isTablet()
    {	
    	return (getResources().getString(R.string.screen_type).equalsIgnoreCase("yes"));
    }

	void wipeEncryptor()
	{
		if(encryptor != null)
		{
			Encryptor tempEncryptor = encryptor;
			encryptor = null;
			tempEncryptor.wipeMasterKeys();
		}
	}
    
    void showErrorDialog(Throwable e)
    {
    	ComponentProvider.getShowMessageDialog(this, 
    			getResources().getString(R.string.common_message_text), 
    			e.getLocalizedMessage(), 
    			ComponentProvider.DRAWABLE_ICON_CANCEL).show();
    }
    
    void showErrorDialog(String message) 
    {
			ComponentProvider.getShowMessageDialog(this, 
					getResources().getString(R.string.common_message_text), 
					message, 
					ComponentProvider.DRAWABLE_ICON_CANCEL).show();
    }
    
    void showInfoDialog(String message)
    {
			ComponentProvider.getShowMessageDialog(this, 
					getResources().getString(R.string.common_message_text), 
					message, 
					ComponentProvider.DRAWABLE_ICON_INFO_BLUE).show();
    }

	void showInfoDialogRed(String message)
	{
		ComponentProvider.getShowMessageDialog(this,
				getResources().getString(R.string.common_message_text),
				message,
				ComponentProvider.DRAWABLE_ICON_INFO_RED).show();
	}

	boolean detectDoubleClick()
	{
		return detectDoubleClick(true);
	}
    
    boolean detectDoubleClick(boolean resetCounter)
    {
    	long span = 1500;
    	
    	if(SystemClock.elapsedRealtime() - lastClickTime < span) {
            return true;
        }
    	if(resetCounter) lastClickTime = SystemClock.elapsedRealtime();
        return false;
    }

    void setScreenLockTime(int delay)
	{
		this.screenLockTime = android.os.Build.VERSION.SDK_INT >= 17 ? SystemClock.elapsedRealtimeNanos() : 0;
		this.screenLockDelay = delay > 0 ? delay : 0;
	}

	boolean checkScreenAutoUnlock()
	{
		if(android.os.Build.VERSION.SDK_INT >= 17 && screenLockDelay > 0) {
			return (SystemClock.elapsedRealtimeNanos() - this.screenLockTime) / 1000000000 < screenLockDelay * 60 ? true : false;
		}
		else return false;
	}

	/** When other methods are not safe (not a good practise, but they are not any "official" safe methods for passing objects and saving states in Android) */
    public static synchronized void setTemporaryObject(Object object, byte[] verificationTag)
	{
		temporaryObjectStorage = new Object[2];

		temporaryObjectStorage[0] = object;
		temporaryObjectStorage[1] = verificationTag;
	}

	public static Object getTemporaryObject(byte[] verificationTag)
	{
		try {
			if(Helpers.isEqualTimeConstant(verificationTag, (byte[])temporaryObjectStorage[1]))
				return temporaryObjectStorage[0];
			else return null;
		} catch (Exception e) {
			return null;
		}
	}

	public static void removeTemporaryObject()
	{
		temporaryObjectStorage = null;
	}
}
