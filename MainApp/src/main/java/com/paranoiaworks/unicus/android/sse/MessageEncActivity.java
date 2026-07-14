package com.paranoiaworks.unicus.android.sse;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.PowerManager;
import android.text.ClipboardManager;
import android.text.Editable;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.ArrowKeyMovementMethod;
import android.text.method.KeyListener;
import android.text.method.ScrollingMovementMethod;
import android.text.method.TransformationMethod;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnFocusChangeListener;
import android.view.ViewGroup;
import android.view.ViewGroup.LayoutParams;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.paranoiaworks.android.sse.interfaces.Lockable;
import com.paranoiaworks.unicus.android.sse.components.ChoiceDialog;
import com.paranoiaworks.unicus.android.sse.components.DisplayLineWrapTransformation;
import com.paranoiaworks.unicus.android.sse.components.ImageToast;
import com.paranoiaworks.unicus.android.sse.components.PasswordDialog;
import com.paranoiaworks.unicus.android.sse.components.ScreenLockDialog;
import com.paranoiaworks.unicus.android.sse.components.SelectionDialog;
import com.paranoiaworks.unicus.android.sse.components.SimpleHTMLDialog;
import com.paranoiaworks.unicus.android.sse.components.SimpleWaitDialog;
import com.paranoiaworks.unicus.android.sse.components.SteganogramSettingsDialog;
import com.paranoiaworks.unicus.android.sse.dao.ActivityMessage;
import com.paranoiaworks.unicus.android.sse.dao.KEMDataModel;
import com.paranoiaworks.unicus.android.sse.dao.PasswordAttributes;
import com.paranoiaworks.unicus.android.sse.misc.CryptFile;
import com.paranoiaworks.unicus.android.sse.misc.CryptFileWrapper;
import com.paranoiaworks.unicus.android.sse.services.ObjectKeeperDummyService;
import com.paranoiaworks.unicus.android.sse.utils.ComponentProvider;
import com.paranoiaworks.unicus.android.sse.utils.Encryptor;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;
import com.paranoiaworks.unicus.android.sse.utils.TEChangeResolver;
import java.io.File;
import java.io.UnsupportedEncodingException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.zip.DataFormatException;

import androidx.annotation.RequiresApi;
import androidx.documentfile.provider.DocumentFile;

import sse.org.bouncycastle.crypto.InvalidCipherTextException;

/**
 * Message Encryptor activity class
 *
 * @author Paranoia Works
 */
public class MessageEncActivity extends CryptActivity implements Lockable {

    private int encryptAlgorithmCode;
    private int stegoAlgorithm;
    private boolean hideInfoMessages;
    private boolean askOnLeave;
    private int finalEncoding;
    private int compression;
    private int addWhiteSpace;
    private int lockOnPause = -1;
    private File steganogramsDir;
    private File carrierImagesDir;
    private Encryptor.SteganogramResult pendingStegoFileResult;
    private View toClipBoardDecButton;
    private View fromClipBoardDecButton;
    private View encryptButton;
    private View decryptButton;
    private View toClipBoardEncButton;
    private View fromClipBoardEncButton;
    private Button passwordButton;
    private Button helpButton;
    private Button fullScreenButton;
    private Button moreOptionsButton;
    private Button cleanButton;
    private EditText encryptedEditText;
    private EditText decryptedEditText;
    private TextView statusBarTV;
    private ViewGroup rootLayout;
    private ViewGroup topContainer;
    private ViewGroup centralContainer;
    private ViewGroup bottomContainer;

    // --- Encrypted field: fast display-only wrapping + tap-to-edit gate (see enterEncDisplayMode/enterEncEditMode) ---
    private boolean encEditMode = false;            // false = fast wrapped display (locked); true = real editing
    private KeyListener encKeyListener;             // the field's original (editable) key listener, restored in edit mode
    private TransformationMethod encWrapTM;         // display-only newline wrapper
    private int encCharsPerLine = 64;               // wrap width in chars, derived from the monospace metrics
    private static final int ENC_EDIT_SLOW_WARN_CHARS = 20000; // warn that editing may be slow above this length

    private PasswordDialog passwordDialog;
    private SelectionDialog moreDialog;
    private Dialog messageAskDialog;
    private ScreenLockDialog sld;
    private Dialog waitDialog;

    LayoutParams tempLayoutParams;

    public static final int MEA_MESSAGE_STATUSTEXT_SET = -2001;
    private static final int MEA_MESSAGE_MOREDIALOG = -2101;
    private static final int MEA_MESSAGE_MOREDIALOG_LOAD = -2102;
    private static final int MEA_MESSAGE_MOREDIALOG_DELETE = -2104;
    private static final int MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM = -2105;
    private static final int MEA_MESSAGE_MOREDIALOG_LOAD_FILE = -2202;
    private static final int MEA_MESSAGE_MOREDIALOG_DELETE_FILE = -2204;
    private static final int MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM_FILE = -2205;
    private static final int MEA_MESSAGE_MOREDIALOG_MAKE_STEGANOGRAM = -2301;
    private static final int MEA_MESSAGE_MOREDIALOG_DECRYPT_STEGANOGRAM = -2302;
    private static final int MEA_MESSAGE_MOREDIALOG_DELETE_STEGANOGRAM = -2303;
    private static final int MEA_MESSAGE_STEGO_ALGORITHM_CHOICE = -2304;
    private static final int MEA_UNIVERSALHANDLER_SHOW_WAITDIALOG = -2401;
    private static final int MEA_UNIVERSALHANDLER_HIDE_WAITDIALOG = -2402;
    private static final int MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG = -2403;
    private static final int MEA_UNIVERSALHANDLER_STEGANOGRAM_MAKE_OUTPUTREPORT = -2404;
    private static final int MEA_UNIVERSALHANDLER_STEGANOGRAM_DECRYPT_SETOUTPUT = -2405;
    private static final int MEA_UNIVERSALHANDLER_STEGO_EXTRACT_FILE_DONE = -2406;
    private static final int MEA_UNIVERSALHANDLER_TEXT_ENCRYPT_SETOUTPUT = -2407;
    private static final int MEA_UNIVERSALHANDLER_URL_ENCRYPT_SETOUTPUT = -2408;
    private static final int MEA_MESSAGE_EXPORT_ENCRYPTED_DIALOG = -2501;
    private static final int MEA_MESSAGE_EXPORT_UNENCRYPTED_DIALOG = -2502;
    private static final int MEA_MESSAGE_IMPORT_ENCRYPTED_DIALOG = -2503;
    private static final int MEA_MESSAGE_IMPORT_UNENCRYPTED_DIALOG = -2504;
    private static final int MEA_HANDLE_CARRIER_PATH = 4001; // request code has to be > 0
    private static final int MEA_HANDLE_BROWSE_FOR_TEXTFILE = 4002;
    private static final int MEA_HANDLE_BROWSE_FOR_STEGANOGRAM = 4003;
    private static final int MEA_HANDLE_BROWSE_FOR_TEXTFILE_UNENCRYPTED = 4004;
    private static final int MEA_HANDLE_SAVE_TO_DIRECTORY_ENCRYPTED = 4005;
    private static final int MEA_HANDLE_SAVE_TO_DIRECTORY_UNENCRYPTED = 4006;
    private static final int MEA_HANDLE_SAVE_STEGO_FILE = 4007;


    public static final String MEA_FILE_EXT = "txt";
    public static final String MEA_STEGANOGRAM_EXT = "jpg";

    public boolean currentEncTextUsed = true;
    private boolean fullScreen = false;
    private boolean sldVeto = false;
    private String lastLoadedFileName = null;
    private String predefinedScreenLockKey = null;
    private TEChangeResolver changeResolver;
    private ObjectKeeperDummyService objectKeeperDummyService = null;
    private int saveStateReason = 0; // 0 - undefined, 1 = pick text file, 2 = pick image, 3 = choose directory


    @Override
    public void onCreate(Bundle savedInstanceState) {
        //this.resolveActivityPreferences("SC_MessageEnc");
        super.onCreate(savedInstanceState);
        this.setContentView(R.layout.la_messageenc);
        this.setTitle(getResources().getString(R.string.common_app_messageEncryptor_name));
        encryptAlgorithmCode = settingDataHolder.getItemAsInt("SC_MessageEnc", "SI_Algorithm");
        stegoAlgorithm = settingDataHolder.getItemAsInt("SC_MessageEnc", "SI_StegoAlgorithm");
        hideInfoMessages = settingDataHolder.getItemAsBoolean("SC_MessageEnc", "SI_HideInfoMessage");
        finalEncoding = settingDataHolder.getItemAsInt("SC_MessageEnc", "SI_FinalEncoding");
        compression = settingDataHolder.getItemAsInt("SC_MessageEnc", "SI_Compression");
        // SI_Compression: 0=Disabled, 1=Auto, 2=LZMA, 3=Kanzi. Set the engine codec globally so it governs
        // text, shareable URLs AND steganograms (all route through Encryptor.encryptPayloadVer3). 'compression
        // >= 1' is the per-call compress flag (Disabled -> no compression). Decode sniffs LZMA vs Kanzi.
        Encryptor.textCompressionCodec = Math.max(0, compression - 1); // 1->AUTO, 2->LZMA, 3->KANZI
        addWhiteSpace = settingDataHolder.getItemAsInt("SC_MessageEnc", "SI_AddWhiteSpace");
        lockOnPause = settingDataHolder.getItemAsInt("SC_MessageEnc", "SI_LockScreenTimeTE");
        askOnLeave = settingDataHolder.getItemAsBoolean("SC_Common", "SI_AskIfReturnToMainPage");

        //Intent - External password
        final android.content.Intent intent = getIntent();
        char[] predefinedPassword = null;
        if (intent != null) {
            predefinedPassword = Helpers.toChars(intent.getCharSequenceExtra(PasswordVaultActivity.PWV_EXTRA_PASSWORD));
            if (predefinedPassword != null) {
                String screenLockKey = intent.getStringExtra(PasswordVaultActivity.PWV_EXTRA_LOCKSCREEN_KEY);

                lockOnPause = intent.getIntExtra(PasswordVaultActivity.PWV_EXTRA_LOCKSCREEN_ON, -1);
                if (lockOnPause > -1) predefinedScreenLockKey = screenLockKey;
                sldVeto = true;
                wipeEncryptor();
            }
        }

        changeResolver = new TEChangeResolver();

        if (!this.isTablet())
            this.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);

        decryptedEditText = (EditText) findViewById(R.id.ME_decryptedEditText);
        decryptedEditText.setBackgroundResource(R.drawable.d_green_border);
        encryptedEditText = (EditText) findViewById(R.id.ME_encryptedEditText);
        encryptedEditText.setBackgroundResource(R.drawable.d_red_border);
        statusBarTV = (TextView) findViewById(R.id.ME_statusBarTextView);
        topContainer = (ViewGroup) findViewById(R.id.ME_topContainer);
        centralContainer = (ViewGroup) findViewById(R.id.ME_centralContainer);
        bottomContainer = (ViewGroup) findViewById(R.id.ME_bottomContainer);
        rootLayout = (ViewGroup) findViewById(R.id.ME_rootLayout);
        decryptedEditText.requestFocus();

        float textSizeMultiplier = 1.0F;
        try {
            textSizeMultiplier = Integer.parseInt(settingDataHolder.getItemValueName("SC_MessageEnc", "SI_FontSizeME").split("::")[0]) / 100.0F;
        } catch (Exception e) {
            e.printStackTrace();
        }
        decryptedEditText.setTextSize(TypedValue.COMPLEX_UNIT_PX, (float) (decryptedEditText.getTextSize() * textSizeMultiplier));
        encryptedEditText.setTextSize(TypedValue.COMPLEX_UNIT_PX, (float) (encryptedEditText.getTextSize() * textSizeMultiplier));
        encryptedEditText.setTypeface(Typeface.MONOSPACE);

        // Encrypted field starts locked in fast wrapped-display mode; a tap (after confirmation) unlocks editing.
        encKeyListener = encryptedEditText.getKeyListener();
        final GestureDetector encTapDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                if (!encEditMode) showEncEditConfirm();
                return false;
            }
        });
        encryptedEditText.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                encTapDetector.onTouchEvent(event); // observe taps; never consume so scroll/edit still work
                return false;
            }
        });
        encryptedEditText.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus && encEditMode) enterEncDisplayMode(); // leaving the field re-locks + re-wraps (fast)
            }
        });
        encryptedEditText.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                int n = computeEncCharsPerLine();
                if (n > 0 && n != encCharsPerLine) {
                    encCharsPerLine = n;
                    if (!encEditMode) refreshEncWrap(); // width changed (e.g. rotation) -> re-fill the line
                }
            }
        });
        encryptedEditText.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ensureEncLayoutComplete(); // pre-Android-10 wrapped-display tail fix, see the method doc
                return true;
            }
        });
        enterEncDisplayMode();

        // Button - Copy Decrypted Message to system clipboard
        toClipBoardDecButton = (View) findViewById(R.id.ME_toClipBoardDecButton);
        toClipBoardDecButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                String text = decryptedEditText.getText().toString().trim();
                if (text.equals("")) {
                    Toast toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_noTextToExport), v);
                    toast.show();

                    blinkDecrypted();
                    return;
                }

                List<String> title = new ArrayList<String>();
                List<Object> tag = new ArrayList<Object>();

                title.add(getResources().getString(R.string.me_copyToClipboard));
                tag.add("me_copyToClipboard_Dec");
                if (android.os.Build.VERSION.SDK_INT >= 21) {
                    title.add(getResources().getString(R.string.me_saveToFile));
                    tag.add("me_saveToFile_Dec");
                }
                title.add(getResources().getString(R.string.me_sendToApp));
                tag.add("me_sendToApp_Dec");

                SelectionDialog exportDecryptedDialog = new SelectionDialog(v, title, null, null, tag,
                        Helpers.capitalizeAllFirstLetters(getResources().getString(R.string.me_decHint)));
                exportDecryptedDialog.setMessageCode(MEA_MESSAGE_EXPORT_UNENCRYPTED_DIALOG);
                if (exportDecryptedDialog != null) exportDecryptedDialog.show();
            }
        });

        // Button - Paste text from clipboard to "decryptedEditText"
        fromClipBoardDecButton = (View) findViewById(R.id.ME_fromClipBoardDecButton);
        fromClipBoardDecButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                List<String> title = new ArrayList<String>();
                List<Object> tag = new ArrayList<Object>();

                title.add(getResources().getString(R.string.me_pasteFromClipboard));
                tag.add("me_pasteFromClipboard_Dec");
                if (android.os.Build.VERSION.SDK_INT >= 21) {
                    title.add(getResources().getString(R.string.me_loadFromFile));
                    tag.add("me_loadFromFile_Dec");
                }

                SelectionDialog importDecryptedDialog = new SelectionDialog(v, title, null, null, tag,
                        Helpers.capitalizeAllFirstLetters(getResources().getString(R.string.me_decHint)));
                importDecryptedDialog.setMessageCode(MEA_MESSAGE_IMPORT_UNENCRYPTED_DIALOG);
                if (importDecryptedDialog != null) importDecryptedDialog.show();
            }
        });

        // Button - Clean Textfield
        cleanButton = (Button) findViewById(R.id.ME_cleanButton);
        cleanButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                decryptedEditText.setText("");
                setEncryptedTextRefreshed("");
                changeResolver.resetLastProcessed();
                currentEncTextUsed = true;
            }
        });

        // Button - Encrypt
        encryptButton = (View) findViewById(R.id.ME_encryptButton);
        encryptButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast toast;
                String text = decryptedEditText.getText().toString().trim();
                if (text.equals("")) {
                    toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_emptyEncTextArea), v);
                    toast.show();

                    blinkDecrypted();

                    return;
                }
                performEncryptText(text);
            }
        });

        // Button - Decrypt
        decryptButton = (View) findViewById(R.id.ME_decryptButton);
        decryptButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                final String text = encryptedEditText.getText().toString().trim();
                if (text.equals("")) {
                    ComponentProvider.getImageToastKO(getResources().getString(R.string.me_emptyDecTextArea), v).show();

                    blinkEncrypted();

                    return;
                }

                if (decryptedEditText.getText().toString().trim().length() > 0 && checkChange()) {
                    Handler decryptTextHandler = new Handler() {
                        public void handleMessage(Message msg) {
                            if (msg.what == 1) {
                                decryptText(text);
                            }
                        }
                    };
                    ComponentProvider.getBaseQuestionDialog(
                            v.getContext(),
                            getResources().getString(R.string.common_continue_text),
                            getResources().getString(R.string.common_replaceText_question),
                            decryptTextHandler,
                            false).show();
                } else {
                    decryptText(text);
                }
            }
        });

        // Button - Copy Encrypted Message to system ClipBoard
        toClipBoardEncButton = (View) findViewById(R.id.ME_toClipBoardEncButton);
        toClipBoardEncButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                String text = encryptedEditText.getText().toString().trim();
                if (text.equals("")) {
                    Toast toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_noTextToExport), v);
                    toast.show();

                    blinkEncrypted();
                    return;
                }

                List<String> title = new ArrayList<String>();
                List<Integer> icon = new ArrayList<Integer>();
                List<Object> tag = new ArrayList<Object>();

                title.add(getResources().getString(R.string.me_copyToClipboard));
                icon.add(null);
                tag.add("me_copyToClipboard_Enc");
                if (android.os.Build.VERSION.SDK_INT >= 21) {
                    title.add(getResources().getString(R.string.me_saveToFile));
                    icon.add(null);
                    tag.add("me_saveToFile_Enc");
                }

                title.add(getResources().getString(R.string.me_sendToApp));
                icon.add(null);
                tag.add("me_sendToApp_Enc");
                title.add(getResources().getString(R.string.me_copyToClipboardAsUrl));
                icon.add(R.drawable.link_icon);   // URL export icon (parity with FE fileactionDialog_encryptAsUrl)
                tag.add("me_copyToClipboardAsUrl_Enc");

                SelectionDialog exportEncryptedDialog = new SelectionDialog(v, title, null, icon, tag,
                        Helpers.capitalizeAllFirstLetters(getResources().getString(R.string.me_encHint)));
                exportEncryptedDialog.setMessageCode(MEA_MESSAGE_EXPORT_ENCRYPTED_DIALOG);
                if (exportEncryptedDialog != null) exportEncryptedDialog.show();
            }
        });

        // Button - Paste text from clipboard to "encryptedEditText"
        fromClipBoardEncButton = (View) findViewById(R.id.ME_fromClipBoardEncButton);
        fromClipBoardEncButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                List<String> title = new ArrayList<String>();
                List<Object> tag = new ArrayList<Object>();

                title.add(getResources().getString(R.string.me_pasteFromClipboard));
                tag.add("me_pasteFromClipboard_Enc");
                if (android.os.Build.VERSION.SDK_INT >= 21) {
                    title.add(getResources().getString(R.string.me_loadFromFile));
                    tag.add("me_loadFromFile_Enc");
                }

                SelectionDialog importEncryptedDialog = new SelectionDialog(v, title, null, null, tag,
                        Helpers.capitalizeAllFirstLetters(getResources().getString(R.string.me_encHint)));
                importEncryptedDialog.setMessageCode(MEA_MESSAGE_IMPORT_ENCRYPTED_DIALOG);
                if (importEncryptedDialog != null) importEncryptedDialog.show();
            }
        });

        // Button - Show "More menu"
        moreOptionsButton = (Button) findViewById(R.id.ME_moreOptionsButton);
        moreOptionsButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                List<String> title = new ArrayList<String>();
                List<String> comment = new ArrayList<String>();
                List<Integer> icon = new ArrayList<Integer>();
                List<Object> tag = new ArrayList<Object>();

                title.add(getResources().getString(R.string.me_moreDialog_loadMessage));
                comment.add(null);
                icon.add(R.drawable.database);
                tag.add("me_moreDialog_loadMessage");
                title.add(getResources().getString(R.string.me_moreDialog_saveMessage));
                comment.add(null);
                icon.add(R.drawable.database);
                tag.add("me_moreDialog_saveMessage");
                title.add(getResources().getString(R.string.me_moreDialog_deleteMessage));
                comment.add(null);
                icon.add(R.drawable.database);
                tag.add("me_moreDialog_deleteMessage");

                File importExportDir = Helpers.getImportExportDir(settingDataHolder);
                if (importExportDir != null) {
                    String commentPrefix = android.os.Build.VERSION.SDK_INT > 27 ? "\uD83D\uDCC2 " : "(dir: ";
                    String commentPostfix = android.os.Build.VERSION.SDK_INT > 27 ? "" : ")";
                    String dirHint = commentPrefix + Helpers.storEmulShorten(importExportDir.getAbsolutePath()) + File.separator + getResources().getString(R.string.textsSubdir) + commentPostfix;
                    title.add(getResources().getString(R.string.me_moreDialog_loadMessageFile));
                    comment.add(dirHint);
                    icon.add(R.drawable.sdcard);
                    tag.add("me_moreDialog_loadMessageFile");
                    title.add(getResources().getString(R.string.me_moreDialog_saveMessageFile));
                    comment.add(dirHint);
                    icon.add(R.drawable.sdcard);
                    tag.add("me_moreDialog_saveMessageFile");
                    title.add(getResources().getString(R.string.me_moreDialog_deleteMessageFile));
                    comment.add(dirHint);
                    icon.add(R.drawable.sdcard);
                    tag.add("me_moreDialog_deleteMessageFile");

                    steganogramsDir = new File(importExportDir.getAbsolutePath() + File.separator + getResources().getString(R.string.steganogramsSubDir));
                    if (!steganogramsDir.exists()) steganogramsDir.mkdirs();
                    String steganogramsDirHint = commentPrefix + Helpers.storEmulShorten(steganogramsDir.getAbsolutePath()) + commentPostfix;

                    String carrierImagePath = (String) settingDataHolder.getPersistentDataObject("STEGANOGRAM_CARRIER_IMAGE_FOLDER");
                    if (carrierImagePath != null)
                        carrierImagesDir = new File(carrierImagePath);
                    if (carrierImagesDir == null || !carrierImagesDir.exists())
                        carrierImagesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);

                    title.add(getResources().getString(R.string.me_moreDialog_importSteganogram));
                    comment.add(steganogramsDirHint);
                    icon.add(R.drawable.steganogram_import);
                    tag.add("me_moreDialog_importSteganogram");
                    title.add(getResources().getString(R.string.me_moreDialog_exportSteganogram));
                    comment.add(steganogramsDirHint);
                    icon.add(R.drawable.steganogram_export);
                    tag.add("me_moreDialog_exportSteganogram");
                    title.add(getResources().getString(R.string.me_moreDialog_deleteSteganogram));
                    comment.add(steganogramsDirHint);
                    icon.add(R.drawable.steganogram_delete);
                    tag.add("me_moreDialog_deleteSteganogram");
                }

                SelectionDialog moreDialog = new SelectionDialog(v, title, comment, icon, tag);
                moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG);
                if (moreDialog != null) moreDialog.show();

                if (importExportDir == null) {
                    Dialog showMessageDialog = ComponentProvider.getShowMessageDialog(v,
                            getResources().getString(R.string.common_invalidPath_text),
                            getResources().getString(R.string.common_importExportPathInvalid)
                                    .replaceAll("<1>", Matcher.quoteReplacement(Helpers.getImportExportPath(settingDataHolder))),
                            ComponentProvider.DRAWABLE_ICON_CANCEL);
                    showMessageDialog.show();
                }
            }
        });

        // Button - Show "Help SimpleHTMLDialog"
        helpButton = (Button) findViewById(R.id.ME_helpButton);
        helpButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                SimpleHTMLDialog simpleHTMLDialog = new SimpleHTMLDialog(v);
                simpleHTMLDialog.addValue("API_VERSION", Integer.toString(android.os.Build.VERSION.SDK_INT));
                simpleHTMLDialog.loadURL(getResources().getString(R.string.helpLink_MessageEncryptor));
                simpleHTMLDialog.show();
            }
        });

        // Full Screen Button
        fullScreenButton = (Button) findViewById(R.id.ME_fullScreenButton);
        fullScreenButton.setOnClickListener(new OnClickListener() {
            @Override
            public synchronized void onClick(View v) {
                Drawable img = null;
                if (fullScreen) {
                    img = getResources().getDrawable(R.drawable.go_fullscreen_cropped);
                    bottomContainer.setVisibility(ViewGroup.VISIBLE);
                    encryptedEditText.setVisibility(ViewGroup.VISIBLE);
                    centralContainer.setVisibility(ViewGroup.VISIBLE);

                    decryptedEditText.setLayoutParams(tempLayoutParams);

                    getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
                } else {
                    if (tempLayoutParams == null)
                        tempLayoutParams = decryptedEditText.getLayoutParams();

                    img = getResources().getDrawable(R.drawable.disable_fullscreen_cropped);
                    bottomContainer.setVisibility(ViewGroup.GONE);
                    encryptedEditText.setVisibility(ViewGroup.GONE);
                    centralContainer.setVisibility(ViewGroup.GONE);

                    RelativeLayout.LayoutParams relativeParams = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT);
                    relativeParams.addRule(RelativeLayout.BELOW, topContainer.getId());
                    decryptedEditText.setLayoutParams(relativeParams);

                    getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
                fullScreenButton.setCompoundDrawablesWithIntrinsicBounds(img, null, null, null);
                fullScreen = !fullScreen;
            }
        });

        // Button - Set Password
        passwordButton = (Button) findViewById(R.id.ME_passwordButton);
        passwordButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (detectDoubleClick()) return;

                passwordDialog = new PasswordDialog(v, PasswordDialog.PD_MODE_SET_PASSWORD, Encryptor.PURPOSE_TEXT_ENCRYPTION);
                passwordDialog.setEncryptAlgorithmCode(encryptAlgorithmCode);
                passwordDialog.setCustomTitle(getResources().getString(R.string.passwordDialog_title_set_session));
                passwordDialog.show();
            }
        });

        decryptedEditText.addTextChangedListener((new TextWatcher() {
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void afterTextChanged(Editable s) {
                setTitleRight(decryptedEditText.getText().length() + " | " + encryptedEditText.getText().length());
                checkChange();
            }
        }));

        encryptedEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                setTitleRight(decryptedEditText.getText().length() + " | " + encryptedEditText.getText().length());
                checkChange();
            }
        });

        // "On Start Set Password"
        if (predefinedPassword == null)
            passwordDialog = new PasswordDialog(this, PasswordDialog.PD_MODE_SET_PASSWORD, Encryptor.PURPOSE_TEXT_ENCRYPTION);
        else {
            passwordDialog = new PasswordDialog(this, PasswordDialog.PD_MODE_SET_PASSWORD, predefinedPassword, Encryptor.PURPOSE_TEXT_ENCRYPTION);
            predefinedPassword = null;
        }
        passwordDialog.setEncryptAlgorithmCode(encryptAlgorithmCode);
        passwordDialog.setCustomTitle(getResources().getString(R.string.passwordDialog_title_set_session));
        passwordDialog.show();

        // Taps on the encrypted field are handled by encTapDetector (set up above): in locked
        // display mode a tap opens the "unlock editing?" confirmation.
    }

    /**
     * Handle Message
     */
    void processMessage() {
        ActivityMessage am = getMessage();
        if (am == null) return;

        int messageCode = am.getMessageCode();
        switch (messageCode) {
            case CryptActivity.COMMON_MESSAGE_SET_ENCRYPTOR:
                wipeEncryptor();
                this.passwordAttributes = (PasswordAttributes) ((List) am.getAttachement()).get(0);
                this.encryptor = (Encryptor) ((List) am.getAttachement()).get(1);
                try {
                    startService(new Intent(this, ObjectKeeperDummyService.class));
                } catch (Exception e) {
                    // Can happen
                }
                ObjectKeeperDummyService.removeTemporaryObject(ObjectKeeperDummyService.APP_ID_TE);
                Drawable bd = getResources().getDrawable(this.passwordAttributes.getDrawableID());
                passwordButton.setBackgroundDrawable(bd);
                passwordButton.setPadding(this.dpToPx(30), this.dpToPx(5), this.dpToPx(30), this.dpToPx(5));
                this.resetMessage();
                break;

            case MessageEncActivity.MEA_MESSAGE_STATUSTEXT_SET:
                setStatusBarText(am.getMainMessage());
                if (encryptedEditText.getTextColors().getDefaultColor() != Color.RED)
                    setEncTextColorBlackOrBlue();
                this.resetMessage();
                break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DECRYPT_STEGANOGRAM: {
                String mm = (String) am.getMainMessage();

                if (mm.equals("me_browseForFile_*?")) {
                    Intent intent = new Intent();
                    intent.setType("image/jpeg");
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setAction(Intent.ACTION_GET_CONTENT);

                    saveStateReason = 2;

                    startActivityForResult(Intent.createChooser(intent, this.getResources().getString(R.string.me_moreDialog_importSteganogram)), MEA_HANDLE_BROWSE_FOR_STEGANOGRAM);
                } else {
                    decryptSteganogram(mm, null);
                }
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_STEGO_ALGORITHM_CHOICE: {
                int selectedAlgo = (Integer) am.getAttachement();
                CryptFileWrapper stegFileForAlgo = (CryptFileWrapper) am.getAttachement2();
                performDecryptSteganogram(stegFileForAlgo, selectedAlgo);
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_HANDLE_CARRIER_PATH: {
                CryptFileWrapper chosenFile = (CryptFileWrapper) am.getAttachement();
                if (chosenFile != null) {
                    if (android.os.Build.VERSION.SDK_INT < 19 && chosenFile.getMode() == CryptFileWrapper.MODE_FILE && chosenFile.getParentFile() != null) {
                        settingDataHolder.addOrReplacePersistentDataObject("STEGANOGRAM_CARRIER_IMAGE_FOLDER", chosenFile.getParentFile().getAbsolutePath());
                        settingDataHolder.save();
                    }

                    try {
                        SteganogramSettingsDialog ssd = new SteganogramSettingsDialog(this, chosenFile, MEA_MESSAGE_MOREDIALOG_MAKE_STEGANOGRAM,
                                stegoAlgorithm, encryptor, null, decryptedEditText.getText().toString().trim());
                        ssd.show();
                    } catch (IllegalStateException e) {
                        showErrorDialog(getResources().getString(R.string.common_invalidImageFile));
                    } catch (Throwable e) {
                        showErrorDialog(e);
                    }
                } else {
                    showErrorDialog(getResources().getString(R.string.common_invalidImageFile));
                }
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_MAKE_STEGANOGRAM: {
                final String inputText = decryptedEditText.getText().toString().trim();

                List<Object> parameters = (List) am.getAttachement();
                final CryptFileWrapper carrierImage = (CryptFileWrapper) parameters.get(0);
                final double imageScale = (Double) parameters.get(1);
                final int jpegQuality = (Integer) parameters.get(2);

                // Generate default filename from carrier image name
                String imageName = carrierImage.getName();
                if (imageName.indexOf(".") < 0) imageName = imageName + ".img";
                String carrierBaseName = imageName.substring(0, imageName.lastIndexOf("."));
                String stegoExt = stegoAlgorithm == Encryptor.STEGO_ALGORITHM_JUNIWARD ? ".juw" : ".f5";
                String defaultFileName = carrierBaseName + stegoExt + ".jpg";

                // Show filename input dialog
                final ChoiceDialog fnDialog = new ChoiceDialog(this, getResources().getString(R.string.common_enterOutputFileName));
                // Select just the base name portion (before the stego extension)
                fnDialog.setTextInput(defaultFileName, 0, carrierBaseName.length());
                fnDialog.setPositiveButton(getResources().getString(R.string.common_ok_text), new Runnable() {
                    @Override
                    public void run() {
                        String chosenFileName = fnDialog.getTextInputValue();
                        if (chosenFileName.isEmpty()) return;
                        performStegoCreate(inputText, carrierImage, imageScale, jpegQuality, chosenFileName);
                    }
                });
                fnDialog.show();
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_EXPORT_ENCRYPTED_DIALOG: {
                Toast toast;
                final String textS = encryptedEditText.getText().toString().trim();
                if (textS.equals("")) {
                    toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_noTextToExport), this);
                    toast.show();

                    blinkEncrypted();

                    return;
                }

                String mainMessage = (String) am.getAttachement();
                if (mainMessage.equals("me_copyToClipboard_Enc")) {
                    Handler continueHandler = new Handler() {
                        public void handleMessage(Message msg) {
                            if (msg.what == 1) {
                                if (setToSystemClipboard(textS)) {
                                    currentEncTextUsed = true;
                                    if (encryptedEditText.getTextColors().getDefaultColor() != Color.RED)
                                        setEncTextColorBlackOrBlue();
                                    if (!hideInfoMessages)
                                        ComponentProvider.getImageToastInfo(getResources().getString(R.string.me_encryptedToClipboard), MessageEncActivity.this).show();
                                }
                            }
                        }
                    };

                    if (checkChange()) {
                        ComponentProvider.getBaseQuestionDialog(
                                this,
                                getResources().getString(R.string.common_continue_text),
                                getResources().getString(R.string.me_redTextWarning),
                                continueHandler,
                                false).show();
                    } else continueHandler.sendMessage(Message.obtain(continueHandler, 1));
                } else if (mainMessage.equals("me_saveToFile_Enc")) {
                    showSAFOutputDirPicker(true);
                } else if (mainMessage.equals("me_sendToApp_Enc")) {
                    Handler continueHandler = new Handler() {
                        public void handleMessage(Message msg) {
                            if (msg.what == 1) {
                                try {
                                    Intent sendIntent = new Intent();
                                    String[] text = {textS};
                                    sendIntent.setAction(Intent.ACTION_SEND);
                                    sendIntent.putExtra(Intent.EXTRA_TEXT, text[0]);
                                    sendIntent.setType("text/plain");
                                    startActivity(Intent.createChooser(sendIntent, getResources().getText(R.string.me_sendToApplication)));
                                    currentEncTextUsed = true;
                                    if (encryptedEditText.getTextColors().getDefaultColor() != Color.RED)
                                        setEncTextColorBlackOrBlue();
                                } catch (Exception e) {
                                    showErrorDialog(e);
                                }
                            }
                        }
                    };

                    if (checkChange()) {
                        ComponentProvider.getBaseQuestionDialog(
                                this,
                                getResources().getString(R.string.common_continue_text),
                                getResources().getString(R.string.me_redTextWarning),
                                continueHandler,
                                false).show();
                    } else continueHandler.sendMessage(Message.obtain(continueHandler, 1));
                } else if (mainMessage.equals("me_copyToClipboardAsUrl_Enc")) {
                    // Re-encrypt the decrypted text using AES + Base62, then format as URL
                    final String decText = decryptedEditText.getText().toString().trim();
                    if (decText.isEmpty()) {
                        ComponentProvider.getImageToast(getResources().getString(R.string.me_urlRequiresDecryptedText),
                                ComponentProvider.DRAWABLE_ICON_CANCEL, this).show();
                        blinkDecrypted();
                        break;
                    }

                    Handler urlContinueHandler = new Handler() {
                        public void handleMessage(Message msg) {
                            if (msg.what == 1) {
                                performEncryptTextAsUrl(decText);
                            }
                        }
                    };

                    if (checkChange()) {
                        ComponentProvider.getBaseQuestionDialog(
                                this,
                                getResources().getString(R.string.common_continue_text),
                                getResources().getString(R.string.me_redTextWarning),
                                urlContinueHandler,
                                false).show();
                    } else urlContinueHandler.sendMessage(Message.obtain(urlContinueHandler, 1));
                }
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_EXPORT_UNENCRYPTED_DIALOG: {
                Toast toast;
                String textS = decryptedEditText.getText().toString().trim();
                if (textS.equals("")) {
                    toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_noTextToExport), this);
                    toast.show();

                    blinkDecrypted();
                    return;
                }

                String mainMessage = (String) am.getAttachement();
                if (mainMessage.equals("me_copyToClipboard_Dec")) {
                    if (setToSystemClipboard(textS))
                        if (!hideInfoMessages)
                            ComponentProvider.getImageToastInfo(getResources().getString(R.string.me_decryptedToClipboard), this).show();
                } else if (mainMessage.equals("me_saveToFile_Dec")) {
                    showSAFOutputDirPicker(false);
                } else if (mainMessage.equals("me_sendToApp_Dec")) {
                    try {
                        Intent sendIntent = new Intent();
                        String[] text = {textS};
                        sendIntent.setAction(Intent.ACTION_SEND);
                        sendIntent.putExtra(Intent.EXTRA_TEXT, text[0]);
                        sendIntent.setType("text/plain");
                        startActivity(Intent.createChooser(sendIntent, getResources().getText(R.string.me_sendToApplication)));
                    } catch (Exception e) {
                        showErrorDialog(e);
                    }
                }
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_IMPORT_ENCRYPTED_DIALOG: {
                String mainMessage = (String) am.getAttachement();
                if (mainMessage.equals("me_pasteFromClipboard_Enc")) {
                    Toast toast;
                    String text = getFromSystemClipboard();
                    if (text.equals("")) {
                        toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_emptyClipboard), this);
                        toast.show();
                        return;
                    }
                    if (KEMDataModel.containsKEMBlock(text)) {
                        showKemBlockDetectedDialog();
                    }
                    currentEncTextUsed = true;
                    setEncryptedTextRefreshed(text);
                    encryptedEditText.setSelection(encryptedEditText.length());
                } else if (mainMessage.equals("me_loadFromFile_Enc")) {
                    try {
                        Intent intent = new Intent();
                        intent.setType("text/*");
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setAction(Intent.ACTION_GET_CONTENT);

                        saveStateReason = 1;

                        startActivityForResult(Intent.createChooser(intent, this.getResources().getString(R.string.me_moreDialog_loadMessageFile)), MEA_HANDLE_BROWSE_FOR_TEXTFILE);
                    } catch (Exception e) {
                        ComponentProvider.getShowMessageDialog(this, "Error", e.getLocalizedMessage(), ComponentProvider.DRAWABLE_ICON_CANCEL);
                        e.printStackTrace();
                    }
                }

            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_IMPORT_UNENCRYPTED_DIALOG: {
                String mainMessage = (String) am.getAttachement();
                if (mainMessage.equals("me_pasteFromClipboard_Dec")) {
                    Toast toast;
                    String text = getFromSystemClipboard();
                    if (text.equals("")) {
                        toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_emptyClipboard), this);
                        toast.show();
                        return;
                    }
                    if (KEMDataModel.containsKEMBlock(text)) {
                        showKemBlockDetectedDialog();
                    }
                    decryptedEditText.setText(text);
                    decryptedEditText.setSelection(decryptedEditText.length());
                } else if (mainMessage.equals("me_loadFromFile_Dec")) {
                    try {
                        Intent intent = new Intent();
                        intent.setType("text/*");
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setAction(Intent.ACTION_GET_CONTENT);

                        saveStateReason = 1;

                        startActivityForResult(Intent.createChooser(intent, this.getResources().getString(R.string.me_moreDialog_loadMessageFile)), MEA_HANDLE_BROWSE_FOR_TEXTFILE_UNENCRYPTED);
                    } catch (Exception e) {
                        ComponentProvider.getShowMessageDialog(this, "Error", e.getLocalizedMessage(), ComponentProvider.DRAWABLE_ICON_CANCEL);
                        e.printStackTrace();
                    }
                }

            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG: {
                String mainMessage = (String) am.getAttachement();
                if (mainMessage.equals("me_moreDialog_saveMessage")) {
                    if (encryptedEditText != null && !encryptedEditText.getText().toString().equals("")) {
                        messageAskDialog = ComponentProvider.getMessageSetNameDialog(this, encryptedEditText.getText().toString().trim(), lastLoadedFileName);
                        messageAskDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
                        messageAskDialog.show();
                    } else
                        ComponentProvider.getImageToast(
                                this.getResources().getString(R.string.me_emptyDecTextArea02),
                                ImageToast.TOAST_IMAGE_CANCEL, this).show();
                } else if (mainMessage.equals("me_moreDialog_loadMessage")) {
                    List<Object> messageData = dbHelper.getMessageNamesAndData();
                    List<String> itemList = messageData != null ? (List<String>) messageData.get(0) : null;

                    if (itemList == null || itemList.size() < 1) {
                        ComponentProvider.getImageToast(
                                this.getResources().getString(R.string.me_moreDialog_noMessagesInDB),
                                ImageToast.TOAST_IMAGE_CANCEL, this).show();
                        return;
                    }

                    List<String> messageComments = Helpers.getMessageCommentsList(
                            (List<Long>) messageData.get(1),
                            (List<Long>) messageData.get(2),
                            this);

                    moreDialog = new SelectionDialog(this,
                            itemList,
                            messageComments,
                            null, null,
                            getResources().getString(R.string.me_moreDialog_loadMessage));
                    moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG_LOAD);

                    if (moreDialog != null) moreDialog.show();
                } else if (mainMessage.equals("me_moreDialog_deleteMessage")) {
                    List<Object> messageData = dbHelper.getMessageNamesAndData();
                    List<String> itemList = messageData != null ? (List<String>) messageData.get(0) : null;

                    if (itemList == null || itemList.size() < 1) {
                        ComponentProvider.getImageToast(
                                this.getResources().getString(R.string.me_moreDialog_noMessagesInDB),
                                ImageToast.TOAST_IMAGE_CANCEL, this).show();
                        return;
                    }

                    List<String> messageComments = Helpers.getMessageCommentsList(
                            (List<Long>) messageData.get(1),
                            (List<Long>) messageData.get(2),
                            this);

                    moreDialog = new SelectionDialog(this,
                            itemList,
                            messageComments,
                            null, null,
                            getResources().getString(R.string.me_moreDialog_deleteMessage));
                    moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG_DELETE);

                    if (moreDialog != null) moreDialog.show();
                } else if (mainMessage.equals("me_moreDialog_saveMessageFile")) {
                    if (encryptedEditText != null && !encryptedEditText.getText().toString().equals("")) {
                        messageAskDialog = ComponentProvider.getMessageSetFileNameDialog(this, encryptedEditText.getText().toString().trim(), lastLoadedFileName);
                        messageAskDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
                        messageAskDialog.show();
                    } else
                        ComponentProvider.getImageToast(
                                this.getResources().getString(R.string.me_emptyDecTextArea02),
                                ImageToast.TOAST_IMAGE_CANCEL, this).show();
                } else if (mainMessage.equals("me_moreDialog_loadMessageFile")) {
                    List<String> fileList = null;

                    File dir = new File(Helpers.getImportExportDir(settingDataHolder).getAbsolutePath() + File.separator + getResources().getString(R.string.textsSubdir));
                    String[] fileArray = dir.list(Helpers.getOnlyExtFilenameFilter(MEA_FILE_EXT));
                    if (fileArray != null) fileList = new ArrayList(Arrays.asList(fileArray));
                    else fileList = new ArrayList<String>();

                    Collections.sort(fileList);

                    List<String> fileComments = Helpers.getFileCommentsList(
                            fileList,
                            dir.getAbsolutePath(),
                            getResources().getConfiguration().locale, -1);

                    List<Object> keys = new ArrayList<Object>(fileList.size());
                    for (int i = 0; i < fileList.size(); ++i) {
                        keys.add(fileList.get(i));
                    }

                    List<Integer> itemType = new ArrayList<Integer>();
                    for (int i = 0; i < fileList.size(); ++i) {
                        itemType.add(SelectionDialog.ITEMTYPE_NORMAL);
                    }

                    List<Integer> icons = new ArrayList<Integer>();


                    if (android.os.Build.VERSION.SDK_INT >= 19) {
                        fileList.add(0, getResources().getString(R.string.common_browseForFile));
                        fileComments.add(0, "(" + getResources().getString(R.string.common_openFilePicker) + ")");
                        itemType.add(0, SelectionDialog.ITEMTYPE_HIGHLIGHTED);
                        keys.add(0, "me_browseForFile_*?");
                        icons.add(R.drawable.diskdir);
                    }

                    moreDialog = new SelectionDialog(this,
                            fileList,
                            fileComments,
                            icons,
                            keys,
                            getResources().getString(R.string.me_moreDialog_loadMessageFile,
                                    true));
                    moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG_LOAD_FILE);
                    moreDialog.setItemTypes(itemType);
                    moreDialog.deferredInit();

                    if (moreDialog != null) moreDialog.show();
                } else if (mainMessage.equals("me_moreDialog_deleteMessageFile")) {
                    List<String> fileList = null;
                    File dir = new File(Helpers.getImportExportDir(settingDataHolder).getAbsolutePath() + File.separator + getResources().getString(R.string.textsSubdir));
                    String[] fileArray = dir.list(Helpers.getOnlyExtFilenameFilter(MEA_FILE_EXT));
                    if (fileArray != null) fileList = Arrays.asList(fileArray);

                    if (fileList == null || fileList.size() < 1) {
                        ComponentProvider.getImageToast(
                                this.getResources().getString(R.string.common_noFiles_text),
                                ImageToast.TOAST_IMAGE_CANCEL, this).show();
                        return;
                    }
                    Collections.sort(fileList);

                    List<String> fileComments = Helpers.getFileCommentsList(
                            fileList,
                            dir.getAbsolutePath(),
                            getResources().getConfiguration().locale, -1);

                    moreDialog = new SelectionDialog(this,
                            fileList,
                            fileComments, null, null,
                            getResources().getString(R.string.me_moreDialog_deleteMessageFile));
                    moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG_DELETE_FILE);

                    if (moreDialog != null) moreDialog.show();
                } else if (mainMessage.equals("me_moreDialog_importSteganogram")) {
                    List<String> fileList = null;
                    String[] fileArray = steganogramsDir.list(Helpers.getOnlyExtFilenameFilter(MEA_STEGANOGRAM_EXT));
                    if (fileArray != null) fileList = new ArrayList(Arrays.asList(fileArray));
                    else fileList = new ArrayList<String>();

                    Collections.sort(fileList);

                    List<String> fileComments = Helpers.getFileCommentsList(
                            fileList,
                            steganogramsDir.getAbsolutePath(),
                            getResources().getConfiguration().locale, -1);

                    List<Object> keys = new ArrayList<Object>(fileList.size());
                    for (int i = 0; i < fileList.size(); ++i) {
                        keys.add(fileList.get(i));
                    }

                    List<Integer> itemType = new ArrayList<Integer>();
                    for (int i = 0; i < fileList.size(); ++i) {
                        itemType.add(SelectionDialog.ITEMTYPE_NORMAL);
                    }

                    List<Integer> icons = new ArrayList<Integer>();

                    if (android.os.Build.VERSION.SDK_INT >= 19) {
                        fileList.add(0, getResources().getString(R.string.common_browseForFile));
                        fileComments.add(0, "(" + getResources().getString(R.string.common_openFilePicker) + ")");
                        itemType.add(0, SelectionDialog.ITEMTYPE_HIGHLIGHTED);
                        keys.add(0, "me_browseForFile_*?");
                        icons.add(R.drawable.diskdir);
                    }

                    moreDialog = new SelectionDialog(this,
                            fileList,
                            fileComments,
                            icons,
                            keys,
                            getResources().getString(R.string.me_moreDialog_importSteganogram),
                            true);
                    moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG_DECRYPT_STEGANOGRAM);
                    moreDialog.setItemTypes(itemType);
                    moreDialog.deferredInit();

                    if (moreDialog != null) moreDialog.show();
                } else if (mainMessage.equals("me_moreDialog_exportSteganogram")) {
                    String text = decryptedEditText.getText().toString().trim();
                    if (text.equals("")) {
                        ComponentProvider.getImageToast(getResources().getString(R.string.me_emptyEncTextArea), ComponentProvider.DRAWABLE_ICON_CANCEL, this).show();

                        blinkDecrypted();

                        return;
                    }

                    Integer dontShowStemImpNote = (Integer) settingDataHolder.getPersistentDataObject("DONTSHOW_STEGIMPNOTE");
                    if (dontShowStemImpNote == null || dontShowStemImpNote < 1) {
                        Handler mdHandler = new Handler() {
                            public void handleMessage(Message msg) {
                                if (msg.what == 1) {
                                    settingDataHolder.addOrReplacePersistentDataObject("DONTSHOW_STEGIMPNOTE", new Integer(1));
                                    settingDataHolder.save();
                                    pickCarrierImage();
                                }
                            }
                        };

                        Dialog md = ComponentProvider.getShowMessageDialog(
                                this,
                                mdHandler, getResources().getString(R.string.me_steganogramImportantNoteTitle),
                                getResources().getString(R.string.me_steganogramImportantNote),
                                ComponentProvider.DRAWABLE_ICON_INFO_RED, null);

                        md.show();
                    } else pickCarrierImage();
                } else if (mainMessage.equals("me_moreDialog_deleteSteganogram")) {
                    List<String> fileList = null;
                    String[] fileArray = steganogramsDir.list(Helpers.getOnlyExtFilenameFilter(MEA_STEGANOGRAM_EXT));
                    if (fileArray != null) fileList = Arrays.asList(fileArray);

                    if (fileList == null || fileList.size() < 1) {
                        ComponentProvider.getImageToast(
                                this.getResources().getString(R.string.common_noFiles_text)
                                        + " (" + MEA_STEGANOGRAM_EXT + "): <br/>" + steganogramsDir.getAbsolutePath(),
                                ImageToast.TOAST_IMAGE_CANCEL, this).show();
                        return;
                    }
                    Collections.sort(fileList);

                    List<String> fileComments = Helpers.getFileCommentsList(
                            fileList,
                            steganogramsDir.getAbsolutePath(),
                            getResources().getConfiguration().locale, -1);

                    moreDialog = new SelectionDialog(this,
                            fileList,
                            fileComments, null, null,
                            getResources().getString(R.string.me_moreDialog_deleteSteganogram));
                    moreDialog.setMessageCode(MEA_MESSAGE_MOREDIALOG_DELETE_STEGANOGRAM);

                    if (moreDialog != null) moreDialog.show();
                }
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_LOAD:
                try {
                    currentEncTextUsed = true;
                    List messageData = new ArrayList<Object>();
                    setEncryptedTextRefreshed(dbHelper.getMessage(am.getMainMessage(), messageData));
                    lastLoadedFileName = am.getMainMessage();
                    setStatusBarText(Helpers.capitalizeFirstLetter(getResources().getString(R.string.me_moreDialog_loadMessage).toLowerCase()) + " : " + am.getMainMessage() + " : OK");
                } catch (UnsupportedEncodingException e) {
                    e.printStackTrace();
                }
                this.resetMessage();
                break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_LOAD_FILE:
                try {
                    String mm = am.getMainMessage();

                    if (mm.equals("me_browseForFile_*?")) {
                        Intent intent = new Intent();
                        intent.setType("text/*");
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setAction(Intent.ACTION_GET_CONTENT);

                        saveStateReason = 1;

                        startActivityForResult(Intent.createChooser(intent, this.getResources().getString(R.string.me_moreDialog_loadMessageFile)), MEA_HANDLE_BROWSE_FOR_TEXTFILE);
                    } else {
                        File file = new File(Helpers.getImportExportDir(settingDataHolder).getAbsolutePath() + File.separator +
                                getResources().getString(R.string.textsSubdir) + File.separator + mm);
                        String text = Helpers.loadStringFromFile(file);
                        currentEncTextUsed = true;
                        setEncryptedTextRefreshed(text);
                        lastLoadedFileName = Helpers.removeExt(mm, MEA_FILE_EXT);
                        setStatusBarText(Helpers.capitalizeFirstLetter(getResources().getString(R.string.me_moreDialog_loadMessageFile).toLowerCase()) + " : " + mm + " : OK");
                    }
                } catch (Exception e) {
                    ComponentProvider.getShowMessageDialog(this, "Error", e.getLocalizedMessage(), ComponentProvider.DRAWABLE_ICON_CANCEL);
                    e.printStackTrace();
                }
                this.resetMessage();
                break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE:
                ComponentProvider.getBaseQuestionDialog(this,
                        this.getResources().getString(R.string.me_moreDialog_deleteMessage_dialogTitle),
                        this.getResources().getString(R.string.common_question_delete)
                                .replaceAll("<1>", Matcher.quoteReplacement(am.getMainMessage())), am.getMainMessage(), MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM
                ).show();
                this.resetMessage();
                break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM:
                if (am.getAttachement().equals(new Integer(1))) {
                    dbHelper.deleteMessage(am.getMainMessage());
                    ComponentProvider.getImageToast(this.getResources().getString
                            (R.string.common_question_delete_confirm), ImageToast.TOAST_IMAGE_OK, this
                    ).show();
                    setStatusBarText(Helpers.capitalizeFirstLetter(getResources().getString(R.string.me_moreDialog_deleteMessage).toLowerCase()) + " : " + am.getMainMessage() + " : OK");
                }
                this.resetMessage();
                break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_FILE: {
                File file = new File(Helpers.getImportExportDir(settingDataHolder).getAbsolutePath() + File.separator +
                        getResources().getString(R.string.textsSubdir) + File.separator + am.getMainMessage());

                ComponentProvider.getBaseQuestionDialog(this,
                        this.getResources().getString(R.string.me_moreDialog_deleteMessage_dialogTitle),
                        this.getResources().getString(R.string.common_question_delete)
                                .replaceAll("<1>", Matcher.quoteReplacement(file.getName())), file.getName(), MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM_FILE,
                        file).show();
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_STEGANOGRAM: {
                File file = new File(steganogramsDir + File.separator + am.getMainMessage());

                ComponentProvider.getBaseQuestionDialog(this,
                        this.getResources().getString(R.string.fe_deleteFile_dialogTitle),
                        this.getResources().getString(R.string.common_question_delete)
                                .replaceAll("<1>", Matcher.quoteReplacement(file.getName())), file.getName(), MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM_FILE,
                        file).show();
            }
            this.resetMessage();
            break;

            case MessageEncActivity.MEA_MESSAGE_MOREDIALOG_DELETE_CONFIRM_FILE: {
                if (am.getAttachement().equals(new Integer(1))) {
                    File fileForDelete = (File) am.getAttachement2();
                    boolean deleted = fileForDelete.delete();
                    if (deleted) {
                        ComponentProvider.getImageToast(this.getResources().getString
                                (R.string.common_question_delete_confirm), ImageToast.TOAST_IMAGE_OK, this
                        ).show();
                        setStatusBarText(Helpers.capitalizeFirstLetter(getResources().getString(R.string.me_moreDialog_deleteMessageFile).toLowerCase()) + " : " + fileForDelete.getName() + " : OK");
                    } else {
                        ComponentProvider.getImageToast(this.getResources().getString
                                (R.string.common_fileFailedToDelete).replaceAll("<1>", Matcher.quoteReplacement(fileForDelete.getName())), ImageToast.TOAST_IMAGE_CANCEL, this
                        ).show();
                    }
                }
            }
            this.resetMessage();
            break;

            case COMMON_MESSAGE_CONFIRM_EXIT:
                if (am.getAttachement() == null || am.getAttachement().equals(new Integer(1))) {
                    String mm = am.getMainMessage();
                    if (mm != null) {
                        setResult(Integer.parseInt(mm));
                    }
                    wipeEncryptor();
                    finish();
                }
                break;

            case EXIT_CASCADE: {
                setResult(EXIT_CASCADE);
                finish();
            }
            break;

            default:
                break;
        }
    }

    private void setStatusBarText(String text) {
        statusBarTV.setText(Helpers.getFormatedTime(System.currentTimeMillis(), getResources().getConfiguration().locale) + " | " + text);
    }

    private boolean checkChange() {
        if (changeResolver.checkChange(decryptedEditText.getText().toString(), encryptedEditText.getText().toString())) {
            setEncTextColorRed();
            return true;
        } else {
            setEncTextColorBlackOrBlue();
            return false;
        }
    }

    private void setEncTextColorRed() {
        encryptedEditText.setTextColor(Color.RED);
    }

    private void setEncTextColorBlackOrBlue() {
        if (currentEncTextUsed)
            encryptedEditText.setTextColor(Color.BLACK);
        else
            encryptedEditText.setTextColor(Color.BLUE);
    }

    // ---- Encrypted field: fast display-only wrapping + tap-to-edit gate ------------------------------

    /** How many monospace chars fit one line of the encrypted field (minus 1 so a wrapped line never
     *  itself soft-wraps, which would reintroduce the slow break-less layout path). */
    private int computeEncCharsPerLine() {
        TextPaint p = encryptedEditText.getPaint();
        float cw = (p != null) ? p.measureText("0") : 0f;
        int avail = encryptedEditText.getWidth() - encryptedEditText.getPaddingLeft() - encryptedEditText.getPaddingRight();
        if (cw <= 0f || avail <= 0) return encCharsPerLine; // not measured yet -> keep previous/fallback
        return Math.max(8, (int) (avail / cw) - 1);
    }

    /** Re-apply the display-only wrap at the current width (forces a re-transform + relayout). */
    private void refreshEncWrap() {
        encWrapTM = new DisplayLineWrapTransformation(encCharsPerLine);
        encryptedEditText.setTransformationMethod(encWrapTM);
    }

    /** Programmatic fill of the encrypted field. In the locked display mode ScrollingMovementMethod keeps
     *  the previous scroll offset over setText (the editable ArrowKey mode resets it via the caret), so
     *  loading new text into a scrolled field would show as blank/truncated - reset the scroll explicitly.
     *  (Re-applying the wrap transformation keeps its line width current; the pre-Android-10 hidden-tail
     *  problem is NOT fixable here - see ensureEncLayoutComplete.) */
    private void setEncryptedTextRefreshed(CharSequence text) {
        encryptedEditText.setText(text);
        if (!encEditMode) {
            refreshEncWrap();
            encryptedEditText.scrollTo(0, 0);
        }
    }

    /** WORKAROUND for a pre-Android-10 framework bug: DynamicLayout advances its end-of-text sentinel by
     *  BASE text length deltas, so with the length-changing wrap transformation installed every layout it
     *  builds ends at getText().length() and the last (transformed - base length) shown characters are
     *  never drawn - one hidden tail character per inserted display newline (e.g. an encrypted blob lost
     *  its trailing "...!" terminator). This affects every construction path (fresh setText, re-applied
     *  transformation, rotation), detectable as layout.getLineEnd(last) < layout.getText().length().
     *  Correction: the layout's own ChangeWatcher span on the Editable (reached via its public TextWatcher
     *  interface, no reflection) is fed a synthetic "missing chars appended at the end" event - its reflow
     *  then re-lays the tail paragraph and moves the sentinel by exactly the missing amount. Called from
     *  an OnPreDrawListener so it covers every layout rebuild; when the layout is already complete (always
     *  on Android 10+) it exits on a single comparison. If the nudge ever failed to complete the layout,
     *  the wrap transformation is dropped for that text (slower layout, but nothing hidden). */
    private void ensureEncLayoutComplete() {
        if (encEditMode || encWrapTM == null) return;
        if (encryptedEditText.getTransformationMethod() != encWrapTM) return;
        Layout layout = encryptedEditText.getLayout();
        if (layout == null || layout.getLineCount() <= 0) return;
        int lastEnd = layout.getLineEnd(layout.getLineCount() - 1);
        int displayLen = layout.getText().length();
        if (lastEnd >= displayLen) return; // layout complete - the usual case, nothing to do

        Editable base = encryptedEditText.getText();
        TextWatcher[] watchers = base.getSpans(0, base.length(), TextWatcher.class);
        for (TextWatcher w : watchers) { // find the DynamicLayout's own reflow hook
            if ("android.text.DynamicLayout$ChangeWatcher".equals(w.getClass().getName()))
                w.onTextChanged(base, lastEnd, 0, displayLen - lastEnd);
        }

        Layout fixed = encryptedEditText.getLayout();
        boolean complete = fixed != null && fixed.getLineCount() > 0
                && fixed.getLineEnd(fixed.getLineCount() - 1) >= fixed.getText().length();
        if (!complete) encryptedEditText.setTransformationMethod(null); // never hide data - drop the fast wrap
        encryptedEditText.invalidate();
    }

    /** Locked, fast mode: the full text is shown wrapped (data untouched) and the field is scroll-only. */
    private void enterEncDisplayMode() {
        encEditMode = false;
        encryptedEditText.setShowSoftInputOnFocus(false);
        encryptedEditText.setCursorVisible(false);
        encryptedEditText.setKeyListener(null);                       // not editable by keyboard
        encryptedEditText.setMovementMethod(ScrollingMovementMethod.getInstance()); // keep it touch-scrollable
        refreshEncWrap();                                             // display-only newlines -> fast layout
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(encryptedEditText.getWindowToken(), 0);
    }

    /** Unlocked editing: real text shown (no display newlines) so the caret/selection map 1:1. */
    private void enterEncEditMode() {
        encEditMode = true;
        encryptedEditText.setTransformationMethod(null);             // show the real, un-wrapped text
        encryptedEditText.setKeyListener(encKeyListener);
        encryptedEditText.setMovementMethod(ArrowKeyMovementMethod.getInstance());
        encryptedEditText.setCursorVisible(true);
        encryptedEditText.setShowSoftInputOnFocus(true);
        encryptedEditText.requestFocus();
        encryptedEditText.setSelection(encryptedEditText.length());
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(encryptedEditText, InputMethodManager.SHOW_IMPLICIT);
    }

    /** Confirm before unlocking editing (with a slowness warning for very long text). */
    private void showEncEditConfirm() {
        String title = getResources().getString(R.string.me_encEdit_confirmTitle);
        String q = getResources().getString(R.string.me_encEdit_confirmMsg);
        if (encryptedEditText.getText().length() > ENC_EDIT_SLOW_WARN_CHARS)
            q += "\n\n" + getResources().getString(R.string.me_encEdit_slowWarning);
        final Handler h = new Handler(Looper.getMainLooper(), new Handler.Callback() {
            @Override
            public boolean handleMessage(Message m) {
                if (m.what == 1) enterEncEditMode();
                return true;
            }
        });
        ComponentProvider.getBaseQuestionDialog(this, title, q, h, false).show();
    }

    private void decryptSteganogram(String stegName, CryptFileWrapper stegCFW) {
        final CryptFileWrapper stegFile = stegCFW != null ? stegCFW : new CryptFileWrapper(new CryptFile(steganogramsDir + File.separator + stegName));

        // Show algorithm selection dialog
        List<String> itemList = new ArrayList<String>();
        List<String> commentList = new ArrayList<String>();
        List<Object> keyList = new ArrayList<Object>();

        itemList.add(getResources().getString(R.string.common_auto_recommended));
        commentList.add(null);
        keyList.add(-1); // auto

        itemList.add("J-UNIWARD");
        commentList.add(null);
        keyList.add(Encryptor.STEGO_ALGORITHM_JUNIWARD);

        itemList.add("F5");
        commentList.add(null);
        keyList.add(Encryptor.STEGO_ALGORITHM_F5);

        SelectionDialog algoDialog = new SelectionDialog(this,
                itemList, commentList, null, keyList,
                getResources().getString(R.string.common_selectStegoAlgorithm), true);
        algoDialog.setAttachment(stegFile);
        algoDialog.deferredInit();
        algoDialog.setMessageCode(MEA_MESSAGE_STEGO_ALGORITHM_CHOICE);
        algoDialog.show();
    }

    /** Encrypt the message text on a background thread (Kanzi/TPAQX can be slow). The modal wait dialog
     *  blocks UI interaction for the duration — i.e. the action buttons are disabled — mirroring the
     *  steganogram tasks. Mirrors the desktop's worker-thread encrypt. */
    private void performEncryptText(final String text) {
        waitDialog = new SimpleWaitDialog(this);
        new Thread(new Runnable() {
            public void run() {
                PowerManager.WakeLock wakeLock;
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ME_ENCRYPT_TEXT");

                wakeLock.acquire();
                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_WAITDIALOG));

                //+ Process
                try {
                    // The codec was applied globally from SI_Compression (see onCreate); it governs text, URL
                    // and steg uniformly. 'compression >= 1' disables compression only for the "Disabled" option.
                    String encOut = encryptor.encryptString(text, finalEncoding, addWhiteSpace, compression >= 1);
                    universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_TEXT_ENCRYPT_SETOUTPUT, encOut));
                } catch (Throwable t) {
                    String msg = t.getMessage() != null ? t.getMessage() : "";
                    if (msg.startsWith("MKE")) throw new Error(msg);
                    universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG, Helpers.getShortenedStackTrace(t, 1)));
                    t.printStackTrace();
                } finally {
                    System.gc();
                }
                //- Process

                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_HIDE_WAITDIALOG));
                wakeLock.release();
            }
        }).start();
    }

    /** Encrypt the message text as a shareable URL on a background thread (mirrors performEncryptText -
     *  key derivation + compression can be slow on long texts). The finished URL is posted to the
     *  universal handler, which copies it to the clipboard on the UI thread. */
    private void performEncryptTextAsUrl(final String text) {
        waitDialog = new SimpleWaitDialog(this);
        new Thread(new Runnable() {
            public void run() {
                PowerManager.WakeLock wakeLock;
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ME_ENCRYPT_TEXT_AS_URL");

                wakeLock.acquire();
                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_WAITDIALOG));

                //+ Process
                try {
                    encryptor.setTemporaryEncryptionAlgorithm(0); // AES-256
                    try {
                        String encrypted = encryptor.encryptString(text, Encryptor.OUTPUT_ENCODING_BASE62, 0, true);
                        String url = "https://pteo.paranoiaworks.mobi/#" + encrypted;

                        // Insert '-' every 50 characters (except at the end)
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < url.length(); i++) {
                            sb.append(url.charAt(i));
                            if ((i + 1) % 50 == 0 && (i + 1) < url.length()) {
                                sb.append('-');
                            }
                        }
                        sb.append('~');

                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_URL_ENCRYPT_SETOUTPUT, sb.toString()));
                    } finally {
                        encryptor.removeTemporaryEncryptionAlgorithm();
                    }
                } catch (Throwable t) {
                    String msg = t.getMessage() != null ? t.getMessage() : "";
                    if (msg.startsWith("MKE")) throw new Error(msg);
                    universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG, Helpers.getShortenedStackTrace(t, 1)));
                    t.printStackTrace();
                } finally {
                    System.gc();
                }
                //- Process

                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_HIDE_WAITDIALOG));
                wakeLock.release();
            }
        }).start();
    }

    private void performDecryptSteganogram(final CryptFileWrapper stegFile, final int selectedAlgorithm) {
        waitDialog = new SimpleWaitDialog(this);
        new Thread(new Runnable() {
            public void run() {
                PowerManager.WakeLock wakeLock;
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ME_DECRYPT_STEGANOGRAM");

                wakeLock.acquire();
                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_WAITDIALOG));

                //+ Process
                try {
                    Encryptor.SteganogramResult result;
                    if (selectedAlgorithm < 0) {
                        result = encryptor.importSteganogramAuto(stegFile);
                    } else {
                        result = encryptor.importSteganogram(stegFile, selectedAlgorithm);
                    }

                    if (result.isFile) {
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_STEGO_EXTRACT_FILE_DONE, result));
                    } else {
                        List<String> outputList = new ArrayList<String>();
                        outputList.add(result.text);
                        outputList.add(stegFile.getName());
                        outputList.add(result.algorithmComment);
                        outputList.add(result.stegoAlgorithmComment);
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_STEGANOGRAM_DECRYPT_SETOUTPUT, outputList));
                    }

                } catch (Exception e) {
                    if (e instanceof IllegalStateException || e instanceof ArrayIndexOutOfBoundsException) {
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG,
                                getResources().getString(R.string.common_invalidPasswordOrSteganogram)));
                    } else {
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG,
                                Helpers.getShortenedStackTrace(e, 1)));
                        e.printStackTrace();
                    }
                } catch (Throwable t) {
                    String msg = t.getMessage() != null ? t.getMessage() : "";
                    if (msg.startsWith("MKE")) throw new Error(msg);
                    universalHandler.sendMessage(Message.obtain(universalHandler,
                            MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG,
                            getResources().getString(R.string.common_insufficientMemory) + " (Java Max Heap: " + Helpers.getMaxHeapSizeInMB() + " MB)<br/><small>" + getResources().getString(R.string.me_steganogramInsufficientMemoryWhatToDo) + "</small>"));
                } finally {
                    System.gc();
                }
                //- Process

                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_HIDE_WAITDIALOG));
                wakeLock.release();
            }
        }).start();
    }

    private void performStegoCreate(final String inputText, final CryptFileWrapper carrierImage,
                                     final double imageScale, final int jpegQuality, final String chosenFileName) {
        waitDialog = new SimpleWaitDialog(this);
        new Thread(new Runnable() {
            public void run() {
                PowerManager.WakeLock wakeLock;
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ME_MAKE_STEGANOGRAM");

                wakeLock.acquire();
                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_WAITDIALOG));

                //+ Process
                try {
                    // Ensure the filename ends with .jpg
                    String fileName = chosenFileName;
                    if (!fileName.toLowerCase().endsWith(".jpg")) fileName = fileName + ".jpg";

                    String outputFilePath = steganogramsDir.getAbsolutePath() + System.getProperty("file.separator") + fileName;
                    File outFile = new File(outputFilePath);

                    // Deduplicate: strip .jpg, append counter, re-add .jpg
                    String pathWithoutJpg = outputFilePath.substring(0, outputFilePath.length() - 4);
                    int i = 0;
                    while (outFile.exists()) {
                        i++;
                        outFile = new File(pathWithoutJpg + "(" + i + ").jpg");
                    }

                    encryptor.exportSteganogram(inputText, null, null, carrierImage, outFile, jpegQuality, imageScale, stegoAlgorithm);

                    List<String> outputReport = new ArrayList<String>();
                    outputReport.add(outFile.getAbsolutePath());
                    outputReport.add(encryptor.getEncryptAlgorithmComment());
                    outputReport.add(Encryptor.getStegoAlgorithmComment(stegoAlgorithm));
                    universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_STEGANOGRAM_MAKE_OUTPUTREPORT, outputReport));

                } catch (Exception e) {
                    String msg = e.getMessage() != null ? e.getMessage() : "";
                    String[] messageParts = msg.split("::");
                    if (messageParts[0].equals("1000") || msg.contains("insufficient capacity") || msg.contains("Verification Failed")) {
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG, getResources().getString(R.string.me_steganogramInsufficientCapacity)));
                    } else {
                        e.printStackTrace();
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG, Helpers.getShortenedStackTrace(e, 1)));
                    }
                } catch (Throwable t) {
                    String msg = t.getMessage() != null ? t.getMessage() : "";
                    if (msg.startsWith("MKE")) throw new Error(msg);
                    if (msg.contains("insufficient capacity") || msg.contains("Verification Failed")) {
                        universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG, getResources().getString(R.string.me_steganogramInsufficientCapacity)));
                    } else {
                        universalHandler.sendMessage(Message.obtain(universalHandler,
                                MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG,
                                getResources().getString(R.string.common_insufficientMemory) + " (Java Max Heap: " + Helpers.getMaxHeapSizeInMB() + " MB)<br/><small>" + getResources().getString(R.string.me_steganogramInsufficientMemoryWhatToDo) + "</small>"));
                    }
                } finally {
                    System.gc();
                }
                //- Process

                universalHandler.sendMessage(Message.obtain(universalHandler, MEA_UNIVERSALHANDLER_HIDE_WAITDIALOG));
                wakeLock.release();
            }
        }).start();
    }

    // Safety dialog shown before saving a file decoded from a URL. Files arrive from
    // potentially untrusted links, so we warn the user before writing anything to disk.
    // Reuses the steganogram file-save path (pendingStegoFileResult + MEA_HANDLE_SAVE_STEGO_FILE).
    private void showUrlFileSafetyDialog(final Encryptor.SteganogramResult result) {
        pendingStegoFileResult = result;
        int n = result.fileData.length;
        String sizeStr = n < 1024 ? n + " B" : (n / 1024) + " KB";
        StringBuffer info = new StringBuffer();
        info.append(getResources().getString(R.string.common_algorithm_text) + ": <b>" + Helpers.bidiWrap(result.algorithmComment) + "</b><br/><br/>");
        info.append(getResources().getString(R.string.me_urlContainsFile) + "<br/><br/>");
        info.append(getResources().getString(R.string.common_file_text) + ": <b>" + Helpers.bidiWrap(result.filename) + "</b> " + Helpers.bidiWrap("(" + sizeStr + ")") + "<br/><br/>");
        info.append("<small>" + getResources().getString(R.string.me_urlFileSafetyWarning) + "</small>");

        ChoiceDialog dialog = new ChoiceDialog(MessageEncActivity.this, getResources().getString(R.string.common_decryption_text), R.drawable.info_icon_red_large);
        dialog.setMessage(info.toString());
        dialog.setPositiveButton(getResources().getString(R.string.common_save_text), new Runnable() {
            @Override
            public void run() {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                saveStateReason = 3;
                startActivityForResult(intent, MEA_HANDLE_SAVE_STEGO_FILE);
            }
        });
        dialog.show();
    }

    private void decryptText(String text) {
        Toast toast;
        try {
            // A shareable URL / Base62 payload may carry a FILE (encryptFileToBase62Url).
            // Detect that first; non-file / non-Base62 inputs fall back to plain text decrypt.
            Encryptor.SteganogramResult urlPayload = encryptor.decryptToPayload(text);
            if (urlPayload != null && urlPayload.isFile) {
                showUrlFileSafetyDialog(urlPayload);
                setEncTextColorBlackOrBlue();
                setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + urlPayload.algorithmComment + " : OK");
                return;
            }
            String decryptedText = (urlPayload != null) ? urlPayload.text : encryptor.decryptString(text);
            decryptedEditText.setText(decryptedText);
            decryptedEditText.setSelection(decryptedEditText.length());
            changeResolver.setLastProcessed(decryptedEditText.getText().toString(), encryptedEditText.getText().toString());
            setEncTextColorBlackOrBlue();
            setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + encryptor.getDecryptAlgorithmComment() + " : OK");
            if (KEMDataModel.containsKEMBlock(decryptedText)) {
                showKemBlockDetectedDialog();
            }
        } catch (DataFormatException e) {
            String exceptionMessage = getResources().getString(R.string.me_decryptChecksumError);
            try {
                String[] messageParams = e.getLocalizedMessage().split("::");
                if (messageParams.length > 2)
                    exceptionMessage = getResources().getString(Integer.parseInt(messageParams[1])).replaceAll("<1>", messageParams[2]);
                else
                    exceptionMessage = getResources().getString(Integer.parseInt(e.getLocalizedMessage()));
            } catch (Exception ie) {
            }
            ;
            toast = ComponentProvider.getImageToastKO(exceptionMessage, this);
            toast.show();
            setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + exceptionMessage);
        } catch (InvalidCipherTextException e) {
            toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_decryptChecksumError), this);
            toast.show();
            setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + getResources().getString(R.string.me_decryptChecksumError));
        } catch (NoSuchAlgorithmException e) {
            toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.common_unknownAlgorithm_text), this);
            toast.show();
            setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + getResources().getString(R.string.common_unknownAlgorithm_text));
        } catch (Exception e) {
            toast = ComponentProvider.getImageToastKO(getResources().getString(R.string.me_decryptError), this);
            toast.show();
            setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + getResources().getString(R.string.me_decryptError));
        }
    }

    private void pickCarrierImage() {
        // Modern system picker (minSdk 21). The old SDK<12 text-path and SDK<19 bundled
        // file-picker fallbacks were unreachable dead code and have been removed.
        ComponentProvider.getImageToast(
                this.getResources().getString(R.string.me_selectCarrierImage),
                ImageToast.TOAST_IMAGE_INFO, this).show();

        Intent intent = new Intent();
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setAction(Intent.ACTION_GET_CONTENT);

        saveStateReason = 2;

        startActivityForResult(Intent.createChooser(intent, this.getResources().getString(R.string.me_selectCarrierImage)), MEA_HANDLE_CARRIER_PATH);
    }

    private void blinkEncrypted() {
        int pL = encryptedEditText.getPaddingLeft();
        int pT = encryptedEditText.getPaddingTop();
        int pR = encryptedEditText.getPaddingRight();
        int pB = encryptedEditText.getPaddingBottom();

        encryptedEditText.setBackgroundResource(R.drawable.d_te_red_blink_red);

        encryptedEditText.setPadding(pL, pT, pR, pB);

        TransitionDrawable transition = (TransitionDrawable) encryptedEditText.getBackground();
        transition.startTransition(500);
    }

    private void blinkDecrypted() {
        int pL = decryptedEditText.getPaddingLeft();
        int pT = decryptedEditText.getPaddingTop();
        int pR = decryptedEditText.getPaddingRight();
        int pB = decryptedEditText.getPaddingBottom();

        decryptedEditText.setBackgroundResource(R.drawable.d_te_red_blink_green);

        decryptedEditText.setPadding(pL, pT, pR, pB);

        TransitionDrawable transition = (TransitionDrawable) decryptedEditText.getBackground();
        transition.startTransition(500);
    }

    @Override
    protected void onStart() {
        super.onStart();
        objectKeeperDummyService = new ObjectKeeperDummyService();
    }

    @Override
    public void onSaveInstanceState(Bundle savedInstanceState) {
        super.onSaveInstanceState(savedInstanceState);

        if (encryptor == null) return;

        Map<String, Object> stateMap = new HashMap<String, Object>();

        stateMap.put("UNENCRYPTED_TEXT", decryptedEditText.getText().toString());
        stateMap.put("ENCRYPTED_TEXT", encryptedEditText.getText().toString());
        stateMap.put("PASSWORD_ATTRIBUTES", passwordAttributes);
        stateMap.put("ENCRYPTOR", encryptor);

        byte[] verificationTag = Helpers.concat("TE_".getBytes(), Encryptor.getRandomBA(64));
        savedInstanceState.putByteArray("VERIFICATION_TAG", verificationTag);
        savedInstanceState.putInt("SAVE_REASON", saveStateReason);

        ObjectKeeperDummyService.setTemporaryObject(stateMap, verificationTag, ObjectKeeperDummyService.APP_ID_TE);
    }

    @Override
    public void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);

        if (savedInstanceState != null && encryptor == null) {
            byte[] verificationTag = savedInstanceState.getByteArray("VERIFICATION_TAG");
            int saveReason = savedInstanceState.getInt("SAVE_REASON");

            if (verificationTag == null) return;

            Map<String, Object> stateMap = (Map<String, Object>) ObjectKeeperDummyService.getTemporaryObject(verificationTag, ObjectKeeperDummyService.APP_ID_TE);

            if (stateMap == null && saveReason < 2) return;

            Encryptor tempEncryptor = null;
            PasswordAttributes tempPasswordAttributes = null;

            decryptedEditText.setText((String) stateMap.get("UNENCRYPTED_TEXT"));
            setEncryptedTextRefreshed((String) stateMap.get("ENCRYPTED_TEXT"));
            tempPasswordAttributes = (PasswordAttributes) stateMap.get("PASSWORD_ATTRIBUTES");
            tempEncryptor = (Encryptor) stateMap.get("ENCRYPTOR");

            final List paramList = new ArrayList();
            paramList.add(tempPasswordAttributes);
            paramList.add(tempEncryptor);

            setMessage(new ActivityMessage(CryptActivity.COMMON_MESSAGE_SET_ENCRYPTOR, null, paramList, null));

            steganogramsDir = new File(Helpers.getImportExportDir(settingDataHolder).getAbsolutePath() + File.separator + getResources().getString(R.string.steganogramsSubDir));

            if (passwordDialog.isShowing()) passwordDialog.cancel();
        }
    }

    @Override
    public void onBackPressed() {
        if (askOnLeave) {
            ComponentProvider.getBaseQuestionDialog(this,
                    getResources().getString(R.string.common_returnToMainMenuTitle),
                    getResources().getString(R.string.common_question_leave)
                            .replaceAll("<1>", getResources().getString(R.string.common_app_messageEncryptor_name)),
                    null,
                    COMMON_MESSAGE_CONFIRM_EXIT
            ).show();
        } else setMessage(new ActivityMessage(COMMON_MESSAGE_CONFIRM_EXIT, null));
    }

    @Override
    public void onWindowFocusChanged(boolean b) {
        if (this.encryptor == null) {
            this.finish();
        }
        super.onWindowFocusChanged(b);
    }

    /**
     * Lock Screen
     */
    private void showScreenLockDialog() {
        if (predefinedScreenLockKey == null)
            sld = new ScreenLockDialog(this, encryptor.getKeyHash());
        else
            sld = new ScreenLockDialog(this, predefinedScreenLockKey);
        sld.show();
    }

    @Override
    protected void onPause() {
        super.onPause();

        if (sld != null && sld.getActiveFlag()) return;

        if (lockOnPause > -1 && encryptor != null) {
            setScreenLockTime(lockOnPause);
            doOnLock();
            if (!Helpers.isScreenOn(this)) showScreenLockDialog();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        ObjectKeeperDummyService.removeTemporaryObject(ObjectKeeperDummyService.APP_ID_TE);

        if (sldVeto) {
            doOnUnlock(); // onPause hid the UI (doOnLock) - restore it, otherwise only the window background stays visible
            sldVeto = false;
            return;
        }

        if (checkScreenAutoUnlock()) {
            doOnUnlock();
            return;
        }

        if (sld != null && sld.getActiveFlag()) return;

        if (lockOnPause > -1 && encryptor != null) {
            doOnLock();
            showScreenLockDialog();
        }
    }

    //+ Lockable
    public void doOnLock() {
        rootLayout.setVisibility(ViewGroup.GONE);
    }

    public void doOnUnlock() {
        rootLayout.setVisibility(ViewGroup.VISIBLE);
        try {
            if (sld != null) sld.cancel();
            sld = null;
        } catch (Exception e) {
        }
        ;
    }
    //- Lockable

    @RequiresApi(api = Build.VERSION_CODES.KITKAT)
    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent resultData) {
        saveStateReason = 0;

        if (requestCode == MEA_HANDLE_CARRIER_PATH) {
            sldVeto = true;
            if (resultCode == RESULT_OK) {
                if (android.os.Build.VERSION.SDK_INT < 19) {
                    String selectedFilePath = new File(resultData.getData().getPath()).getAbsolutePath();
                    this.setMessage(new ActivityMessage(MEA_HANDLE_CARRIER_PATH, null, new CryptFileWrapper(new CryptFile(selectedFilePath))));
                } else {
                    final List<Uri> uris = Helpers.extractUriFromIntent(resultData);

                    if (uris.size() > 0) {
                        try {
                            DocumentFile dFile = DocumentFile.fromSingleUri(this, uris.get(0));
                            if (dFile.exists() && dFile.length() > 0) {
                                this.setMessage(new ActivityMessage(MEA_HANDLE_CARRIER_PATH, null, new CryptFileWrapper(dFile, this)));
                                return;
                            }
                        } catch (Exception e) {
                            //e.printStackTrace();
                        }

                        try {
                            String selectedFilePath = Helpers.getRealPathFromUriExtended(this, uris.get(0));
                            if (selectedFilePath != null) {
                                CryptFile testFile = new CryptFile(selectedFilePath);
                                if (testFile.exists() && testFile.isFile() && testFile.length() > 0) {
                                    this.setMessage(new ActivityMessage(MEA_HANDLE_CARRIER_PATH, null, new CryptFileWrapper(testFile)));
                                } else {
                                    throw new IllegalStateException();
                                }
                            } else {
                                throw new IllegalStateException();
                            }
                        } catch (Exception e) {
                            this.setMessage(new ActivityMessage(MEA_HANDLE_CARRIER_PATH, null, null));
                        }
                    }
                }
            }
        } else if (requestCode == MEA_HANDLE_BROWSE_FOR_TEXTFILE || requestCode == MEA_HANDLE_BROWSE_FOR_TEXTFILE_UNENCRYPTED) {
            sldVeto = true;
            if (resultCode == RESULT_OK) {
                CryptFileWrapper chosenFile = Helpers.getCFWFromChooserIntent(this, resultData, false);
                if (chosenFile != null) {

                    try {
                        String text = Helpers.loadStringFromFile(chosenFile);
                        lastLoadedFileName = Helpers.removeExt(chosenFile.getName(), MEA_FILE_EXT);

                        if (KEMDataModel.containsKEMBlock(text)) {
                            showKemBlockDetectedDialog();
                        }
                        if (requestCode == MEA_HANDLE_BROWSE_FOR_TEXTFILE) {
                            currentEncTextUsed = true;
                            setEncryptedTextRefreshed(text);
                        } else decryptedEditText.setText(text);

                        setStatusBarText(Helpers.capitalizeFirstLetter(getResources().getString(R.string.me_moreDialog_loadMessageFile).toLowerCase()) + " : " + chosenFile.getName() + " : OK");
                    } catch (Exception e) {
                        showErrorDialog(getResources().getString(R.string.common_invalidFile));
                    } catch (Throwable t) {
                        showErrorDialog(getResources().getString(R.string.common_insufficientMemory) + " (Java Max Heap: " + Helpers.getMaxHeapSizeInMB() + " MB)<br/><small>");
                    } finally {
                        System.gc();
                    }
                } else {
                    showErrorDialog(getResources().getString(R.string.common_invalidPath_text));
                }
            }
        } else if (requestCode == MEA_HANDLE_BROWSE_FOR_STEGANOGRAM) {
            sldVeto = true;
            if (resultCode == RESULT_OK) {
                CryptFileWrapper chosenFile = Helpers.getCFWFromChooserIntent(this, resultData, true);
                if (chosenFile != null) {
                    decryptSteganogram(null, chosenFile);
                } else {
                    showErrorDialog(getResources().getString(R.string.common_invalidPath_text));
                }
            }
        } else if (resultCode == RESULT_OK && android.os.Build.VERSION.SDK_INT >= 21 && (requestCode == MEA_HANDLE_SAVE_TO_DIRECTORY_ENCRYPTED || requestCode == MEA_HANDLE_SAVE_TO_DIRECTORY_UNENCRYPTED)) {
            Uri treeUri = resultData.getData();
            DocumentFile pickedDir = DocumentFile.fromTreeUri(this, treeUri);

            try {
                getContentResolver().takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION |
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) {
                e.printStackTrace();
            }

            String textToSave = (requestCode == MEA_HANDLE_SAVE_TO_DIRECTORY_ENCRYPTED) ? encryptedEditText.getText().toString().trim() : decryptedEditText.getText().toString().trim();

            Dialog fileSaveDialog = ComponentProvider.getMessageSetFileNameDialog(this, textToSave, lastLoadedFileName, new CryptFileWrapper(pickedDir, this));
            fileSaveDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            fileSaveDialog.show();
        } else if (requestCode == MEA_HANDLE_SAVE_STEGO_FILE && resultCode == RESULT_OK && resultData != null) {
            sldVeto = true;
            Uri treeUri = resultData.getData();
            DocumentFile pickedDir = DocumentFile.fromTreeUri(this, treeUri);
            try {
                getContentResolver().takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION |
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) {
                e.printStackTrace();
            }

            Encryptor.SteganogramResult result = pendingStegoFileResult;
            pendingStegoFileResult = null;
            if (result != null) {
                // Try to resolve SAF URI to a real File path
                File outputDir = null;
                if (pickedDir != null) {
                    String path = Helpers.getRealPathFromUriExtended(this, pickedDir.getUri());
                    if (path != null) {
                        File realDir = new File(path);
                        if (realDir.exists() && realDir.canWrite()) outputDir = realDir;
                    }
                }

                try {
                    String outputFileName = result.filename;
                    String baseName = outputFileName;
                    String ext = "";
                    int dotIdx = outputFileName.lastIndexOf(".");
                    if (dotIdx > 0) {
                        baseName = outputFileName.substring(0, dotIdx);
                        ext = outputFileName.substring(dotIdx);
                    }

                    String savedDisplayName;
                    String savedParentPath = null;

                    if (outputDir != null) {
                        // Path resolution succeeded - use File API
                        File outFile = new File(outputDir, outputFileName);
                        int idx = 0;
                        while (outFile.exists()) {
                            idx++;
                            outFile = new File(outputDir, baseName + "(" + idx + ")" + ext);
                        }
                        java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile);
                        fos.write(result.fileData);
                        fos.close();
                        savedDisplayName = outFile.getName();
                        if (outFile.getParentFile() != null)
                            savedParentPath = outFile.getParentFile().getAbsolutePath();
                    } else if (pickedDir != null) {
                        // Path resolution failed - use DocumentFile API (SAF)
                        String uniqueName = outputFileName;
                        DocumentFile existing = pickedDir.findFile(uniqueName);
                        int idx = 0;
                        while (existing != null && existing.exists()) {
                            idx++;
                            uniqueName = baseName + "(" + idx + ")" + ext;
                            existing = pickedDir.findFile(uniqueName);
                        }
                        DocumentFile outDoc = pickedDir.createFile("application/octet-stream", uniqueName);
                        java.io.OutputStream os = getContentResolver().openOutputStream(outDoc.getUri());
                        os.write(result.fileData);
                        os.close();
                        savedDisplayName = outDoc.getName();
                    } else {
                        // No valid directory - save to steganograms dir as last resort
                        File outFile = new File(steganogramsDir, outputFileName);
                        int idx = 0;
                        while (outFile.exists()) {
                            idx++;
                            outFile = new File(steganogramsDir, baseName + "(" + idx + ")" + ext);
                        }
                        java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile);
                        fos.write(result.fileData);
                        fos.close();
                        savedDisplayName = outFile.getName();
                        if (outFile.getParentFile() != null)
                            savedParentPath = outFile.getParentFile().getAbsolutePath();
                    }

                    String algInfo = result.algorithmComment;
                    if (result.stegoAlgorithmComment != null) algInfo += " + " + result.stegoAlgorithmComment;

                    StringBuffer report = new StringBuffer();
                    report.append(getResources().getString(R.string.common_algorithm_text) + ": <b>" + algInfo + "</b><br/><br/>");
                    report.append(getResources().getString(R.string.fe_report_outputFile).replaceAll("<1>", Matcher.quoteReplacement(savedDisplayName)) + "<br/>");
                    if (savedParentPath != null)
                        report.append("<small>(" + savedParentPath + ")</small>");

                    ComponentProvider.getShowMessageDialog(this,
                            getResources().getString(R.string.common_decryption_text),
                            report.toString(),
                            ComponentProvider.DRAWABLE_ICON_OK).show();
                } catch (Exception e) {
                    showErrorDialog(Helpers.getShortenedStackTrace(e, 1));
                }
            }
        }
    }

    private void showSAFOutputDirPicker(boolean encrypted) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        int request = encrypted ? MEA_HANDLE_SAVE_TO_DIRECTORY_ENCRYPTED : MEA_HANDLE_SAVE_TO_DIRECTORY_UNENCRYPTED;
        saveStateReason = 3;
        startActivityForResult(intent, request);
    }

    @SuppressWarnings("deprecation")
    private boolean setToSystemClipboard(String text) {
        try {
            ClipboardManager ClipMan = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipMan.setText(text);
            return true;
        } catch (Exception e) {
            ComponentProvider.getImageToastKO(e.getLocalizedMessage(), this).show();
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private void showKemBlockDetectedDialog() {
        ComponentProvider.getShowMessageDialog(this, null,
                getResources().getString(R.string.pwv_pqc_kemBlockDetected),
                ComponentProvider.DRAWABLE_ICON_INFO_BLUE).show();
    }

    private String getFromSystemClipboard() {
        ClipboardManager ClipMan = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        String text = null;
        try {
            text = ClipMan.getText().toString().trim();
        } catch (Exception e) {
            // Empty clipboard (Android 3.0+)
        }
        if (text == null) text = "";
        return text;
    }

    // Handler for miscellaneous background activities
    Handler universalHandler = new Handler() {
        public void handleMessage(Message msg) {
            if (msg.what == MEA_UNIVERSALHANDLER_SHOW_WAITDIALOG) {
                if (waitDialog != null) waitDialog.show();
                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_HIDE_WAITDIALOG) {
                if (waitDialog != null) waitDialog.cancel();
                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_SHOW_ERRORDIALOG) {
                showErrorDialog((String) msg.obj);
                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_STEGANOGRAM_DECRYPT_SETOUTPUT) {
                List outputReport = (List) msg.obj;
                String iFileName = (String) outputReport.get(1);
                String decAlgComment = (String) outputReport.get(2);
                String stegoAlgComment = (String) outputReport.get(3);

                decryptedEditText.setText((String) outputReport.get(0));

                setEncryptedTextRefreshed("");
                setStatusBarText(getResources().getString(R.string.common_decryption_text) + " : " + decAlgComment + " + " + stegoAlgComment + " : " + iFileName + " : OK");

                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_TEXT_ENCRYPT_SETOUTPUT) {
                String encOut = (String) msg.obj;
                setEncryptedTextRefreshed(encOut);
                if (encEditMode) { enterEncDisplayMode(); encryptedEditText.scrollTo(0, 0); } // show new output fast & locked
                encryptedEditText.setSelection(encryptedEditText.length());
                changeResolver.setLastProcessed(decryptedEditText.getText().toString(), encryptedEditText.getText().toString());
                currentEncTextUsed = false;
                setEncTextColorBlackOrBlue();
                setStatusBarText(getResources().getString(R.string.common_encryption_text) + " : " + encryptor.getEncryptAlgorithmComment() + " : OK");
                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_URL_ENCRYPT_SETOUTPUT) {
                String urlText = (String) msg.obj;
                if (setToSystemClipboard(urlText)) {
                    currentEncTextUsed = true;
                    if (encryptedEditText.getTextColors().getDefaultColor() != Color.RED)
                        setEncTextColorBlackOrBlue();
                    String message = getResources().getString(R.string.me_urlCopiedToClipboard);
                    if (urlText.length() > 32000) {
                        message += String.format(getResources().getString(R.string.me_urlTooLong), urlText.length());
                    }
                    ComponentProvider.getShowMessageDialog(MessageEncActivity.this,
                            null,
                            message,
                            ComponentProvider.DRAWABLE_ICON_OK).show();
                }
                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_STEGO_EXTRACT_FILE_DONE) {
                final Encryptor.SteganogramResult result = (Encryptor.SteganogramResult) msg.obj;
                pendingStegoFileResult = result;

                String algInfo = result.algorithmComment;
                if (result.stegoAlgorithmComment != null) algInfo += " + " + result.stegoAlgorithmComment;

                StringBuffer info = new StringBuffer();
                info.append(getResources().getString(R.string.common_algorithm_text) + ": <b>" + Helpers.bidiWrap(algInfo) + "</b><br/><br/>");
                info.append(getResources().getString(R.string.common_steganogramContainsFile) + "<br/><br/>");
                info.append(getResources().getString(R.string.common_file_text) + ": <b>" + Helpers.bidiWrap(result.filename) + "</b>");

                ChoiceDialog dialog = new ChoiceDialog(MessageEncActivity.this, getResources().getString(R.string.common_decryption_text), R.drawable.info_icon_large);
                dialog.setMessage(info.toString());
                dialog.setPositiveButton(getResources().getString(R.string.common_save_text), new Runnable() {
                    @Override
                    public void run() {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                        saveStateReason = 3;
                        startActivityForResult(intent, MEA_HANDLE_SAVE_STEGO_FILE);
                    }
                });
                dialog.show();

                return;
            }
            if (msg.what == MEA_UNIVERSALHANDLER_STEGANOGRAM_MAKE_OUTPUTREPORT) {
                List outputReport = (List) msg.obj;
                File of = new File((String) outputReport.get(0));
                String encAlgComment = (String) outputReport.get(1);
                String stegoAlgComment = (String) outputReport.get(2);

                setStatusBarText(getResources().getString(R.string.common_encryption_text) + " : " + encAlgComment + " + " + stegoAlgComment + " : " + of.getName() + " : OK");

                StringBuffer report = new StringBuffer();
                report.append(getResources().getString(R.string.common_algorithm_text) + ": <b>" + Helpers.bidiWrap(encAlgComment + " + " + stegoAlgComment) + "</b><br/><br/>");
                report.append(getResources().getString(R.string.fe_report_outputFile).replaceAll("<1>", Matcher.quoteReplacement(Helpers.bidiWrap(of.getName()))) + "<br/>");
                if (of.getParentFile() != null)
                    report.append("<small>" + Helpers.bidiWrap("(" + of.getParentFile().getAbsolutePath() + ")") + "</small>");

                ComponentProvider.getShowMessageDialog(MessageEncActivity.this,
                        getResources().getString(R.string.fe_report_enc_title),
                        report.toString(),
                        ComponentProvider.DRAWABLE_ICON_OK).show();

                return;
            }
        }
    };
}
