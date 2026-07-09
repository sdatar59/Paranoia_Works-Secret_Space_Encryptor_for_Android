package com.paranoiaworks.unicus.android.sse.autofill;

import com.paranoiaworks.unicus.android.sse.dao.VaultV2;
import com.paranoiaworks.unicus.android.sse.misc.StringSentinel;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;

/**
 * Stateless read-only decryptor for the persisted Password-Vault blob.
 *
 * <p>Mirrors the current-format branch of {@code PasswordVaultActivity.deserializeVault} but without
 * any of its write/migration side effects — this is a pure "blob → VaultV2" function used by the
 * autofill session. Only the current on-disk format version is supported ({@link #PWV_FORMAT_VERSION});
 * an older, not-yet-migrated vault must be opened once in the Password Vault app so its normal
 * migration path runs. That keeps all format-upgrade logic in one place.
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
public final class VaultReadOnlyLoader {

    /** Must stay in sync with {@code PasswordVaultActivity.PWV_DBPREFIX}. */
    public static final String PWV_DBPREFIX = "PASSWORD_VAULT";

    /** Must stay in sync with {@code PasswordVaultActivity.PWV_FORMAT_VERSION}. */
    public static final int PWV_FORMAT_VERSION = 4;

    private VaultReadOnlyLoader() {}

    /**
     * Decrypt and inflate a vault blob into a {@link VaultV2}.
     *
     * @param blob       the raw BLOB_REP payload
     * @param version    the stored format version (from BLOB_REP.VERSION)
     * @param encryptor  the unlocked vault encryptor
     * @return the vault
     * @throws Exception on unsupported version, wrong password (MAC failure), or corrupt data
     */
    public static VaultV2 decryptVault(byte[] blob, int version, Encryptor encryptor) throws Exception {
        if (version != PWV_FORMAT_VERSION)
            throw new UnsupportedOperationException("Unsupported vault format version: " + version);

        // Ensure the in-memory StringSentinel group exists, but NEVER re-key it if the vault app (or a
        // previous autofill load) already initialised it — re-keying would break a vault open elsewhere.
        if (!StringSentinel.isInitialized(VaultV2.SS_GROUP_ID))
            StringSentinel.init(VaultV2.SS_GROUP_ID);

        byte[] decrypted = encryptor.decryptEAXWithAlgCodeAndKdfV4(blob);
        try {
            Object obj = Encryptor.decompressObjectLZMA(decrypted);
            if (!(obj instanceof VaultV2))
                throw new UnsupportedOperationException("Unexpected vault object type");
            VaultV2 vault = (VaultV2) obj;
            vault.notifyFolderDataSetChanged();
            return vault;
        } finally {
            java.util.Arrays.fill(decrypted, (byte) 0);
        }
    }
}
