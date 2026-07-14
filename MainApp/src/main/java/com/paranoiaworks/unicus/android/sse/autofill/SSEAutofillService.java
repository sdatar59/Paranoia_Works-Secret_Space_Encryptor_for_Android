package com.paranoiaworks.unicus.android.sse.autofill;

import android.app.PendingIntent;
import android.app.assist.AssistStructure;
import android.content.Intent;
import android.os.Build;
import android.os.CancellationSignal;
import android.service.autofill.AutofillService;
import android.service.autofill.FillCallback;
import android.service.autofill.FillRequest;
import android.service.autofill.FillResponse;
import android.service.autofill.SaveCallback;
import android.service.autofill.SaveRequest;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import com.paranoiaworks.unicus.android.sse.AutofillUnlockActivity;
import com.paranoiaworks.unicus.android.sse.dao.SettingDataHolder;
import com.paranoiaworks.unicus.android.sse.dao.VaultV2;
import com.paranoiaworks.unicus.android.sse.utils.DBHelper;

import java.util.List;

/**
 * SSE Password-Vault autofill provider (Android Autofill Framework, API 26+).
 *
 * <p>Serves credentials from the encrypted Password Vault into login forms of other apps and websites.
 * The whole feature is opt-in ({@code SC_PasswordVault / SI_EnableAutofill}) and strictly
 * <strong>read-only</strong>: {@link #onSaveRequest} is a no-op and no response ever carries a
 * {@code SaveInfo}, so the system never offers to save or modify vault data through autofill.
 *
 * <p>Flow: parse the request → if it has no password field, or the feature is off, or the requester is
 * this very app, answer {@code null} silently. Otherwise, if the vault session is unlocked
 * ({@link AutofillVaultGate}) build credential datasets directly; if locked, return a single
 * "Unlock SSE Password Vault" entry whose selection launches {@link AutofillUnlockActivity} to ask for
 * the vault password and produce the real datasets.
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
@RequiresApi(api = Build.VERSION_CODES.O)
public class SSEAutofillService extends AutofillService {

    public static final String SETTING_CATEGORY = "SC_PasswordVault";
    public static final String SETTING_ENABLE = "SI_EnableAutofill";
    public static final String SETTING_LOCKTIME = "SI_AutofillLockTime";

    @Override
    public void onFillRequest(@NonNull FillRequest request, @NonNull CancellationSignal cancellationSignal,
                              @NonNull FillCallback callback) {
        try {
            DBHelper dbHelper = DBHelper.initDB(getApplicationContext());
            SettingDataHolder settings = SettingDataHolder.getInstance(dbHelper);

            // Under Application Launch Protection the settings blob is encrypted, so the "autofill enabled"
            // flag cannot be read from a locked SDH before the app is unlocked. Read it from the cleartext
            // mirror instead (fall back to the SDH when the mirror is not present yet - e.g. an install that
            // has not saved settings since the update).
            int[] pub = SettingDataHolder.readAutofillPublicFlags(dbHelper);
            boolean autofillEnabled = (pub != null) ? (pub[0] == 1)
                    : settings.getItemAsBoolean(SETTING_CATEGORY, SETTING_ENABLE);
            if (!autofillEnabled) {
                callback.onSuccess(null);
                return;
            }

            AssistStructure structure = getLatestStructure(request);
            if (structure == null) { callback.onSuccess(null); return; }

            // Never offer our own app's fields (e.g. the vault editor) to itself.
            String requesterPackage = getRequesterPackage(structure);
            if (getPackageName().equals(requesterPackage)) { callback.onSuccess(null); return; }

            AutofillStructureParser.Parsed parsed = new AutofillStructureParser().parse(structure);
            if (parsed.passwordId == null) { callback.onSuccess(null); return; } // nothing to fill

            String host = parsed.webDomain; // null for a native app
            String pkg = (host == null) ? requesterPackage : null;

            if (AutofillVaultGate.isUnlocked()) {
                VaultV2 vault = AutofillVaultGate.loadVaultReadOnly(dbHelper);
                List<AutofillMatcher.Match> matches = AutofillMatcher.findMatches(vault, host, pkg);
                FillResponse response = AutofillResponseBuilder.buildDatasets(this, parsed, matches);
                callback.onSuccess(response); // may be null (no match) — that's fine
            } else {
                // Edge case: no vault has been created yet — offering the "unlock" entry would only
                // ask for a password that cannot exist. Stay silent instead.
                if (!dbHelper.blobDataExists(VaultReadOnlyLoader.PWV_DBPREFIX)) {
                    callback.onSuccess(null);
                    return;
                }
                FillResponse response = buildLockedResponse(parsed, host, pkg);
                callback.onSuccess(response);
            }
        } catch (Throwable t) {
            // Autofill callbacks must always be answered; treat any failure as "nothing to offer".
            try { callback.onSuccess(null); } catch (Throwable ignore) {}
        }
    }

    @Override
    public void onSaveRequest(@NonNull SaveRequest request, @NonNull SaveCallback callback) {
        // Read-only feature: nothing is ever saved through autofill. (No SaveInfo is set, so this is
        // not expected to be called; answer success defensively.)
        callback.onSuccess();
    }

    // --- helpers ----------------------------------------------------------------------------------

    private FillResponse buildLockedResponse(AutofillStructureParser.Parsed parsed, String host, String pkg) {
        Intent intent = new Intent(this, AutofillUnlockActivity.class);
        intent.putExtra(AutofillUnlockActivity.EXTRA_PASSWORD_ID, parsed.passwordId);
        if (parsed.usernameId != null) intent.putExtra(AutofillUnlockActivity.EXTRA_USERNAME_ID, parsed.usernameId);
        if (host != null) intent.putExtra(AutofillUnlockActivity.EXTRA_HOST, host);
        if (pkg != null) intent.putExtra(AutofillUnlockActivity.EXTRA_PACKAGE, pkg);

        int flags = PendingIntent.FLAG_CANCEL_CURRENT
                | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, 1001, intent, flags);

        String prompt = getString(com.paranoiaworks.unicus.android.sse.R.string.autofill_unlock_prompt);
        return AutofillResponseBuilder.buildAuthentication(this, parsed, prompt, pi.getIntentSender());
    }

    private static AssistStructure getLatestStructure(FillRequest request) {
        List<android.service.autofill.FillContext> contexts = request.getFillContexts();
        if (contexts == null || contexts.isEmpty()) return null;
        return contexts.get(contexts.size() - 1).getStructure();
    }

    private static String getRequesterPackage(AssistStructure structure) {
        try {
            if (structure.getActivityComponent() != null)
                return structure.getActivityComponent().getPackageName();
        } catch (Throwable ignore) {}
        return null;
    }
}
