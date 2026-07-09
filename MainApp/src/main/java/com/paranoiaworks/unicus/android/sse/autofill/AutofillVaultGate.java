package com.paranoiaworks.unicus.android.sse.autofill;

import android.os.SystemClock;

import com.paranoiaworks.unicus.android.sse.dao.VaultV2;
import com.paranoiaworks.unicus.android.sse.misc.StringSentinel;
import com.paranoiaworks.unicus.android.sse.utils.DBHelper;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;

import java.util.ArrayList;

/**
 * Process-global holder for the Password-Vault autofill session.
 *
 * <p>The autofill feature is deliberately <em>read-only</em>: it decrypts the existing vault blob to
 * offer credentials and never writes anything back (no SaveInfo, no DB update). This class keeps the
 * single piece of session state that must outlive a single fill request — the unlocked
 * {@link Encryptor} (master keys derived from the user's vault password) — behind an auto-lock timeout.
 *
 * <p>Coexistence with an open {@code PasswordVaultActivity}: the vault's in-memory strings are held in
 * {@link StringSentinel} objects keyed by the process-global group {@link VaultV2#SS_GROUP_ID}. That
 * activity regenerates the group key on enter and destroys it on exit. This gate therefore
 * <strong>only ever</strong> calls {@link StringSentinel#init(int)} when the group is not already
 * initialised, and <strong>never</strong> calls {@code destroy(...)} — a freshly deserialized vault
 * simply joins whatever key generation is current, so the autofill loader and an open vault activity
 * never invalidate each other's data (see PasswordVaultActivity's identical guard).
 *
 * <p>Thread-safety: autofill requests arrive on binder threads; every accessor is {@code synchronized}
 * on the class.
 *
 * @author Paranoia Works
 * @version 1.0.0 (autofill v1 — read-only)
 */
public final class AutofillVaultGate {

    /** Auto-lock: how long the unlocked encryptor is retained after the last unlock, in minutes.
     *  0 = lock immediately (one unlock per fill request); &lt;0 = never auto-lock while the process lives. */
    private static Encryptor sessionEncryptor;
    private static long unlockedAtNanos;
    private static int lockTimeoutMinutes;

    private AutofillVaultGate() {}

    /**
     * Cache the encryptor obtained from a successful password entry as the current autofill session.
     * A previously cached encryptor (if any) is wiped first.
     *
     * @param encryptor      the unlocked vault encryptor (ownership transfers to the gate)
     * @param timeoutMinutes auto-lock timeout (see field docs)
     */
    public static synchronized void setUnlocked(Encryptor encryptor, int timeoutMinutes) {
        wipe();
        sessionEncryptor = encryptor;
        lockTimeoutMinutes = timeoutMinutes;
        unlockedAtNanos = SystemClock.elapsedRealtimeNanos();
    }

    /** @return true if an unlocked, non-expired encryptor is currently held. */
    public static synchronized boolean isUnlocked() {
        if (sessionEncryptor == null) return false;
        if (isExpired()) {
            wipe();
            return false;
        }
        return true;
    }

    /**
     * Load the current vault, decrypting it read-only with the cached session encryptor. A fresh copy
     * is deserialized on every call (typical vaults decrypt in milliseconds) so the returned object
     * always reflects the persisted state and nothing decrypted is retained between requests.
     *
     * @return the vault, or {@code null} if locked/expired, if there is no vault yet, or on any
     *         decrypt/format error (callers treat null as "offer unlock" or "no data").
     */
    public static synchronized VaultV2 loadVaultReadOnly(DBHelper dbHelper) {
        if (!isUnlocked()) return null;
        try {
            ArrayList otherData = new ArrayList();
            byte[] blob = dbHelper.getBlobData(VaultReadOnlyLoader.PWV_DBPREFIX, null, otherData);
            if (blob == null) return null;
            int version = ((Integer) otherData.get(0)).intValue();
            return VaultReadOnlyLoader.decryptVault(blob, version, sessionEncryptor);
        } catch (Throwable t) {
            // Never leak backend exceptions into the autofill pipeline; a null simply yields no data.
            return null;
        }
    }

    /** Wipe and forget the current session (master keys zeroed). Safe to call when already locked. */
    public static synchronized void wipe() {
        if (sessionEncryptor != null) {
            Encryptor tmp = sessionEncryptor;
            sessionEncryptor = null;
            try {
                tmp.wipeMasterKeys();
            } catch (Throwable ignore) {
            }
        }
        unlockedAtNanos = 0;
    }

    private static boolean isExpired() {
        if (lockTimeoutMinutes < 0) return false;          // never auto-lock
        if (lockTimeoutMinutes == 0) return true;          // lock immediately (single-use)
        long elapsedSec = (SystemClock.elapsedRealtimeNanos() - unlockedAtNanos) / 1_000_000_000L;
        return elapsedSec >= (long) lockTimeoutMinutes * 60L;
    }
}
