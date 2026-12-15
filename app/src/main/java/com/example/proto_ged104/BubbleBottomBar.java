package com.example.proto_ged104;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.animation.PathInterpolator;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

public class BubbleBottomBar extends View {

    /** One destination: navigation id, icon, and spoken label. */
    public static final class Item {
        public final int id;
        public final int iconRes;
        @NonNull public final String label;

        public Item(int id, int iconRes, @NonNull String label) {
            this.id = id;
            this.iconRes = iconRes;
            this.label = label;
        }
    }

    /** Fired when the user taps a tab. Not fired for programmatic selection. */
    public interface OnItemSelectedListener {
        void onItemSelected(int itemId);
    }

    private static final int BAR_COLOR = 0xFF3640E0;
    private static final int BUBBLE_COLOR = 0xFFFFFFFF;
    private static final int ICON_COLOR = 0xFFFFFFFF;
    /** Degrees below the top edge where the circular bite hands off to the shoulder. */
    private static final float MEET_OFFSET_DEGREES = 36f;
    private static final float OUTER_RADIUS_DP = 28f;
    /** Blue disc as a fraction of the white ring. Larger means a thinner white rim. */
    private static final float INNER_SCALE = 0.82f;
    private static final float SELECTED_ICON_DP = 26f;
    /** Dark gap between the white ring and the blue edge. */
    private static final float SCOOP_GAP_DP = 4f;
    /** Extra horizontal run after the shoulder meets the flat top. */
    private static final float FILLET_DP = 14f;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path barPath = new Path();
    private final RectF arcRect = new RectF();
    private final PathInterpolator motion = new PathInterpolator(0.22f, 1f, 0.36f, 1f);

    private Item[] items = new Item[0];
    private Drawable[] icons = new Drawable[0];
    private int selectedIndex;
    /** Horizontal center of the bubble. Negative until the view has a size. */
    private float indicatorX = -1f;
    @Nullable private ValueAnimator moveAnimator;
    @Nullable private OnItemSelectedListener listener;

    public BubbleBottomBar(Context context) {
        super(context);
        init();
    }

    public BubbleBottomBar(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public BubbleBottomBar(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    /** Shadows need a software layer; the bar is small enough that this stays cheap. */
    private void init() {
        barPaint.setColor(BAR_COLOR);
        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setShadowLayer(dp(10), 0f, dp(4), 0x66000000);
        bubblePaint.setColor(BUBBLE_COLOR);
        bubblePaint.setStyle(Paint.Style.FILL);
        innerPaint.setColor(BAR_COLOR);
        innerPaint.setStyle(Paint.Style.FILL);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
    }

    /** Replaces the tabs. The first tab is selected until something else is chosen. */
    public void setItems(@NonNull Item[] items) {
        this.items = items;
        icons = new Drawable[items.length];
        for (int i = 0; i < items.length; i++) {
            Drawable drawable = ContextCompat.getDrawable(getContext(), items[i].iconRes);
            icons[i] = drawable == null ? null : drawable.mutate();
        }
        selectedIndex = 0;
        indicatorX = getWidth() > 0 ? centerFor(0) : -1f;
        updateDescription();
        invalidate();
    }

    public void setOnItemSelectedListener(@Nullable OnItemSelectedListener listener) {
        this.listener = listener;
    }

    /**
     * Moves the bubble to the tab with this navigation id.
     * Does nothing if that tab is already selected, so a destination callback cannot loop.
     */
    public void setSelectedItemId(int itemId) {
        int index = indexOf(itemId);
        if (index < 0 || index == selectedIndex) {
            return;
        }
        selectedIndex = index;
        updateDescription();
        if (getWidth() == 0) {
            indicatorX = -1f;
            return;
        }
        animateTo(centerFor(index));
    }

    public int getSelectedItemId() {
        if (items.length == 0) {
            return View.NO_ID;
        }
        return items[selectedIndex].id;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        // Width changed, so a pixel target from the previous size is no longer valid.
        if (moveAnimator != null) {
            moveAnimator.cancel();
        }
        indicatorX = centerFor(selectedIndex);
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (items.length == 0 || getWidth() == 0) {
            return;
        }
        if (indicatorX < 0f) {
            indicatorX = centerFor(selectedIndex);
        }
        drawBar(canvas);
        drawInactiveIcons(canvas);
        drawBubble(canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (items.length == 0) {
            return super.onTouchEvent(event);
        }
        if (event.getAction() == MotionEvent.ACTION_UP) {
            int index = nearestIndex(event.getX());
            if (index != selectedIndex) {
                selectedIndex = index;
                updateDescription();
                animateTo(centerFor(index));
                playSoundEffect(SoundEffectConstants.CLICK);
                if (listener != null) {
                    listener.onItemSelected(items[index].id);
                }
            }
            performClick();
            return true;
        }
        return event.getAction() == MotionEvent.ACTION_DOWN || super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Blue pill with a circular bite that stays just outside the white ring. */
    private void drawBar(Canvas canvas) {
        float barLeft = dp(16);
        float barRight = getWidth() - dp(16);
        float barBottom = getHeight() - dp(12);
        float barTop = barBottom - dp(64);
        float corner = dp(22);
        float outerR = dp(OUTER_RADIUS_DP);
        float drop = dp(8);
        float scoopR = outerR + dp(SCOOP_GAP_DP);
        float cx = indicatorX;
        float cy = barTop + drop;
        float half = (float) Math.sqrt(Math.max(0f, scoopR * scoopR - drop * drop));
        float fillet = dp(FILLET_DP);

        float aLeft = (float) Math.toDegrees(Math.atan2(-drop, -half));
        float aRight = (float) Math.toDegrees(Math.atan2(-drop, half));
        float meetLeft = aLeft - MEET_OFFSET_DEGREES;
        float meetRight = aRight + MEET_OFFSET_DEGREES;
        float sweep = meetRight - meetLeft;
        if (sweep > 0f) {
            sweep -= 360f;
        }

        float[] meetL = pointOnCircle(cx, cy, scoopR, meetLeft);
        float[] meetR = pointOnCircle(cx, cy, scoopR, meetRight);
        // Shoulder controls sit on the top edge, so the curve cannot rise into a bump.
        float[] shoulderL = tangentMeetTop(meetL, meetLeft, barTop, true);
        float[] shoulderR = tangentMeetTop(meetR, meetRight, barTop, false);
        float flatLeft = Math.max(barLeft + corner, shoulderL[0] - fillet);
        float flatRight = Math.min(barRight - corner, shoulderR[0] + fillet);

        barPath.reset();
        barPath.moveTo(barLeft, barTop + corner);
        arcRect.set(barLeft, barTop, barLeft + corner * 2f, barTop + corner * 2f);
        barPath.arcTo(arcRect, 180f, 90f, false);
        barPath.lineTo(flatLeft, barTop);
        barPath.cubicTo(lerp(flatLeft, shoulderL[0], 0.55f), barTop, shoulderL[0], barTop, meetL[0], meetL[1]);
        arcRect.set(cx - scoopR, cy - scoopR, cx + scoopR, cy + scoopR);
        barPath.arcTo(arcRect, meetLeft, sweep, false);
        barPath.cubicTo(shoulderR[0], barTop, lerp(shoulderR[0], flatRight, 0.55f), barTop, flatRight, barTop);
        barPath.lineTo(barRight - corner, barTop);
        arcRect.set(barRight - corner * 2f, barTop, barRight, barTop + corner * 2f);
        barPath.arcTo(arcRect, 270f, 90f, false);
        barPath.lineTo(barRight, barBottom - corner);
        arcRect.set(barRight - corner * 2f, barBottom - corner * 2f, barRight, barBottom);
        barPath.arcTo(arcRect, 0f, 90f, false);
        barPath.lineTo(barLeft + corner, barBottom);
        arcRect.set(barLeft, barBottom - corner * 2f, barLeft + corner * 2f, barBottom);
        barPath.arcTo(arcRect, 90f, 90f, false);
        barPath.close();
        canvas.drawPath(barPath, barPaint);
    }

    /** White ring, blue center, and the selected icon. */
    private void drawBubble(Canvas canvas) {
        float barBottom = getHeight() - dp(12);
        float barTop = barBottom - dp(64);
        float outerR = dp(OUTER_RADIUS_DP);
        float cx = indicatorX;
        float cy = barTop + dp(8);
        canvas.drawCircle(cx, cy, outerR, bubblePaint);
        float innerR = outerR * INNER_SCALE;
        canvas.drawCircle(cx, cy, innerR, innerPaint);
        drawIcon(canvas, selectedIndex, cx, cy, dp(SELECTED_ICON_DP));
    }

    private void drawInactiveIcons(Canvas canvas) {
        float barBottom = getHeight() - dp(12);
        float barTop = barBottom - dp(64);
        float iconY = (barTop + barBottom) / 2f;
        for (int i = 0; i < items.length; i++) {
            if (i == selectedIndex) {
                continue;
            }
            drawIcon(canvas, i, centerFor(i), iconY, dp(22));
        }
    }

    private void drawIcon(Canvas canvas, int index, float cx, float cy, float size) {
        if (index < 0 || index >= icons.length || icons[index] == null) {
            return;
        }
        Drawable icon = icons[index];
        icon.setTint(ICON_COLOR);
        int half = (int) (size / 2f);
        int left = Math.round(cx) - half;
        int top = Math.round(cy) - half;
        icon.setBounds(left, top, left + (int) size, top + (int) size);
        icon.draw(canvas);
    }

    /** Keeps the end bubbles clear of the rounded caps. */
    private float centerFor(int index) {
        if (items.length == 0) {
            return getWidth() / 2f;
        }
        float barLeft = dp(16);
        float barRight = getWidth() - dp(16);
        float corner = dp(22);
        // Match the shoulder width so the end tabs are not clipped into a bump.
        float reach = shoulderReach();
        float minCenter = barLeft + corner + reach;
        float maxCenter = barRight - corner - reach;
        if (minCenter > maxCenter) {
            minCenter = barLeft + corner;
            maxCenter = barRight - corner;
        }
        if (items.length == 1) {
            return (minCenter + maxCenter) / 2f;
        }
        return minCenter + (maxCenter - minCenter) * index / (float) (items.length - 1);
    }

    private int nearestIndex(float x) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < items.length; i++) {
            float distance = Math.abs(x - centerFor(i));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private int indexOf(int itemId) {
        for (int i = 0; i < items.length; i++) {
            if (items[i].id == itemId) {
                return i;
            }
        }
        return -1;
    }

    private void animateTo(float targetX) {
        if (moveAnimator != null) {
            moveAnimator.cancel();
        }
        final float start = indicatorX < 0f ? targetX : indicatorX;
        ValueAnimator animator = ValueAnimator.ofFloat(start, targetX);
        animator.setDuration(340);
        animator.setInterpolator(motion);
        animator.addUpdateListener(animation -> {
            indicatorX = (float) animation.getAnimatedValue();
            invalidate();
        });
        moveAnimator = animator;
        animator.start();
    }

    private void updateDescription() {
        if (items.length == 0) {
            setContentDescription(null);
            return;
        }
        setContentDescription(items[selectedIndex].label);
    }

    private static float[] pointOnCircle(float cx, float cy, float radius, float degrees) {
        double radians = Math.toRadians(degrees);
        return new float[]{
                cx + radius * (float) Math.cos(radians),
                cy + radius * (float) Math.sin(radians)
        };
    }

    /** Distance from the bubble center to where the top edge is flat again. */
    private float shoulderReach() {
        float drop = dp(8);
        float scoopR = dp(OUTER_RADIUS_DP) + dp(SCOOP_GAP_DP);
        float half = (float) Math.sqrt(Math.max(0f, scoopR * scoopR - drop * drop));
        float meet = (float) Math.toDegrees(Math.atan2(-drop, half)) + MEET_OFFSET_DEGREES;
        float[] point = pointOnCircle(0f, drop, scoopR, meet);
        float[] hit = tangentMeetTop(point, meet, 0f, false);
        return Math.abs(hit[0]) + dp(FILLET_DP);
    }

    /**
     * Where the circle's tangent hits the top of the bar.
     * Incoming shoulders use the opposite direction, because the curve arrives at the arc.
     */
    private static float[] tangentMeetTop(float[] point, float degrees, float barTop, boolean incoming) {
        double radians = Math.toRadians(degrees);
        float tx = (float) Math.sin(radians);
        float ty = (float) -Math.cos(radians);
        if (incoming) {
            tx = -tx;
            ty = -ty;
        }
        // A downward tangent never reaches the top edge. Stay on the edge at this x instead.
        if (ty >= -0.001f) {
            return new float[]{point[0], barTop};
        }
        float distance = (barTop - point[1]) / ty;
        return new float[]{point[0] + tx * distance, barTop};
    }

    private static float lerp(float start, float end, float amount) {
        return start + (end - start) * amount;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
