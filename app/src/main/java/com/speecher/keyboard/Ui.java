package com.speecher.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Colours, sizes and small view helpers. Two palettes: dark (the default, same as the desktop app)
 * and light, modelled on Samsung One UI's own light screens. {@link #applyTheme} picks one.
 */
final class Ui {
    static int BG, FG, MUTED, ACCENT, ACCENT_PRESSED, KEY, KEY_PRESSED, BORDER, OK, CARD;
    static boolean light;

    static {
        palette(false);
    }

    static final String KEY_THEME = "theme";             // "dark" (default) or "light"

    static void applyTheme(Context c) {
        palette("light".equals(prefs(c).getString(KEY_THEME, "dark")));
    }

    private static void palette(boolean l) {
        light = l;
        BG = l ? 0xFFF2F2F2 : 0xFF16161A;
        CARD = l ? 0xFFFFFFFF : 0xFF1D1D22;
        FG = l ? 0xFF111111 : 0xFFF4F4F6;
        MUTED = l ? 0xFF6E6E73 : 0xFF9A9AA6;
        ACCENT = l ? 0xFF3E91FF : 0xFFFF5A4E;
        ACCENT_PRESSED = l ? 0xFF2F7DE6 : 0xFFE04A40;
        KEY = l ? 0xFFEDEDF0 : 0xFF26262D;
        KEY_PRESSED = l ? 0xFFDCDCE1 : 0xFF3A3A44;
        BORDER = l ? 0x00000000 : 0xFF33333B;
        OK = l ? 0xFF1E9E55 : 0xFF4CD787;
    }

    /** Window, status bar and navigation bar in the current palette. Call after applyTheme. */
    static void styleWindow(android.app.Activity a) {
        android.view.Window w = a.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));
        w.setStatusBarColor(BG);
        w.setNavigationBarColor(BG);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            w.getDecorView();   // the insets controller exists only once the decor view does
            android.view.WindowInsetsController ic = w.getInsetsController();
            int bars = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (ic != null) ic.setSystemBarsAppearance(light ? bars : 0, bars);
        }
    }

    /** A switch coloured for the current palette (One UI: white thumb on a blue track). */
    static void tint(android.widget.Switch s) {
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new android.content.res.ColorStateList(st, new int[]{
                light ? 0xFFFFFFFF : ACCENT, light ? 0xFFFFFFFF : 0xFFBDBDC4}));
        s.setTrackTintList(new android.content.res.ColorStateList(st, new int[]{
                light ? ACCENT : (ACCENT & 0x00FFFFFF) | 0x88000000, light ? 0xFFC6C6CB : 0x55FFFFFF}));
        s.setTrackTintMode(android.graphics.PorterDuff.Mode.SRC_IN);
    }

    static final String PREFS = "speecher";
    static final String KEY_API = "groq_key";
    static final String KEY_AUTO_START = "auto_start";
    static final String KEY_AUTO_RETURN = "auto_return";
    static final String KEY_PUNCTUATION = "punctuation";      // smart punctuation (default on)
    static final String KEY_DICTIONARY = "dictionary";        // personal words, one per line
    static final String KEY_SCREEN_T = "screen_translate";    // show the T button (default on)
    static final String KEY_SCREEN_TO = "screen_translate_to"; // "he"/"en"/"es", default "he"
    static final String KEY_WAVE_BG = "wave_background";      // 0 (transparent, default) .. 100 (black) behind the recording wave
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
        b.setBackground(keyBg(c, primary ? ACCENT : KEY, primary ? ACCENT_PRESSED : KEY_PRESSED, 10));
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
