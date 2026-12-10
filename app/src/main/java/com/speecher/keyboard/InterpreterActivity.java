package com.speecher.keyboard;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Face-to-face interpreter. The phone lies between two people: the top half is turned toward the
 * other person. Each side taps its button, speaks, taps again; the other side sees the translation
 * in big letters and hears it read aloud.
 */
public class InterpreterActivity extends Activity {
    private static final String KEY_THEIRS = "interp_theirs";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Recorder recorder;
    private boolean recordingMine;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String mine = "he", theirs;
    private Button myBtn, theirBtn, langBtn;
    private TextView myText, theirText, myHint, theirHint;
    // the last exchange, so it can be corrected and re-translated, or replayed
    private String lastSaid, lastOut, lastTo;
    private boolean lastMe;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);
        Ui.styleWindow(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        theirs = Ui.prefs(this).getString(KEY_THEIRS, "es");
        tts = new TextToSpeech(this, s -> ttsReady = s == TextToSpeech.SUCCESS);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(this, 16);
        root.setPadding(p, p, p, p);

        // their half, upside down so the person across the table can read it
        LinearLayout top = half();
        top.setRotation(180f);
        theirText = big();
        theirText.setOnClickListener(v -> onTextTap(false));
        top.addView(theirText, new LinearLayout.LayoutParams(-1, 0, 1));
        theirHint = hint();
        top.addView(theirHint);
        theirBtn = Ui.button(this, "", false, v -> toggle(false));
        top.addView(theirBtn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 64)));
        root.addView(top, new LinearLayout.LayoutParams(-1, 0, 1));

        langBtn = Ui.button(this, "", false, v -> nextLanguage());
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(-1, -2);
        mid.topMargin = mid.bottomMargin = Ui.dp(this, 10);
        root.addView(langBtn, mid);

        LinearLayout bottom = half();
        myText = big();
        myText.setOnClickListener(v -> onTextTap(true));
        bottom.addView(myText, new LinearLayout.LayoutParams(-1, 0, 1));
        myHint = hint();
        bottom.addView(myHint);
        myBtn = Ui.button(this, "", true, v -> toggle(true));
        bottom.addView(myBtn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 64)));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        labels();

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
        if (Ui.apiKey(this).isEmpty()) myText.setText("אין מפתח Groq: הדבק אותו בהגדרות של Speecher.");
    }

    private void toggle(boolean me) {
        if (recorder != null) {
            if (recordingMine != me) return;  // the other side is still talking
            byte[] pcm = recorder.stop();
            recorder = null;
            labels();
            translate(pcm, me);
            return;
        }
        if (tts != null) tts.stop();
        myHint.setText("");
        theirHint.setText("");
        Recorder r = new Recorder();
        try {
            r.start(new Recorder.Listener() {
                @Override public void onLevel(float level) { }
                @Override public void onLimit() { ui.post(() -> toggle(me)); }
            });
        } catch (IllegalStateException | SecurityException e) {
            (me ? myText : theirText).setText(checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                    ? "צריך לאשר גישה למיקרופון" : "המיקרופון תפוס כרגע. נסה שוב בעוד רגע.");
            return;
        }
        recorder = r;
        recordingMine = me;
        labels();
    }

    private void translate(byte[] pcm, boolean me) {
        String to = me ? theirs : mine;
        TextView speakerSide = me ? myText : theirText, listenerSide = me ? theirText : myText;
        speakerSide.setText("…");
        worker.execute(() -> {
            String said = null, out = null, err = null;
            try {
                GroqClient.Result r = Speech.fromPcm(this, pcm, null);
                said = r.text;
                if (!said.isEmpty()) out = GroqClient.translate(said, to, Ui.apiKey(this));
            } catch (GroqClient.GroqException e) {
                err = SpeecherIME.apiError(e);
            } catch (IOException | RuntimeException e) {
                err = "תקלה: " + e.getMessage();
            }
            String s = said, o = out, er = err;
            ui.post(() -> {
                if (er != null) {
                    speakerSide.setText(er);
                } else if (o == null) {
                    speakerSide.setText("לא שמעתי. נסה שוב.");
                } else {
                    show(s, o, to, me);
                }
            });
        });
    }

    private void show(String said, String out, String to, boolean me) {
        lastSaid = said;
        lastOut = out;
        lastTo = to;
        lastMe = me;
        (me ? myText : theirText).setText(said);
        (me ? theirText : myText).setText(out);
        // hints in each reader's language: the speaker can fix the text, the listener can hear it again
        String speakerLang = me ? mine : theirs, listenerLang = to;
        (me ? myHint : theirHint).setText(editHint(speakerLang));
        (me ? theirHint : myHint).setText(replayHint(listenerLang));
        speak(out, to);
    }

    /** Speaker side: fix the transcription and translate again. Listener side: hear it again. */
    private void onTextTap(boolean mySide) {
        if (lastSaid == null || recorder != null) return;
        if (mySide != lastMe) {
            speak(lastOut, lastTo);
            return;
        }
        android.widget.EditText e = new android.widget.EditText(this);
        e.setText(lastSaid);
        e.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        e.setSelection(e.getText().length());
        int p = Ui.dp(this, 20);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(e);
        new android.app.AlertDialog.Builder(this, Ui.light
                ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("תיקון הטקסט")
                .setView(box)
                .setPositiveButton("תרגם והשמע", (d, w) -> retranslate(e.getText().toString().trim()))
                .setNegativeButton("ביטול", null)
                .show();
    }

    private void retranslate(String said) {
        if (said.isEmpty()) return;
        boolean me = lastMe;
        String to = lastTo;
        (me ? theirText : myText).setText("…");
        worker.execute(() -> {
            String out = null, err = null;
            try {
                out = GroqClient.translate(said, to, Ui.apiKey(this));
            } catch (GroqClient.GroqException e) {
                err = SpeecherIME.apiError(e);
            } catch (IOException | RuntimeException e) {
                err = "תקלה: " + e.getMessage();
            }
            String o = out, er = err;
            ui.post(() -> {
                if (er != null) (me ? theirText : myText).setText(er);
                else show(said, o, to, me);
            });
        });
    }

    private static String editHint(String lang) {
        return "es".equals(lang) ? "✎ Toca el texto para corregirlo" : "en".equals(lang) ? "✎ Tap the text to fix it"
                : "✎ הקש על הטקסט כדי לתקן ולתרגם מחדש";
    }

    private static String replayHint(String lang) {
        return "es".equals(lang) ? "🔊 Toca para escuchar otra vez" : "en".equals(lang) ? "🔊 Tap to hear it again"
                : "🔊 הקש כדי לשמוע שוב";
    }

    private TextView hint() {
        TextView t = Ui.text(this, "", 13, Ui.MUTED);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        t.setLayoutParams(lp);
        t.setPadding(0, 0, 0, Ui.dp(this, 8));
        return t;
    }

    private void speak(String text, String lang) {
        if (!ttsReady) return;
        Locale l = "he".equals(lang) ? new Locale("iw", "IL") : "es".equals(lang) ? new Locale("es", "ES") : Locale.US;
        if (tts.isLanguageAvailable(l) < TextToSpeech.LANG_AVAILABLE) return;  // no voice installed: text only
        tts.setLanguage(l);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "speecher");
    }

    private void nextLanguage() {
        if (recorder != null) return;
        theirs = "es".equals(theirs) ? "en" : "es";
        Ui.prefs(this).edit().putString(KEY_THEIRS, theirs).apply();
        labels();
    }

    private void labels() {
        boolean recMe = recorder != null && recordingMine, recThem = recorder != null && !recordingMine;
        myBtn.setText(recMe ? "■ סיימתי" : "● אני מדבר (עברית)");
        theirBtn.setText(recThem ? ("es".equals(theirs) ? "■ Terminé" : "■ Done")
                : ("es".equals(theirs) ? "● Hablar (español)" : "● Speak (English)"));
        langBtn.setText("השפה של הצד השני: " + ("es".equals(theirs) ? "ספרדית" : "אנגלית") + " · הקש להחלפה");
    }

    private LinearLayout half() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.round(this, Ui.CARD, 16));
        int p = Ui.dp(this, 12);
        l.setPadding(p, p, p, p);
        return l;
    }

    private TextView big() {
        TextView t = Ui.text(this, "", 26, Ui.FG);
        t.setGravity(Gravity.CENTER);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        return t;
    }

    @Override
    protected void onDestroy() {
        if (recorder != null) recorder.stop();
        if (tts != null) tts.shutdown();
        worker.shutdownNow();
        super.onDestroy();
    }
}
