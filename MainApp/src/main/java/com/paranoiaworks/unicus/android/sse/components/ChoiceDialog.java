package com.paranoiaworks.unicus.android.sse.components;

import android.content.Context;
import android.text.Html;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.paranoiaworks.unicus.android.sse.R;

/**
 * Universal two-button "Choice" dialog (application style)
 * Optional parts: html message, single-line text input, custom content view
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
public class ChoiceDialog extends SecureDialog {

	private Button positiveButton;
	private Button negativeButton;
	private TextView textTV;
	private TextView titleTV;
	private ImageView iconIV;
	private SecureEditText inputET;
	private LinearLayout customViewContainer;

	public ChoiceDialog(Context context, String title) {
		this(context, title, R.drawable.ask_icon_large);
	}

	public ChoiceDialog(Context context, String title, int iconDrawableResource) {
		super(context, R.style.Dialog_CustomAlert);
		getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
		init(title, iconDrawableResource);
	}

	private void init(String title, int icon)
	{
		this.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
		this.setContentView(R.layout.lc_choice_dialog);
		this.setCancelable(true);
		this.setCanceledOnTouchOutside(false);

		iconIV = (ImageView) this.findViewById(R.id.CHD_icon);
		titleTV = (TextView) this.findViewById(R.id.CHD_title);
		textTV = (TextView) this.findViewById(R.id.CHD_text);
		inputET = (SecureEditText) this.findViewById(R.id.CHD_input);
		customViewContainer = (LinearLayout) this.findViewById(R.id.CHD_customContainer);
		negativeButton = (Button) this.findViewById(R.id.CHD_negative);
		positiveButton = (Button) this.findViewById(R.id.CHD_positive);

		iconIV.setImageResource(icon);
		titleTV.setText(Html.fromHtml(title));
		textTV.setVisibility(View.GONE);

		// both buttons close the dialog by default
		setPositiveButton(null, null);
		setNegativeButton(null, null);
	}

	/** Set main dialog text (basic html tags allowed) */
	public ChoiceDialog setMessage(String htmlText)
	{
		textTV.setText(Html.fromHtml(htmlText));
		textTV.setVisibility(View.VISIBLE);
		return this;
	}

	/** Show a single-line text input field, preset text selected from selectionStart to selectionEnd */
	public SecureEditText setTextInput(String presetText, int selectionStart, int selectionEnd)
	{
		if(presetText == null) presetText = "";
		inputET.setText(presetText);
		if(selectionStart >= 0 && selectionEnd >= selectionStart && selectionEnd <= presetText.length())
			inputET.setSelection(selectionStart, selectionEnd);
		inputET.setVisibility(View.VISIBLE);
		inputET.requestFocus();
		getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
		return inputET;
	}

	/** Trimmed value of the text input field */
	public String getTextInputValue()
	{
		return inputET.getText().toString().trim();
	}

	/** Add a custom view below the message text */
	public ChoiceDialog setCustomView(View view)
	{
		customViewContainer.addView(view);
		customViewContainer.setVisibility(View.VISIBLE);
		return this;
	}

	/** Right button (default OK) - the dialog is closed after the action is executed */
	public ChoiceDialog setPositiveButton(String text, final Runnable action)
	{
		if(text != null) positiveButton.setText(text);
		positiveButton.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if(action != null) action.run();
				cancel();
			}
		});
		return this;
	}

	/** Left button (default Cancel) - the dialog is closed after the action is executed */
	public ChoiceDialog setNegativeButton(String text, final Runnable action)
	{
		if(text != null) negativeButton.setText(text);
		negativeButton.setOnClickListener(new View.OnClickListener()
		{
			@Override
			public void onClick(View v)
			{
				if(action != null) action.run();
				cancel();
			}
		});
		return this;
	}

	/** Direct access - for a custom onClickListener (closing the dialog is then up to the caller) */
	public Button getPositiveButton() {
		return positiveButton;
	}

	/** Direct access - for a custom onClickListener (closing the dialog is then up to the caller) */
	public Button getNegativeButton() {
		return negativeButton;
	}

	@Override
	public boolean onKeyDown(int keyCode, KeyEvent event) {
		if (keyCode == KeyEvent.KEYCODE_SEARCH) {
			return true;
		} else return super.onKeyDown(keyCode, event);
	}
}
