package com.example.proto_ged104;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Blue menu header. The bottom edge rolls sideways when the menu opens. */
public class WaveHeaderDrawable extends Drawable {

    /** Samples along the width. Enough to keep the curve smooth while it moves. */
    private static final int STEPS = 28;
    /** How many crests fit across the header. */
    private static final float CYCLES = 1.5f;
    /** How long one roll takes after the menu opens. */
    private static final long ROLL_DURATION_MS = 1100L;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    /** How far the wave rises and falls, in pixels. */
    private final float waveHeight;
    /** Shifts the crests sideways. One unit is a full crest-to-crest roll. */
    private float phase;
    @Nullable private ValueAnimator roll;

    public WaveHeaderDrawable(int color, float waveHeight) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        this.waveHeight = waveHeight;
    }

    /** Rolls the wave one crest further, then lets it settle. */
    public void play() {
        if (roll != null) {
            roll.cancel();
        }
        float start = phase;
        roll = ValueAnimator.ofFloat(start, start + 1f);
        roll.setDuration(ROLL_DURATION_MS);
        roll.setInterpolator(new DecelerateInterpolator());
        roll.addUpdateListener(animation -> {
            phase = (float) animation.getAnimatedValue();
            invalidateSelf();
        });
        roll.start();
    }

    /** Stops a roll that is still running. */
    public void stop() {
        if (roll != null) {
            roll.cancel();
            roll = null;
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        float width = bounds.width();
        float height = bounds.height();
        if (width <= 0f || height <= 0f) {
            return;
        }

        float left = bounds.left;
        float top = bounds.top;
        float right = bounds.right;
        float bottom = bounds.bottom;
        // Keep the whole curve inside the view so the white panel shows through the dips.
        float wave = Math.min(waveHeight, height);
        float base = bottom - wave;

        path.reset();
        path.moveTo(left, top);
        path.lineTo(left, edgeY(0f, base, wave));
        for (int step = 1; step <= STEPS; step++) {
            float across = step / (float) STEPS;
            path.lineTo(left + width * across, edgeY(across, base, wave));
        }
        path.lineTo(right, top);
        path.close();
        canvas.drawPath(path, paint);
    }

    /** Height of the wave edge at a point across the header. 0 is the left, 1 is the right. */
    private float edgeY(float across, float base, float wave) {
        double angle = (across * CYCLES + phase) * Math.PI * 2.0;
        float sine = (float) Math.sin(angle);
        return base + wave * (0.5f + 0.5f * sine);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    @Deprecated
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
