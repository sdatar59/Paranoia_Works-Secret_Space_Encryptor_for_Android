package com.paranoiaworks.unicus.android.sse.components;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Message;
import android.provider.Settings;
import android.view.View;
import android.view.autofill.AutofillManager;

import com.paranoiaworks.android.sse.interfaces.SettingsCheckBoxCustom;
import com.paranoiaworks.unicus.android.sse.R;
import com.paranoiaworks.unicus.android.sse.autofill.AutofillVaultGate;
import com.paranoiaworks.unicus.android.sse.dao.SettingDataHolder;
import com.paranoiaworks.unicus.android.sse.utils.ComponentProvider;

/**
 * Custom settings CheckBox handler for "Password Autofill" ({@code SC_PasswordVault / SI_EnableAutofill}).
 *
 * <p>Enabling shows a short explanation and then sends the user to the system "set autofill service"
 * screen so SSE can be selected as the provider. Disabling wipes any unlocked autofill session and, if
 * SSE is the current provider, clears it. The whole feature requires API 26+; the setting item itself
 * is hidden below that via the {@code apiversion|26} directive, and this class guards defensively too.
 *
 * <p>Instantiated by reflection from {@code SettingsActivity} via the
 * {@code (View, Handler)} constructor; {@link #doOnCheck()} / {@link #doOnUncheck()} report the outcome
 * back through the handler ({@link SettingsCheckBoxCustom#OK} persists the new state,
 * {@link SettingsCheckBoxCustom#CANCEL} reverts the checkbox).
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
@SuppressLint("NewApi") // API-gated by SI_EnableAutofill (apiversion|26) + explicit SDK_INT checks
public class SettingsAutofillDialog implements SettingsCheckBoxCustom {

    private final Activity context;
    private final Handler handler;

    public SettingsAutofillDialog(View v, Handler handler) {
        this.context = getActivityFromContext(v.getContext());
        this.handler = handler;
    }

    @Override
    public void doOnCheck() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            ComponentProvider.getShowMessageDialog(context, null,
                    context.getString(R.string.autofill_requires_android8),
                    ComponentProvider.DRAWABLE_ICON_INFO_RED).show();
            handler.sendMessage(Message.obtain(handler, SettingsCheckBoxCustom.CANCEL));
            return;
        }

        Handler questionHandler = new Handler() {
            @Override
            public void handleMessage(Message msg) {
                if (msg.what == 1) { // confirmed
                    handler.sendMessage(Message.obtain(handler, SettingsCheckBoxCustom.OK));
                    requestSystemAutofillService();
                } else {
                    handler.sendMessage(Message.obtain(handler, SettingsCheckBoxCustom.CANCEL));
                }
            }
        };

        ComponentProvider.getBaseQuestionDialog(context,
                context.getString(R.string.SI_EnableAutofill),
                context.getString(R.string.autofill_enable_question),
                questionHandler, false).show();
    }

    /**
     * Called by {@code SettingsActivity} before persisting an enabled CheckBoxCustom. The autofill
     * toggle is always self-consistent: it only expresses intent to serve credentials. Whether SSE is
     * the OS-selected autofill provider is orthogonal — the service simply is never invoked otherwise —
     * so there is nothing to validate here.
     */
    public static boolean checkConsistency(SettingDataHolder settingDataHolder) {
        return true;
    }

    @Override
    public void doOnUncheck() {
        // Drop any unlocked session immediately, and release the system provider slot if it's us.
        AutofillVaultGate.wipe();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                AutofillManager afm = context.getSystemService(AutofillManager.class);
                if (afm != null && afm.hasEnabledAutofillServices()) afm.disableAutofillServices();
            } catch (Throwable ignore) {
            }
        }
        handler.sendMessage(Message.obtain(handler, SettingsCheckBoxCustom.OK));
    }

    private void requestSystemAutofillService() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            context.startActivity(intent);
        } catch (Throwable t) {
            // Some ROMs lack the screen; fall back to the general autofill settings, else ignore.
            try {
                context.startActivity(new Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE));
            } catch (Throwable ignore) {
            }
        }
    }

    private static Activity getActivityFromContext(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
