package tv.glasshome.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * "Rabbit Ears": a little old-school TV under the clock that wakes up with the real TV after power-on.
 *
 * Three moods follow {@link Readiness}: waking up (tilted, eyes shut, antennas drooping, "z z", night-navy
 * screen), stretching (arms up, squint and yawn, dawn-peach screen) and wide awake (antennas tall, big eyes,
 * smile, sky-blue screen). A short line under it says the same in words.
 *
 * It is drawn from plain shapes on a 64-unit grid (the approved mockup's SVG, shape for shape), built once into
 * Paths so drawing allocates nothing. It holds still while the TV is busy so it never adds to the lag it reports;
 * moods change with a half-second crossfade, "wide awake" gets one small hop, and three minutes later it fades
 * away. It comes back if the TV gets busy again. It never takes focus.
 */
final class TvBuddy extends View {

    private static final int INK = 0xFF3A3045, BODY = 0xFFF6EEDF, CHEEK = 0xD9FF9E9E, TONGUE = 0xFFFF8A8A,
            SPARK = 0xFFFFE27A, SLEEPY = 0xFFDCE3F2, WHITE = 0xFFFFFFFF, ZZZ = 0xE6FFFFFF;
    private static final int[] SCREEN = {0xFF2E3754, 0xFFFFC59A, 0xFFA9DEFF};
    static final String[] MESSAGE = {"TV is waking up", "TV is stretching", "TV is wide awake"};

    /** The drawing's view box in grid units: x from -9, y from -9, 82 wide and 76 tall (room for the arms). */
    private static final float VB_X = -9, VB_Y = -9, VB_W = 82, VB_H = 76;
    private static final float CHAR_W_DP = 50, GAP_DP = -4, WIDTH_DP = 140, TEXT_SP = 12.5f;
    private static final long FADE_MS = 500, AWAKE_SHOW_MS = 3 * 60 * 1000L;

    /** One shape: a filled and/or stroked path, or a "z" of text. */
    private static final class Item {
        Path path;
        int fill, stroke;
        float width;
        boolean tilt;
        String text;
        float x, y, size;
    }

    private final Item[][] moods = new Item[3][];
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zzz = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float dp, charW, charH, gap, textSize;

    private int mood = -1, prevMood = -1;
    private float mix = 1; // 0 = previous mood, 1 = current mood
    private boolean wanted, room = true, everShown;
    private ValueAnimator fade;

    private final Runnable sleepAway = () -> {
        wanted = false;
        updateShown();
    };

    TvBuddy(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        charW = CHAR_W_DP * dp;
        charH = charW * VB_H / VB_W;
        gap = GAP_DP * dp; // negative: the box has empty grid below the feet
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SP, c.getResources().getDisplayMetrics());
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        zzz.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        zzz.setSubpixelText(true);
        label.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        label.setTextSize(textSize);
        label.setTextAlign(Paint.Align.CENTER);
        label.setColor(0xF2FFFFFF);
        label.setShadowLayer(6 * dp, 0, dp, 0x80000000); // same shadow as Glass Home's other white text
        for (int s = 0; s < 3; s++) moods[s] = rabbitEars(s);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setAlpha(0);
        setVisibility(GONE);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(WIDTH_DP * dp), Math.round(charH + gap + textSize * 1.35f));
    }

    /** New level from {@link Readiness}. */
    void setLevel(int level) {
        if (level == mood) return;
        removeCallbacks(sleepAway);
        if (level == Readiness.AWAKE && !everShown) {
            mood = level; // already awake when we first looked (e.g. Glass Home restarted): stay out of the way
            return;
        }
        boolean showing = getVisibility() == VISIBLE && getAlpha() > 0;
        prevMood = mood;
        mood = level;
        setContentDescription(MESSAGE[level]);
        wanted = true;
        if (showing && prevMood >= 0) crossfade();
        else mix = 1;
        updateShown();
        if (level == Readiness.AWAKE) {
            if (room) hop();
            postDelayed(sleepAway, AWAKE_SHOW_MS);
        }
    }

    /** False while the tray or a stack covers the spot under the clock (Home states other than the first). */
    void setRoom(boolean r) {
        if (room == r) return;
        room = r;
        updateShown();
    }

    private void updateShown() {
        float to = wanted && room ? 1 : 0;
        animate().cancel();
        if (to == 1) {
            everShown = true;
            setVisibility(VISIBLE);
        }
        animate().alpha(to).setDuration(to == 1 ? 400 : 250)
                .withEndAction(() -> {
                    if (getAlpha() == 0) setVisibility(GONE);
                }).start();
    }

    private void crossfade() {
        if (fade != null) fade.cancel();
        mix = 0;
        fade = ValueAnimator.ofFloat(0, 1);
        fade.setDuration(FADE_MS);
        fade.addUpdateListener(a -> {
            mix = (float) a.getAnimatedValue();
            invalidate();
        });
        fade.start();
    }

    private void hop() {
        float up = -4.5f * dp;
        setTranslationY(0);
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(550);
        a.setInterpolator(new PathInterpolator(0.2f, 0.8f, 0.3f, 1f));
        a.addUpdateListener(v -> {
            float t = (float) v.getAnimatedValue();
            setTranslationY(up * (float) Math.sin(Math.PI * t)); // up and back down once
        });
        a.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(sleepAway);
        if (fade != null) fade.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mood < 0) return;
        float left = (getWidth() - charW) / 2f;
        if (mix < 1 && prevMood >= 0) {
            drawMood(canvas, prevMood, left, Math.round(255 * (1 - mix)));
            drawMood(canvas, mood, left, Math.round(255 * mix));
        } else {
            drawMood(canvas, mood, left, 255);
        }
    }

    private void drawMood(Canvas canvas, int m, float left, int alpha) {
        if (alpha <= 0) return;
        boolean layered = alpha < 255;
        if (layered) {
            box.set(left - 2 * dp, 0, left + charW + 2 * dp, charH);
            canvas.saveLayerAlpha(box, alpha);
        }
        int base = canvas.save();
        float k = charW / VB_W;
        canvas.translate(left, 0);
        canvas.scale(k, k);
        canvas.translate(-VB_X, -VB_Y);
        boolean tilted = false;
        for (Item it : moods[m]) {
            if (it.tilt != tilted) {
                if (it.tilt) {
                    canvas.save();
                    canvas.rotate(-6, 32, 52);
                } else {
                    canvas.restore();
                }
                tilted = it.tilt;
            }
            if (it.text != null) {
                zzz.setColor(it.fill);
                zzz.setTextSize(it.size);
                canvas.drawText(it.text, it.x, it.y, zzz);
                continue;
            }
            if (it.fill != 0) {
                fill.setColor(it.fill);
                canvas.drawPath(it.path, fill);
            }
            if (it.width > 0) {
                line.setColor(it.stroke);
                line.setStrokeWidth(it.width);
                canvas.drawPath(it.path, line);
            }
        }
        canvas.restoreToCount(base);
        if (layered) canvas.restore();
        // The words fade with the drawing.
        label.setAlpha(Math.round(0xF2 * alpha / 255f));
        canvas.drawText(MESSAGE[m], getWidth() / 2f, charH + gap + textSize, label);
    }

    // =====================================================================================================
    // The drawing (grid units, same numbers as the mockup)
    // =====================================================================================================

    /** Collects shapes for one mood. */
    private static final class Shapes {
        final List<Item> items = new ArrayList<>();
        boolean tilt;

        Item add(Path p, int fill, int stroke, float width) {
            Item it = new Item();
            it.path = p;
            it.fill = fill;
            it.stroke = stroke;
            it.width = width;
            it.tilt = tilt;
            items.add(it);
            return it;
        }

        void line(float x1, float y1, float x2, float y2, float w) {
            Path p = new Path();
            p.moveTo(x1, y1);
            p.lineTo(x2, y2);
            add(p, 0, INK, w);
        }

        void circle(float cx, float cy, float r, int fill, float w) {
            Path p = new Path();
            p.addCircle(cx, cy, r, Path.Direction.CW);
            add(p, fill, INK, w);
        }

        void ellipse(float cx, float cy, float rx, float ry, int fill, float w) {
            Path p = new Path();
            p.addOval(new RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW);
            add(p, fill, INK, w);
        }

        void round(float x, float y, float w, float h, float r, int fill, float sw) {
            Path p = new Path();
            p.addRoundRect(new RectF(x, y, x + w, y + h), r, r, Path.Direction.CW);
            add(p, fill, INK, sw);
        }

        /** A quadratic stroke, e.g. a closed eye. */
        void curve(float x1, float y1, float cx, float cy, float x2, float y2, int color, float w) {
            Path p = new Path();
            p.moveTo(x1, y1);
            p.quadTo(cx, cy, x2, y2);
            add(p, 0, color, w);
        }

        void z(float x, float y, float size) {
            Item it = add(null, ZZZ, 0, 0);
            it.text = "z";
            it.x = x;
            it.y = y;
            it.size = size;
        }

        /** A four-point sparkle. */
        void spark(float x, float y, float r) {
            Path p = new Path();
            p.moveTo(x, y - r);
            p.quadTo(x, y, x + r, y);
            p.quadTo(x, y, x, y + r);
            p.quadTo(x, y, x - r, y);
            p.quadTo(x, y, x, y - r);
            p.close();
            add(p, SPARK, 0, 0);
        }

        Item[] done() {
            return items.toArray(new Item[0]);
        }
    }

    private static void face(Shapes g, int s, float lx, float rx, float ey, float my) {
        if (s == Readiness.WAKING) {
            g.curve(lx - 3.5f, ey, lx, ey + 2.8f, lx + 3.5f, ey, SLEEPY, 1.8f);
            g.curve(rx - 3.5f, ey, rx, ey + 2.8f, rx + 3.5f, ey, SLEEPY, 1.8f);
            g.ellipse(32, my, 1.7f, 1.3f, SLEEPY, 0);
            return;
        }
        if (s == Readiness.STRETCHING) {
            Path squint = new Path();
            squint.moveTo(lx - 3, ey - 2.2f);
            squint.lineTo(lx + 2, ey);
            squint.lineTo(lx - 3, ey + 2.2f);
            g.add(squint, 0, INK, 1.8f);
            g.curve(rx - 3.5f, ey + .6f, rx, ey - 2.6f, rx + 3.5f, ey + .6f, INK, 1.8f);
            g.circle(rx, ey + .9f, 1.4f, INK, 0);
            g.ellipse(32, my, 2.8f, 3.5f, INK, 0);
            g.ellipse(32, my + 1.6f, 1.6f, 1.2f, TONGUE, 0);
            return;
        }
        for (float x : new float[]{lx, rx}) {
            g.circle(x, ey - .5f, 3.9f, WHITE, 1.4f);
            g.circle(x + .5f, ey, 2, INK, 0);
            g.circle(x + 1.3f, ey - 1, .8f, WHITE, 0);
        }
        Path smile = new Path();
        smile.moveTo(26, my - 2);
        smile.quadTo(32, my + 5.5f, 38, my - 2);
        smile.close();
        g.add(smile, INK, INK, 1.2f);
        g.ellipse(32, my + 1.6f, 2.3f, 1.2f, TONGUE, 0);
        g.circle(lx - 4.5f, ey + 6, 2.2f, CHEEK, 0);
        g.circle(rx + 4.5f, ey + 6, 2.2f, CHEEK, 0);
    }

    /** Stretching arms: in front of the body, reaching up and out, with round mitten hands. */
    private static void arms(Shapes g, float l, float r, float y) {
        Path a = new Path();
        a.moveTo(l + 1, y);
        a.cubicTo(l - 6, y - 2, l - 11, y - 8, l - 11, y - 17);
        g.add(a, 0, INK, 2.2f);
        Path b = new Path();
        b.moveTo(r - 1, y);
        b.cubicTo(r + 6, y - 2, r + 11, y - 8, r + 11, y - 17);
        g.add(b, 0, INK, 2.2f);
        g.circle(l - 11, y - 19.5f, 3, BODY, 1.6f);
        g.circle(r + 11, y - 19.5f, 3, BODY, 1.6f);
    }

    private static Item[] rabbitEars(int s) {
        Shapes g = new Shapes();
        float[][] ants = s == 0 ? new float[][]{{27, 15, 15, 12}, {37, 15, 49, 12}}
                : s == 1 ? new float[][]{{27, 15, 18, 6}, {37, 15, 45, 2}}
                : new float[][]{{27, 15, 21, 2}, {37, 15, 43, 2}};
        g.tilt = s == Readiness.WAKING; // drowsy: the whole set leans over
        for (float[] a : ants) {
            g.line(a[0], a[1], a[2], a[3], 1.8f);
            g.circle(a[2], a[3], 2.2f, BODY, 1.5f);
        }
        g.ellipse(22, 51.5f, 4.5f, 2.4f, BODY, 1.5f);
        g.ellipse(42, 51.5f, 4.5f, 2.4f, BODY, 1.5f);
        g.round(9, 15, 46, 34, 11, BODY, 1.9f);
        g.round(15, 20, 34, 24, 7, SCREEN[s], 1.4f);
        face(g, s, 24, 40, 31, 38);
        if (s == Readiness.STRETCHING) arms(g, 9, 55, 34);
        g.tilt = false;
        if (s == Readiness.WAKING) {
            g.z(52, 12, 9);
            g.z(58, 6, 6.5f);
        }
        if (s == Readiness.AWAKE) {
            g.spark(53, 9, 4);
            g.spark(11, 7, 2.6f);
        }
        return g.done();
    }
}
