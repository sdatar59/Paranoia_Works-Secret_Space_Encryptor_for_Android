package com.paranoiaworks.unicus.android.sse.autofill;

import android.content.Context;
import android.os.Build;
import android.service.autofill.Dataset;
import android.service.autofill.FillResponse;
import android.view.View;
import android.view.autofill.AutofillId;
import android.view.autofill.AutofillValue;
import android.widget.RemoteViews;

import androidx.annotation.RequiresApi;

import com.paranoiaworks.unicus.android.sse.R;

import java.util.Arrays;
import java.util.List;

/**
 * Builds the {@link FillResponse} / {@link Dataset}s handed back to the Android autofill framework.
 *
 * <p>Read-only by design: responses never carry a {@code SaveInfo}, so the system never shows a
 * "save password?" prompt and the module cannot be asked to persist anything.
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
@RequiresApi(api = Build.VERSION_CODES.O)
public final class AutofillResponseBuilder {

    private AutofillResponseBuilder() {}

    /**
     * Build a response of concrete credential datasets.
     *
     * @return a FillResponse, or {@code null} if there is nothing to offer (no password field, or no
     *         matches) — the caller should then return {@code null} to the framework.
     */
    public static FillResponse buildDatasets(Context context, AutofillStructureParser.Parsed parsed,
                                             List<AutofillMatcher.Match> matches) {
        if (parsed == null || parsed.passwordId == null) return null;
        if (matches == null || matches.isEmpty()) return null;

        FillResponse.Builder response = new FillResponse.Builder();
        boolean any = false;

        for (AutofillMatcher.Match m : matches) {
            Dataset dataset = buildOneDataset(context, parsed, m);
            if (dataset != null) {
                response.addDataset(dataset);
                any = true;
            }
            Arrays.fill(m.password, ' '); // framework has copied the value into the Dataset; drop ours
        }

        return any ? response.build() : null;
    }

    private static Dataset buildOneDataset(Context context, AutofillStructureParser.Parsed parsed,
                                           AutofillMatcher.Match m) {
        RemoteViews presentation = new RemoteViews(context.getPackageName(), R.layout.l_autofill_dataset);
        presentation.setTextViewText(R.id.autofill_label, m.label);
        if (m.account != null && m.account.length() > 0) {
            presentation.setTextViewText(R.id.autofill_account, m.account);
            presentation.setViewVisibility(R.id.autofill_account, View.VISIBLE);
        } else {
            presentation.setViewVisibility(R.id.autofill_account, View.GONE);
        }

        Dataset.Builder db = new Dataset.Builder(presentation);
        boolean filled = false;

        if (parsed.passwordId != null) {
            db.setValue(parsed.passwordId, AutofillValue.forText(new String(m.password)), presentation);
            filled = true;
        }
        if (parsed.usernameId != null && m.account != null && m.account.length() > 0) {
            db.setValue(parsed.usernameId, AutofillValue.forText(m.account), presentation);
        }

        if (!filled) return null;
        try {
            return db.build();
        } catch (IllegalArgumentException e) {
            return null; // no value set for any id (defensive)
        }
    }

    /**
     * Build a single "authenticate to unlock" entry: one dataset covering the username + password
     * fields whose selection launches {@code authIntent} (a PendingIntent to the unlock activity).
     *
     * @return the FillResponse, or {@code null} if there is no password field.
     */
    public static FillResponse buildAuthentication(Context context, AutofillStructureParser.Parsed parsed,
                                                   String promptLabel,
                                                   android.content.IntentSender authIntent) {
        if (parsed == null || parsed.passwordId == null) return null;

        RemoteViews presentation = new RemoteViews(context.getPackageName(), R.layout.l_autofill_dataset);
        presentation.setTextViewText(R.id.autofill_label, promptLabel);
        presentation.setViewVisibility(R.id.autofill_account, View.GONE);

        Dataset.Builder db = new Dataset.Builder(presentation);
        db.setValue(parsed.passwordId, null, presentation);
        if (parsed.usernameId != null) db.setValue(parsed.usernameId, null, presentation);
        db.setAuthentication(authIntent);

        return new FillResponse.Builder().addDataset(db.build()).build();
    }
}
