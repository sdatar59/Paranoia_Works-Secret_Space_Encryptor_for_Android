package com.paranoiaworks.unicus.android.sse;

import android.app.Application;

import com.paranoiaworks.unicus.android.sse.config.DynamicConfig;

/**
 * Basic Configuration
 * 
 * @author Paranoia Works
 */
public class StaticApp extends Application {

    public static final String VERSION_FLAVOR = "F";
    public static final boolean SHOW_UPGRADE_FEATURES = true;
    public static final int SHOW_REVIEW_ABOUT = 0;
    public static final String LICENSE_LEVEL_TAG = "LICENSE_LEVEL";
    
    public static boolean ENABLE_ZSTD = false;
    public static boolean ENABLE_KANZI = false; // gates only the behaviour of the TE "Auto" codec (off -> LZMA-if-smaller; on -> min(LZMA,Kanzi,raw))
    public static final String FILES_UNCOMPRESSIBLE = "|avi|mov|mpg|mpeg|mpe|svi|3gp|mp4|mkv|wmv|asf|swf|vob|divx|m1v|m2v|m4v|flv|webm|ogv|ts|m2ts|mts|f4v|rmvb|rm|h264|h265|hevc|av1|vp8|vp9|mxf|gxf|mp3|mp2|ogg|aac|flac|m4a|ape|wma|mpc|mp+|mpp|swa|opus|wv|tak|m4b|m4p|mka|spx|dsf|dff|ac3|dts|weba|jpg|jpeg|jif|jp2|jps|png|gif|webp|heic|heif|avif|jxl|jpf|j2k|j2c|jxr|wdp|hdp|rar|zip|arj|jar|tar|s7z|7z|zipx|ace|cab|gzip|bz2|arc|lzma|msi|msix|xz|zst|lz|gz|lz4|lzo|sfark|sz|tgz|tbz2|txz|tlz|lzh|lha|br|zstd|iso|enc|gpg|pgp|age|apk|dmg|pkg|deb|rpm|snap|flatpak|appimage|ipa|crx|xpi|docx|dotx|xlsx|xltx|pptx|potx|ppsx|sldx|odt|ods|odp|odg|epub|cbz|cbr|cb7|woff|woff2|mtmp|";


    @Override
    public void onCreate() {
        super.onCreate();
        // zstd level/worker caps are derived from device RAM in DynamicConfig (system-dependent tuning).
        DynamicConfig.applyZstdRamCaps(this);
    }
}

