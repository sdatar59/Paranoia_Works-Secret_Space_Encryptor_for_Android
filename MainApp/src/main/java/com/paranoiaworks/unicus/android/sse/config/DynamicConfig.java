package com.paranoiaworks.unicus.android.sse.config;

import android.app.ActivityManager;
import android.content.Context;

import com.paranoiaworks.sse.NativeZstd;
import com.paranoiaworks.unicus.android.sse.StaticApp;
import com.paranoiaworks.unicus.android.sse.dao.SettingDataHolder;
import com.paranoiaworks.unicus.android.sse.utils.Helpers;

/**
 * Configuration that requires some "Current State / System Depended Adjustment"
 *
 * @author Paranoia Works
 * @version 1.0.0
 */
public class DynamicConfig {

    private static final int MAX_CTR_PARALLELIZATION_NC = 4; // 1, 2, 4, 8, ...
    private static final int MAX_CTR_PARALLELIZATION_PI = 1;

    public static int getCTRParallelizationPI()
    {
        Integer ctrParallelizationPI = (Integer)SettingDataHolder.getSessionCacheObject("CTRParallelizationPI");
        if(ctrParallelizationPI != null) return ctrParallelizationPI;
        else {
            int cores = getNumberOfCPUCores();
            if(cores > 6) ctrParallelizationPI = 4;
            else if(cores >= 4) ctrParallelizationPI = 2;
            else ctrParallelizationPI = 1;
            if(MAX_CTR_PARALLELIZATION_PI < ctrParallelizationPI) ctrParallelizationPI = MAX_CTR_PARALLELIZATION_PI;
            SettingDataHolder.addOrReplaceSessionCacheObject("CTRParallelizationPI", ctrParallelizationPI);
            return ctrParallelizationPI;
        }
    }

    public static int getCTRParallelizationNC()
    {
        Integer ctrParallelizationNC = (Integer)SettingDataHolder.getSessionCacheObject("CTRParallelizationNC");
        if(ctrParallelizationNC != null) return ctrParallelizationNC;
        else {
            int cores = getNumberOfCPUCores();
            if(cores > 6) ctrParallelizationNC = 4;
            else if(cores >= 4) ctrParallelizationNC = 2;
            else ctrParallelizationNC = 1;
            if(MAX_CTR_PARALLELIZATION_NC < ctrParallelizationNC) ctrParallelizationNC = MAX_CTR_PARALLELIZATION_NC;
            SettingDataHolder.addOrReplaceSessionCacheObject("CTRParallelizationNC", ctrParallelizationNC);
            return ctrParallelizationNC;
        }
    }

    public static int getNumberOfCPUCores()
    {
        int cores = 1;
        Integer coresCached = (Integer)SettingDataHolder.getSessionCacheObject("CPU_CORES");

        if (coresCached != null) {
            cores = coresCached;
        }
        else {
            try {
                cores = Helpers.getNumberOfCores();
                SettingDataHolder.addOrReplaceSessionCacheObject("CPU_CORES", cores);
            } catch (Exception e) {
                // N/A
            }
        }
        return cores;
    }

    // --- zstd ENCODE config (the build flag stays in StaticApp.ENABLE_ZSTD; the tunables live here) ---

    /** Platform caps for the adaptive zstd level / worker count - lowered on low-RAM devices by StaticApp
     *  (from ActivityManager) so high levels / many MT workers do not exhaust native RAM. Tune here. */
    public static int zstdMaxLevel = 19;
    public static int zstdMaxWorkers = Math.min(4, Runtime.getRuntime().availableProcessors());

    /** True when zstd ENCODE is usable: a full zstd build ({@link StaticApp#ENABLE_ZSTD}) AND the native
     *  codec (folded into pwncenc) is loaded. Without the native library only the decoder exists, so the
     *  app behaves as decoder-only - it never writes zstd (it writes DEFLATE). */
    public static boolean isZstdEncodeAvailable() {
        return StaticApp.ENABLE_ZSTD && NativeZstd.isNativeCodeAvailable();
    }

    /** Adaptive zstd level from the TOTAL job size, clamped by {@link #zstdMaxLevel}: &lt;=16MB-&gt;19,
     *  &lt;=128MB-&gt;12, else 9; a negative/unknown total -&gt; the conservative (low-RAM, fast) tier. */
    public static int zstdLevelForTotal(long totalBytes) {
        if(totalBytes < 0) totalBytes = Long.MAX_VALUE;
        int level;
        if(totalBytes <= 16L * 1024 * 1024)        level = 19;
        else if(totalBytes <= 128L * 1024 * 1024)  level = 12;
        else                                       level = 9;
        return Math.min(level, zstdMaxLevel);
    }

    /** MT workers for the job - single-threaded for small jobs (read-dominated); else clamped by
     *  {@link #zstdMaxWorkers} and the core count (each worker adds ~one CCtx of native RAM). */
    public static int zstdWorkersForTotal(long totalBytes) {
        if(totalBytes >= 0 && totalBytes < 16L * 1024 * 1024) return 0;
        return Math.max(0, Math.min(zstdMaxWorkers, Runtime.getRuntime().availableProcessors()));
    }

    /** Derive {@link #zstdMaxLevel}/{@link #zstdMaxWorkers} from total device RAM and apply them - call once
     *  at app start (StaticApp.onCreate). The native CCtx is off-heap (L19 ~81 MB per worker, L12 ~48,
     *  L9 ~12), so low-RAM devices are scaled down to stay within budget; the Encryptor.zstdLevelForTotal/
     *  zstdWorkersForTotal helpers then clamp the per-job choice to these caps. On any error the defaults stand. */
    public static void applyZstdRamCaps(Context context) {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long ramMb = mi.totalMem / (1024L * 1024L);
            if (ramMb < 2048) {            // < 2 GB
                zstdMaxLevel = 9;
                zstdMaxWorkers = 1;
            } else if (ramMb < 4096) {     // 2-4 GB
                zstdMaxLevel = 12;
                zstdMaxWorkers = 2;
            } else {                       // 4 GB+
                zstdMaxLevel = 19;
                zstdMaxWorkers = Math.min(4, Runtime.getRuntime().availableProcessors());
            }
        } catch (Throwable t) {
            // keep the defaults
        }
    }
}
