package app.voyahmusic.player.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;

import app.voyahmusic.player.R;
import app.voyahmusic.shared.ui.UiKit;

import static app.voyahmusic.player.ui.IntroPacing.clamp;
import static app.voyahmusic.player.ui.IntroPacing.ease;
import static app.voyahmusic.player.ui.IntroPacing.lerp;
import static app.voyahmusic.player.ui.IntroPacing.span;

/** Draws the record, tonearm and sound in one pass over the already-laid-out player. */
final class MusicIntroScene implements StartupScene {
    private static final float ENTRY_END = 180f;
    static final float NEEDLE_CONTACT = 430f;
    static final float RELEASE = 1310f;
    static final float END = 1940f;

    private static final float IRIS_CLEAR = .86f;
    private static final float SPIN_UP_DEGREES = 106f;
    private static final int SILVER = 0xffc7d9ec;
    private static final int GOLD = 0xffead4ad;
    private static final int[] BEATS = {430, 690, 955, 1210};
    private static final float[] BAR_LEVELS = {.68f, .97f, .80f, 1f, .88f, .67f, .52f, .38f, .25f};
    private static final float[] BAR_PHASES = {.14f, .56f, .81f, .29f, .04f, .72f, .41f, .91f, .21f};
    private static final float[] BAR_DELAYS = {0f, 16f, 29f, 44f, 58f, 73f, 89f, 103f, 118f};

    private final Context context;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF recordBounds = new RectF();
    private final Matrix irisMatrix = new Matrix();
    private final Bitmap vinyl;
    private final int background;
    private final int accent;
    private final int textColor;
    private final int coolSignal;
    private final int warmSignal;
    private final String title;
    private final Shader iris;
    private Shader ambient;
    private Shader equalizer;
    private String shownTitle;
    private float titleY;
    private float titleX;
    private float meterWidth;
    private float meterHeight;
    private float meterY;
    private float width;
    private float height;
    private float reach;
    private float radius;
    private float recordX;
    private float recordY;

    MusicIntroScene(Context context) {
        this.context = context;
        UiKit ui = new UiKit(context);
        background = ui.background;
        accent = ui.accent;
        textColor = ui.textColor;
        coolSignal = ui.light ? blend(textColor, accent, .70f) : SILVER;
        warmSignal = ui.light ? 0xff875719 : GOLD;
        title = context.getString(R.string.player_name);
        vinyl = BitmapFactory.decodeResource(context.getResources(), R.drawable.startup_vinyl);
        titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        iris = new RadialGradient(0f, 0f, 1f,
                new int[] {alpha(background, 0f), alpha(background, 0f), background},
                new float[] {0f, IRIS_CLEAR, 1f}, Shader.TileMode.CLAMP);
    }

    @Override public float durationMillis() {
        return END;
    }

    @Override public float recordX() {
        return recordX;
    }

    @Override public float recordY() {
        return recordY;
    }

    @Override public float contentScale(float time, boolean returning) {
        float entry = returning ? ease(time, 0f, ENTRY_END) : 1f;
        return 1f - .10f * Math.min(entry, 1f - opening(time));
    }

    @Override public void layout(int width, int height) {
        this.width = width;
        this.height = height;
        boolean wide = width >= 1.65f * height;
        radius = wide ? Math.min(height * .335f, width * .203f) : Math.min(width * .29f, height * .255f);
        recordX = width * (wide ? .34f : .45f);
        recordY = height * (wide ? .51f : .37f);
        recordBounds.set(-radius, -radius, radius, radius);
        meterWidth = wide ? Math.min(width * .33f, radius * 2.45f) : Math.min(width * .72f, radius * 2.65f);
        meterHeight = radius * (wide ? .60f : .48f);
        titleX = wide ? width * .55f : (width - meterWidth) / 2f;
        titleY = wide ? recordY - radius * .21f : recordY + radius * 1.37f;
        meterY = titleY + radius * (wide ? .87f : .67f);
        float textSp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 44f, context.getResources().getDisplayMetrics());
        titlePaint.setTextSize(Math.max(1f, Math.min(textSp, radius * .30f)));
        float titleWidth = titlePaint.measureText(title);
        if (titleWidth > meterWidth) {
            titlePaint.setTextSize(Math.max(1f, titlePaint.getTextSize() * meterWidth / titleWidth));
        }
        shownTitle = TextUtils.ellipsize(title, titlePaint, meterWidth, TextUtils.TruncateAt.END).toString();

        reach = (float) Math.hypot(Math.max(recordX, width - recordX), Math.max(recordY, height - recordY));
        int glow = blend(coolSignal, accent, .24f);
        ambient = new RadialGradient(recordX, recordY, Math.max(1f, radius * 2.15f),
                new int[] {alpha(glow, .24f), alpha(glow, .09f), alpha(glow, 0f)},
                new float[] {0f, .52f, 1f}, Shader.TileMode.CLAMP);
        equalizer = new LinearGradient(0f, meterY - Math.max(1f, meterHeight), 0f, meterY,
                new int[] {warmSignal, coolSignal, blend(background, coolSignal, .64f)},
                new float[] {0f, .44f, 1f}, Shader.TileMode.CLAMP);
    }

    /** Radius of the clear opening, expressed as a fraction of the distance to the far corner. */
    static float opening(float time) {
        float progress = span(time, RELEASE, END);
        return progress * progress * (3f - 2f * progress);
    }

    @Override public void draw(Canvas canvas, float time, boolean returning) {
        if (radius <= 0f || time >= END) return;
        float entry = returning ? ease(time, 0f, ENTRY_END) : 1f;
        float open = opening(time);
        float edge = reach * open;
        drawBackdrop(canvas, entry, edge);

        float leave = ease(time, RELEASE + 40f, RELEASE + 405f);
        float opacity = entry * (1f - leave);
        float impact = beat(time, 0f);
        float glow = opacity * (.72f + .28f * impact);
        fill.setShader(ambient);
        fill.setAlpha(alpha255(glow));
        canvas.drawCircle(recordX, recordY, radius * 2.15f, fill);
        fill.setShader(null);

        float pulse = span(time, NEEDLE_CONTACT, NEEDLE_CONTACT + 420f);
        drawRing(canvas, radius * (1.01f + .77f * pulse), pulse, entry * .7f);
        float lastPulse = span(time, BEATS[BEATS.length - 1], RELEASE + 315f);
        drawRing(canvas, radius * (1.02f + .64f * lastPulse), lastPulse, entry * .64f);

        if (opacity > 0f) {
            drawRecord(canvas, time, leave, impact, opacity);
            drawSignal(canvas, time, opacity);
        }
        // The bright edge follows the clear opening while the sides of the player are still covered.
        if (edge > 0f) drawRing(canvas, edge, span(time, RELEASE, END), .92f);
    }

    private void drawBackdrop(Canvas canvas, float entry, float edge) {
        fill.setShader(null);
        fill.setColor(alpha(background, entry));
        if (edge > 0f) {
            float outerRadius = edge / IRIS_CLEAR;
            irisMatrix.setScale(outerRadius, outerRadius);
            irisMatrix.postTranslate(recordX, recordY);
            iris.setLocalMatrix(irisMatrix);
            fill.setShader(iris);
        }
        canvas.drawRect(0f, 0f, width, height, fill);
        fill.setShader(null);
    }

    private void drawRecord(Canvas canvas, float time, float leave, float impact, float opacity) {
        float spinUp = span(time, 0f, NEEDLE_CONTACT);
        float speed = 2f * SPIN_UP_DEGREES / NEEDLE_CONTACT;
        float angle = -38f + SPIN_UP_DEGREES * spinUp * spinUp + speed * Math.max(0f, time - NEEDLE_CONTACT);
        float scale = .94f + .06f * ease(time, 0f, NEEDLE_CONTACT) + .065f * impact + .26f * leave;
        canvas.save();
        canvas.translate(recordX - radius * .34f * leave, recordY);
        canvas.scale(radius, radius);
        canvas.save();
        canvas.scale(scale / radius, scale / radius);
        canvas.rotate(angle);
        image.setAlpha(alpha255(opacity));
        canvas.drawBitmap(vinyl, null, recordBounds, image);
        canvas.restore();

        fill.setColor(alpha(SILVER, opacity));
        canvas.drawCircle(0f, 0f, .023f, fill);
        drawArm(canvas, time, opacity, impact);
        canvas.restore();
    }

    private void drawArm(Canvas canvas, float time, float opacity, float impact) {
        float placement = ease(time, 75f, NEEDLE_CONTACT);
        canvas.save();
        canvas.translate(.91f, -.61f);
        fill.setColor(alpha(blend(background, SILVER, .54f), opacity));
        canvas.drawCircle(0f, 0f, .104f, fill);
        fill.setColor(alpha(SILVER, .88f * opacity));
        canvas.drawCircle(0f, 0f, .066f, fill);
        canvas.rotate(lerp(-8f, 37f, placement) + 6f * span(time, NEEDLE_CONTACT, RELEASE));
        fill.setStrokeCap(Paint.Cap.ROUND);
        fill.setStrokeWidth(.039f);
        canvas.drawLine(0f, .035f, 0f, .64f, fill);
        fill.setColor(alpha(blend(SILVER, GOLD, .22f + .66f * impact), opacity));
        canvas.drawRoundRect(-.045f, .57f, .045f, .76f, .022f, .022f, fill);
        canvas.restore();
    }

    private void drawSignal(Canvas canvas, float time, float opacity) {
        titlePaint.setColor(alpha(textColor, opacity));
        canvas.drawText(shownTitle, titleX, titleY, titlePaint);
        float step = meterWidth / BAR_LEVELS.length;
        float barWidth = step * .50f;
        float resting = Math.max(2f, radius * .023f);
        for (int i = 0; i < BAR_LEVELS.length; i++) {
            float x = titleX + step * i;
            float energy = beat(time, BAR_DELAYS[i]);
            float playing = ease(time, NEEDLE_CONTACT + BAR_DELAYS[i], NEEDLE_CONTACT + BAR_DELAYS[i] + 110f);
            float rhythm = .5f + .5f * (float) Math.sin(.018f * time + 2f * Math.PI * BAR_PHASES[i]);
            float level = BAR_LEVELS[i] * playing * (.10f + .24f * rhythm + .66f * energy);
            fill.setShader(equalizer);
            fill.setAlpha(alpha255(opacity));
            canvas.drawRoundRect(x, meterY - resting - level * meterHeight, x + barWidth, meterY,
                    resting * .64f, resting * .64f, fill);
        }
        fill.setShader(null);
    }

    private void drawRing(Canvas canvas, float at, float progress, float strength) {
        if (progress <= 0f || progress >= 1f) return;
        float visibility = strength * Math.min(1f, progress * 10f) * (1f - progress);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(Math.max(2f, radius * .047f));
        fill.setColor(alpha(accent, .30f * visibility));
        canvas.drawCircle(recordX, recordY, at, fill);
        fill.setStrokeWidth(Math.max(1f, radius * .016f));
        fill.setColor(alpha(coolSignal, visibility));
        canvas.drawCircle(recordX, recordY, at, fill);
        fill.setStyle(Paint.Style.FILL);
    }

    private static float beat(float time, float delay) {
        float level = 0f;
        for (int when : BEATS) {
            float phase = span(time - delay, when, when + 195f);
            float tail = span(phase, .18f, 1f);
            level = Math.max(level, Math.min(1f, phase / .18f) * (1f - tail) * (1f - tail));
        }
        return level;
    }

    private static int alpha(int color, float opacity) {
        return (color & 0x00ffffff) | alpha255(opacity) << 24;
    }

    private static int alpha255(float opacity) {
        return Math.round(255f * clamp(opacity));
    }

    private static int blend(int from, int to, float weight) {
        return Color.rgb(Math.round(lerp(Color.red(from), Color.red(to), weight)),
                Math.round(lerp(Color.green(from), Color.green(to), weight)),
                Math.round(lerp(Color.blue(from), Color.blue(to), weight)));
    }
}
