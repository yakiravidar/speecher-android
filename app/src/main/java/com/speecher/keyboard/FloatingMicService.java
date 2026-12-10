package com.speecher.keyboard;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A Speecher microphone that floats over another keyboard (e.g. Samsung's), on top of its own mic key.
 * Tap to start / tap to stop; long press for the translate menu; drag to move it. The text goes into the focused field
 * and onto the clipboard, without switching keyboards.
 */
public class FloatingMicService extends AccessibilityService {
    private static final String TAG = "SpeecherFloat";
    private static final long LONG_PRESS_MS = 500;
    private static final int MIN_BYTES = 16000;
    private static final int IDLE = 0, TOGGLE = 2, BUSY = 3;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private WindowManager wm;
    private MicButton bubble;
    private WindowManager.LayoutParams bp;
    private boolean bubbleShown;
    private final Rect ime = new Rect();

    private Recorder recorder;
    private int state = IDLE;
    private long pressedAt, startedAt;
    private float downX, downY;
    private int downPx, downPy;
    private boolean dragging, longPressed, menuShown;
    private LinearLayout menu;
    private ScreenTranslator screenT;
    private WaveBar wave;
    private boolean waveShown;
    private String target;        // translate into this language ("he"/"en"/"es"), or null; kept until changed
    private int generation;

    @Override
    protected void onServiceConnected() {
        wm = getSystemService(WindowManager.class);
        Ui.applyTheme(this);
        bubble = new MicButton(this);
        bubble.setBackground(Ui.round(this, Ui.KEY, 10));
        bubble.setCircle(0.9f);
        bubble.setBars(true);
        target = Ui.prefs(this).getString(Ui.KEY_TRANSLATE, null);
        bubble.setBadge(letter(target));
        bubble.setOnTouchListener(this::onTouch);
        bp = params(WindowManager.LayoutParams.WRAP_CONTENT);
        screenT = new ScreenTranslator(this, wm, worker);
        connected = true;
        Ui.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener);
        scheduleUpdate();
        worker.execute(() -> {
            UpdateChecker.check(this, false);
            String v = UpdateChecker.available(this);
            if (v != null) ui.post(() -> Toast.makeText(this,
                    "Speecher: גרסה חדשה " + v + " זמינה. פתח את Speecher לעדכון.", Toast.LENGTH_LONG).show());
        });
    }

    private boolean connected;

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> ui.post(() -> {
                if (!connected) return;
                if (Ui.KEY_THEME.equals(key)) {          // dark/light switched in Settings
                    Ui.applyTheme(this);
                    bubble.setBackground(Ui.round(this, Ui.KEY, 10));
                    bubble.invalidate();
                }
                if (screenT != null) screenT.sync();
            });

    /** Turned off in Accessibility: drop every overlay now; the window token is no longer valid. */
    @Override
    public boolean onUnbind(android.content.Intent intent) {
        connected = false;
        ui.removeCallbacks(update);
        Ui.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener);
        cancel();
        hideWave();
        hideBubble();
        hideMenu();
        if (screenT != null) screenT.hide();
        return super.onUnbind(intent);
    }

    private WindowManager.LayoutParams params(int size) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        return p;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        scheduleUpdate();
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        cancel();
        hideBubble();
        if (screenT != null) screenT.hide();
        hideWave();
        Ui.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener);
        worker.shutdownNow();
        super.onDestroy();
    }

    // ---------- following the keyboard ----------

    private void scheduleUpdate() {
        ui.removeCallbacks(update);
        ui.postDelayed(update, 80);
        ui.postDelayed(update, 400); // again after the keyboard's slide-in animation
    }

    private final Runnable update = this::update;

    private void update() {
        if (!connected) return;
        if (screenT != null) screenT.sync();
        if (dragging) return;
        AccessibilityWindowInfo win = null;
        List<AccessibilityWindowInfo> windows;
        try {
            windows = getWindows();
        } catch (RuntimeException ex) {
            return;
        }
        for (AccessibilityWindowInfo w : windows) {
            if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) { win = w; break; }
        }
        AccessibilityNodeInfo root = win == null ? null : win.getRoot();
        String pkg = root != null && root.getPackageName() != null ? root.getPackageName().toString() : "";
        Rect b = new Rect();
        if (win != null) win.getBoundsInScreen(b);
        if (win == null || pkg.equals(getPackageName()) || b.height() < Ui.dp(this, 150)) {
            hideBubble();
            hideMenu();
            if (state == TOGGLE) cancel(); // keyboard went away while recording
            return;
        }
        ime.set(b);
        Rect key = keyRect(root, b);
        int w = key.width(), h = key.height();
        bp.width = w;
        bp.height = h;
        bp.x = key.left;
        bp.y = key.top;
        if (bubbleShown) wm.updateViewLayout(bubble, bp);
        else {
            try {
                wm.addView(bubble, bp);
                bubbleShown = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "bubble overlay failed", e);
            }
        }
    }

    /**
     * Where the mic goes: the user's own spot (after dragging it), else the bottom-right corner of the
     * navigation bar under the keyboard, on top of Android's accessibility button.
     */
    private Rect keyRect(AccessibilityNodeInfo root, Rect b) {
        Rect screen = wm.getCurrentWindowMetrics().getBounds();
        int nav = screen.bottom - b.bottom;                     // navigation bar under the keyboard
        int size = nav >= Ui.dp(this, 36) ? Math.min(nav - Ui.dp(this, 4), Ui.dp(this, 48)) : Ui.dp(this, 44);
        float dx = Ui.prefs(this).getFloat(Ui.KEY_BUBBLE_DX, Float.NaN);
        float dy = Ui.prefs(this).getFloat(Ui.KEY_BUBBLE_DY, Float.NaN);
        int cx, cy;
        if (!Float.isNaN(dx) && !Float.isNaN(dy)) {
            cx = b.left + Math.round(dx * b.width());
            cy = b.bottom - Math.round(dy);
        } else if (nav >= Ui.dp(this, 36)) {
            cy = b.bottom + nav / 2;
            cx = screen.right - nav / 2;
        } else {
            cy = screen.bottom - size / 2 - Ui.dp(this, 4);
            cx = screen.right - size / 2 - Ui.dp(this, 8);
        }
        cx = Math.max(size / 2, Math.min(screen.right - size / 2, cx));
        cy = Math.max(size / 2, Math.min(screen.bottom - size / 2, cy));
        return new Rect(cx - size / 2, cy - size / 2, cx - size / 2 + size, cy - size / 2 + size);
    }

    private void hideBubble() {
        if (bubbleShown) {
            wm.removeViewImmediate(bubble);
            bubbleShown = false;
        }
    }

    // ---------- touch: tap = start/stop, long press = translate menu, drag = move ----------

    private final Runnable longPress = () -> {
        if (state == IDLE && !dragging) {
            longPressed = true;
            bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showMenu();
        }
    };

    private boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                downPx = bp.x;
                downPy = bp.y;
                dragging = false;
                longPressed = false;
                pressedAt = SystemClock.uptimeMillis();
                if (state == IDLE) ui.postDelayed(longPress, LONG_PRESS_MS);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float mx = e.getRawX() - downX, my = e.getRawY() - downY;
                if (!dragging && !longPressed && state == IDLE && Math.hypot(mx, my) > Ui.dp(this, 14)) {
                    dragging = true; // a drag moves the button
                    ui.removeCallbacks(longPress);
                    hideMenu();
                }
                if (dragging) {
                    bp.x = downPx + Math.round(mx);
                    bp.y = downPy + Math.round(my);
                    wm.updateViewLayout(bubble, bp);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                ui.removeCallbacks(longPress);
                if (dragging) {
                    dragging = false;
                    float cx = bp.x + bp.width / 2f, cy = bp.y + bp.height / 2f;
                    Ui.prefs(this).edit()
                            .putFloat(Ui.KEY_BUBBLE_DX, Math.max(0, Math.min(1, (cx - ime.left) / Math.max(1, ime.width()))))
                            .putFloat(Ui.KEY_BUBBLE_DY, ime.bottom - cy)
                            .apply();
                    return true;
                }
                if (longPressed || e.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
                if (menuShown) {           // tapping the mic again closes the menu
                    hideMenu();
                    return true;
                }
                if (state == IDLE) {
                    start();               // in the current mode (translation stays as chosen)
                } else if (state == TOGGLE && SystemClock.uptimeMillis() - startedAt > 300) {
                    stop();
                }
                return true;
            default:
                return true;
        }
    }

    // ---------- translate menu ----------

    private void showMenu() {
        hideMenu();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(this, 0xF41D1D22, 14));
        int p = Ui.dp(this, 6);
        box.setPadding(p, p, p, p);
        TextView title = Ui.text(this, "לתרגם ל…", 13, Ui.MUTED);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 4));
        box.addView(title);
        String[][] items = {{"en", "E · English"}, {"es", "S · Español"}, {"he", "H · עברית"}, {"", "בלי תרגום"}};
        for (String[] it : items) {
            boolean current = it[0].isEmpty() ? target == null : it[0].equals(target);
            TextView t = Ui.text(this, (current ? "✓ " : "") + it[1], 16, current ? Ui.OK : Ui.FG);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.keyBg(this, Ui.KEY, Ui.KEY_PRESSED, 10));
            t.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
            t.setOnClickListener(v -> {
                hideMenu();
                target = it[0].isEmpty() ? null : it[0];
                Ui.prefs(this).edit().putString(Ui.KEY_TRANSLATE, target).apply();
                bubble.setBadge(letter(target));
                if (target != null) start(); // picked a language: start talking right away
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 132), -2);
            lp.topMargin = Ui.dp(this, 4);
            box.addView(t, lp);
        }
        box.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_OUTSIDE) hideMenu();
            return false;
        });
        WindowManager.LayoutParams mp = params(WindowManager.LayoutParams.WRAP_CONTENT);
        mp.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int sw = wm.getCurrentWindowMetrics().getBounds().right;
        mp.x = Math.max(Ui.dp(this, 4), Math.min(sw - box.getMeasuredWidth() - Ui.dp(this, 4),
                bp.x + bp.width - box.getMeasuredWidth()));
        mp.y = Math.max(0, bp.y - box.getMeasuredHeight() - Ui.dp(this, 6));
        wm.addView(box, mp);
        menu = box;
        menuShown = true;
        ui.removeCallbacks(hideMenuLater);
        ui.postDelayed(hideMenuLater, 8000);
    }

    private final Runnable hideMenuLater = this::hideMenu;

    /** H / E / S for the chosen translation language, nothing when not translating. */
    private static String letter(String lang) {
        if ("he".equals(lang)) return "H";
        if ("en".equals(lang)) return "E";
        if ("es".equals(lang)) return "S";
        return null;
    }

    private void hideMenu() {
        ui.removeCallbacks(hideMenuLater);
        if (menuShown && menu != null) {
            wm.removeViewImmediate(menu);
        }
        menuShown = false;
        menu = null;
    }

    // ---------- recording ----------

    private void start() {
        if (Ui.apiKey(this).isEmpty()) {
            say("אין מפתח Groq. פתח את Speecher להגדרה", Ui.ACCENT, 3000);
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            say("אין הרשאת מיקרופון. פתח את Speecher", Ui.ACCENT, 3000);
            return;
        }
        Recorder r = new Recorder();
        try {
            r.start(new Recorder.Listener() {
                @Override
                public void onLevel(float level) {
                    ui.post(() -> {
                        bubble.setLevel(level);
                        if (waveShown) wave.push(level);
                    });
                }

                @Override
                public void onLimit() {
                    ui.post(() -> { if (recorder != null) stop(); });
                }
            });
        } catch (RuntimeException ex) {
            say("המיקרופון לא זמין", Ui.ACCENT, 2500);
            return;
        }
        recorder = r;
        state = TOGGLE;
        startedAt = SystemClock.uptimeMillis();
        bubble.setState(MicButton.RECORDING);
        bubble.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        showWave();
    }

    // ---------- the recording wave above the text box ----------

    private void showWave() {
        if (wave == null) wave = new WaveBar(this);
        wave.reset();
        WindowManager.LayoutParams p = waveParams();
        try {
            if (waveShown) wm.updateViewLayout(wave, p);
            else {
                wave.setAlpha(0f);
                wave.setScaleX(0.96f);
                wm.addView(wave, p);
                waveShown = true;
            }
            wave.animate().alpha(1f).scaleX(1f).setDuration(180).start();
        } catch (RuntimeException e) {
            Log.w(TAG, "wave overlay failed", e);
        }
    }

    private void hideWave() {
        if (!waveShown) return;
        waveShown = false;
        wave.animate().cancel();
        try {
            wm.removeViewImmediate(wave);
        } catch (RuntimeException ignored) {
            // already gone
        }
    }

    /** Just above the box being typed in when it sits near the keyboard (chats), else just above the keyboard. */
    private WindowManager.LayoutParams waveParams() {
        Rect screen = wm.getCurrentWindowMetrics().getBounds();
        Rect kb = ime.isEmpty() ? new Rect(0, screen.bottom * 2 / 3, screen.right, screen.bottom) : ime;
        int h = Ui.dp(this, 46), gap = Ui.dp(this, 10);
        int w = Math.min(kb.width() - Ui.dp(this, 32), Ui.dp(this, 440));
        int y = kb.top - h - gap;
        try {
            AccessibilityNodeInfo f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (f != null) {
                Rect fr = new Rect();
                f.getBoundsInScreen(fr);
                if (fr.bottom <= kb.top + gap && fr.top > kb.top - Ui.dp(this, 240) && fr.top - h - gap > Ui.dp(this, 48)) {
                    y = fr.top - h - gap;
                }
            }
        } catch (RuntimeException ignored) {
            // no focus info: stay above the keyboard
        }
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = kb.centerX() - w / 2;
        p.y = Math.max(Ui.dp(this, 48), y);
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        return p;
    }

    private void cancel() {
        if (recorder != null) {
            recorder.stop();
            recorder = null;
        }
        if (state == TOGGLE) {
            state = IDLE;
            bubble.setState(MicButton.IDLE);
            hideWave();
        }
    }

    private void stop() {
        Recorder r = recorder;
        recorder = null;
        byte[] pcm = r == null ? new byte[0] : r.stop();
        bubble.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (pcm.length < MIN_BYTES) {
            state = IDLE;
            bubble.setState(MicButton.IDLE);
            hideWave();

            return;
        }
        if (silent(pcm)) Log.w(TAG, "recording is digital silence: microphone blocked in the background?");
        state = BUSY;
        bubble.setState(MicButton.BUSY);
        if (waveShown) wave.setState(WaveBar.BUSY);
        String to = target;
        int gen = ++generation;
        worker.execute(() -> {
            GroqClient.Result res = null;
            String err = null;
            try {
                res = Speech.fromPcm(this, pcm, to);
            } catch (GroqClient.GroqException ex) {
                err = SpeecherIME.apiError(ex);
            } catch (UnknownHostException ex) {
                err = "אין חיבור לאינטרנט";
            } catch (IOException ex) {
                err = "תקלת רשת: " + ex.getMessage();
            } catch (RuntimeException ex) {
                err = "תשובה לא צפויה מ-Groq";
            }
            GroqClient.Result fres = res;
            String ferr = err;
            ui.post(() -> {
                if (gen != generation) return;
                state = IDLE;
                bubble.setState(MicButton.IDLE);
                hideWave();
                if (ferr != null) say(ferr, Ui.ACCENT, 4000);
                else deliver(fres, silent(pcm));
            });
        });
    }

    private static boolean silent(byte[] pcm) {
        for (int i = 0; i < pcm.length; i += 2) if (pcm[i] != 0 || pcm[i + 1] != 0) return false;
        return true;
    }

    private void deliver(GroqClient.Result r, boolean silentAudio) {
        if (r.text.isEmpty()) {
            if (silentAudio) say("המיקרופון לא הקליט", Ui.ACCENT, 2500);
            return;
        }
        if (r.translateFailed) say("התרגום נכשל, נכתב בשפה המקורית", Ui.ACCENT, 3000);
        setClip(r.text);
        boolean inserted = insert(r.text);
        if (!inserted) Toast.makeText(this, "Speecher: הטקסט הועתק ללוח", Toast.LENGTH_SHORT).show();
    }

    // ---------- text output ----------

    private boolean insert(String text) {
        AccessibilityNodeInfo n = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (n == null || !n.isEditable()) return false;
        if (n.isPassword()) return false;
        CharSequence cur = n.isShowingHintText() ? "" : n.getText();
        String base = cur == null ? "" : cur.toString();
        int st = n.getTextSelectionStart(), en = n.getTextSelectionEnd();
        if (st < 0 || st > base.length()) st = en = base.length();
        if (en < st || en > base.length()) en = st;
        String t = text;
        if (st > 0 && !Character.isWhitespace(base.charAt(st - 1))) t = " " + t;

        // Paste keeps the app's own formatting and cursor handling.
        if (!t.equals(text)) setClip(t);
        boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        if (!t.equals(text)) ui.postDelayed(() -> setClip(text), 500);
        if (ok) return true;

        // Fallback: write the whole field.
        String nt = base.substring(0, st) + t + base.substring(en);
        Bundle a = new Bundle();
        a.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, nt);
        ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, a);
        if (ok) {
            Bundle s = new Bundle();
            s.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, st + t.length());
            s.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, st + t.length());
            n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, s);
        }
        return ok;
    }

    private void setClip(String text) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Speecher", text));
    }

    // ---------- messages: errors only, nothing while recording ----------

    private void say(String text, int color, long hideAfterMs) {
        if (color == Ui.ACCENT && hideAfterMs > 0) Toast.makeText(this, "Speecher: " + text, Toast.LENGTH_SHORT).show();
    }
}
