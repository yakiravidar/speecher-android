package com.speecher.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * The recording indicator shown above the text box: a slim dark glass pill with a live, glowing
 * cyan-to-violet sound wave, a pulsing dot and a timer. While the text is being transcribed, the
 * wave settles into a thin line with a light sweeping across it.
 */
final class WaveBar extends View {
    static final int RECORDING = 1, BUSY = 2;
    private static final int CYAN = 0xFF22D3EE, BLUE = 0xFF3B82F6, VIOLET = 0xFFA78BFA;
    private static final long SAMPLE_MS = 50;           // Recorder reports about 20 levels a second

    private final float[] hist = new float[160];         // newest first
    private int count;
    private long lastPush, startedAt, stateAt;
    private int state = RECORDING;
    private float smooth;
    private float opacity;                                // background: 0 = transparent (default) .. 1 = black

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;

    WaveBar(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        bg.setColor(0xFF070B16);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1f * d);
        bar.setStrokeCap(Paint.Cap.ROUND);
        bar.setStrokeWidth(2.4f * d);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeWidth(6f * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        text.setColor(0xFFDCEBFF);
        text.setTextSize(13 * d);
        text.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        text.setLetterSpacing(0.06f);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        reset();
    }

    void reset() {
        setOpacity(Ui.prefs(getContext()).getInt(Ui.KEY_WAVE_BG, 0) / 100f);
        count = 0;
        smooth = 0;
        state = RECORDING;
        startedAt = stateAt = lastPush = SystemClock.uptimeMillis();
        invalidate();
    }

    /** Background darkness, 0..1. Also used live by the slider's preview in Settings. */
    void setOpacity(float o) {
        opacity = Math.max(0f, Math.min(1f, o));
        boolean dark = opacity >= 0.5f;
        // with little background the timer must still read on light and dark apps alike
        text.setColor(dark ? 0xFFDCEBFF : 0xFF3B82F6);
        text.setFakeBoldText(!dark);
        text.setShadowLayer(dark ? 0 : 3 * d, 0, 0, dark ? 0 : 0x66000000);
        bg.setAlpha(Math.round(255 * opacity));
        rim.setAlpha(Math.round(255 * Math.min(1f, opacity * 1.5f)));
        invalidate();
    }

    /** Fill the wave with a made-up voice, for the preview in Settings. */
    void demo(long now) {
        float v = (float) (0.45 + 0.35 * Math.sin(now / 180.0) * Math.sin(now / 470.0));
        push(Math.max(0.05f, v));
    }

    void push(float level) {
        smooth = smooth * 0.35f + level * 0.65f;
        System.arraycopy(hist, 0, hist, 1, hist.length - 1);
        // a little variety between neighbours so it reads as a wave, not a block
        hist[0] = smooth * (0.78f + 0.22f * (float) Math.random());
        count = Math.min(count + 1, hist.length);
        lastPush = SystemClock.uptimeMillis();
    }

    void setState(int s) {
        if (s == state) return;
        state = s;
        stateAt = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        Shader s = new LinearGradient(0, 0, w, 0, new int[]{VIOLET, BLUE, CYAN}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        bar.setShader(s);
        glow.setShader(s);
        line.setShader(s);
        rim.setShader(new LinearGradient(0, 0, w, 0, new int[]{0x55A78BFA, 0x333B82F6, 0x8822D3EE},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float w = getWidth(), h = getHeight(), mid = h / 2f;
        float inset = 0.5f * d;
        r.set(inset, inset, w - inset, h - inset);
        if (opacity > 0.01f) {
            c.drawRoundRect(r, mid, mid, bg);
            c.drawRoundRect(r, mid, mid, rim);
        }

        // right side: pulsing dot + timer (or "transcribing" dots)
        float pad = 16 * d;
        float dotX = w - pad - 3.5f * d;
        float t = ((now - startedAt) % 1400) / 1400f;
        if (state == RECORDING) {
            dot.setColor(CYAN);
            dot.setAlpha((int) (110 * (1 - t)));
            c.drawCircle(dotX, mid, (3.5f + 7f * t) * d, dot);
            dot.setAlpha(255);
            c.drawCircle(dotX, mid, 3.5f * d, dot);
            long s = (now - startedAt) / 1000;
            String time = (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
            float tw = text.measureText("0:00");
            text.setAlpha(230);
            c.drawText(time, dotX - 10 * d - tw, mid + text.getTextSize() * 0.36f, text);
        } else {
            for (int i = 0; i < 3; i++) {
                float p = (float) Math.sin(((now - stateAt) / 180.0) - i * 0.9);
                dot.setColor(CYAN);
                dot.setAlpha((int) (90 + 140 * Math.max(0, p)));
                c.drawCircle(dotX - i * 9 * d, mid, 2.6f * d, dot);
            }
        }
        float waveRight = w - pad - 3.5f * d - 10 * d - text.measureText("0:00") - 14 * d;
        float waveLeft = pad;

        if (state == RECORDING) drawWave(c, now, waveLeft, waveRight, mid, h);
        else drawSweep(c, now, waveLeft, waveRight, mid);
        postInvalidateOnAnimation();
    }

    private void drawWave(Canvas c, long now, float left, float right, float mid, float h) {
        float step = 5f * d;
        float frac = Math.min(1f, (now - lastPush) / (float) SAMPLE_MS);
        float maxAmp = h / 2f - 9 * d, minAmp = 1.2f * d;
        int n = (int) ((right - left) / step) + 2;
        for (int i = 0; i < n; i++) {
            float x = right - (i + frac) * step;
            if (x < left) break;
            float lv = i < count ? hist[i] : 0f;
            // idle shimmer so silence still looks alive, not dead
            float idle = (float) (0.5 + 0.5 * Math.sin(now / 260.0 + i * 0.55)) * 0.06f;
            float amp = Math.max(minAmp, (float) Math.pow(Math.min(1f, Math.max(lv * 1.25f, idle)), 0.85) * maxAmp);
            // fade out toward the left edge, brightest at the newest side
            float edge = Math.min(1f, (x - left) / (48 * d));
            float fresh = 0.55f + 0.45f * (1f - Math.min(1f, i / (float) n));
            int a = (int) (255 * edge * fresh);
            glow.setAlpha((int) (a * (0.28f - 0.10f * opacity)));
            c.drawLine(x, mid - amp, x, mid + amp, glow);
            bar.setAlpha(a);
            c.drawLine(x, mid - amp, x, mid + amp, bar);
        }
    }

    private void drawSweep(Canvas c, long now, float left, float right, float mid) {
        line.setStrokeWidth(1.6f * d);
        line.setAlpha(70);
        c.drawLine(left, mid, right, mid, line);
        float span = right - left, seg = span * 0.28f;
        float p = ((now - stateAt) % 1100) / 1100f;
        float x = left - seg + p * (span + seg);
        float a = Math.max(left, x), b = Math.min(right, x + seg);
        if (b > a) {
            line.setStrokeWidth(2.6f * d);
            line.setAlpha(255);
            c.drawLine(a, mid, b, mid, line);
            glow.setAlpha(60);
            c.drawLine(a, mid, b, mid, glow);
        }
    }
}
