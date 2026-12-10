package com.speecher.keyboard;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Speecher keyboard: one big microphone button.
 * Hold it to talk (release to finish), or tap once to start and tap again to stop.
 * The text goes into the focused field and is also copied to the clipboard.
 */
public class SpeecherIME extends InputMethodService {
    private static final long HOLD_MS = 450;      // pressed longer than this = push-to-talk
    private static final int MIN_BYTES = 16000;   // 0.5 s of audio
    private static final int MODE_NONE = 0, MODE_HOLD = 1, MODE_TOGGLE = 2;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private MicButton mic;
    private TextView status, badge;
    private Recorder recorder;
    private int mode = MODE_NONE;
    private long pressedAt, startedAt;
    private boolean busy;
    private int generation;          // bumps on cancel, so late results are ignored
    private byte[] failedPcm;        // kept after a network/API error so the user can retry
    private String lastLang;

    // ---------- lifecycle ----------

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false; // never take over the whole screen in landscape
    }

    @Override
    public View onCreateInputView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); // keys stay in the same place in Hebrew too
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(this, 8);
        root.setPadding(p, p / 2, p, p);

        // top bar: language badge | status | settings
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        badge = Ui.text(this, lastLang == null ? "AUTO" : badgeText(lastLang), 12, Ui.MUTED);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(outline());
        badge.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
        top.addView(badge, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 24)));

        status = Ui.text(this, "", 14, Ui.FG);
        status.setGravity(Gravity.CENTER);
        status.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        status.setMaxLines(2);
        status.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        status.setOnClickListener(v -> onStatusTap());
        top.addView(status, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));

        ImageView gear = Ui.iconKey(this, R.drawable.ic_settings, "Settings");
        gear.setBackground(Ui.keyBg(this, Ui.BG, Ui.KEY_PRESSED, 18));
        gear.setColorFilter(Ui.MUTED);
        gear.setOnClickListener(v -> openSettings());
        top.addView(gear, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        root.addView(top, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));

        // the microphone
        FrameLayout micArea = new FrameLayout(this);
        mic = new MicButton(this);
        mic.setOnTouchListener(this::onMicTouch);
        micArea.addView(mic, new FrameLayout.LayoutParams(Ui.dp(this, 170), Ui.dp(this, 170), Gravity.CENTER));
        root.addView(micArea, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 172)));

        // bottom keys: switch keyboard | space | backspace | enter
        LinearLayout keys = new LinearLayout(this);
        int gap = Ui.dp(this, 4);
        int h = Ui.dp(this, 52);

        ImageView sw = Ui.iconKey(this, R.drawable.ic_keyboard, "Switch keyboard");
        sw.setOnClickListener(v -> switchBack());
        sw.setOnLongClickListener(v -> { picker(); return true; });
        keys.addView(sw, keyLp(Ui.dp(this, 64), h, 0, gap));

        TextView space = Ui.text(this, "רווח", 15, Ui.MUTED);
        space.setGravity(Gravity.CENTER);
        space.setBackground(Ui.keyBg(this, Ui.KEY, Ui.KEY_PRESSED, 10));
        space.setClickable(true);
        space.setOnClickListener(v -> { tap(v); commit(" "); });
        keys.addView(space, keyLp(0, h, 1, gap));

        ImageView del = Ui.iconKey(this, R.drawable.ic_backspace, "Backspace");
        del.setOnTouchListener(new Repeater(() -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)));
        keys.addView(del, keyLp(Ui.dp(this, 64), h, 0, gap));

        ImageView enter = Ui.iconKey(this, R.drawable.ic_enter, "Enter");
        enter.setOnClickListener(v -> { tap(v); enter(); });
        keys.addView(enter, keyLp(Ui.dp(this, 64), h, 0, 0));
        root.addView(keys, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, h));

        showIdle();
        return root;
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        // dark navigation bar under the dark keyboard
        try {
            android.view.Window w = getWindow().getWindow();
            if (w != null) {
                w.setNavigationBarColor(Ui.BG);
                if (android.os.Build.VERSION.SDK_INT >= 30 && w.getInsetsController() != null) {
                    w.getInsetsController().setSystemBarsAppearance(0,
                            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                }
            }
        } catch (RuntimeException ignored) {
            // cosmetic only
        }
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        ui.removeCallbacks(autoStart);
        if (!busy && mode == MODE_NONE) {
            showIdle();
            // Opened to dictate: start listening right away (setting, on by default)
            if (!restarting && Ui.prefs(this).getBoolean(Ui.KEY_AUTO_START, true)) ui.postDelayed(autoStart, 250);
        }
    }

    private final Runnable autoStart = () -> {
        if (!busy && mode == MODE_NONE && isInputViewShown() && Ui.hasMicAndKey(this)) startRecording(true);
    };

    @Override
    public void onFinishInputView(boolean finishingInput) {
        super.onFinishInputView(finishingInput);
        ui.removeCallbacks(autoStart);
        cancelRecording();
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        cancelRecording();
    }

    @Override
    public void onDestroy() {
        cancelRecording();
        worker.shutdownNow();
        super.onDestroy();
    }

    // ---------- microphone ----------

    private boolean onMicTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (busy) return true;
                if (mode == MODE_NONE) {
                    pressedAt = SystemClock.uptimeMillis();
                    startRecording(false);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (mode == MODE_HOLD) {
                    // first release: short press -> keep recording until the next tap; long press -> finish now
                    if (SystemClock.uptimeMillis() - pressedAt < HOLD_MS && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        mode = MODE_TOGGLE;
                        updateRecordingStatus();
                    } else {
                        stopAndTranscribe();
                    }
                } else if (mode == MODE_TOGGLE && e.getActionMasked() == MotionEvent.ACTION_UP
                        && SystemClock.uptimeMillis() - startedAt > 300) {
                    stopAndTranscribe();
                }
                return true;
            default:
                return true;
        }
    }

    /** auto: started by opening the keyboard, so it runs until the next tap. */
    private void startRecording(boolean auto) {
        if (Ui.apiKey(this).isEmpty()) {
            say("אין מפתח Groq · הקש כאן להגדרה", Ui.ACCENT);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            say("צריך הרשאת מיקרופון · הקש כאן", Ui.ACCENT);
            return;
        }
        Recorder r = new Recorder();
        try {
            r.start(new Recorder.Listener() {
                @Override
                public void onLevel(float level) {
                    ui.post(() -> { if (mic != null) mic.setLevel(level); });
                }

                @Override
                public void onLimit() {
                    ui.post(() -> { if (recorder != null) stopAndTranscribe(); });
                }
            });
        } catch (RuntimeException ex) {
            say("המיקרופון לא זמין (אולי בשימוש באפליקציה אחרת)", Ui.ACCENT);
            return;
        }
        recorder = r;
        failedPcm = null;
        mode = auto ? MODE_TOGGLE : MODE_HOLD;
        startedAt = SystemClock.uptimeMillis();
        mic.setState(MicButton.RECORDING);
        mic.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        ticker.run();
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (mode == MODE_NONE) return;
            updateRecordingStatus();
            ui.postDelayed(this, 250);
        }
    };

    private void updateRecordingStatus() {
        long s = (SystemClock.uptimeMillis() - startedAt) / 1000;
        String t = String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
        say("מקליט " + t + (mode == MODE_TOGGLE ? " · הקש לסיום" : " · שחרר לסיום"), Ui.ACCENT);
    }

    private void cancelRecording() {
        ui.removeCallbacks(ticker);
        if (recorder != null) {
            recorder.stop();
            recorder = null;
        }
        if (mode != MODE_NONE) {
            mode = MODE_NONE;
            if (mic != null) mic.setState(MicButton.IDLE);
            showIdle();
        }
    }

    private void stopAndTranscribe() {
        ui.removeCallbacks(ticker);
        mode = MODE_NONE;
        Recorder r = recorder;
        recorder = null;
        byte[] pcm = r == null ? new byte[0] : r.stop();
        mic.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (pcm.length < MIN_BYTES) {
            mic.setState(MicButton.IDLE);
            say("קצר מדי · החזק תוך כדי דיבור, או הקש פעם להתחלה ופעם לסיום", Ui.MUTED);
            return;
        }
        transcribe(pcm);
    }

    private void transcribe(byte[] pcm) {
        busy = true;
        mic.setState(MicButton.BUSY);
        say("מתמלל…", Ui.FG);
        String key = Ui.apiKey(this);
        int gen = ++generation;
        worker.execute(() -> {
            GroqClient.Result res = null;
            String err = null;
            try {
                res = GroqClient.transcribe(pcm, key);
            } catch (GroqClient.GroqException ex) {
                err = apiError(ex);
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
                busy = false;
                if (mic != null) mic.setState(MicButton.IDLE);
                if (ferr != null) {
                    failedPcm = pcm;
                    say(ferr + " · הקש כאן לנסות שוב", Ui.ACCENT);
                } else {
                    deliver(fres);
                }
            });
        });
    }

    private void deliver(GroqClient.Result r) {
        lastLang = r.language;
        if (badge != null) {
            badge.setText(badgeText(r.language));
            badge.setTextColor(Ui.FG);
        }
        if (r.text.isEmpty()) {
            say("לא נשמע דיבור", Ui.MUTED);
            return;
        }
        boolean copied = copyToClipboard(r.text);
        boolean inserted = isInputViewShown() && commitDictation(r.text);
        String where = inserted ? (copied ? "✓ הוכנס והועתק" : "✓ הוכנס") : (copied ? "✓ הועתק ללוח" : "לא הוכנס");
        String note = r.retried ? " · זוהה " + GroqClient.str(r.detectedRaw) + ", נשלח שוב כ" + langName(r.language) : "";
        say(where + " · " + langName(r.language) + note, Ui.OK);
        if (!inserted) Toast.makeText(this, "Speecher: הטקסט הועתק ללוח", Toast.LENGTH_SHORT).show();
        if (inserted && Ui.prefs(this).getBoolean(Ui.KEY_AUTO_RETURN, true)) {
            // back to the previous keyboard (e.g. Samsung) once the text is in
            ui.postDelayed(() -> { if (!busy && mode == MODE_NONE) switchBack(); }, 700);
        }
        ui.postDelayed(() -> { if (!busy && mode == MODE_NONE && failedPcm == null) showIdle(); }, 4000);
    }

    // ---------- text output ----------

    private boolean commitDictation(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        CharSequence before = ic.getTextBeforeCursor(1, 0);
        String t = text;
        if (before != null && before.length() > 0 && !Character.isWhitespace(before.charAt(0))) t = " " + t;
        return ic.commitText(t, 1);
    }

    private void commit(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s, 1);
    }

    private boolean copyToClipboard(String text) {
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei != null && isPassword(ei.inputType)) return false; // never put passwords on the clipboard
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm == null) return false;
        ClipData clip = ClipData.newPlainText("Speecher", text);
        cm.setPrimaryClip(clip);
        return true;
    }

    private static boolean isPassword(int type) {
        int cls = type & InputType.TYPE_MASK_CLASS, v = type & InputType.TYPE_MASK_VARIATION;
        return (cls == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
                || (cls == InputType.TYPE_CLASS_NUMBER && v == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }

    private void enter() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ic == null) return;
        if (ei != null) {
            int action = ei.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noAction = (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            boolean multiLine = (ei.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
            if (!noAction && !multiLine && action != EditorInfo.IME_ACTION_NONE
                    && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action);
                return;
            }
        }
        sendKeyChar('\n');
    }

    // ---------- keyboard switching / settings ----------

    private void switchBack() {
        if (!switchToPreviousInputMethod()) picker();
    }

    private void picker() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.showInputMethodPicker();
    }

    private void openSettings() {
        Intent i = new Intent(this, SettingsActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    private void onStatusTap() {
        if (busy || mode != MODE_NONE) return;
        if (failedPcm != null) {
            byte[] p = failedPcm;
            failedPcm = null;
            transcribe(p);
            return;
        }
        if (Ui.apiKey(this).isEmpty()
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            openSettings();
        }
    }

    // ---------- status ----------

    private void showIdle() {
        if (status == null) return;
        if (Ui.apiKey(this).isEmpty()) {
            say("אין מפתח Groq · הקש כאן להגדרה", Ui.ACCENT);
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            say("צריך הרשאת מיקרופון · הקש כאן", Ui.ACCENT);
        } else {
            say("החזק לדיבור · או הקש להתחלה ולעצירה", Ui.MUTED);
        }
    }

    private void say(String s, int color) {
        if (status == null) return;
        status.setText(s);
        status.setTextColor(color);
    }

    static String apiError(GroqClient.GroqException ex) {
        switch (ex.code) {
            case 401: return "מפתח ה-API נדחה (401), בדוק אותו בהגדרות";
            case 403: return "Groq חסם את הבקשה (403)";
            case 413: return "ההקלטה גדולה מדי";
            case 429: return "חריגה ממכסת Groq, נסה בעוד רגע";
            default: return ex.code >= 500 ? "תקלה בשרת של Groq (" + ex.code + ")" : ex.getMessage();
        }
    }

    static String badgeText(String lang) {
        if ("he".equals(lang)) return "עב";
        if ("en".equals(lang)) return "EN";
        if ("es".equals(lang)) return "ES";
        return "AUTO";
    }

    static String langName(String lang) {
        if ("he".equals(lang)) return "עברית";
        if ("en".equals(lang)) return "אנגלית";
        if ("es".equals(lang)) return "ספרדית";
        return String.valueOf(lang);
    }

    private android.graphics.drawable.GradientDrawable outline() {
        android.graphics.drawable.GradientDrawable g = Ui.round(this, Ui.BG, 12);
        g.setStroke(Ui.dp(this, 1), Ui.BORDER);
        return g;
    }

    private static LinearLayout.LayoutParams keyLp(int w, int h, float weight, int rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h, weight);
        lp.rightMargin = rightMargin;
        return lp;
    }

    private static void tap(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    /** Backspace: one delete on press, then repeats while held. */
    private final class Repeater implements View.OnTouchListener {
        private final Runnable action;
        private final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                action.run();
                ui.postDelayed(this, 50);
            }
        };

        Repeater(Runnable action) {
            this.action = action;
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    tap(v);
                    action.run();
                    ui.postDelayed(repeat, 400);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    ui.removeCallbacks(repeat);
                    return true;
                default:
                    return true;
            }
        }
    }
}
