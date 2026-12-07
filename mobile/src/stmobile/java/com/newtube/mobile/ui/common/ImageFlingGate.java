package com.newtube.mobile.ui.common;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

/**
 * MEETUBE(images): holds new image requests while a list flings fast (decoding what is already flying
 * past only competes with the frame and the player) and lets them go as soon as the list slows down.
 */
public final class ImageFlingGate extends RecyclerView.OnScrollListener implements View.OnAttachStateChangeListener {
    private static final float FAST_DP_PER_FRAME = 40f;
    private static final long RESUME_MS = 150;

    private final float mFastPx;
    private final Runnable mResume;
    private final RecyclerView mList;
    private boolean mPaused;

    private ImageFlingGate(@NonNull RecyclerView list) {
        mList = list;
        mFastPx = FAST_DP_PER_FRAME * list.getResources().getDisplayMetrics().density;
        mResume = this::resume;
    }

    public static void attach(@NonNull RecyclerView list) {
        ImageFlingGate gate = new ImageFlingGate(list);
        list.addOnScrollListener(gate);
        list.addOnAttachStateChangeListener(gate);
    }

    @Override
    public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
        if (Math.abs(dy) > mFastPx && list.getScrollState() == RecyclerView.SCROLL_STATE_SETTLING) {
            list.removeCallbacks(mResume);
            if (!mPaused) {
                mPaused = true;
                Glide.with(list).pauseRequests();
            }
            list.postDelayed(mResume, RESUME_MS);
        }
    }

    @Override
    public void onScrollStateChanged(@NonNull RecyclerView list, int state) {
        if (state != RecyclerView.SCROLL_STATE_SETTLING) {
            list.removeCallbacks(mResume);
            resume();
        }
    }

    @Override
    public void onViewAttachedToWindow(@NonNull View v) {
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull View v) {
        mList.removeCallbacks(mResume);
        resume();
    }

    private void resume() {
        if (mPaused) {
            mPaused = false;
            Glide.with(mList).resumeRequests();
        }
    }
}
