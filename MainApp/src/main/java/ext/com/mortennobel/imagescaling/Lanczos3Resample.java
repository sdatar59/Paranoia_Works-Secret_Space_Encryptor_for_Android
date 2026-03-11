/*
 * Copyright 2013, Morten Nobel-Joergensen
 *
 * License: The BSD 3-Clause License
 * http://opensource.org/licenses/BSD-3-Clause
 *
 * AWT-free rewrite for use on Android and other non-AWT platforms.
 * Based on ResampleOp by Morten Nobel-Joergensen and Heinz Doerr.
 */
package ext.com.mortennobel.imagescaling;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * High-quality Lanczos3 image resizer that operates on raw pixel byte arrays.
 * No AWT dependency — works on Android, server, or any Java platform.
 *
 * <p>Pixel data is channel-interleaved: for 4-channel RGBA data the byte array
 * is laid out as {@code [R,G,B,A, R,G,B,A, ...]} row by row, top to bottom.
 * The resizer is channel-order agnostic — it works identically for RGBA, ARGB,
 * BGRA, RGB, BGR, or single-channel grayscale.
 *
 * <h3>Usage</h3>
 * <pre>{@code
 * // One-shot static call:
 * byte[] result = Lanczos3Resample.resize(srcPixels, srcW, srcH, 4, dstW, dstH);
 *
 * // With progress tracking:
 * Lanczos3Resample resizer = new Lanczos3Resample();
 * resizer.addProgressListener(fraction -> Log.d("resize", (int)(fraction*100) + "%"));
 * byte[] result = resizer.resize(srcPixels, srcW, srcH, 4, dstW, dstH);
 * }</pre>
 *
 * <h3>Android Bitmap conversion</h3>
 * <pre>{@code
 * // Bitmap -> byte[]
 * ByteBuffer buf = ByteBuffer.allocate(bitmap.getByteCount());
 * bitmap.copyPixelsToBuffer(buf);
 * byte[] pixels = buf.array();
 *
 * byte[] scaled = Lanczos3Resample.resize(pixels, bitmap.getWidth(), bitmap.getHeight(), 4, dstW, dstH);
 *
 * // byte[] -> Bitmap
 * Bitmap result = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888);
 * result.copyPixelsFromBuffer(ByteBuffer.wrap(scaled));
 * }</pre>
 */
public class Lanczos3Resample {

    private static final int MAX_CHANNEL_VALUE = 255;
    private static final ResampleFilter FILTER = new Lanczos3Filter();

    private final List<ProgressListener> listeners = new ArrayList<ProgressListener>();
    private int numberOfThreads = Runtime.getRuntime().availableProcessors();
    private final AtomicInteger multipleInvocationLock = new AtomicInteger();

    // Per-invocation state (not thread-safe across concurrent resize calls)
    private int nrChannels;
    private int srcWidth;
    private int srcHeight;
    private int dstWidth;
    private int dstHeight;
    private int processedItems;
    private float totalItems;
    private SubSamplingData horizontalSubsamplingData;
    private SubSamplingData verticalSubsamplingData;

    public Lanczos3Resample() {
    }

    public int getNumberOfThreads() {
        return numberOfThreads;
    }

    public void setNumberOfThreads(int numberOfThreads) {
        this.numberOfThreads = numberOfThreads;
    }

    public void addProgressListener(ProgressListener listener) {
        listeners.add(listener);
    }

    public boolean removeProgressListener(ProgressListener listener) {
        return listeners.remove(listener);
    }

    /**
     * Convenience static method for one-shot resizing with default settings.
     *
     * @param srcPixels   source pixel data, channel-interleaved, length must be srcWidth * srcHeight * nrChannels
     * @param srcWidth    source image width in pixels
     * @param srcHeight   source image height in pixels
     * @param nrChannels  number of channels per pixel (1 = gray, 3 = RGB/BGR, 4 = RGBA/ARGB/etc.)
     * @param dstWidth    target width in pixels (minimum 3)
     * @param dstHeight   target height in pixels (minimum 3)
     * @return resized pixel data in the same channel-interleaved format, length dstWidth * dstHeight * nrChannels
     */
    public static byte[] resize(byte[] srcPixels, int srcWidth, int srcHeight, int nrChannels,
                                int dstWidth, int dstHeight) {
        return new Lanczos3Resample().doResize(srcPixels, srcWidth, srcHeight, nrChannels, dstWidth, dstHeight);
    }

    /**
     * Resize the given image pixel data using Lanczos3 interpolation.
     *
     * @param srcPixels   source pixel data, channel-interleaved
     * @param srcWidth    source image width in pixels
     * @param srcHeight   source image height in pixels
     * @param nrChannels  number of channels per pixel (1, 3, or 4)
     * @param dstWidth    target width (minimum 3)
     * @param dstHeight   target height (minimum 3)
     * @return resized pixel data
     */
    public byte[] doResize(byte[] srcPixels, int srcWidth, int srcHeight, int nrChannels,
                           int dstWidth, int dstHeight) {
        if (dstWidth < 3 || dstHeight < 3) {
            throw new IllegalArgumentException(
                    "Target size was " + dstWidth + "x" + dstHeight + " but must be at least 3x3.");
        }
        if (nrChannels < 1 || nrChannels > 4) {
            throw new IllegalArgumentException("nrChannels must be 1..4, was " + nrChannels);
        }
        if (srcPixels.length < srcWidth * srcHeight * nrChannels) {
            throw new IllegalArgumentException("srcPixels array too small for " +
                    srcWidth + "x" + srcHeight + "x" + nrChannels);
        }

        assert multipleInvocationLock.incrementAndGet() == 1 : "Multiple concurrent invocations detected";

        this.nrChannels = nrChannels;
        this.srcWidth = srcWidth;
        this.srcHeight = srcHeight;
        this.dstWidth = dstWidth;
        this.dstHeight = dstHeight;

        byte[][] workPixels = new byte[srcHeight][dstWidth * nrChannels];

        this.processedItems = 0;
        this.totalItems = srcHeight + dstWidth;

        // Pre-calculate sub-sampling
        horizontalSubsamplingData = createSubSampling(FILTER, srcWidth, dstWidth);
        verticalSubsamplingData = createSubSampling(FILTER, srcHeight, dstHeight);

        // --- Horizontal pass: src -> work ---
        final byte[] srcCopy = srcPixels;
        final byte[][] workCopy = workPixels;
        Thread[] threads = new Thread[numberOfThreads - 1];
        for (int i = 1; i < numberOfThreads; i++) {
            final int fi = i;
            threads[i - 1] = new Thread(new Runnable() {
                public void run() {
                    horizontallyFromSrcToWork(srcCopy, workCopy, fi, numberOfThreads);
                }
            });
            threads[i - 1].start();
        }
        horizontallyFromSrcToWork(srcCopy, workCopy, 0, numberOfThreads);
        waitForAllThreads(threads);

        // --- Vertical pass: work -> out ---
        byte[] outPixels = new byte[dstWidth * dstHeight * nrChannels];
        final byte[] outCopy = outPixels;
        for (int i = 1; i < numberOfThreads; i++) {
            final int fi = i;
            threads[i - 1] = new Thread(new Runnable() {
                public void run() {
                    verticalFromWorkToDst(workCopy, outCopy, fi, numberOfThreads);
                }
            });
            threads[i - 1].start();
        }
        verticalFromWorkToDst(workCopy, outCopy, 0, numberOfThreads);
        waitForAllThreads(threads);

        assert multipleInvocationLock.decrementAndGet() == 0 : "Multiple concurrent invocations detected";

        return outPixels;
    }

    // ---- Horizontal filtering ----

    private void horizontallyFromSrcToWork(byte[] srcPixels, byte[][] workPixels, int start, int delta) {
        if (nrChannels == 1) {
            horizontallyFromSrcToWorkGray(srcPixels, workPixels, start, delta);
            return;
        }
        final boolean useChannel3 = nrChannels > 3;

        for (int k = start; k < srcHeight; k += delta) {
            final int srcRowOffset = k * srcWidth * nrChannels;

            for (int i = dstWidth - 1; i >= 0; i--) {
                int sampleLocation = i * nrChannels;
                final int max = horizontalSubsamplingData.arrN[i];

                float sample0 = 0.0f;
                float sample1 = 0.0f;
                float sample2 = 0.0f;
                float sample3 = 0.0f;
                int index = i * horizontalSubsamplingData.numContributors;
                for (int j = max - 1; j >= 0; j--) {
                    float arrWeight = horizontalSubsamplingData.arrWeight[index];
                    int pixelIndex = srcRowOffset + horizontalSubsamplingData.arrPixel[index] * nrChannels;

                    sample0 += (srcPixels[pixelIndex] & 0xff) * arrWeight;
                    sample1 += (srcPixels[pixelIndex + 1] & 0xff) * arrWeight;
                    sample2 += (srcPixels[pixelIndex + 2] & 0xff) * arrWeight;
                    if (useChannel3) {
                        sample3 += (srcPixels[pixelIndex + 3] & 0xff) * arrWeight;
                    }
                    index++;
                }

                workPixels[k][sampleLocation] = toByte(sample0);
                workPixels[k][sampleLocation + 1] = toByte(sample1);
                workPixels[k][sampleLocation + 2] = toByte(sample2);
                if (useChannel3) {
                    workPixels[k][sampleLocation + 3] = toByte(sample3);
                }
            }
            processedItems++;
            if (start == 0) {
                setProgress();
            }
        }
    }

    private void horizontallyFromSrcToWorkGray(byte[] srcPixels, byte[][] workPixels, int start, int delta) {
        for (int k = start; k < srcHeight; k += delta) {
            final int srcRowOffset = k * srcWidth;

            for (int i = dstWidth - 1; i >= 0; i--) {
                final int max = horizontalSubsamplingData.arrN[i];

                float sample0 = 0.0f;
                int index = i * horizontalSubsamplingData.numContributors;
                for (int j = max - 1; j >= 0; j--) {
                    float arrWeight = horizontalSubsamplingData.arrWeight[index];
                    int pixelIndex = srcRowOffset + horizontalSubsamplingData.arrPixel[index];

                    sample0 += (srcPixels[pixelIndex] & 0xff) * arrWeight;
                    index++;
                }

                workPixels[k][i] = toByte(sample0);
            }
            processedItems++;
            if (start == 0) {
                setProgress();
            }
        }
    }

    // ---- Vertical filtering ----

    private void verticalFromWorkToDst(byte[][] workPixels, byte[] outPixels, int start, int delta) {
        if (nrChannels == 1) {
            verticalFromWorkToDstGray(workPixels, outPixels, start, delta);
            return;
        }
        boolean useChannel3 = nrChannels > 3;
        for (int x = start; x < dstWidth; x += delta) {
            final int xLocation = x * nrChannels;
            for (int y = dstHeight - 1; y >= 0; y--) {
                final int yTimesNumContributors = y * verticalSubsamplingData.numContributors;
                final int max = verticalSubsamplingData.arrN[y];
                final int sampleLocation = (y * dstWidth + x) * nrChannels;

                float sample0 = 0.0f;
                float sample1 = 0.0f;
                float sample2 = 0.0f;
                float sample3 = 0.0f;
                int index = yTimesNumContributors;
                for (int j = max - 1; j >= 0; j--) {
                    int valueLocation = verticalSubsamplingData.arrPixel[index];
                    float arrWeight = verticalSubsamplingData.arrWeight[index];
                    sample0 += (workPixels[valueLocation][xLocation] & 0xff) * arrWeight;
                    sample1 += (workPixels[valueLocation][xLocation + 1] & 0xff) * arrWeight;
                    sample2 += (workPixels[valueLocation][xLocation + 2] & 0xff) * arrWeight;
                    if (useChannel3) {
                        sample3 += (workPixels[valueLocation][xLocation + 3] & 0xff) * arrWeight;
                    }
                    index++;
                }

                outPixels[sampleLocation] = toByte(sample0);
                outPixels[sampleLocation + 1] = toByte(sample1);
                outPixels[sampleLocation + 2] = toByte(sample2);
                if (useChannel3) {
                    outPixels[sampleLocation + 3] = toByte(sample3);
                }
            }
            processedItems++;
            if (start == 0) {
                setProgress();
            }
        }
    }

    private void verticalFromWorkToDstGray(byte[][] workPixels, byte[] outPixels, int start, int delta) {
        for (int x = start; x < dstWidth; x += delta) {
            for (int y = dstHeight - 1; y >= 0; y--) {
                final int yTimesNumContributors = y * verticalSubsamplingData.numContributors;
                final int max = verticalSubsamplingData.arrN[y];
                final int sampleLocation = y * dstWidth + x;

                float sample0 = 0.0f;
                int index = yTimesNumContributors;
                for (int j = max - 1; j >= 0; j--) {
                    int valueLocation = verticalSubsamplingData.arrPixel[index];
                    float arrWeight = verticalSubsamplingData.arrWeight[index];
                    sample0 += (workPixels[valueLocation][x] & 0xff) * arrWeight;
                    index++;
                }

                outPixels[sampleLocation] = toByte(sample0);
            }
            processedItems++;
            if (start == 0) {
                setProgress();
            }
        }
    }

    // ---- Sub-sampling pre-calculation (identical to original) ----

    static SubSamplingData createSubSampling(ResampleFilter filter, int srcSize, int dstSize) {
        float scale = (float) dstSize / (float) srcSize;
        int[] arrN = new int[dstSize];
        int numContributors;
        float[] arrWeight;
        int[] arrPixel;

        final float fwidth = filter.getSamplingRadius();
        float centerOffset = 0.5f / scale;

        if (scale < 1.0f) {
            final float width = fwidth / scale;
            numContributors = (int) (width * 2.0f + 2);
            arrWeight = new float[dstSize * numContributors];
            arrPixel = new int[dstSize * numContributors];

            final float fNormFac = (float) (1f / (Math.ceil(width) / fwidth));

            for (int i = 0; i < dstSize; i++) {
                final int subindex = i * numContributors;
                float center = i / scale + centerOffset;
                int left = (int) Math.floor(center - width);
                int right = (int) Math.ceil(center + width);
                for (int j = left; j <= right; j++) {
                    float weight = filter.apply((center - j) * fNormFac);
                    if (weight == 0.0f) {
                        continue;
                    }
                    int n;
                    if (j < 0) {
                        n = -j;
                    } else if (j >= srcSize) {
                        n = srcSize - j + srcSize - 1;
                    } else {
                        n = j;
                    }
                    int k = arrN[i];
                    arrN[i]++;
                    if (n < 0 || n >= srcSize) {
                        weight = 0.0f;
                    }
                    arrPixel[subindex + k] = n;
                    arrWeight[subindex + k] = weight;
                }
                final int max = arrN[i];
                float tot = 0;
                for (int k = 0; k < max; k++)
                    tot += arrWeight[subindex + k];
                if (tot != 0f) {
                    for (int k = 0; k < max; k++)
                        arrWeight[subindex + k] /= tot;
                }
            }
        } else {
            numContributors = (int) (fwidth * 2.0f + 1);
            arrWeight = new float[dstSize * numContributors];
            arrPixel = new int[dstSize * numContributors];

            for (int i = 0; i < dstSize; i++) {
                final int subindex = i * numContributors;
                float center = i / scale + centerOffset;
                int left = (int) Math.floor(center - fwidth);
                int right = (int) Math.ceil(center + fwidth);
                for (int j = left; j <= right; j++) {
                    float weight = filter.apply(center - j);
                    if (weight == 0.0f) {
                        continue;
                    }
                    int n;
                    if (j < 0) {
                        n = -j;
                    } else if (j >= srcSize) {
                        n = srcSize - j + srcSize - 1;
                    } else {
                        n = j;
                    }
                    int k = arrN[i];
                    arrN[i]++;
                    if (n < 0 || n >= srcSize) {
                        weight = 0.0f;
                    }
                    arrPixel[subindex + k] = n;
                    arrWeight[subindex + k] = weight;
                }
                final int max = arrN[i];
                float tot = 0;
                for (int k = 0; k < max; k++)
                    tot += arrWeight[subindex + k];
                if (tot != 0f) {
                    for (int k = 0; k < max; k++)
                        arrWeight[subindex + k] /= tot;
                }
            }
        }
        return new SubSamplingData(arrN, arrPixel, arrWeight, numContributors);
    }

    // ---- Helpers ----

    private static byte toByte(float f) {
        if (f < 0) {
            return 0;
        }
        if (f > MAX_CHANNEL_VALUE) {
            return (byte) MAX_CHANNEL_VALUE;
        }
        return (byte) (f + 0.5f);
    }

    private void setProgress() {
        float fraction = processedItems / totalItems;
        for (ProgressListener listener : listeners) {
            listener.notifyProgress(fraction);
        }
    }

    private void waitForAllThreads(Thread[] threads) {
        try {
            for (Thread t : threads) {
                t.join(Long.MAX_VALUE);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    // ---- Inner class ----

    static class SubSamplingData {
        final int[] arrN;
        final int[] arrPixel;
        final float[] arrWeight;
        final int numContributors;

        SubSamplingData(int[] arrN, int[] arrPixel, float[] arrWeight, int numContributors) {
            this.arrN = arrN;
            this.arrPixel = arrPixel;
            this.arrWeight = arrWeight;
            this.numContributors = numContributors;
        }
    }
}
