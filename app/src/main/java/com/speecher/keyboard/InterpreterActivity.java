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
    private TextView myText, theirText;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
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
        top.addView(theirText, new LinearLayout.LayoutParams(-1, 0, 1));
        theirBtn = Ui.button(this, "", false, v -> toggle(false));
        top.addView(theirBtn, new LinearLayout.LayoutParams(-1, Ui.dp(this, 64)));
        root.addView(top, new LinearLayout.LayoutParams(-1, 0, 1));

        langBtn = Ui.button(this, "", false, v -> nextLanguage());
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(-1, -2);
        mid.topMargin = mid.bottomMargin = Ui.dp(this, 10);
        root.addView(langBtn, mid);

        LinearLayout bottom = half();
        myText = big();
        bottom.addView(myText, new LinearLayout.LayoutParams(-1, 0, 1));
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
        Recorder r = new Recorder();
        try {
            r.start(new Recorder.Listener() {
                @Override public void onLevel(float level) { }
                @Override public void onLimit() { ui.post(() -> toggle(me)); }
            });
        } catch (IllegalStateException | SecurityException e) {
            (me ? myText : theirText).setText("המיקרופון לא זמין");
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
                    speakerSide.setText(s);
                    listenerSide.setText(o);
                    speak(o, to);
                }
            });
        });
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
        l.setBackground(Ui.round(this, 0xFF1D1D22, 16));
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
