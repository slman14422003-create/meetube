package com.newtube.mobile.ui.common;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * MEETUBE(glass): pauses the live blur of every glass on a {@link GlassSource} while a list flings fast
 * (they draw their plain tint), and brings it back when the list slows down or stops.
 */
public final class GlassScrollGate extends RecyclerView.OnScrollListener {
    private static final float FAST_DP_PER_FRAME = 28f;
    private static final long RESUME_MS = 120;

    private final GlassSource mSource;
    private final float mFastPx;
    private final Runnable mResume;

    public GlassScrollGate(@NonNull GlassSource source) {
        mSource = source;
        mFastPx = FAST_DP_PER_FRAME * source.getResources().getDisplayMetrics().density;
        mResume = () -> mSource.setScrollPaused(false);
    }

    public static void attach(@NonNull RecyclerView list, @NonNull GlassSource source) {
        list.addOnScrollListener(new GlassScrollGate(source));
    }

    @Override
    public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
        if (Math.abs(dy) > mFastPx && list.getScrollState() == RecyclerView.SCROLL_STATE_SETTLING) {
            list.removeCallbacks(mResume);
            mSource.setScrollPaused(true);
            list.postDelayed(mResume, RESUME_MS);
        }
    }

    @Override
    public void onScrollStateChanged(@NonNull RecyclerView list, int state) {
        if (state == RecyclerView.SCROLL_STATE_IDLE || state == RecyclerView.SCROLL_STATE_DRAGGING) {
            list.removeCallbacks(mResume);
            mSource.setScrollPaused(false);
        }
    }
}
