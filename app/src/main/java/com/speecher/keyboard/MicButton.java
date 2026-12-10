package com.speecher.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

/** The big round microphone button. Draws idle / recording (with live level ring) / busy (spinner). */
final class MicButton extends View {
    static final int IDLE = 0, RECORDING = 1, BUSY = 2;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable mic;
    private final RectF oval = new RectF();
    private int state = IDLE;
    private float level, shown;
    private float spin;
    private float circle = 0.74f; // circle radius as a share of the view's half-size
    private String badge;          // language letter: H / E / S
    private boolean bars;
    private final float[] history = new float[7];
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    MicButton(Context c) {
        super(c);
        mic = c.getDrawable(R.drawable.ic_mic).mutate();
        ring.setStyle(Paint.Style.FILL);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(Ui.ACCENT);
        setContentDescription("Microphone");
    }

    void setCircle(float share) {
        circle = share;
        invalidate();
    }

    void setBadge(String b) {
        badge = b;
        invalidate();
    }

    void setState(int s) {
        state = s;
        if (s != RECORDING) level = shown = 0;
        java.util.Arrays.fill(history, 0);
        invalidate();
    }

    void setLevel(float l) {
        level = l;
        if (bars && state == RECORDING) {
            System.arraycopy(history, 1, history, 0, history.length - 1);
            history[history.length - 1] = l;
        }
        invalidate();
    }

    /** Recording shows a scrolling sound graph (like the desktop app) instead of the mic icon. */
    void setBars(boolean on) {
        bars = on;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2, cy = h / 2;
        float maxR = Math.min(w, h) / 2f;
        float r = maxR * circle;

        if (state == RECORDING) {
            shown += (level - shown) * 0.35f;
            ring.setColor(Ui.ACCENT);
            ring.setAlpha(60);
            c.drawCircle(cx, cy, r + (maxR - r) * (0.25f + 0.75f * shown), ring);
            fill.setColor(Ui.ACCENT);
        } else {
            fill.setColor(state == BUSY ? Ui.KEY_PRESSED : Ui.KEY);
        }
        c.drawCircle(cx, cy, r, fill);

        if (bars && state == RECORDING) {
            // live sound graph: newest bar on the right
            int n = history.length;
            float span = r * 1.3f, step = span / n, bw = step * 0.55f, maxH = r * 1.15f;
            bar.setColor(0xFFFFFFFF);
            bar.setStrokeWidth(bw);
            bar.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < n; i++) {
                float v = Math.min(1f, history[i] * 1.25f);
                float hh = Math.max(bw, v * maxH);
                float x = cx - span / 2 + step * (i + 0.5f);
                c.drawLine(x, cy - hh / 2 + bw / 2, x, cy + hh / 2 - bw / 2, bar);
            }
        } else {
            int iconSize = (int) (r * 0.95f);
            mic.setBounds((int) (cx - iconSize / 2f), (int) (cy - iconSize / 2f),
                    (int) (cx + iconSize / 2f), (int) (cy + iconSize / 2f));
            mic.setTint(state == IDLE ? Ui.ACCENT : (state == BUSY ? Ui.MUTED : 0xFFFFFFFF));
            mic.draw(c);
        }

        if (badge != null) {
            // language letter in a small blue dot, top-right corner
            float br = Math.min(w, h) * 0.2f;
            float bx = w - br - Math.min(w, h) * 0.03f, byc = br + Math.min(w, h) * 0.03f;
            fill.setColor(0xFF2F6FED);
            c.drawCircle(bx, byc, br, fill);
            badgePaint.setColor(0xFFFFFFFF);
            badgePaint.setTextSize(br * 1.35f);
            badgePaint.setFakeBoldText(true);
            badgePaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(badge, bx, byc - (badgePaint.descent() + badgePaint.ascent()) / 2, badgePaint);
        }

        if (state == BUSY) {
            arc.setStrokeWidth(r * 0.09f);
            float a = r + r * 0.12f;
            oval.set(cx - a, cy - a, cx + a, cy + a);
            spin = (spin + 9) % 360;
            c.drawArc(oval, spin, 100, false, arc);
            postInvalidateOnAnimation();
        } else if (state == RECORDING && Math.abs(level - shown) > 0.01f) {
            postInvalidateOnAnimation();
        }
    }
}
