package com.speecher.keyboard;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Setup: paste the Groq key, allow the microphone, turn the keyboard on, try it. */
public class SettingsActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private EditText keyField;
    private TextView keyStatus, micStatus, imeStatus, a11yStatus;
    private Button micBtn, updateBtn;
    private WaveBar wavePreview;
    private final Runnable demo = new Runnable() {
        @Override public void run() {
            if (wavePreview != null) wavePreview.demo(android.os.SystemClock.uptimeMillis());
            ui.postDelayed(this, 50);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);
        Ui.styleWindow(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 20);
        col.setPadding(p, p, p, p);
        scroll.addView(col);

        TextView title = Ui.text(this, "● Speecher", 26, Ui.FG);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        col.addView(title);
        col.addView(Ui.text(this, "מקלדת הכתבה: מדברים, והטקסט נכתב בשפה שדיברת (עברית, אנגלית או ספרדית).", 14, Ui.MUTED));
        updateBtn = Ui.button(this, "", true, v -> startActivity(new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse(UpdateChecker.APK_URL))));
        updateBtn.setVisibility(View.GONE);
        col.addView(updateBtn, lpTop(12));

        // 1. API key
        LinearLayout c1 = card(col, "1 · מפתח Groq API");
        c1.addView(Ui.text(this, "מקבלים מפתח ב-console.groq.com ← API Keys, מעתיקים, ומדביקים כאן.", 13, Ui.MUTED));
        keyField = new EditText(this);
        keyField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyField.setHint("gsk_…");
        keyField.setHintTextColor(Ui.MUTED);
        keyField.setTextColor(Ui.FG);
        keyField.setTextDirection(View.TEXT_DIRECTION_LTR);
        keyField.setText(Ui.apiKey(this));
        keyField.setBackground(Ui.round(this, Ui.KEY, 10));
        keyField.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        c1.addView(keyField, lpTop(8));
        LinearLayout row = new LinearLayout(this);
        row.addView(button("הדבק", false, v -> paste()), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(space());
        row.addView(button("הצג / הסתר", false, v -> toggleShow()), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(space());
        row.addView(button("שמור ובדוק", true, v -> saveAndTest()), new LinearLayout.LayoutParams(0, -2, 1));
        c1.addView(row, lpTop(8));
        keyStatus = Ui.text(this, "", 13, Ui.MUTED);
        c1.addView(keyStatus, lpTop(6));

        // 2. microphone
        LinearLayout c2 = card(col, "2 · מיקרופון");
        micStatus = Ui.text(this, "", 13, Ui.MUTED);
        c2.addView(micStatus);
        micBtn = button("אפשר מיקרופון", true, v -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1));
        c2.addView(micBtn, lpTop(8));

        // 3. keyboard
        LinearLayout c3 = card(col, "3 · הפעלת המקלדת");
        imeStatus = Ui.text(this, "", 13, Ui.MUTED);
        c3.addView(imeStatus);
        LinearLayout row3 = new LinearLayout(this);
        row3.addView(button("הפעל בהגדרות", false, v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))),
                new LinearLayout.LayoutParams(0, -2, 1));
        row3.addView(space());
        row3.addView(button("בחר מקלדת", true, v -> picker()), new LinearLayout.LayoutParams(0, -2, 1));
        c3.addView(row3, lpTop(8));

        // 4. floating mic over Samsung's keyboard
        LinearLayout c5 = card(col, "4 · מיקרופון צף מעל מקלדת סמסונג");
        c5.addView(Ui.text(this, "כפתור מיקרופון של Speecher שמופיע בפינה הימנית התחתונה כשמקלדת סמסונג פתוחה. "
                + "לוחצים, מדברים, לוחצים שוב, והטקסט נכתב בלי להחליף מקלדת. גוררים את הכפתור כדי להזיז אותו.\n"
                + "מפעילים ב: נגישות ← אפליקציות מותקנות ← Speecher – מיקרופון צף. אנדרואיד יזהיר ששירות נגישות יכול לראות את המסך; "
                + "Speecher קורא רק את מיקום המקלדת ואת השדה שבו כותבים.", 13, Ui.MUTED));
        a11yStatus = Ui.text(this, "", 13, Ui.MUTED);
        c5.addView(a11yStatus, lpTop(6));
        LinearLayout row5 = new LinearLayout(this);
        row5.addView(button("הפעל בנגישות", true, v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))),
                new LinearLayout.LayoutParams(0, -2, 1));
        row5.addView(space());
        row5.addView(button("אפס מיקום כפתור", false, v -> {
            Ui.prefs(this).edit().remove(Ui.KEY_BUBBLE_DX).remove(Ui.KEY_BUBBLE_DY).apply();
            a11yStatus.setText("המיקום אופס. הכפתור יחזור לפינה הימנית התחתונה.");
        }), new LinearLayout.LayoutParams(0, -2, 1));
        c5.addView(row5, lpTop(8));

        // 5. keyboard behaviour
        LinearLayout c6 = card(col, "5 · התנהגות מקלדת Speecher");
        c6.addView(toggle("להתחיל להקליט מיד כשהמקלדת נפתחת", Ui.KEY_AUTO_START), lpTop(4));
        c6.addView(toggle("לחזור למקלדת הקודמת אחרי שהטקסט נכנס", Ui.KEY_AUTO_RETURN), lpTop(4));

        // look: dark or Samsung-style light
        LinearLayout c0 = card(col, "עיצוב");
        LinearLayout themeRow = new LinearLayout(this);
        for (String[] t : new String[][]{{"dark", "כהה"}, {"light", "בהיר (כמו סמסונג)"}}) {
            boolean on = t[0].equals(Ui.light ? "light" : "dark");
            Button tb = button((on ? "✓ " : "") + t[1], on, v -> {
                if (on) return;
                Ui.prefs(this).edit().putString(Ui.KEY_THEME, t[0]).commit();
                Ui.applyTheme(this);
                recreate();
            });
            themeRow.addView(tb, new LinearLayout.LayoutParams(0, -2, 1) {{ setMarginEnd(Ui.dp(SettingsActivity.this, 8)); }});
        }
        c0.addView(themeRow, lpTop(8));

        // 6. smarter text and extra tools
        LinearLayout c7 = card(col, "6 · יכולות נוספות");
        c7.addView(toggle("פיסוק חכם: נקודות, פסיקים וסימני שאלה, בלי \"אממ\"", Ui.KEY_PUNCTUATION), lpTop(4));
        c7.addView(Ui.text(this, "רקע לגל הקול בזמן הקלטה (שמאל: שקוף, ימין: שחור)", 14, Ui.FG), lpTop(10));
        wavePreview = new WaveBar(this);
        c7.addView(wavePreview, new LinearLayout.LayoutParams(-1, Ui.dp(this, 46)) {{ topMargin = Ui.dp(SettingsActivity.this, 8); }});
        android.widget.SeekBar waveBg = new android.widget.SeekBar(this);
        waveBg.setMax(100);
        waveBg.setProgress(Ui.prefs(this).getInt(Ui.KEY_WAVE_BG, 0));
        waveBg.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);   // left = transparent, right = black
        waveBg.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        waveBg.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        waveBg.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) {
                wavePreview.setOpacity(v / 100f);
                if (user) Ui.prefs(SettingsActivity.this).edit().putInt(Ui.KEY_WAVE_BG, v).apply();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        c7.addView(waveBg, lpTop(6));
        c7.addView(toggle("כפתור T בפינה העליונה: מתרגם את הטקסט שעל המסך (לחיצה ארוכה מחליפה שפה)", Ui.KEY_SCREEN_T), lpTop(4));
        c7.addView(Ui.text(this, "המילון שלי: שמות ומילים שהתמלול טועה בהם, אחד בכל שורה (למשל: Speecher, Groq, שמות של חברים).", 13, Ui.MUTED), lpTop(10));
        EditText dict = new EditText(this);
        dict.setMinLines(2);
        dict.setGravity(Gravity.TOP | Gravity.START);
        dict.setTextColor(Ui.FG);
        dict.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        dict.setBackground(Ui.round(this, Ui.KEY, 10));
        dict.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        dict.setText(Ui.prefs(this).getString(Ui.KEY_DICTIONARY, ""));
        dict.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                Ui.prefs(SettingsActivity.this).edit().putString(Ui.KEY_DICTIONARY, e.toString()).apply();
            }
        });
        c7.addView(dict, lpTop(6));
        c7.addView(Ui.text(this, "הודעות קוליות: בוואטסאפ לוחצים לחיצה ארוכה על הודעה קולית ← שיתוף ← Speecher · תמלול.", 13, Ui.MUTED), lpTop(10));
        c7.addView(button("פתח מתורגמן (שיחה פנים מול פנים)", false,
                v -> startActivity(new Intent(this, InterpreterActivity.class))), lpTop(8));

        // 7. try it
        LinearLayout c4 = card(col, "7 · נסה כאן");
        c4.addView(Ui.text(this, "הקש בשדה, עבור למקלדת Speecher, והחזק את המיקרופון תוך כדי דיבור (או הקש פעם להתחלה ופעם לסיום). "
                + "הטקסט נכתב בשדה וגם מועתק ללוח. כפתור המקלדת בפינה מחזיר למקלדת הקודמת.", 13, Ui.MUTED));
        EditText test = new EditText(this);
        test.setMinLines(3);
        test.setGravity(Gravity.TOP | Gravity.START);
        test.setTextColor(Ui.FG);
        test.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        test.setBackground(Ui.round(this, Ui.KEY, 10));
        test.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        c4.addView(test, lpTop(8));

        TextView foot = Ui.text(this, "המפתח נשמר מוצפן, רק בטלפון הזה. ההקלטה נשלחת ל-Groq לתמלול בלבד. גרסה "
                + UpdateChecker.current(this), 12, Ui.MUTED);
        col.addView(foot, lpTop(16));
        setContentView(scroll);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(demo);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.removeCallbacks(demo);
        ui.post(demo);
        refresh();
        new Thread(() -> {
            UpdateChecker.check(this, false);
            ui.post(this::refresh);
        }, "speecher-update").start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) refresh(); // after returning from the keyboard picker
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // denied for good: only the app's system settings page can grant it now
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", getPackageName(), null)));
        }
        refresh();
    }

    private void refresh() {
        String v = UpdateChecker.available(this);
        updateBtn.setVisibility(v == null ? View.GONE : View.VISIBLE);
        if (v != null) updateBtn.setText("גרסה חדשה " + v + " זמינה · הקש להורדה");
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        micStatus.setText(mic ? "✓ יש הרשאת מיקרופון" : "עדיין אין הרשאה להקליט");
        micStatus.setTextColor(mic ? Ui.OK : Ui.ACCENT);
        micBtn.setVisibility(mic ? View.GONE : View.VISIBLE);

        boolean enabled = imeEnabled();
        boolean current = imeCurrent();
        imeStatus.setText(current ? "✓ Speecher היא המקלדת הפעילה עכשיו"
                : enabled ? "✓ המקלדת מופעלת. בחר אותה כשתרצה להכתיב (או מכפתור המקלדת בשורת הניווט)."
                : "המקלדת עדיין כבויה: לחץ \"הפעל בהגדרות\" והדלק את Speecher.");
        imeStatus.setTextColor(enabled ? Ui.OK : Ui.ACCENT);

        boolean a11y = a11yEnabled();
        if (!a11yStatus.getText().toString().startsWith("המיקום")) {
            a11yStatus.setText(a11y ? "✓ המיקרופון הצף פעיל" : "כבוי");
            a11yStatus.setTextColor(a11y ? Ui.OK : Ui.MUTED);
        }

        if (keyStatus.getText().length() == 0) {
            boolean has = !Ui.apiKey(this).isEmpty();
            keyStatus.setText(has ? "✓ מפתח שמור" : "אין עדיין מפתח");
            keyStatus.setTextColor(has ? Ui.OK : Ui.ACCENT);
        }
    }

    private boolean imeEnabled() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        for (InputMethodInfo i : imm.getEnabledInputMethodList()) {
            if (i.getPackageName().equals(getPackageName())) return true;
        }
        return false;
    }

    private boolean a11yEnabled() {
        String list = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (list == null) return false;
        for (String id : list.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(id);
            if (cn != null && cn.getPackageName().equals(getPackageName())) return true;
        }
        return false;
    }

    private boolean imeCurrent() {
        String id = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        if (id == null) return false;
        ComponentName cn = ComponentName.unflattenFromString(id);
        return cn != null && cn.getPackageName().equals(getPackageName());
    }

    private void picker() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        imm.showInputMethodPicker();
    }

    private void paste() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            if (t != null) keyField.setText(t.toString().trim());
        }
    }

    private boolean shown;

    private void toggleShow() {
        shown = !shown;
        keyField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (shown ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
        keyField.setSelection(keyField.getText().length());
    }

    private void saveAndTest() {
        String key = keyField.getText().toString().trim().replaceAll("\\s+", "");
        keyField.setText(key);
        SecretStore.put(this, key);
        if (key.isEmpty()) {
            keyStatus.setText("המפתח נמחק");
            keyStatus.setTextColor(Ui.MUTED);
            return;
        }
        keyStatus.setText("נשמר. בודק מול Groq…");
        keyStatus.setTextColor(Ui.MUTED);
        new Thread(() -> {
            String msg;
            int color;
            try {
                int code = GroqClient.testKey(key);
                if (code == 200) { msg = "✓ המפתח נשמר ועובד"; color = Ui.OK; }
                else if (code == 401) { msg = "Groq דחה את המפתח (401). בדוק שהעתקת את כולו."; color = Ui.ACCENT; }
                else { msg = "נשמר, אבל Groq ענה HTTP " + code; color = Ui.ACCENT; }
            } catch (Exception e) {
                msg = "נשמר, אבל לא הצלחתי לבדוק (אין אינטרנט?)";
                color = Ui.ACCENT;
            }
            String m = msg;
            int c = color;
            ui.post(() -> { keyStatus.setText(m); keyStatus.setTextColor(c); });
        }, "speecher-keytest").start();
    }

    // ---------- views ----------

    private LinearLayout card(LinearLayout parent, String heading) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(this, Ui.CARD, Ui.light ? 24 : 16);
        bg.setStroke(Ui.dp(this, 1), Ui.BORDER);
        c.setBackground(bg);
        int p = Ui.dp(this, 16);
        c.setPadding(p, p, p, p);
        TextView h = Ui.text(this, heading, 17, Ui.FG);
        h.setTypeface(h.getTypeface(), android.graphics.Typeface.BOLD);
        c.addView(h, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 14);
        parent.addView(c, lp);
        return c;
    }

    private Button button(String text, boolean primary, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(primary ? 0xFFFFFFFF : Ui.FG);
        b.setBackground(Ui.keyBg(this, primary ? Ui.ACCENT : Ui.KEY, primary ? Ui.ACCENT_PRESSED : Ui.KEY_PRESSED, 10));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    private android.widget.Switch toggle(String label, String key) {
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setText(label);
        sw.setTextColor(Ui.FG);
        sw.setTextSize(14);
        sw.setChecked(Ui.prefs(this).getBoolean(key, true));
        sw.setOnCheckedChangeListener((b, on) -> Ui.prefs(this).edit().putBoolean(key, on).apply());
        sw.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        Ui.tint(sw);
        return sw;
    }

    private View space() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        return v;
    }

    private LinearLayout.LayoutParams lpTop(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, dp);
        return lp;
    }
}
