package com.paranoiaworks.unicus.android.sse.components;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.paranoiaworks.unicus.android.sse.CryptActivity;
import com.paranoiaworks.unicus.android.sse.dao.SettingDataHolder;

/**
 * Dialog with screen-shot taking protection
 * 
 * @author Paranoia Works
 * @version 1.0.2
 */

public class SecureDialog extends Dialog {
	
	private boolean protectionActive = true;
	protected SettingDataHolder settingDataHolder;

	public SecureDialog(Context context) {
		super(context);
		setSDH(context);
		setProtection();
	}

	protected SecureDialog(Context context, boolean cancelable,
			OnCancelListener cancelListener) {
		super(context, cancelable, cancelListener);
		setSDH(context);
		setProtection();
	}
	
	public SecureDialog(Context context, int themeResId) {
		super(context, themeResId);
		setSDH(context);
		setProtection();
	}

	@Override
	public void setContentView(int layoutResID) {
		super.setContentView(layoutResID);
		applyEdgeToEdgeInsets();
	}

	@Override
	public void setContentView(View view) {
		super.setContentView(view);
		applyEdgeToEdgeInsets();
	}

	@Override
	public void setContentView(View view, ViewGroup.LayoutParams params) {
		super.setContentView(view, params);
		applyEdgeToEdgeInsets();
	}

	/**
	 * On API 35+ (edge-to-edge mandatory), dialogs with MATCH_PARENT windows
	 * draw behind system bars. Apply padding to the content root to avoid this.
	 */
	private void applyEdgeToEdgeInsets() {
		if (Build.VERSION.SDK_INT < 35) return;
		if (getWindow() == null) return;

		View contentRoot = getWindow().getDecorView().findViewById(android.R.id.content);
		if (contentRoot instanceof ViewGroup) {
			View child = ((ViewGroup) contentRoot).getChildAt(0);
			if (child != null) {
				final int origLeft   = child.getPaddingLeft();
				final int origTop    = child.getPaddingTop();
				final int origRight  = child.getPaddingRight();
				final int origBottom = child.getPaddingBottom();

				ViewCompat.setOnApplyWindowInsetsListener(child, (v, windowInsets) -> {
					Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
					v.setPadding(
						origLeft   + insets.left,
						origTop    + insets.top,
						origRight  + insets.right,
						origBottom + insets.bottom
					);
					return windowInsets;
				});
			}
		}
	}

	private void setSDH(Context context)
	{
		try {
			CryptActivity a = getActivityFromContext(context);
			settingDataHolder = a.getSettingDataHolder();
		} catch (Exception e) {
			// swallow
		}
	}

	private void setProtection()
	{
		try {
			protectionActive = settingDataHolder.getItemAsBoolean("SC_Common", "SI_PreventScreenshots");
		} catch (Exception e) {
			e.printStackTrace();
		}
		if(protectionActive)
			getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
	}

	protected static CryptActivity getActivityFromContext(Context context)
	{
		while (!(context instanceof CryptActivity))
		{
			if (!(context instanceof ContextWrapper)) {
				context = null;
			}
			ContextWrapper contextWrapper = (ContextWrapper) context;
			if (contextWrapper == null) {
				return null;
			}
			context = contextWrapper.getBaseContext();
			if (context == null) {
				return null;
			}
		}
		return (CryptActivity) context;
	}
}
