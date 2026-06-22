package com.paranoiaworks.unicus.android.sse.components;

import android.graphics.Rect;
import android.text.method.TransformationMethod;
import android.view.View;

/**
 * Display-only line wrapper: inserts a '\n' every {@code every} characters into the text that is
 * <em>shown</em> by the view, while the view's real text ({@code getText()}) stays untouched.
 *
 * <p>Purpose: laying out one very long break-less string (e.g. an encrypted Base32/Base62 blob) in a
 * TextView/EditText is O(n&sup2;) because the line breaker has no break opportunities to wrap on.
 * Feeding the layout engine pre-broken text makes it ~linear (measured ~16x faster at 50k chars),
 * and because this is a {@link TransformationMethod} the underlying data is unaffected — clipboard,
 * file output and decryption keep reading the original, newline-free string.
 *
 * <p>NOTE: this transformation changes the <em>length</em> of the shown text, which desynchronises the
 * caret/selection of a freely-editable EditText (Android maps those by raw index, 1:1, like
 * {@code PasswordTransformationMethod}'s dots). Use it only on text that is not being edited in place
 * (i.e. remove it before switching a field into an editable mode).
 *
 * @author Paranoia Works
 */
public class DisplayLineWrapTransformation implements TransformationMethod {

    private final int every;

    public DisplayLineWrapTransformation(int every) {
        this.every = every > 0 ? every : 64;
    }

    @Override
    public CharSequence getTransformation(CharSequence source, View view) {
        if (source == null) return source;
        int len = source.length();
        if (len <= every) return source;
        StringBuilder b = new StringBuilder(len + len / every + 1);
        for (int i = 0; i < len; i++) {
            b.append(source.charAt(i));
            if ((i + 1) % every == 0 && (i + 1) < len) b.append('\n');
        }
        return b;
    }

    @Override
    public void onFocusChanged(View view, CharSequence sourceText, boolean focused, int direction, Rect previouslyFocusedRect) {
        // no-op
    }
}
