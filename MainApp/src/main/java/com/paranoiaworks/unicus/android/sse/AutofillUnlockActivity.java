package com.paranoiaworks.unicus.android.sse;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.view.autofill.AutofillId;
import android.view.autofill.AutofillManager;

import androidx.annotation.RequiresApi;

import com.paranoiaworks.unicus.android.sse.autofill.AutofillMatcher;
import com.paranoiaworks.unicus.android.sse.autofill.AutofillResponseBuilder;
import com.paranoiaworks.unicus.android.sse.autofill.AutofillStructureParser;
import com.paranoiaworks.unicus.android.sse.autofill.AutofillVaultGate;
import com.paranoiaworks.unicus.android.sse.autofill.SSEAutofillService;
import com.paranoiaworks.unicus.android.sse.autofill.VaultReadOnlyLoader;
import com.paranoiaworks.unicus.android.sse.components.ImageToast;
import com.paranoiaworks.unicus.android.sse.components.PasswordDialog;
import com.paranoiaworks.unicus.android.sse.dao.ActivityMessage;
import com.paranoiaworks.unicus.android.sse.dao.SettingDataHolder;
import com.paranoiaworks.unicus.android.sse.dao.VaultV2;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;

import java.util.List;

/**
 * Transient, dialog-styled activity launched when an autofill request arrives while the vault session
 * is locked. It asks for the vault password by reusing the app's own {@link PasswordDialog} (identical
 * mode/purpose to the Password Vault's start screen — no new password UI), and on success decrypts the
 * vault read-only, builds the matching credential datasets, and returns them to the autofill framework
 * via {@link AutofillManager#EXTRA_AUTHENTICATION_RESULT}.
 *
 * <p>Extends {@link CryptActivity} (like every other screen in the app) so it inherits FLAG_SECURE, the
 * language context, and the dialog messaging pipeline — {@link #processMessage()} receives
 * {@code COMMON_MESSAGE_SET_ENCRYPTOR} from the password dialog. It must live in this package because
 * {@code CryptActivity.processMessage()} is package-private.
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
@RequiresApi(api = Build.VERSION_CODES.O)
public class AutofillUnlockActivity extends CryptActivity {

    public static final String EXTRA_PASSWORD_ID = "sse.autofill.PASSWORD_ID";
    public static final String EXTRA_USERNAME_ID = "sse.autofill.USERNAME_ID";
    public static final String EXTRA_HOST = "sse.autofill.HOST";
    public static final String EXTRA_PACKAGE = "sse.autofill.PACKAGE";

    private AutofillStructureParser.Parsed parsed;
    private String host;
    private String pkg;
    private int encryptAlgorithmCode;
    private boolean resultDelivered = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // This activity's theme is Theme.Translucent.NoTitleBar - the base class must not request
        // FEATURE_CUSTOM_TITLE (crashes on API < 35 when the autofill framework installs the decor).
        forceNoCustomTitle();
        super.onCreate(savedInstanceState);

        parsed = new AutofillStructureParser.Parsed();
        parsed.passwordId = getParcelableExtraCompat(EXTRA_PASSWORD_ID, AutofillId.class);
        parsed.usernameId = getParcelableExtraCompat(EXTRA_USERNAME_ID, AutofillId.class);
        host = getIntent().getStringExtra(EXTRA_HOST);
        pkg = getIntent().getStringExtra(EXTRA_PACKAGE);

        if (parsed.passwordId == null) { finishCancelled(); return; }

        // Edge case: no vault created yet (or deleted since the fill request was built) - don't ask
        // for a password that cannot exist. The service normally filters this out already.
        if (!dbHelper.blobDataExists(VaultReadOnlyLoader.PWV_DBPREFIX)) {
            new ImageToast(getResources().getString(R.string.autofill_no_vault),
                    ImageToast.TOAST_IMAGE_INFO, this).show();
            finishCancelled();
            return;
        }

        encryptAlgorithmCode = settingDataHolder.getItemAsInt(
                SSEAutofillService.SETTING_CATEGORY, "SI_Algorithm");

        showUnlockDialog();
    }

    private void showUnlockDialog() {
        PasswordDialog dialog = new PasswordDialog(this, PasswordDialog.PD_MODE_ENTER_PASSWORD,
                Encryptor.PURPOSE_PASSWORD_VAULT);
        dialog.setEncryptAlgorithmCode(encryptAlgorithmCode);
        dialog.setParentMessage("autofill_unlock");
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        // Cancelling the password dialog (back / outside tap) aborts the whole unlock.
        dialog.setOnCancelListener(d -> { if (!resultDelivered) finishCancelled(); });
        dialog.show();
    }

    /** Receives the Encryptor built by PasswordDialog from the entered password. */
    @Override
    void processMessage() {
        ActivityMessage am = getMessage();
        if (am == null) return;
        if (am.getMessageCode() != CryptActivity.COMMON_MESSAGE_SET_ENCRYPTOR) { resetMessage(); return; }

        List attachment = (List) am.getAttachement();
        Encryptor enc = (Encryptor) attachment.get(1);
        resetMessage();

        VaultV2 vault = null;
        byte[] blob = null;
        try {
            java.util.ArrayList otherData = new java.util.ArrayList();
            blob = dbHelper.getBlobData(VaultReadOnlyLoader.PWV_DBPREFIX, null, otherData);
            if (blob != null) {
                int version = ((Integer) otherData.get(0)).intValue();
                vault = VaultReadOnlyLoader.decryptVault(blob, version, enc);
            }
        } catch (Throwable t) {
            vault = null; // wrong password (MAC failure) or corrupt/old format
        }

        if (blob == null) {
            // No vault stored yet — nothing to autofill (normally caught in onCreate already).
            enc.wipeMasterKeys();
            new ImageToast(getResources().getString(R.string.autofill_no_vault),
                    ImageToast.TOAST_IMAGE_INFO, this).show();
            finishCancelled();
            return;
        }

        if (vault == null) {
            // Wrong password: wipe, warn, and let the user try again (dialog is re-shown).
            enc.wipeMasterKeys();
            new ImageToast(getResources().getString(R.string.pwv_failedOnEnter),
                    ImageToast.TOAST_IMAGE_CANCEL, this).show();
            showUnlockDialog();
            return;
        }

        // Correct password: cache the session (ownership of enc transfers to the gate) and answer.
        // Read the auto-relock timeout from the cleartext autofill mirror when present (the app-launch SDH
        // may be encrypted/locked and unreadable before app unlock); fall back to the SDH otherwise.
        int[] pub = SettingDataHolder.readAutofillPublicFlags(dbHelper);
        int lockTime = (pub != null) ? pub[1] : settingDataHolder.getItemAsInt(
                SSEAutofillService.SETTING_CATEGORY, SSEAutofillService.SETTING_LOCKTIME);
        AutofillVaultGate.setUnlocked(enc, lockTime);

        List<AutofillMatcher.Match> matches = AutofillMatcher.findMatches(vault, host, pkg);
        android.service.autofill.FillResponse response =
                AutofillResponseBuilder.buildDatasets(this, parsed, matches);

        if (response == null) {
            // Unlocked fine, but nothing matches this app/site. Leave the session unlocked (so other
            // fields on the page get served silently) and simply return no fill.
            new ImageToast(getResources().getString(R.string.autofill_no_match),
                    ImageToast.TOAST_IMAGE_INFO, this).show();
            finishCancelled();
            return;
        }

        Intent result = new Intent();
        result.putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, response);
        resultDelivered = true;
        setResult(Activity.RESULT_OK, result);
        finish();
    }

    private void finishCancelled() {
        resultDelivered = true;
        setResult(Activity.RESULT_CANCELED);
        finish();
    }

    @SuppressWarnings("unchecked")
    private <T> T getParcelableExtraCompat(String key, Class<T> clazz) {
        Intent i = getIntent();
        if (i == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return i.getParcelableExtra(key, clazz);
        }
        return (T) i.getParcelableExtra(key);
    }
}
