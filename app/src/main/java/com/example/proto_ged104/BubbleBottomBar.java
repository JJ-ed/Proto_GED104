package com.example.proto_ged104;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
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

    private static final int BUBBLE_COLOR = 0xFFFFFFFF;
    private static final int ICON_COLOR = 0xFFFFFFFF;
    /** Degrees below the top edge where the circular bite hands off to the shoulder. */
    private static final float MEET_OFFSET_DEGREES = 36f;
    private static final float OUTER_RADIUS_DP = 28f;
    /** Blue disc as a fraction of the white ring. Larger means a thinner white rim. */
    private static final float INNER_SCALE = 0.82f;
    private static final float ICON_DP = 26f;
    /** How long the pill, notch, and logos take to settle on a new tab. */
    private static final long MOVE_DURATION_MS = 520L;
    /** Dark gap between the white ring and the blue edge. */
    private static final float SCOOP_GAP_DP = 4f;
    /** Extra horizontal run after the shoulder meets the flat top. */
    private static final float FILLET_DP = 14f;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path barPath = new Path();
    private final RectF arcRect = new RectF();
    /** Decelerates, then passes the tab a little so the pill settles back. */
    private final PathInterpolator motion = new PathInterpolator(0.34f, 1.4f, 0.4f, 1f);

    private Item[] items = new Item[0];
    private Drawable[] icons = new Drawable[0];
    private int selectedIndex;
    /** Logo that owns the pill once a move has finished. */
    private int pillIndex;
    /** Logo drawn in the pill at the start of the current move. */
    private int leavingIndex;
    /** Logo the pill is handing off to. */
    private int arrivingIndex;
    /** How far the outgoing logo had risen when this move started. 1 is inside the circle. */
    private float leavingLift = 1f;
    /** How far the incoming logo had risen when this move started. 0 is down in the bar. */
    private float arrivingLift;
    /** 0 when a move starts, 1 when the logos have finished swapping. Can pass 1 while the pill overshoots. */
    private float moveFraction = 1f;
    private boolean moving;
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
        int barColor = ContextCompat.getColor(getContext(), R.color.bar_blue);
        barPaint.setColor(barColor);
        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setShadowLayer(dp(10), 0f, dp(4), 0x66000000);
        bubblePaint.setColor(BUBBLE_COLOR);
        bubblePaint.setStyle(Paint.Style.FILL);
        innerPaint.setColor(barColor);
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
        pillIndex = 0;
        leavingIndex = 0;
        arrivingIndex = 0;
        moving = false;
        moveFraction = 1f;
        cancelMove();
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
            pillIndex = index;
            moving = false;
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
        cancelMove();
        moving = false;
        moveFraction = 1f;
        pillIndex = selectedIndex;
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
        // Raised logos paint over the circle so the chosen one can travel up into it.
        drawRaisedIcons(canvas);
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

    /** White ring and blue center. Logos are drawn separately so they can rise into the circle. */
    private void drawBubble(Canvas canvas) {
        float outerR = dp(OUTER_RADIUS_DP);
        float cx = indicatorX;
        float cy = bubbleCenterY();
        canvas.drawCircle(cx, cy, outerR, bubblePaint);
        canvas.drawCircle(cx, cy, outerR * INNER_SCALE, innerPaint);
    }

    /** Logos that are still sitting in the bar, underneath the circle. */
    private void drawInactiveIcons(Canvas canvas) {
        float size = dp(ICON_DP);
        for (int i = 0; i < items.length; i++) {
            if (liftFor(i) > 0f) {
                continue;
            }
            drawIcon(canvas, i, centerFor(i), barIconY(), size, 255);
        }
    }

    /**
     * The chosen logo travels straight up from its slot into the circle.
     * The previous logo travels straight down out of the circle into the bar.
     */
    private void drawRaisedIcons(Canvas canvas) {
        float size = dp(ICON_DP);
        float barY = barIconY();
        float circleY = bubbleCenterY();
        for (int i = 0; i < items.length; i++) {
            float lift = liftFor(i);
            if (lift <= 0f) {
                continue;
            }
            drawIcon(canvas, i, centerFor(i), lerp(barY, circleY, lift), size, 255);
        }
    }

    /** 1 when the logo is inside the circle, 0 when it is resting in the bar. */
    private float liftFor(int index) {
        if (!moving) {
            return index == pillIndex ? 1f : 0f;
        }
        float t = clamp(moveFraction, 0f, 1f);
        if (index == leavingIndex && leavingIndex == arrivingIndex) {
            return 1f;
        }
        if (index == leavingIndex) {
            return lerp(leavingLift, 0f, t);
        }
        if (index == arrivingIndex) {
            return lerp(arrivingLift, 1f, t);
        }
        return 0f;
    }

    private float barIconY() {
        return barTop() + dp(32);
    }

    private float bubbleCenterY() {
        return barTop() + dp(8);
    }

    private float barTop() {
        return getHeight() - dp(12) - dp(64);
    }

    private void drawIcon(Canvas canvas, int index, float cx, float cy, float size, int alpha) {
        if (alpha <= 0 || index < 0 || index >= icons.length || icons[index] == null) {
            return;
        }
        Drawable icon = icons[index];
        icon.setTint(ICON_COLOR);
        icon.setAlpha(alpha);
        int px = Math.max(1, Math.round(size));
        int half = px / 2;
        int left = Math.round(cx) - half;
        int top = Math.round(cy) - half;
        icon.setBounds(left, top, left + px, top + px);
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
        // A cancelled move keeps the logo that is still higher, closer to the circle.
        int origin = !moving ? pillIndex : (moveFraction < 0.55f ? leavingIndex : arrivingIndex);
        float originLift = liftFor(origin);
        float destinationLift = liftFor(selectedIndex);
        cancelMove();
        leavingIndex = origin;
        arrivingIndex = selectedIndex;
        leavingLift = originLift;
        arrivingLift = destinationLift;
        moving = true;
        moveFraction = 0f;
        final float start = indicatorX < 0f ? targetX : indicatorX;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(MOVE_DURATION_MS);
        animator.setInterpolator(motion);
        animator.addUpdateListener(animation -> {
            // The interpolator may pass 1, which lets the pill overshoot and settle.
            float t = (float) animation.getAnimatedValue();
            moveFraction = t;
            indicatorX = lerp(start, targetX, t);
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (moveAnimator != animation) {
                    return;
                }
                moving = false;
                moveFraction = 1f;
                pillIndex = arrivingIndex;
                indicatorX = targetX;
                invalidate();
            }
        });
        moveAnimator = animator;
        animator.start();
    }

    /** Drops a running move without letting its end callback settle the pill. */
    private void cancelMove() {
        if (moveAnimator == null) {
            return;
        }
        ValueAnimator old = moveAnimator;
        moveAnimator = null;
        old.cancel();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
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
