package com.paranoiaworks.unicus.android.sse.autofill;

import android.app.assist.AssistStructure;
import android.os.Build;
import android.text.InputType;
import android.view.autofill.AutofillId;

import androidx.annotation.RequiresApi;

import java.util.Locale;

/**
 * Walks an {@link AssistStructure} to locate the username and password fields to fill and to identify
 * the requesting website/app.
 *
 * <p>Detection order per field: W3C/Android autofill hints first (the reliable signal that a well-formed
 * form provides), then a heuristic fallback over inputType + the hint text / resource-entry id / HTML
 * attributes (for the many apps and pages that set no hints). The first web domain encountered anywhere
 * in the tree is taken as the request's domain.
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
@RequiresApi(api = Build.VERSION_CODES.O)
public final class AutofillStructureParser {

    /** Parsed result. A request is "fillable" iff {@link #passwordId} is non-null. */
    public static final class Parsed {
        public AutofillId usernameId;
        public AutofillId passwordId;
        public String webDomain;   // lower-case host or null
        public boolean sawUsernameHint;
    }

    private final Parsed result = new Parsed();

    public Parsed parse(AssistStructure structure) {
        int windows = structure.getWindowNodeCount();
        for (int i = 0; i < windows; ++i) {
            traverse(structure.getWindowNodeAt(i).getRootViewNode());
        }
        return result;
    }

    private void traverse(AssistStructure.ViewNode node) {
        if (node == null) return;

        if (result.webDomain == null) {
            String wd = node.getWebDomain();
            if (wd != null && wd.length() > 0) result.webDomain = normalizeHost(wd);
        }

        classify(node);

        for (int i = 0; i < node.getChildCount(); ++i) {
            traverse(node.getChildAt(i));
        }
    }

    private void classify(AssistStructure.ViewNode node) {
        AutofillId id = node.getAutofillId();
        if (id == null) return;

        // Only fillable text inputs are of interest.
        int type = node.getInputType();
        int cls = type & InputType.TYPE_MASK_CLASS;
        boolean isTextClass = (cls == InputType.TYPE_CLASS_TEXT);

        // 1) Explicit autofill hints (strongest signal).
        String[] hints = node.getAutofillHints();
        if (hints != null) {
            for (String h : hints) {
                if (h == null) continue;
                String lh = h.toLowerCase(Locale.ROOT);
                if (isPasswordHint(lh)) { setPassword(id); return; }
                if (isUsernameHint(lh)) { setUsername(id); return; }
            }
        }

        if (!isTextClass) return;

        // 2) Heuristic fallback: inputType variation + textual cues.
        boolean passwordVariation = isPasswordInputType(type);
        String cues = collectCues(node);

        if (passwordVariation || containsAny(cues, "password", "passwd", "pwd", "passcode", "pincode")
                || containsToken(cues, "pin")) {
            setPassword(id);
        } else if (containsAny(cues, "email", "e-mail", "username", "user name", "userid", "user id",
                "user_id", "login", "account", "phone", "mobile")) {
            setUsername(id);
        }
    }

    // --- classification helpers -------------------------------------------------------------------

    private static boolean isPasswordHint(String h) {
        return h.contains("password"); // covers "password", "current-password", "new-password"
    }

    private static boolean isUsernameHint(String h) {
        return h.equals("username") || h.contains("emailaddress") || h.equals("email")
                || h.contains("username") || h.contains("email");
    }

    private static boolean isPasswordInputType(int type) {
        int cls = type & InputType.TYPE_MASK_CLASS;
        int var = type & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_TEXT) {
            return var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        if (cls == InputType.TYPE_CLASS_NUMBER) {
            return (type & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return false;
    }

    /** Gather lower-case textual cues from hint text, resource id entry, and HTML attributes. */
    private static String collectCues(AssistStructure.ViewNode node) {
        StringBuilder sb = new StringBuilder();
        CharSequence hint = node.getHint();
        if (hint != null) sb.append(hint).append(' ');
        String idEntry = node.getIdEntry();
        if (idEntry != null) sb.append(idEntry).append(' ');
        if (node.getHtmlInfo() != null && node.getHtmlInfo().getAttributes() != null) {
            for (android.util.Pair<String, String> attr : node.getHtmlInfo().getAttributes()) {
                if (attr.second != null) sb.append(attr.second).append(' ');
                if (attr.first != null) sb.append(attr.first).append(' ');
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String hay, String... needles) {
        if (hay == null) return false;
        for (String n : needles) if (hay.contains(n)) return true;
        return false;
    }

    /**
     * True if a needle appears as a whole word (no letter immediately before or after). Used for short,
     * ambiguous cues like "pin" that would otherwise substring-match unrelated ids such as "shipping",
     * "shopping" or "coping". Underscores and digits count as boundaries (e.g. "user_pin", "pin2").
     */
    private static boolean containsToken(String hay, String... needles) {
        if (hay == null) return false;
        for (String n : needles) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?<![a-z])" + java.util.regex.Pattern.quote(n) + "(?![a-z])").matcher(hay);
            if (m.find()) return true;
        }
        return false;
    }

    private void setPassword(AutofillId id) {
        if (result.passwordId == null) result.passwordId = id;
    }

    private void setUsername(AutofillId id) {
        result.sawUsernameHint = true;
        if (result.usernameId == null) result.usernameId = id;
    }

    static String normalizeHost(String domain) {
        String h = AutofillMatcher.extractHost(domain.toLowerCase(Locale.ROOT));
        return h;
    }
}
