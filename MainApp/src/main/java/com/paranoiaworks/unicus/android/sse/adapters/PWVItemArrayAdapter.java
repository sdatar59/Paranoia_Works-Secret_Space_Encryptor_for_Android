package com.paranoiaworks.unicus.android.sse.adapters;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Shader.TileMode;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.RelativeLayout.LayoutParams;

import com.paranoiaworks.unicus.android.sse.R;
import com.paranoiaworks.unicus.android.sse.components.TextViewMod;
import com.paranoiaworks.unicus.android.sse.dao.VaultFolderV2;
import com.paranoiaworks.unicus.android.sse.dao.VaultItemV2;
import com.paranoiaworks.unicus.android.sse.utils.ColorHelper;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import java.util.List;

import ext.com.andraskindler.quickscroll.Scrollable;

/**
 * Provides "Password Item Row" appearance (for the Items section of Password Vault)
 * 
 * @author Paranoia Works
 * @version 1.1.1
 */
public class PWVItemArrayAdapter extends BaseAdapter implements Scrollable {
	private final Activity context;
	private final List<VaultItemV2> items;
	private float customFontSizeMultiplier = 1.0F;
	private boolean dataHasChanged = false;
	
	public PWVItemArrayAdapter(Activity context, List<VaultItemV2> items)
	{
		this.context = context;
		this.items = items;	
	}
	
    public int getCount() {
        return items.size();
    }
    
    public Object getItem(int position) {
    	return items.get(position);
    }
    
    public long getItemId(int position) {
        return position;
    }
	
	static class ViewHolder {
		public ImageView itemIcon;
		public TextViewMod itemName;
		public TextViewMod itemAccount;
		public TextViewMod itemPassword;
		public TextViewMod itemDate;
		public RelativeLayout passDateLine;
		public RelativeLayout mainLayout;
		public ViewGroup namePaswordDelimeter;
		public double originalTextSize = -1;
		public int originalColor;
		public int originalPasswordColor;
		public RelativeLayout.LayoutParams originalPassDateLineParams;
		public Drawable originalIconBg;
		
		public boolean lastRenderSpecial = false;
	}
	
	public void setFontSizeMultiplier(float multiplier)
	{
		customFontSizeMultiplier = multiplier;
	}

	@Override
	public synchronized View getView(int position, View convertView, ViewGroup parent) {

		ViewHolder holder;
		View rowView = convertView;
		if (rowView == null) {
			LayoutInflater inflater = context.getLayoutInflater();
			rowView = inflater.inflate(R.layout.lc_passwordvault_item_listrow, null, true);
			holder = new ViewHolder();
			holder.itemName = (TextViewMod) rowView.findViewById(R.id.PWVI_itemName);
			holder.itemAccount = (TextViewMod) rowView.findViewById(R.id.PWVI_itemAccount);
			holder.itemPassword = (TextViewMod) rowView.findViewById(R.id.PWVI_itemPassword);
			holder.itemDate = (TextViewMod) rowView.findViewById(R.id.PWVI_itemDate);
			holder.itemIcon = (ImageView) rowView.findViewById(R.id.PWVI_itemIcon);
			holder.passDateLine = (RelativeLayout) rowView.findViewById(R.id.PWVI_passDateLine);
			holder.mainLayout = (RelativeLayout) rowView.findViewById(R.id.PWVI_RowLayout);
			holder.namePaswordDelimeter = (ViewGroup) rowView.findViewById(R.id.PWVI_namePasswordDelimiter);
			
			if (holder.originalTextSize < 0)
			{
				//float den = rowView.getResources().getDisplayMetrics().density;
				holder.originalTextSize = holder.itemName.getTextSize();
				holder.itemName.setTextSize(TypedValue.COMPLEX_UNIT_PX, (float)(holder.originalTextSize * 1.32 * customFontSizeMultiplier));
				holder.itemAccount.setTextSize(TypedValue.COMPLEX_UNIT_PX, (float)(holder.originalTextSize * 1.28 * customFontSizeMultiplier));
				holder.itemPassword.setTextSize(TypedValue.COMPLEX_UNIT_PX, (float)(holder.originalTextSize * 1.28 * customFontSizeMultiplier));
				holder.originalColor = rowView.getResources().getColor(R.color.white_file);
				holder.originalPasswordColor = rowView.getResources().getColor(R.color.lightblue_file);
				holder.originalPassDateLineParams = (LayoutParams) holder.passDateLine.getLayoutParams();
				holder.originalIconBg = holder.itemIcon.getBackground();
				resetView(holder, rowView);
			}
			
			rowView.setTag(holder);
			
		} else {
			holder = (ViewHolder) rowView.getTag();
		}
			
		VaultItemV2 tempItem = items.get(position);
		holder.itemName.setTag(tempItem.getItemSecurityHash());
		if (holder.lastRenderSpecial) resetView(holder, rowView);
		
		if (!tempItem.isSpecial())
		{
			holder.itemName.setCharArrayAndWipe(tempItem.getItemName());
			if(items.get(items.size() - 1).getSpecialCode() == VaultItemV2.SPEC_SEARCH) {
				VaultFolderV2 parentFolder = tempItem.getParentFolder();
				if(parentFolder != null) {
					Drawable dr = context.getResources().getDrawable(ColorHelper.getColorBean(parentFolder.getColorCode()).folderIconRId);
					Bitmap bitmap = ((BitmapDrawable) dr).getBitmap();
					int size = holder.itemName.getLineHeight();
					Drawable d = new BitmapDrawable(context.getResources(), Bitmap.createScaledBitmap(bitmap, size, size, true));
					holder.itemName.setCompoundDrawablesWithIntrinsicBounds(null, null, d, null);
				}
			}
			else holder.itemName.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
			if(tempItem.isExtendedItem() && Helpers.trim(tempItem.getItemAccount()).length > 0) {
				holder.itemAccount.setVisibility(View.VISIBLE);
				holder.namePaswordDelimeter.setVisibility(View.GONE);
				holder.itemAccount.setCharArrayAndWipe(tempItem.getItemAccount());
			}
			else {
				holder.itemAccount.setVisibility(View.GONE);
				holder.namePaswordDelimeter.setVisibility(View.VISIBLE);
			}
			
			char[] tempPassword = Helpers.trim(tempItem.getItemPassword());
			if(tempItem.isSelected())
			{				
				if(tempPassword.length == 0)
					tempPassword = tempItem.getItemComment();
				holder.mainLayout.setBackgroundResource(R.drawable.d_itemicon_bg);
				holder.itemPassword.setCharArrayAndWipe(tempPassword);
				holder.lastRenderSpecial = true;
				holder.itemDate.setText("");
			}		
			else
			{
				if(tempPassword.length == 0)
					holder.itemPassword.setCharArrayAndWipe(tempItem.getItemComment());
				else
					holder.itemPassword.setText("********");
				holder.itemDate.setText(Helpers.getFormatedDate(tempItem.getDateModified(), rowView.getResources().getConfiguration().locale));
			}
			holder.itemIcon.setImageResource(ColorHelper.getColorBean(tempItem.getColorCode()).itemIconRId);

		} else {
			int code = tempItem.getSpecialCode();
			holder.itemAccount.setVisibility(View.GONE);
			holder.namePaswordDelimeter.setVisibility(View.VISIBLE);
			holder.itemName.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
			switch (code) 
	        {
		        case VaultItemV2.SPEC_GOBACKITEM:
		        	Shader textShader = new LinearGradient(0, 0, 0, holder.itemName.getTextSize(), 
		        			new int[]{tempItem.getColorCode(), holder.originalColor},
		        			new float[]{0, 1}, TileMode.CLAMP);
		        	
		        	holder.itemName.setCharArrayAndWipe(Helpers.concatAndWipe(((rowView.getResources().getString(R.string.pwv_folder_text)) + ": ").toCharArray(), tempItem.getItemName()));
		        	holder.itemName.getPaint().setShader(textShader);
		        	holder.itemIcon.setImageResource(R.drawable.item_back);
		        	holder.itemIcon.setBackgroundResource(R.drawable.null_image);
		        	holder.itemPassword.setText("");
		        	holder.itemDate.setText("");
		        	holder.passDateLine.setLayoutParams(new LayoutParams(0, 0));
		        	rowView.setBackgroundResource(R.drawable.d_filerow_a);
		        	break;
		        case VaultItemV2.SPEC_NEWITEM:
		        	holder.itemName.setText(rowView.getResources().getString(R.string.pwv_newItem_text));
		        	holder.itemIcon.setImageResource(R.drawable.add_new);
		        	holder.itemIcon.setBackgroundResource(R.drawable.null_image);
		        	holder.itemPassword.setText("");
		        	holder.passDateLine.setLayoutParams(new LayoutParams(0, 0));
		        	rowView.setBackgroundResource(R.drawable.d_filerow_a);
		        	break;
				case VaultItemV2.SPEC_SEARCH:
					holder.itemName.setText(rowView.getResources().getString(R.string.common_search_Text));
					holder.itemIcon.setImageResource(R.drawable.item_search);
					holder.itemIcon.setBackgroundResource(R.drawable.null_image);
					holder.itemPassword.setText("");
					holder.passDateLine.setLayoutParams(new LayoutParams(0, 0));
					rowView.setBackgroundResource(R.drawable.d_filerow_a);
					break;
	        }
			
			holder.lastRenderSpecial = true;
		}

		rowView.getBackground().setDither(true);
		return rowView;
	}
	
	private void resetView(ViewHolder holder, View rowView)
	{
		rowView.setBackgroundResource(R.drawable.d_filerow);
		holder.itemName.setTextColor(holder.originalColor);
		holder.itemName.getPaint().setShader(null);
		holder.itemPassword.setTextColor(holder.originalPasswordColor);
		holder.itemDate.setTextColor(holder.originalColor);
		holder.passDateLine.setLayoutParams(holder.originalPassDateLineParams);
		holder.itemIcon.setBackgroundDrawable(holder.originalIconBg);
		holder.mainLayout.setBackgroundResource(R.drawable.d_null_semitrans);
		holder.lastRenderSpecial = false;
	}
	
	@Override
	public void notifyDataSetChanged()
	{
		super.notifyDataSetChanged();
		dataHasChanged = true;
	}
	
	public String getIndicatorForPosition(int childposition, int groupposition) {
		VaultItemV2 tempItem = items.get(childposition);
		if(tempItem.isSpecial()) {
			if(tempItem.getSpecialCode() == VaultItemV2.SPEC_NEWITEM) return "+:Y";
			else return "..:Y";
		}
		return Character.toUpperCase(tempItem.getItemName()[0]) + ":W";
	}

	public int getScrollPosition(int childposition, int groupposition) {
		return childposition;
	}
	
	public synchronized boolean hasDataChanged()
	{
		boolean temp = dataHasChanged;
		dataHasChanged = false;
		return temp;
	}
}