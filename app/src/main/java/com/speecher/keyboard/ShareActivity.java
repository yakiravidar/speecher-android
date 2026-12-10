package com.speecher.keyboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Share" a voice message (WhatsApp, Telegram, a recording...) to Speecher: it shows the text,
 * and can translate it, copy it or share it on.
 */
public class ShareActivity extends Activity {
    private static final int MAX_BYTES = 24 * 1024 * 1024; // Groq's upload limit is 25 MB
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView status, body;
    private GroqClient.Upload upload;
    private String original = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);
        Ui.styleWindow(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 20);
        col.setPadding(p, p, p, p);
        scroll.addView(col);

        TextView title = Ui.text(this, "● תמלול הודעה קולית", 22, Ui.FG);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        col.addView(title);
        status = Ui.text(this, "מתמלל…", 14, Ui.MUTED);
        col.addView(status, lp(8));
        body = Ui.text(this, "", 18, Ui.FG);
        body.setTextIsSelectable(true);
        body.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        body.setBackground(Ui.round(this, Ui.KEY, 12));
        int q = Ui.dp(this, 14);
        body.setPadding(q, q, q, q);
        col.addView(body, lp(12));

        LinearLayout tr = new LinearLayout(this);
        tr.addView(Ui.button(this, "תרגם לעברית", false, v -> run("he")), weight());
        tr.addView(gap());
        tr.addView(Ui.button(this, "English", false, v -> run("en")), weight());
        tr.addView(gap());
        tr.addView(Ui.button(this, "Español", false, v -> run("es")), weight());
        col.addView(tr, lp(12));
        LinearLayout act = new LinearLayout(this);
        act.addView(Ui.button(this, "העתק", true, v -> copy()), weight());
        act.addView(gap());
        act.addView(Ui.button(this, "שתף", false, v -> share()), weight());
        act.addView(gap());
        act.addView(Ui.button(this, "מקור", false, v -> body.setText(original)), weight());
        col.addView(act, lp(8));
        setContentView(scroll);

        if (Ui.apiKey(this).isEmpty()) {
            status.setText("אין מפתח Groq. פתח את Speecher והדבק מפתח קודם.");
            status.setTextColor(Ui.ACCENT);
            return;
        }
        Uri uri = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri == null) {
            status.setText("לא התקבל קובץ שמע.");
            status.setTextColor(Ui.ACCENT);
            return;
        }
        worker.execute(() -> {
            try {
                upload = read(uri);
                ui.post(() -> run(null));
            } catch (IOException | RuntimeException e) {   // SecurityException: no permission to read it
                ui.post(() -> {
                    status.setText("לא הצלחתי לקרוא את הקובץ. נסה לשתף שוב מהאפליקציה עצמה.");
                    status.setTextColor(Ui.ACCENT);
                });
            }
        });
    }

    /** translateTo null = just transcribe (with punctuation). */
    private void run(String translateTo) {
        if (upload == null) return;
        if (translateTo != null && original.isEmpty()) return;
        status.setText(translateTo == null ? "מתמלל…" : "מתרגם…");
        status.setTextColor(Ui.MUTED);
        worker.execute(() -> {
            String text = null, err = null;
            try {
                if (translateTo == null) {
                    GroqClient.Result r = Speech.fromFile(this, upload, null);
                    original = r.text;
                    text = r.text;
                } else {
                    text = GroqClient.translate(original, translateTo, Ui.apiKey(this));
                }
            } catch (GroqClient.GroqException e) {
                err = SpeecherIME.apiError(e);
            } catch (UnknownHostException e) {
                err = "אין חיבור לאינטרנט";
            } catch (IOException | RuntimeException e) {
                err = "התמלול נכשל: " + e.getMessage();
            }
            String t = text, er = err;
            ui.post(() -> {
                if (er != null) {
                    status.setText(er);
                    status.setTextColor(Ui.ACCENT);
                } else if (t == null || t.isEmpty()) {
                    status.setText("לא זוהה דיבור בהודעה.");
                } else {
                    status.setText(translateTo == null ? "✓ תומלל" : "✓ תורגם");
                    status.setTextColor(Ui.OK);
                    body.setText(t);
                }
            });
        });
    }

    private GroqClient.Upload read(Uri uri) throws IOException {
        String name = "voice.ogg";
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
        } catch (RuntimeException ignored) {
            // some apps don't answer the query
        }
        String mime = getContentResolver().getType(uri);
        if (mime == null) mime = "audio/ogg";
        name = withExtension(name, mime);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("empty");
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BYTES) throw new IOException("הקובץ גדול מ-24MB");
            }
        }
        return new GroqClient.Upload(out.toByteArray(), name, mime, 0);
    }

    /** Groq picks the decoder by file extension: make sure there is a sensible one. */
    static String withExtension(String name, String mime) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String ext : new String[]{".ogg", ".opus", ".mp3", ".m4a", ".mp4", ".wav", ".flac", ".webm", ".aac", ".amr", ".3gp"}) {
            if (n.endsWith(ext)) return n.endsWith(".aac") || n.endsWith(".amr") || n.endsWith(".3gp") ? name + ".m4a" : name;
        }
        String m = mime.toLowerCase(Locale.ROOT);
        if (m.contains("opus")) return name + ".opus";
        if (m.contains("ogg")) return name + ".ogg";
        if (m.contains("mpeg") || m.contains("mp3")) return name + ".mp3";
        if (m.contains("wav")) return name + ".wav";
        if (m.contains("webm")) return name + ".webm";
        return name + ".m4a";
    }

    private void copy() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        cm.setPrimaryClip(ClipData.newPlainText("Speecher", body.getText()));
        Toast.makeText(this, "הועתק", Toast.LENGTH_SHORT).show();
    }

    private void share() {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body.getText().toString());
        startActivity(Intent.createChooser(i, "שתף טקסט"));
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(this, top);
        return l;
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private View gap() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        return v;
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
