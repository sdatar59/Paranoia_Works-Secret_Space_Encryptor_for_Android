package com.paranoiaworks.unicus.android.sse.dao;

import android.content.Context;
import android.content.res.Resources;

import com.paranoiaworks.unicus.android.sse.R;
import com.paranoiaworks.unicus.android.sse.StaticApp;
import com.paranoiaworks.unicus.android.sse.config.SettingsUpdater;
import com.paranoiaworks.unicus.android.sse.utils.DBHelper;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

import java.io.IOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Keeps Application Settings
 * 
 * @author Paranoia Works
 * @version 1.3.2
 * @related DB table BLOB_REP(ID = SETTINGS), data.xml
 */
public class SettingDataHolder implements Serializable {

	private static final long serialVersionUID = 10L;	
	public static final String SDH_DBPREFIX = "SETTINGS";
	private static Lock lock = new ReentrantLock();
	private static SettingDataHolder INSTANCE = null;
	private static Map<String, Object> sessionCacheObjectMap = null;
		
	private long dateCreated;
	private Map<String, String> data = new HashMap<String, String>();
	private Map<String, Object> persistentDataObjectMap;
	private transient DBHelper dbHelper;

	// --- Application Launch Protection (settings-at-rest encryption) ------------------------------
	// When protection is on, the serialized+XZ blob is AES-256/EAX encrypted (Encryptor.encryptSettingsBlob)
	// under a key derived from the launch password. Neither of these fields is serialized (transient), so the
	// secret never lands on disk and the locked/placeholder state is per-process only.
	private transient byte[] sessionPasswordSHA3; // SHA3-512 of the launch password (in-RAM session secret)
	private transient boolean locked;             // true = encrypted store not yet unlocked; INSTANCE holds defaults only

	/** DB id of the small cleartext mirror of the autofill flags (so autofill can work before app unlock). */
	public static final String AUTOFILL_PUBLIC_DBPREFIX = "AUTOFILL_PUBLIC";

	private SettingDataHolder() 
	{
		this.dateCreated = System.currentTimeMillis();
	}	 

	private static void init(DBHelper dbHelper)
	{
		if(!dbHelper.isDBReady()) throw new Error("DB is not ready");

		// A launch-protected store is AES/EAX encrypted and cannot be decoded here (no password yet).
		// In that case INSTANCE becomes a LOCKED placeholder holding only default values: it must never be
		// persisted (save() is a no-op while locked, so it can't clobber the real encrypted blob) and the
		// caller (LauncherActivity) must unlock() before the real settings are available.
		boolean encrypted = isStoredSettingsEncrypted(dbHelper);
		SettingDataHolder sdhTemp = encrypted ? null : loadSDH(dbHelper); // try to load from DB

		if (sdhTemp != null) {
			INSTANCE = sdhTemp;
		}
		else {
			INSTANCE = new SettingDataHolder(); // fresh store, or a locked placeholder for an encrypted one
			if (encrypted) INSTANCE.locked = true;
		}

		INSTANCE.setDBHelper(dbHelper);
		INSTANCE.loadDefaultValues();

		if (!INSTANCE.locked) SettingsUpdater.update(INSTANCE);
	}

	/** Get only instance of the SettingDataHolder */
	public static synchronized SettingDataHolder getInstance(DBHelper dbHelper)
	{
		lock.lock();
		try {
			if(INSTANCE == null) init(dbHelper);
			return INSTANCE;
		} finally {
			lock.unlock();
		}
	}

	/** Get Session Data Object if Available */
	public static Object getSessionCacheObject(String key)
	{
		if(sessionCacheObjectMap == null ) createSessionCacheObjectMap();
		return sessionCacheObjectMap.get(key);
	}

	/** Add or Replace Session Data Object */
	public static void addOrReplaceSessionCacheObject(String key, Object dataObject)
	{
		if(sessionCacheObjectMap == null ) createSessionCacheObjectMap();
		Object test = sessionCacheObjectMap.get(key);
		if(test != null) sessionCacheObjectMap.remove(key);
		sessionCacheObjectMap.put(key, dataObject);
	}

	/** Replace current Instance with new - only for really special tasks */
	public void replaceInstance(SettingDataHolder injectedSdh)
	{
		lock.lock();
		INSTANCE = injectedSdh;
		save();
		init(dbHelper);
		lock.unlock();
	}

	/** Get DBHelper */
	public DBHelper getDBHelper()
	{
		return this.dbHelper;
	}

	/** Set DBHelper */
	private void setDBHelper(DBHelper dbHelper)
	{
		this.dbHelper = dbHelper;
	}
	
	/** Get data when SettingDataHolder object has been created */
	public long getDateCreated() {
		return dateCreated;
	}
	
	/** Get number of stored Settings Items */
	public int getItemsCount() {
		return data.size();
	}
	
	/** Get Item by Category and Item names - as String value */
	public String getItem(String categoryName, String itemName)
	{
		String itemCode = categoryName + ":" + itemName;
		return data.get(itemCode);
	}
	
	/** Get Item by Category and Item names - as int value */
	public int getItemAsInt(String categoryName, String itemName)
	{
		return Integer.parseInt(getItem(categoryName, itemName));
	}
	
	/** Get Item by Category and Item names - as boolean value */
	public boolean getItemAsBoolean(String categoryName, String itemName)
	{
		String boolString = getItem(categoryName, itemName);
		if(boolString == null) return false;
		return Boolean.parseBoolean(boolString);
	}
	
	/** Add or Replace Item identified by Category and Item names */
	public void addOrReplaceItem(String categoryName, String itemName, String item)
	{
		lock.lock();
		try {
			String itemCode = categoryName + ":" + itemName;
			String test = data.get(itemCode);
			if(test != null) data.remove(itemCode);
			data.put(itemCode, item);
		} finally {
			lock.unlock();
		}
	}
	
	/** Get Item Value NAME (for selector) */
	public String getItemValueName(String categoryName, String itemName)
	{
		return getItemValueNames(categoryName, itemName).get(
				Integer.parseInt(getItem(categoryName, itemName)));
	}
	
	/** Get Item Value Names List */
	public List<String> getItemValueNames(String categoryName, String itemName)
	{
		List<String> names = new ArrayList<String>();
		Context cn = dbHelper.getContext();
		Resources res = cn.getResources();
    	String[] settingsItemsTemp = res.getStringArray(R.array.settings_items_pro);
    	
        for(String settingItem : settingsItemsTemp) 
        { 
        	String[] parAndDir = settingItem.split("!!");
        	String[] parameters = parAndDir[0].split("\\|\\|");
        	if(!parameters[0].equals(categoryName) || !parameters[1].equals(itemName)) continue;	
        	names = Arrays.asList(parameters[4].split("\\|"));
        }
        return names;
	}
	
	/** Get Persistent Data Object */
	public Object getPersistentDataObject(String key)
	{
		if(persistentDataObjectMap == null ) createPersistentDataObjectMap();
		return persistentDataObjectMap.get(key);
	}

	/** Get Persistent Data Object as Boolean */
	public boolean getPersistentDataObjectAsBoolean(String key)
	{
		Boolean bool = (Boolean)getPersistentDataObject(key);
		if(bool == null) return false;
		return bool;
	}
	
	/** Add or Replace Persistent Data Object */
	public void addOrReplacePersistentDataObject(String key, Object dataObject)
	{
		lock.lock();
		try {
			if(persistentDataObjectMap == null ) createPersistentDataObjectMap();
			Object test = persistentDataObjectMap.get(key);
			if(test != null) persistentDataObjectMap.remove(key);
			persistentDataObjectMap.put(key, dataObject);
		} finally {
			lock.unlock();
		}
	}

	public int getLicenceLevel() {
		Integer licenseLevel = (Integer)getPersistentDataObject(StaticApp.LICENSE_LEVEL_TAG);
		if(licenseLevel != null) return licenseLevel;
		else return 0;
	}

	private void createPersistentDataObjectMap()
	{
		persistentDataObjectMap = Collections.synchronizedMap(new HashMap<String, Object>());
	}

	private static void createSessionCacheObjectMap()
	{
		sessionCacheObjectMap = Collections.synchronizedMap(new HashMap<String, Object>());
	}
		
	/** Get default values for the newly created SettingDataHolder object or Update Current (from data.xml) */
	private void loadDefaultValues()
	{
		Context cn = dbHelper.getContext();
		Resources res = cn.getResources();
    	String[] settingsItemsTemp = res.getStringArray(R.array.settings_items_pro);
    	
    	String itemCode = null;
    	String[] parameters = null;
    	String defaultValue = null;
    	
        for(String settingItem : settingsItemsTemp) 
        { 
        	String[] parAndDir = settingItem.split("!!");
        	parameters = parAndDir[0].split("\\|\\|");
        	itemCode = parameters[0] + ":" + parameters[1];
        	defaultValue = parameters[parameters.length - 1];
    		
    		if(data.get(itemCode) != null) continue;
    		data.put(itemCode, defaultValue);   	
        } 
	}
	
	/** Load SettingDataHolder object from DB*/
	private static SettingDataHolder loadSDH(DBHelper dbHelper)
	{
		try {
			StringBuffer dbhs = new StringBuffer();
			ArrayList otherData = new ArrayList();
			byte[] sdh = dbHelper.getBlobData(SDH_DBPREFIX, dbhs, otherData);
			int version = ((Integer)otherData.get(0)).intValue();

			SettingDataHolder settingDataHolder = null;

			if(version == 0)
				settingDataHolder = (SettingDataHolder)Encryptor.unzipObject(sdh, null);
			else if(version == 1)
				settingDataHolder = (SettingDataHolder)Encryptor.decompressObjectLZMA(sdh);

			return settingDataHolder;

		} catch (Exception e) {
			e.printStackTrace();
		}
		return null;
	}
	
	/** Save SettingDataHolder object to DB*/
	public synchronized void save()
	{
		lock.lock();
		try {
			SettingDataHolder sdhForSave = INSTANCE;
			if(sdhForSave == null || sdhForSave.getItemsCount() < 1) throw new Error("sdhForSave is invalid");

			// Never persist a locked placeholder - it only holds defaults and would clobber the real
			// encrypted store with a bogus plaintext blob.
			if(sdhForSave.locked) return;

			// Application Launch Protection: encrypt the blob iff protection is ON (persisted flag) AND we
			// hold the session secret. The persisted flag is authoritative for "protection on"; the on-disk
			// leading byte (0xFD plaintext vs 0x01 encrypted) is therefore a faithful shadow of it.
			boolean protectionOn = sdhForSave.getItemAsBoolean("SC_Common", "SI_AppStartProtection");
			if(protectionOn && sdhForSave.sessionPasswordSHA3 == null) return; // no-downgrade: refuse to write plaintext over a protected store without the credential

			byte[] xz = Encryptor.compressObjectLZMA(sdhForSave);
			byte[] blob;
			if(protectionOn) {
				blob = Encryptor.createSettingsCipher().encryptSettingsBlob(xz, sdhForSave.sessionPasswordSHA3);
				Arrays.fill(xz, (byte) 0);
			} else {
				blob = xz;
			}
			dbHelper.insertUpdateBlobData(SDH_DBPREFIX, blob, 1);

			writeAutofillPublicMirror(sdhForSave);
		} catch (Exception e) {
			e.printStackTrace();
		} finally {
			lock.unlock();
		}
	}

	// --- Application Launch Protection API -------------------------------------------------------

	/** True if the settings blob stored in the DB is in the encrypted (launch-protected) format. */
	public static boolean isStoredSettingsEncrypted(DBHelper dbHelper)
	{
		try {
			byte[] blob = dbHelper.getBlobData(SDH_DBPREFIX);
			return Encryptor.isEncryptedSettingsBlob(blob);
		} catch (Throwable t) {
			return false;
		}
	}

	/** True if the current INSTANCE is a locked placeholder (encrypted store not yet unlocked this session). */
	public boolean isLocked() { return locked; }

	/** True if a launch-password session secret is held (protection armed this session). */
	public boolean hasSessionPassword() { return sessionPasswordSHA3 != null; }

	/** Arm the session secret from the launch password (in memory only; call save() to persist encrypted). */
	public void setSessionPassword(char[] password)
	{
		lock.lock();
		try {
			if(sessionPasswordSHA3 != null) Arrays.fill(sessionPasswordSHA3, (byte) 0);
			sessionPasswordSHA3 = deriveSessionSecret(password);
			locked = false;
		} finally {
			lock.unlock();
		}
	}

	/** Wipe the session secret (protection disabled this session). */
	public void clearSessionPassword()
	{
		lock.lock();
		try {
			if(sessionPasswordSHA3 != null) { Arrays.fill(sessionPasswordSHA3, (byte) 0); sessionPasswordSHA3 = null; }
		} finally {
			lock.unlock();
		}
	}

	/** Constant-time check that the given password matches this session's launch password. */
	public boolean verifySessionPassword(char[] password)
	{
		if(sessionPasswordSHA3 == null) return false;
		byte[] candidate = deriveSessionSecret(password);
		boolean ok = Helpers.isEqualTimeConstant(candidate, sessionPasswordSHA3);
		Arrays.fill(candidate, (byte) 0);
		return ok;
	}

	/**
	 * Unlock a launch-protected settings store: decrypt the stored blob with the given password and, on
	 * success, install the decrypted holder as the INSTANCE and arm the session secret. Returns false on a
	 * wrong password (EAX tag failure) or corrupt data, leaving the current (locked) INSTANCE untouched.
	 */
	public static synchronized boolean unlock(DBHelper dbHelper, char[] password)
	{
		lock.lock();
		byte[] sha3 = null;
		try {
			byte[] blob = dbHelper.getBlobData(SDH_DBPREFIX);
			if(!Encryptor.isEncryptedSettingsBlob(blob)) return false;

			sha3 = deriveSessionSecret(password);
			byte[] xz = Encryptor.createSettingsCipher().decryptSettingsBlob(blob, sha3); // throws on wrong password
			SettingDataHolder decoded = (SettingDataHolder) Encryptor.decompressObjectLZMA(xz);
			Arrays.fill(xz, (byte) 0);

			decoded.setDBHelper(dbHelper);
			decoded.loadDefaultValues();
			decoded.sessionPasswordSHA3 = sha3;
			sha3 = null; // ownership transferred to the decoded instance
			decoded.locked = false;

			INSTANCE = decoded;
			SettingsUpdater.update(INSTANCE);
			return true;
		} catch (Throwable t) {
			return false;
		} finally {
			if(sha3 != null) Arrays.fill(sha3, (byte) 0);
			lock.unlock();
		}
	}

	/** SHA3-512 of the code-point-normalised password bytes - the session secret / Argon2 input. */
	private static byte[] deriveSessionSecret(char[] password)
	{
		char[] cp = Encryptor.convertToCodePoints(password);
		byte[] pb = Helpers.toBytes(cp, true);
		byte[] sha3 = Encryptor.getSHA3Hash(pb, 512);
		Arrays.fill(pb, (byte) 0);
		Arrays.fill(cp, ' ');
		return sha3;
	}

	// --- Cleartext autofill mirror ---------------------------------------------------------------
	// Autofill (SSEAutofillService / AutofillUnlockActivity) can run before the app-launch SDH is unlocked,
	// so the two flags it needs are mirrored here in the clear. This is the only settings data readable while
	// protection is on and the app has not been unlocked in the current process (an accepted, minimal leak).

	/** Write the small cleartext mirror of the autofill flags. Best-effort. */
	private void writeAutofillPublicMirror(SettingDataHolder sdh)
	{
		try {
			boolean enabled = sdh.getItemAsBoolean("SC_PasswordVault", "SI_EnableAutofill");
			int lockTime = 0;
			try { lockTime = sdh.getItemAsInt("SC_PasswordVault", "SI_AutofillLockTime"); } catch (Exception e) { /* keep 0 */ }
			byte[] rec = new byte[] {
					(byte)(enabled ? 1 : 0),
					(byte)((lockTime >> 24) & 0xFF),
					(byte)((lockTime >> 16) & 0xFF),
					(byte)((lockTime >> 8) & 0xFF),
					(byte)(lockTime & 0xFF)
			};
			dbHelper.insertUpdateBlobData(AUTOFILL_PUBLIC_DBPREFIX, rec, 1);
		} catch (Throwable t) {
			// mirror is best-effort
		}
	}

	/** Read the cleartext autofill mirror: {enabled(0/1), lockTime} or null if not present. */
	public static int[] readAutofillPublicFlags(DBHelper dbHelper)
	{
		try {
			byte[] rec = dbHelper.getBlobData(AUTOFILL_PUBLIC_DBPREFIX);
			if(rec == null || rec.length < 5) return null;
			int lockTime = ((rec[1] & 0xFF) << 24) | ((rec[2] & 0xFF) << 16) | ((rec[3] & 0xFF) << 8) | (rec[4] & 0xFF);
			return new int[]{ rec[0] & 0xFF, lockTime };
		} catch (Throwable t) {
			return null;
		}
	}
}
