package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * MEETUBE(glass): one frozen, blurred copy of a {@link GlassSource}, taken once. Glass that sits on a
 * page which does not change (the greeting overlay) draws from it instead of blurring the live page.
 */
public final class GlassSnapshot {
    private static final int SCALE = 8;
    private static final ExecutorService BLUR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "glass-snapshot");
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    public interface Callback {
        void onReady(@Nullable GlassSnapshot snapshot);
    }

    private final Bitmap mBitmap;
    private final float mScaleX;
    private final float mScaleY;

    private GlassSnapshot(Bitmap bitmap, int sourceW, int sourceH) {
        mBitmap = bitmap;
        mScaleX = sourceW / (float) bitmap.getWidth();
        mScaleY = sourceH / (float) bitmap.getHeight();
    }

    /** Copies the source's pixels from the window once, blurs them off the main thread, then calls back on it. */
    public static void capture(@NonNull Activity activity, @NonNull GlassSource source, float blurPx,
            @NonNull Callback callback) {
        Handler main = new Handler(Looper.getMainLooper());
        int w = source.getWidth();
        int h = source.getHeight();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || w <= 0 || h <= 0 || !source.isShown()) {
            callback.onReady(null);
            return;
        }
        int[] loc = new int[2];
        source.getLocationInWindow(loc);
        View decor = activity.getWindow().getDecorView();
        Rect area = new Rect(loc[0], loc[1], loc[0] + w, loc[1] + h);
        if (!area.intersect(0, 0, decor.getWidth(), decor.getHeight()) || area.width() < SCALE || area.height() < SCALE) {
            callback.onReady(null);
            return;
        }
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, area.width() / SCALE), Math.max(1, area.height() / SCALE),
                Bitmap.Config.ARGB_8888);
        int sw = area.width();
        int sh = area.height();
        try {
            PixelCopy.request(activity.getWindow(), area, bitmap, result -> {
                if (result != PixelCopy.SUCCESS) {
                    bitmap.recycle();
                    callback.onReady(null);
                    return;
                }
                int radius = Math.max(1, Math.round(blurPx / SCALE));
                BLUR.execute(() -> {
                    blur(bitmap, radius);
                    main.post(() -> callback.onReady(new GlassSnapshot(bitmap, sw, sh)));
                });
            }, main);
        } catch (IllegalArgumentException e) {
            bitmap.recycle();
            callback.onReady(null);
        }
    }

    /** Draws the part of the page under a view at {@code x}, {@code y} (source pixels) into its {@code w} x {@code h}. */
    void draw(@NonNull Canvas canvas, int x, int y, int w, int h, @Nullable Paint paint) {
        if (mBitmap.isRecycled()) {
            return;
        }
        int save = canvas.save();
        canvas.clipRect(0, 0, w, h);
        canvas.translate(-x, -y);
        canvas.scale(mScaleX, mScaleY);
        canvas.drawBitmap(mBitmap, 0f, 0f, paint);
        canvas.restoreToCount(save);
    }

    public void recycle() {
        if (!mBitmap.isRecycled()) {
            mBitmap.recycle();
        }
    }

    static void blur(Bitmap bitmap, int radius) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] a = new int[w * h];
        int[] b = new int[w * h];
        bitmap.getPixels(a, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            box(a, b, w, h, radius, true);
            box(b, a, w, h, radius, false);
        }
        bitmap.setPixels(a, 0, w, 0, 0, w, h);
    }

    private static void box(int[] in, int[] out, int w, int h, int r, boolean horizontal) {
        int lines = horizontal ? h : w;
        int len = horizontal ? w : h;
        int step = horizontal ? 1 : w;
        int lineStep = horizontal ? w : 1;
        int div = 2 * r + 1;
        for (int l = 0; l < lines; l++) {
            int base = l * lineStep;
            int sr = 0;
            int sg = 0;
            int sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[base + Math.min(len - 1, Math.max(0, i)) * step];
                sr += (c >> 16) & 0xFF;
                sg += (c >> 8) & 0xFF;
                sb += c & 0xFF;
            }
            for (int i = 0; i < len; i++) {
                out[base + i * step] = 0xFF000000 | (sr / div << 16) | (sg / div << 8) | (sb / div);
                int add = in[base + Math.min(len - 1, i + r + 1) * step];
                int rem = in[base + Math.max(0, i - r) * step];
                sr += ((add >> 16) & 0xFF) - ((rem >> 16) & 0xFF);
                sg += ((add >> 8) & 0xFF) - ((rem >> 8) & 0xFF);
                sb += (add & 0xFF) - (rem & 0xFF);
            }
        }
    }
}
