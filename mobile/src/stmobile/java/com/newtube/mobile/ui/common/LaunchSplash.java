package com.newtube.mobile.ui.common;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * MEETUBE(launch): played over Home's first frame once per process: a soft glow, the ring draws
 * itself, the play mark springs in and the name rises under it. Colours follow the system theme.
 */
public final class LaunchSplash {
    private static final long PLAY_MS = 1000;
    private static final long FADE_MS = 280;
    private static boolean sPlayed;

    private LaunchSplash() {
    }

    public static void play(Activity activity) {
        if (sPlayed) {
            return;
        }
        sPlayed = true;
        Mark splash = new Mark(activity);
        splash.setClickable(true); // nothing under it takes a tap before it is gone
        ((ViewGroup) activity.getWindow().getDecorView()).addView(splash,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f).setDuration(PLAY_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            splash.mProgress = (float) a.getAnimatedValue();
            splash.invalidate();
        });
        animator.start();
        splash.animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setStartDelay(PLAY_MS).setDuration(FADE_MS)
                .setInterpolator(Motion.STANDARD)
                .withEndAction(() -> ((ViewGroup) splash.getParent()).removeView(splash));
    }

    private static final class Mark extends View {
        float mProgress;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlow = new Paint();
        private final Path mTriangle = new Path();
        private final RectF mRing = new RectF(27.5f, 27.5f, 80.5f, 80.5f);
        private final int mBackground;
        private final int mColor;
        private final int mRingColor;

        Mark(Context context) {
            super(context);
            mBackground = ContextCompat.getColor(context, R.color.mobile_color_background);
            mRingColor = ContextCompat.getColor(context, R.color.theme_icon_ring);
            // theme_icon_fg is picked for the icon's own disc; on the page the ring colour always reads
            mColor = mRingColor;
            mTriangle.moveTo(47, 43.5f);
            mTriangle.cubicTo(47, 41.2f, 49.4f, 39.8f, 51.4f, 41);
            mTriangle.lineTo(68, 51);
            mTriangle.cubicTo(69.9f, 52.2f, 69.9f, 55.8f, 68, 57);
            mTriangle.lineTo(51.4f, 67);
            mTriangle.cubicTo(49.4f, 68.2f, 47, 66.8f, 47, 64.5f);
            mTriangle.close();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            mGlow.setShader(new RadialGradient(w / 2f, h / 2f, Math.max(1, Math.min(w, h) * 0.6f),
                    (mRingColor & 0x00FFFFFF) | 0x40000000, mRingColor & 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float density = getResources().getDisplayMetrics().density;
            canvas.drawColor(mBackground);
            mGlow.setAlpha((int) (255 * part(0f, 0.5f)));
            canvas.drawPaint(mGlow);

            Matrix unit = new Matrix();
            unit.setScale(density * 1.8f, density * 1.8f);
            unit.preTranslate(-54, -54);
            unit.postTranslate(cx, cy);
            canvas.save();
            canvas.concat(unit);

            float ring = ease(part(0f, 0.6f));
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            mPaint.setStrokeWidth(5);
            mPaint.setColor(mRingColor);
            if (ring > 0) {
                canvas.drawArc(mRing, -50 + 0f, 326 * ring, false, mPaint);
            }

            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(mColor);
            float pop = part(0.3f, 0.7f);
            if (pop > 0) {
                float t = pop - 1;
                float scale = 1 + t * t * (2.7f * t + 1.7f); // a small overshoot
                canvas.save();
                canvas.scale(scale, scale, 54, 54);
                canvas.drawPath(mTriangle, mPaint);
                canvas.restore();
                canvas.drawCircle(65, 29.6f, 3.4f * Math.max(0, scale), mPaint);
            }
            canvas.restore();

            float text = ease(part(0.5f, 0.9f));
            mPaint.setAlpha((int) (255 * text));
            mPaint.setTextAlign(Paint.Align.CENTER);
            mPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            mPaint.setTextSize(26 * density);
            mPaint.setLetterSpacing(0.06f);
            canvas.drawText("MeeTube", cx, cy + (96 + 12 * (1 - text)) * density, mPaint);
            mPaint.setAlpha(255);
        }

        private float part(float from, float to) {
            return Math.max(0f, Math.min(1f, (mProgress - from) / (to - from)));
        }

        private static float ease(float t) {
            float u = 1 - t;
            return 1 - u * u * u;
        }
    }
}
