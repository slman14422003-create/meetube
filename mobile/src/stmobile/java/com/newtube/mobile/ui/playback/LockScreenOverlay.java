package com.newtube.mobile.ui.playback;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextClock;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * The music lock screen: a full-screen player drawn inside the playback activity and shown over the
 * keyguard. Only while audio-only is playing and the player was on screen when the phone locked.
 * It never unlocks anything: swiping up asks Android to show its own unlock.
 */
public final class LockScreenOverlay {
    private static final String PREFS = "meetube_player";
    private static final String KEY = "lock_player";

    public interface Host {
        boolean eligible();
        Video video();
        boolean playing();
        long positionMs();
        long durationMs();
        void toggle();
        void next();
        void previous();
    }

    private final MobilePlaybackActivity mActivity;
    private final Host mHost;
    private long mPausedAt;
    private View mRoot;
    private ImageView mBackdrop;
    private ImageView mArt;
    private ImageView mPlay;
    private TextView mTitle;
    private TextView mAuthor;
    private TextView mElapsed;
    private TextView mTotal;
    private ProgressBar mProgress;
    private String mShownImage;

    private final OnBackPressedCallback mBack = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            // Back stays on the lock screen.
        }
    };

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            if (mRoot != null) {
                bind();
                mRoot.postDelayed(this, 500);
            }
        }
    };

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                hide();
            } else if (SystemClock.uptimeMillis() - mPausedAt < 2000 && mHost.eligible()) {
                show(); // SCREEN_OFF that arrived after onPause
            }
        }
    };

    LockScreenOverlay(MobilePlaybackActivity activity, Host host) {
        mActivity = activity;
        mHost = host;
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        ContextCompat.registerReceiver(activity, mReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true);
    }

    public static void setEnabled(Context context, boolean on) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
    }

    boolean isShown() {
        return mRoot != null;
    }

    /** Call from onPause: a pause with the screen already off means the phone was locked. */
    void onPause() {
        mPausedAt = SystemClock.uptimeMillis();
        PowerManager power = (PowerManager) mActivity.getSystemService(Context.POWER_SERVICE);
        if (power != null && !power.isInteractive() && mHost.eligible()) {
            show();
        }
    }

    void onResume() {
        KeyguardManager keyguard = (KeyguardManager) mActivity.getSystemService(Context.KEYGUARD_SERVICE);
        if (mRoot != null && keyguard != null && !keyguard.isKeyguardLocked()) {
            hide();
        }
    }

    void onDestroy() {
        hide();
        mActivity.unregisterReceiver(mReceiver);
    }

    private void showOverKeyguard(boolean on) {
        if (Build.VERSION.SDK_INT >= 27) {
            mActivity.setShowWhenLocked(on);
        } else if (on) {
            mActivity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        } else {
            mActivity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
    }

    private void show() {
        if (mRoot != null) {
            return;
        }
        build();
        ((ViewGroup) mActivity.getWindow().getDecorView()).addView(mRoot, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mActivity.getOnBackPressedDispatcher().addCallback(mActivity, mBack);
        showOverKeyguard(true);
        mTick.run();
    }

    void hide() {
        if (mRoot == null) {
            return;
        }
        showOverKeyguard(false);
        mBack.remove();
        mRoot.removeCallbacks(mTick);
        ((ViewGroup) mRoot.getParent()).removeView(mRoot);
        mRoot = null;
        mShownImage = null;
    }

    private void unlock() {
        KeyguardManager keyguard = (KeyguardManager) mActivity.getSystemService(Context.KEYGUARD_SERVICE);
        if (keyguard == null || !keyguard.isKeyguardLocked()) {
            hide();
        } else if (Build.VERSION.SDK_INT >= 26) {
            keyguard.requestDismissKeyguard(mActivity, new KeyguardManager.KeyguardDismissCallback() {
                @Override
                public void onDismissSucceeded() {
                    hide();
                }
            });
        } else {
            hide(); // Android 7: the system's own lock screen comes back
        }
    }

    private void build() {
        FrameLayout root = new FrameLayout(mActivity) {
            private float mDownY;

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    mDownY = event.getY();
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP && mDownY - event.getY() > dp(90)) {
                    unlock();
                }
                return true; // nothing reaches the app underneath
            }
        };
        root.setBackgroundColor(Color.BLACK);
        root.setTranslationZ(dp(100));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);

        mBackdrop = new ImageView(mActivity);
        mBackdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(mBackdrop, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(mActivity);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x66000000, 0x99000000, 0xF2000000}));
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout column = new LinearLayout(mActivity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(dp(28), dp(48), dp(28), dp(36));

        TextClock clock = new TextClock(mActivity);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        style(clock, 64, Color.WHITE);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        column.addView(clock);
        TextClock date = new TextClock(mActivity);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        style(date, 15, 0xCCFFFFFF);
        column.addView(date);

        // The artwork takes what is left, so short and landscape screens still fit the controls.
        mArt = new ImageView(mActivity);
        mArt.setAdjustViewBounds(true);
        mArt.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams art = new LinearLayout.LayoutParams(-1, 0, 1f);
        art.setMargins(0, dp(20), 0, dp(20));
        column.addView(mArt, art);

        mTitle = new TextView(mActivity);
        style(mTitle, 20, Color.WHITE);
        mTitle.setTypeface(Typeface.DEFAULT_BOLD);
        mTitle.setMaxLines(2);
        mTitle.setEllipsize(TextUtils.TruncateAt.END);
        column.addView(mTitle, new LinearLayout.LayoutParams(-1, -2));
        mAuthor = new TextView(mActivity);
        style(mAuthor, 14, 0xB3FFFFFF);
        mAuthor.setMaxLines(1);
        column.addView(mAuthor, new LinearLayout.LayoutParams(-1, -2));

        mProgress = new ProgressBar(mActivity, null, android.R.attr.progressBarStyleHorizontal);
        mProgress.setMax(1000);
        mProgress.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        mProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        column.addView(mProgress, new LinearLayout.LayoutParams(-1, dp(24)));
        FrameLayout times = new FrameLayout(mActivity);
        times.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        mElapsed = new TextView(mActivity);
        style(mElapsed, 12, 0xB3FFFFFF);
        times.addView(mElapsed, new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT));
        mTotal = new TextView(mActivity);
        style(mTotal, 12, 0xB3FFFFFF);
        times.addView(mTotal, new FrameLayout.LayoutParams(-2, -2, Gravity.RIGHT));
        column.addView(times, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout controls = new LinearLayout(mActivity);
        controls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        controls.setGravity(Gravity.CENTER);
        controls.addView(button(R.drawable.ic_player_previous, 56, mHost::previous));
        mPlay = button(R.drawable.ic_player_play, 76, mHost::toggle);
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(0x33FFFFFF);
        mPlay.setBackground(disc);
        controls.addView(mPlay);
        controls.addView(button(R.drawable.ic_player_next, 56, mHost::next));
        column.addView(controls, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(mActivity);
        hint.setText(R.string.mobile_lock_swipe);
        style(hint, 13, 0x99FFFFFF);
        hint.setPadding(0, dp(18), 0, dp(6));
        hint.setOnClickListener(v -> unlock()); // for TalkBack
        column.addView(hint);

        root.addView(column, new FrameLayout.LayoutParams(Math.min(dp(480),
                mActivity.getResources().getDisplayMetrics().widthPixels), -1, Gravity.CENTER_HORIZONTAL));
        mRoot = root;
    }

    private void bind() {
        Video video = mHost.video();
        if (video != null) {
            mTitle.setText(video.getTitle());
            mAuthor.setText(video.author);
            String image = video.cardImageUrl;
            if (image != null && !image.equals(mShownImage) && !mActivity.isDestroyed()) {
                mShownImage = image;
                Glide.with(mActivity).load(image).into(mArt);
                Glide.with(mActivity).load(image).override(24, 24).into(mBackdrop); // upscaled = soft blur
            }
        }
        long position = Math.max(0, mHost.positionMs());
        long duration = Math.max(0, mHost.durationMs());
        mProgress.setProgress(duration > 0 ? (int) (position * 1000 / duration) : 0);
        mElapsed.setText(DateUtils.formatElapsedTime(position / 1000));
        mTotal.setText(duration > 0 ? DateUtils.formatElapsedTime(duration / 1000) : "");
        mPlay.setImageResource(mHost.playing() ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
    }

    private ImageView button(int icon, int size, Runnable action) {
        ImageView button = new ImageView(mActivity);
        button.setImageResource(icon);
        button.setColorFilter(Color.WHITE);
        int pad = dp(size / 4);
        button.setPadding(pad, pad, pad, pad);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setOnClickListener(v -> {
            action.run();
            bind();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(size), dp(size));
        params.setMargins(dp(12), dp(8), dp(12), 0);
        button.setLayoutParams(params);
        return button;
    }

    private static void style(TextView view, int sp, int color) {
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
    }

    private int dp(int value) {
        return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
    }
}
