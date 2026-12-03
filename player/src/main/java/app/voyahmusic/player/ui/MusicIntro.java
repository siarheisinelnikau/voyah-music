package app.voyahmusic.player.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.Choreographer;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.util.function.Consumer;

import static app.voyahmusic.player.ui.IntroPacing.ease;

/** Owns the finite startup animation and gives control back to the existing player on dismissal. */
@SuppressLint("ViewConstructor")
final class MusicIntro extends View {
    private static final int STEADY_FRAMES = 3;
    private static final long SETTLE_LIMIT_NANOS = 150_000_000L;
    private static final float WATCHDOG_SLACK_MS = 1_500f;
    private static final float CONTENT_DEPTH = .10f;

    private final float durationScale;
    private final float heldMillis;
    private final boolean veiled;
    private final View content;
    private final Consumer<Boolean> onInterruption;
    private final MusicIntroScene scene;
    private final Choreographer.FrameCallback tick = this::onFrame;
    private final Runnable watchdog = this::finish;

    private IntroPacing.Settle settle;
    private IntroPacing.Clock clock;
    private long frameNanos = 16_666_667L;
    private long firstFrame = -1L;
    private boolean scheduled;
    private boolean finished;
    private boolean shown;
    private boolean drawn;
    private float introMillis;

    MusicIntro(Context context, View content, float durationScale, float heldMillis, boolean veiled,
            Consumer<Boolean> onInterruption) {
        super(context);
        this.durationScale = durationScale;
        this.heldMillis = heldMillis;
        this.veiled = veiled;
        this.content = content;
        this.onInterruption = onInterruption;
        scene = new MusicIntroScene(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOutlineProvider(null);
        setTranslationZ(1_000f);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Display display = getDisplay();
        float refresh = display == null ? 60f : display.getRefreshRate();
        frameNanos = (long) (1_000_000_000L / (refresh >= 20f ? refresh : 60f));
        settle = new IntroPacing.Settle(frameNanos, STEADY_FRAMES);
        if (heldMillis >= 0f) introMillis = heldMillis;
    }

    @Override protected void onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(tick);
        removeCallbacks(watchdog);
        scheduled = false;
        placeContent(0f);
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            shown = true;
            schedule();
        } else if (shown && heldMillis < 0f && !finished) {
            onInterruption.accept(clock != null || !veiled);
            post(this::finish);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) schedule();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        scene.layout(width, height);
        if (heldMillis >= 0f) post(() -> {
            if (!finished && isAttachedToWindow()) placeContent(contentDepth(heldMillis));
        });
    }

    @Override protected void onDraw(Canvas canvas) {
        scene.draw(canvas, introMillis, veiled);
        if (!drawn) {
            drawn = true;
            schedule();
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) performClick();
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        finish();
        return true;
    }

    private void schedule() {
        if (!drawn || heldMillis >= 0f || scheduled || finished) return;
        scheduled = true;
        Choreographer.getInstance().postFrameCallback(tick);
    }

    private void onFrame(long now) {
        scheduled = false;
        if (finished || getWindowVisibility() != VISIBLE) return;
        // A drawn opening frame and window focus let the native launch surface hand off before motion starts.
        if (clock == null) {
            if (!hasWindowFocus()) return;
            if (firstFrame < 0) {
                firstFrame = now;
                float limit = SETTLE_LIMIT_NANOS / 1_000_000f + MusicIntroScene.END * 1.5f;
                postDelayed(watchdog, (long) (limit * durationScale + WATCHDOG_SLACK_MS));
            }
            if (!veiled && !settle.onFrame(now) && now - firstFrame < SETTLE_LIMIT_NANOS) {
                schedule();
                return;
            }
            clock = new IntroPacing.Clock(frameNanos, (long) (MusicIntroScene.END * durationScale * 1_000_000L));
        }
        introMillis = clock.onFrame(now) / 1_000_000f / durationScale;
        if (introMillis >= MusicIntroScene.END) {
            finish();
            return;
        }
        placeContent(contentDepth(introMillis));
        invalidate();
        schedule();
    }

    void finish() {
        if (finished) return;
        finished = true;
        Choreographer.getInstance().removeFrameCallback(tick);
        removeCallbacks(watchdog);
        placeContent(0f);
        ViewParent parent = getParent();
        if (parent instanceof ViewGroup group) group.removeView(this);
    }

    private float contentDepth(float time) {
        float entry = veiled ? ease(time, 0f, MusicIntroScene.ENTRY_END) : 1f;
        return Math.min(entry, 1f - MusicIntroScene.opening(time));
    }

    private void placeContent(float depth) {
        if (content == null) return;
        if (depth <= 0f) {
            content.setScaleX(1f);
            content.setScaleY(1f);
            content.resetPivot();
            return;
        }
        // Translate the overlay's record center into the player's own coordinates.
        float x = scene.recordX;
        float y = scene.recordY;
        for (View view = content; view != null && view != getParent(); ) {
            x -= view.getLeft();
            y -= view.getTop();
            ViewParent parent = view.getParent();
            view = parent instanceof View ? (View) parent : null;
        }
        float scale = 1f - CONTENT_DEPTH * depth;
        content.setPivotX(x);
        content.setPivotY(y);
        content.setScaleX(scale);
        content.setScaleY(scale);
    }
}
