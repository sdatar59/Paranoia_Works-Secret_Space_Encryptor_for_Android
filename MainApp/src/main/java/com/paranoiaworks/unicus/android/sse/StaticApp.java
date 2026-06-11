package com.paranoiaworks.unicus.android.sse;

import android.app.Application;

import com.paranoiaworks.unicus.android.sse.config.DynamicConfig;

/**
 * Basic Configuration
 * 
 * @author Paranoia Works
 * @version 1.1.2
 */
public class StaticApp extends Application {

    public static final String VERSION_FLAVOR = "F";
    public static final boolean SHOW_UPGRADE_FEATURES = true;
    public static final int SHOW_REVIEW_ABOUT = 0;
    public static final String LICENSE_LEVEL_TAG = "LICENSE_LEVEL";

    /** zstd build switch - mirrors desktop StaticConfig.ENABLE_ZSTD and Apple Config.swift
     *  GlobalConstants.ENABLE_ZSTD. true = full zstd: "Compression On" writes zstd (ZIP method 93) when
     *  the native pwncenc codec is loaded, else DEFLATE. false = decoder-only (always WRITE DEFLATE;
     *  still READ zstd via the native codec or the pure-Java aircompressor fallback). Without the native
     *  library the app behaves as false regardless - see DynamicConfig.isZstdEncodeAvailable(). */
    public static final boolean ENABLE_ZSTD = true;

    @Override
    public void onCreate() {
        super.onCreate();
        // zstd level/worker caps are derived from device RAM in DynamicConfig (system-dependent tuning).
        DynamicConfig.applyZstdRamCaps(this);
    }
}

