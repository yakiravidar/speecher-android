package com.speecher.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.TextView;

/** Colours (same palette as the desktop app), sizes and small view helpers. */
final class Ui {
    static final int BG = 0xFF16161A;
    static final int FG = 0xFFF4F4F6;
    static final int MUTED = 0xFF9A9AA6;
    static final int ACCENT = 0xFFFF5A4E;
    static final int KEY = 0xFF26262D;
    static final int KEY_PRESSED = 0xFF3A3A44;
    static final int BORDER = 0xFF33333B;
    static final int OK = 0xFF4CD787;

    static final String PREFS = "speecher";
    static final String KEY_API = "groq_key";
    static final String KEY_AUTO_START = "auto_start";
    static final String KEY_AUTO_RETURN = "auto_return";
    static final String KEY_PUNCTUATION = "punctuation";      // smart punctuation (default on)
    static final String KEY_DICTIONARY = "dictionary";        // personal words, one per line
    static final String KEY_SCREEN_T = "screen_translate";    // show the T button (default on)
    static final String KEY_SCREEN_TO = "screen_translate_to"; // "he"/"en"/"es", default "he"
    static final String KEY_TRANSLATE = "translate_to";  // floating mic: "he"/"en"/"es" or absent
    static final String KEY_BUBBLE_DX = "bubble_x2";   // floating mic: centre x as a fraction of keyboard width
    static final String KEY_BUBBLE_DY = "bubble_y2";   // floating mic: centre y as px above the keyboard bottom (negative = below)

    private Ui() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String apiKey(Context c) {
        return SecretStore.get(c);
    }

    static boolean hasMicAndKey(Context c) {
        return !apiKey(c).isEmpty() && c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static Drawable keyBg(Context c, int normal, int pressed, float radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, round(c, pressed, radiusDp));
        s.addState(new int[]{}, round(c, normal, radiusDp));
        return s;
    }

    static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static ImageView iconKey(Context c, int icon, String description) {
        ImageView v = new ImageView(c);
        v.setImageResource(icon);
        v.setColorFilter(FG);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setBackground(keyBg(c, KEY, KEY_PRESSED, 10));
        v.setContentDescription(description);
        v.setClickable(true);
        v.setHapticFeedbackEnabled(true);
        return v;
    }

    static android.widget.Button button(Context c, String text, boolean primary, android.view.View.OnClickListener l) {
        android.widget.Button b = new android.widget.Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(primary ? 0xFFFFFFFF : FG);
        b.setBackground(keyBg(c, primary ? ACCENT : KEY, primary ? 0xFFE04A40 : KEY_PRESSED, 10));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    static String langLetter(String code) {
        return "en".equals(code) ? "E" : "es".equals(code) ? "S" : "H";
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        return t;
    }
}
