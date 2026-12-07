package com.newtube.mobile.ui.browse;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.FocusTimer;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.GlassSnapshot;
import com.newtube.mobile.ui.common.GlassSource;
import com.newtube.mobile.ui.common.GlassView;
import com.newtube.mobile.ui.common.MobileSnackbar;
import com.newtube.mobile.ui.common.Motion;
import com.newtube.mobile.ui.common.UsageStats;
import com.newtube.mobile.ui.playback.SleepTimer;
import com.newtube.mobile.ui.settings.MobileSettingsActivity;
import com.newtube.mobile.ui.settings.SettingsPages;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * MEETUBE(greeting): a held brand pill frosts the whole screen (a full-screen glass over the page)
 * with a greeting for the time of day. MeeTube and MeeTune each show their own stats, timer and
 * shortcuts. A tap anywhere else, or Back, closes it.
 */
public final class GreetingOverlay {
    private static final int[] SLEEP_MINUTES = {15, 30, 45, 60, 90};
    private static final int[] PERIODS = {
            R.string.mobile_greet_morning,
            R.string.mobile_greet_afternoon,
            R.string.mobile_greet_evening,
            R.string.mobile_greet_night,
    };
    /** The last quote shown, so the next open never repeats it. */
    private static int sLastQuote = -1;

    private final ComponentActivity mActivity;
    private final View mOverlay;
    private final View mBlurTarget;
    private final ViewGroup mContent;
    private final View mStats;
    private final View mTimer;
    private static final float SNAPSHOT_BLUR_DP = 20f;
    private final List<GlassView> mFrosted = new ArrayList<>();
    private GlassSnapshot mSnapshot;
    private int mStatsWidth = -1;
    private boolean mStatsBound;
    private int mSelectedDay = -1;
    private float mBarsMax;
    private int mShowToken;
    private final Runnable mTimerTick = this::bindTimer;
    private final OnBackPressedCallback mBack = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            hide();
        }
    };

    public GreetingOverlay(ComponentActivity activity, View overlay, View blurTarget) {
        mActivity = activity;
        mOverlay = overlay;
        mBlurTarget = blurTarget;
        mContent = overlay.findViewById(R.id.mobile_greet_content);
        Glass.blur(mOverlay, mBlurTarget);
        if (mOverlay instanceof GlassView) {
            mFrosted.add((GlassView) mOverlay);
        }
        mOverlay.setOnClickListener(v -> hide());
        mContent.setOnClickListener(v -> hide()); // the scroll view above eats taps on empty space

        mStats = LayoutInflater.from(activity).inflate(R.layout.item_mobile_greet_stats, mContent, false);
        frost(mStats);
        ((TextView) mStats.findViewById(R.id.stats_hero_label)).setText(R.string.mobile_stats_hero_label);
        mStats.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != mStatsWidth) {
                mStatsWidth = r - l;
                sizeStats(mStatsWidth);
                if (mStatsBound) {
                    bindStats();
                }
            }
        });

        ViewGroup column = mContent;
        boolean twoColumns = activity.getResources().getBoolean(R.bool.greet_two_columns);
        if (twoColumns) {
            ((android.widget.LinearLayout) mContent).setOrientation(android.widget.LinearLayout.HORIZONTAL);
            android.widget.LinearLayout right = new android.widget.LinearLayout(activity);
            right.setOrientation(android.widget.LinearLayout.VERTICAL);
            right.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams left = new android.widget.LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
            left.gravity = android.view.Gravity.CENTER_VERTICAL;
            android.widget.LinearLayout.LayoutParams rightLp = new android.widget.LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
            rightLp.setMarginStart(Math.round(16 * activity.getResources().getDisplayMetrics().density));
            rightLp.gravity = android.view.Gravity.CENTER_VERTICAL;
            mContent.addView(mStats, left);
            mContent.addView(right, rightLp);
            column = right;
        } else {
            mContent.addView(mStats);
        }

        mTimer = LayoutInflater.from(activity).inflate(R.layout.item_mobile_greet_focus, column, false);
        column.addView(mTimer);
        frost(mTimer);
        mTimer.findViewById(R.id.focus_label).setOnClickListener(this::pickMinutes);
        mTimer.findViewById(R.id.focus_toggle).setOnClickListener(this::toggleTimer);
        mTimer.findViewById(R.id.focus_label).setOnLongClickListener(v -> {
            if (FocusTimer.remainingMs() >= 0) {
                return false;
            }
            askMinutes();
            return true;
        });

        View actions = LayoutInflater.from(activity).inflate(R.layout.item_mobile_greet_actions, column, false);
        column.addView(actions);
        frost(actions);
        action(actions, R.id.greet_action_settings, () -> open(null));
        action(actions, R.id.greet_action_customize, () -> open(SettingsPages.CUSTOMIZE));
        action(actions, R.id.greet_action_update, () -> {
            if (AppUpdatePresenter.isInAppUpdatesDisabled()) {
                open(SettingsPages.ABOUT); // store build: no updater, the version lives in About
            } else {
                AppUpdatePresenter.instance(mActivity).start(true);
            }
        });
    }

    private void action(View row, @androidx.annotation.IdRes int id, Runnable action) {
        row.findViewById(id).setOnClickListener(v -> {
            hide();
            action.run();
        });
    }

    /** The hero number and the chart take their size from the card's width, not from a fixed dimension. */
    private void sizeStats(int cardWidthPx) {
        float[] sizes = statsSizes(cardWidthPx, mActivity.getResources().getDisplayMetrics().density);
        TextView hero = mStats.findViewById(R.id.stats_hero);
        hero.setAutoSizeTextTypeUniformWithConfiguration(Math.round(sizes[0]), Math.round(sizes[1]), 1,
                android.util.TypedValue.COMPLEX_UNIT_PX);
        View chart = mStats.findViewById(R.id.stats_chart);
        ViewGroup.LayoutParams lp = chart.getLayoutParams();
        lp.height = Math.round(sizes[2]);
        chart.setLayoutParams(lp);
        mBarsMax = sizes[2];
    }

    /** {hero min px, hero max px, chart height px} for a card {@code widthPx} wide. */
    static float[] statsSizes(int widthPx, float density) {
        float max = Math.max(28 * density, Math.min(widthPx * 0.14f, 64 * density));
        float min = Math.max(18 * density, max * 0.5f);
        float chart = Math.max(48 * density, Math.min(widthPx * 0.2f, 120 * density));
        return new float[] {min, max, chart};
    }

    /** MEETUBE(stats): its own heavier frost of the page, so a card or button reads as frosted glass on the greeting's. */
    private void frost(View glass) {
        ((GlassView) glass).setBlur(SNAPSHOT_BLUR_DP);
        Glass.blur(glass, mBlurTarget);
        mFrosted.add((GlassView) glass);
    }

    private boolean canSnapshot() {
        return android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && Glass.liveBlur()
                && mBlurTarget instanceof GlassSource && mBlurTarget.isShown();
    }

    private void applySnapshot(GlassSnapshot snapshot) {
        releaseSnapshot();
        mSnapshot = snapshot;
        for (GlassView glass : mFrosted) {
            glass.setSnapshot(snapshot);
        }
    }

    private void releaseSnapshot() {
        for (GlassView glass : mFrosted) {
            glass.setSnapshot(null);
        }
        if (mSnapshot != null) {
            mSnapshot.recycle();
            mSnapshot = null;
        }
    }

    private void open(String pageId) {
        mActivity.startActivity(MobileSettingsActivity.intent(mActivity, pageId));
    }

    public void show() {
        mSelectedDay = -1;
        bindStats();
        bindTimer();

        mBack.remove(); // re-added last, so it is the callback Back reaches first
        mActivity.getOnBackPressedDispatcher().addCallback(mBack);

        mOverlay.animate().cancel();
        int token = ++mShowToken;
        if (!canSnapshot()) {
            reveal();
            return;
        }
        GlassSnapshot.capture(mActivity, (GlassSource) mBlurTarget,
                SNAPSHOT_BLUR_DP * mActivity.getResources().getDisplayMetrics().density, snapshot -> {
                    if (token != mShowToken) {
                        if (snapshot != null) {
                            snapshot.recycle();
                        }
                        return;
                    }
                    if (snapshot != null) {
                        applySnapshot(snapshot);
                    }
                    reveal();
                });
    }

    private void reveal() {
        mOverlay.setVisibility(View.VISIBLE);
        mOverlay.setAlpha(0f);
        // Alpha only, in one cached layer: scaling moved every glass card, and each one re-blurred the page per frame.
        mOverlay.animate().alpha(1f).setDuration(Glass.reduceMotion() ? 0 : Motion.ENTER_MS)
                .setInterpolator(Motion.EMPHASIZED_DECELERATE).withLayer().start();
    }

    private void hide() {
        mBack.remove();
        mTimer.removeCallbacks(mTimerTick);
        mShowToken++;
        if (mOverlay.getVisibility() != View.VISIBLE) {
            return;
        }
        mOverlay.animate().cancel();
        mOverlay.animate().alpha(0f).setDuration(Glass.reduceMotion() ? 0 : Motion.EXIT_MS)
                .setInterpolator(Motion.EMPHASIZED_ACCELERATE).withLayer()
                .withEndAction(() -> {
                    mOverlay.setVisibility(View.GONE);
                    releaseSnapshot();
                }).start();
    }

    /** MEETUBE(focus): a held Timer pill asks for any length in minutes. */
    private void askMinutes() {
        float dp = mActivity.getResources().getDisplayMetrics().density;
        android.widget.EditText input = new android.widget.EditText(mActivity);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(3)});
        input.setHint(R.string.mobile_focus_custom_hint);
        input.setText(String.valueOf(FocusTimer.minutes()));
        input.setSelectAllOnFocus(true);
        android.widget.FrameLayout box = new android.widget.FrameLayout(mActivity);
        box.setPadding(Math.round(24 * dp), Math.round(8 * dp), Math.round(24 * dp), 0);
        box.addView(input);
        androidx.appcompat.app.AlertDialog dialog = FocusTimer.frosted(new com.google.android.material.dialog.MaterialAlertDialogBuilder(
                mActivity, R.style.MobileAlertDialog)
                .setTitle(R.string.mobile_focus_custom_title)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        FocusTimer.setMinutes(Integer.parseInt(input.getText().toString().trim()));
                    } catch (NumberFormatException ignored) {
                        return; // empty: keep the old length
                    }
                    bindTimer();
                })
                .setNegativeButton(android.R.string.cancel, null));
        dialog.setOnShowListener(d -> {
            input.requestFocus();
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        });
        dialog.show();
    }

    private int pickedMinutes() {
        return FocusTimer.minutes();
    }

    private boolean timerRunning() {
        return FocusTimer.remainingMs() >= 0;
    }

    private void pickMinutes(View label) {
        if (timerRunning()) {
            return;
        }
        com.newtube.mobile.ui.common.Haptics.tick(label);
        FocusTimer.nextMinutes();
        bindTimer();
    }

    private void toggleTimer(View toggle) {
        Motion.nudge(toggle);
        if (timerRunning()) {
            FocusTimer.stop();
            bindTimer();
            return;
        }
        int minutes = pickedMinutes();
        FocusTimer.start();
        String message = mActivity.getString(R.string.mobile_focus_started, minutes);
        hide();
        MobileSnackbar.show(mActivity, message);
    }

    /** MEETUBE(focus): the picked minutes, or the countdown (ticking each second while shown). */
    private void bindTimer() {
        mTimer.removeCallbacks(mTimerTick);
        long left = FocusTimer.remainingMs();
        boolean running = left >= 0;
        TextView label = mTimer.findViewById(R.id.focus_label);
        android.widget.ImageButton toggle = mTimer.findViewById(R.id.focus_toggle);
        if (running) {
            String remaining = String.format(java.util.Locale.getDefault(), "%d:%02d", left / 60_000, left / 1000 % 60);
            label.setText(mActivity.getString(
                    R.string.mobile_focus_running, remaining));
            mTimer.postDelayed(mTimerTick, left > 0 ? left % 1000 + 1 : 500);
        } else {
            label.setText(mActivity.getString(
                    R.string.mobile_focus_idle, pickedMinutes()));
        }
        toggle.setImageResource(running ? R.drawable.ic_mobile_focus_stop : R.drawable.ic_player_play);
        toggle.setContentDescription(mActivity.getString(running ? R.string.mobile_focus_stop : R.string.mobile_focus_start));
    }

    private long screenMs(int daysAgo) {
        return UsageStats.appMs(daysAgo);
    }

    private long playbackMs(int daysAgo) {
        return UsageStats.watchMs(daysAgo);
    }

    private long itemCount(int daysAgo) {
        return UsageStats.videos(daysAgo);
    }

    /**
     * MEETUBE(stats): today's on-screen time, playback, item count and daily average for this side.
     * The last seven days appear below. Tapping a bar shows that day's totals.
     */
    private void bindStats() {
        android.content.Context context = mActivity;
        float dp = context.getResources().getDisplayMetrics().density;
        mStatsBound = true;
        float barsMax = mBarsMax > 0 ? mBarsMax : 64 * dp;
        long week = 0;
        long max = 1;
        long[] days = new long[7];
        for (int i = 0; i < 7; i++) {
            days[i] = screenMs(i);
            week += days[i];
            max = Math.max(max, days[i]);
        }

        ((TextView) mStats.findViewById(R.id.stats_hero)).setText(UsageStats.duration(days[0]));
        ViewGroup numbers = mStats.findViewById(R.id.stats_numbers);
        numbers.removeAllViews();
        number(numbers, UsageStats.duration(playbackMs(0)),
                R.string.mobile_stats_watched);
        number(numbers, String.valueOf(itemCount(0)),
                R.string.mobile_stats_videos);
        number(numbers, UsageStats.duration(week / 7), R.string.mobile_stats_avg);

        int accent = com.google.android.material.color.MaterialColors.getColor(mStats,
                androidx.appcompat.R.attr.colorPrimary);
        ViewGroup bars = mStats.findViewById(R.id.stats_bars);
        ViewGroup labels = mStats.findViewById(R.id.stats_days);
        bars.removeAllViews();
        labels.removeAllViews();
        boolean quiet = true;
        for (int i = 0; i < 7; i++) {
            quiet &= days[i] == 0 && playbackMs(i) == 0 && itemCount(i) == 0;
        }
        mStats.findViewById(R.id.stats_empty).setVisibility(quiet ? View.VISIBLE : View.GONE);
        bars.setVisibility(quiet ? View.GONE : View.VISIBLE);
        labels.setVisibility(quiet ? View.GONE : View.VISIBLE);
        mStats.findViewById(R.id.stats_footer).setVisibility(quiet ? View.GONE : View.VISIBLE);
        if (quiet) {
            return;
        }
        for (int i = 6; i >= 0; i--) {
            // The bar fills a full-height, clickable column, so a short bar is as easy to tap as a tall one.
            android.widget.FrameLayout column = new android.widget.FrameLayout(context);
            View bar = new View(context);
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setCornerRadius(6 * dp);
            shape.setColor(accent);
            bar.setBackground(shape);
            column.addView(bar, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(Math.round(4 * dp), Math.round(barsMax * days[i] / max)), android.view.Gravity.BOTTOM));
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.setMarginStart(Math.round(4 * dp));
            lp.setMarginEnd(Math.round(4 * dp));
            int daysAgo = i;
            column.setOnClickListener(v -> {
                com.newtube.mobile.ui.common.Haptics.tick(v);
                selectDay(daysAgo);
            });
            bars.addView(column, lp);

            TextView label = new TextView(context);
            label.setText(UsageStats.weekday(i));
            label.setGravity(android.view.Gravity.CENTER);
            label.setTextSize(11);
            labels.addView(label, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        selectDay(mSelectedDay);
    }

    /** Lights {@code daysAgo}'s bar and label and spells its day out under the bars; -1: no pick yet, a hint. */
    private void selectDay(int daysAgo) {
        mSelectedDay = daysAgo;
        android.content.Context context = mActivity;
        ViewGroup bars = mStats.findViewById(R.id.stats_bars);
        ViewGroup labels = mStats.findViewById(R.id.stats_days);
        int lit = daysAgo < 0 ? 0 : daysAgo; // no pick: today's bar stands out
        for (int k = 0; k < bars.getChildCount(); k++) {
            boolean on = 6 - k == lit; // bars run oldest (6 days ago) to today
            View bar = ((ViewGroup) bars.getChildAt(k)).getChildAt(0);
            bar.animate().alpha(on ? 1f : 0.4f).setDuration(Glass.reduceMotion() ? 0 : Motion.ENTER_MS).start();
            ((TextView) labels.getChildAt(k)).setTextColor(androidx.core.content.ContextCompat.getColor(context,
                    on ? R.color.mobile_color_on_surface : R.color.mobile_color_on_surface_secondary));
        }
        TextView footer = mStats.findViewById(R.id.stats_footer);
        if (daysAgo < 0) {
            footer.setText(R.string.mobile_stats_tap);
            return;
        }
        java.util.Calendar day = java.util.Calendar.getInstance();
        day.add(java.util.Calendar.DAY_OF_YEAR, -daysAgo);
        String name = daysAgo == 0 ? context.getString(R.string.mobile_stats_today)
                : new java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(day.getTime());
        if (screenMs(daysAgo) == 0 && playbackMs(daysAgo) == 0 && itemCount(daysAgo) == 0) {
            footer.setText(context.getString(R.string.mobile_stats_empty_day, name));
            return;
        }
        footer.setText(context.getString(R.string.mobile_stats_day, name,
                UsageStats.duration(screenMs(daysAgo)), UsageStats.duration(playbackMs(daysAgo)),
                String.valueOf(itemCount(daysAgo))));
    }

    private void number(ViewGroup row, String value, @StringRes int label) {
        android.widget.LinearLayout column = new android.widget.LinearLayout(mActivity);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        column.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        TextView big = new TextView(mActivity);
        big.setText(value);
        big.setTextSize(20);
        big.setTypeface(big.getTypeface(), android.graphics.Typeface.BOLD);
        big.setTextColor(androidx.core.content.ContextCompat.getColor(mActivity, R.color.mobile_color_on_surface));
        TextView small = new TextView(mActivity);
        small.setText(label);
        small.setTextSize(12);
        small.setTextColor(androidx.core.content.ContextCompat.getColor(mActivity, R.color.mobile_color_on_surface_secondary));
        big.setGravity(android.view.Gravity.CENTER); // a column's children fill its width: centre the text
        small.setGravity(android.view.Gravity.CENTER);
        column.addView(big);
        column.addView(small);
        row.addView(column, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    /** A random quote index other than {@code last} (when there is more than one). */
    static int nextQuote(int count, int last, java.util.Random random) {
        if (count < 2) {
            return 0;
        }
        int next = random.nextInt(count - 1);
        return next >= last && last >= 0 ? next + 1 : next;
    }

    /** Index into PERIODS: morning 5-11, afternoon 12-16, evening 17-20, night 21-4. */
    static int period(int hour) {
        return hour >= 5 && hour < 12 ? 0 : hour >= 12 && hour < 17 ? 1 : hour >= 17 && hour < 21 ? 2 : 3;
    }
}
