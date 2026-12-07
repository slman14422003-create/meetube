package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.metrics.performance.FrameData;
import androidx.metrics.performance.JankStats;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * MEETUBE(glass): steps Glass quality Full -> Light -> Flat when JankStats keeps seeing janky frames
 * on this phone. Never runs once the person picked a quality in Settings, below API 31 or at Flat.
 */
public final class AdaptiveGlass {
    static final int WINDOW_FRAMES = 240;
    static final int WARMUP_FRAMES = 120;
    static final float JANKY_SHARE = 0.15f;
    static final int STRIKES = 2;
    private static final long COOLDOWN_MS = 20_000;

    private static final Executor EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AdaptiveGlass");
        thread.setDaemon(true);
        return thread;
    });
    private static boolean sAttached;

    private AdaptiveGlass() {
    }

    /** Starts watching {@code activity}'s frames; call after setContentView. Idempotent per process. */
    public static synchronized void attach(@NonNull Activity activity) {
        Context app = activity.getApplicationContext();
        if (sAttached || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || Glass.isExplicit(app)
                || Glass.quality() >= Glass.QUALITY_FLAT) {
            return;
        }
        Meter meter = new Meter(app, activity);
        try {
            meter.stats = JankStats.createAndTrack(activity.getWindow(), EXECUTOR, meter);
        } catch (RuntimeException e) {
            return;
        }
        sAttached = true;
        activity.getApplication().registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(@NonNull Activity a) {
                if (a == activity) {
                    meter.reset();
                    meter.stats.setTrackingEnabled(true);
                }
            }

            @Override public void onActivityPaused(@NonNull Activity a) {
                if (a == activity) {
                    meter.stats.setTrackingEnabled(false);
                }
            }

            @Override public void onActivityDestroyed(@NonNull Activity a) {
                if (a == activity) {
                    meter.stats.setTrackingEnabled(false);
                    a.getApplication().unregisterActivityLifecycleCallbacks(this);
                    synchronized (AdaptiveGlass.class) {
                        sAttached = false;
                    }
                }
            }

            @Override public void onActivityCreated(@NonNull Activity a, android.os.Bundle state) { }
            @Override public void onActivityStarted(@NonNull Activity a) { }
            @Override public void onActivityStopped(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull android.os.Bundle state) { }
        });
    }

    /** True when {@code strikes} janky windows in a row call for a step down. */
    static boolean shouldStepDown(int jankyFrames, int frames, int strikes) {
        return frames > 0 && (float) jankyFrames / frames >= JANKY_SHARE && strikes + 1 >= STRIKES;
    }

    private static final class Meter implements JankStats.OnFrameListener {
        private final Context mContext;
        private final Activity mActivity;
        private final Handler mMain = new Handler(Looper.getMainLooper());
        JankStats stats;
        private int mSkipped;
        private int mFrames;
        private int mJanky;
        private int mStrikes;
        private long mLastStep;

        Meter(Context context, Activity activity) {
            mContext = context;
            mActivity = activity;
        }

        synchronized void reset() {
            mSkipped = 0;
            mFrames = 0;
            mJanky = 0;
            mStrikes = 0;
        }

        @Override
        public synchronized void onFrame(@NonNull FrameData frame) {
            if (mSkipped < WARMUP_FRAMES) {
                mSkipped++;
                return;
            }
            mFrames++;
            if (frame.isJank()) {
                mJanky++;
            }
            if (mFrames < WINDOW_FRAMES) {
                return;
            }
            boolean janky = (float) mJanky / mFrames >= JANKY_SHARE;
            if (shouldStepDown(mJanky, mFrames, janky ? mStrikes : 0)) {
                mStrikes = 0;
                long now = SystemClock.elapsedRealtime();
                if (now - mLastStep >= COOLDOWN_MS) {
                    mLastStep = now;
                    mMain.post(this::stepDown);
                }
            } else {
                mStrikes = janky ? mStrikes + 1 : 0;
            }
            mFrames = 0;
            mJanky = 0;
        }

        private void stepDown() {
            if (Glass.stepDown(mContext)) {
                View root = mActivity.getWindow().getDecorView();
                Glass.refresh(root);
                if (Glass.quality() >= Glass.QUALITY_FLAT) {
                    stats.setTrackingEnabled(false);
                }
            }
        }
    }
}
