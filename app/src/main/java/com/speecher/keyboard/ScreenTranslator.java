package com.speecher.keyboard;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * A small "T" button at the top right of the screen. Tap: the text on the screen is translated
 * and shown in a panel. Long press: change the target language (H / E / S).
 * Reads the text through the accessibility tree, so no screenshot or screen-recording permission.
 */
final class ScreenTranslator {
    private static final int MAX_CHARS = 6000;
    private final AccessibilityService svc;
    private final WindowManager wm;
    private final ExecutorService worker;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView button;
    private LinearLayout panel;
    private TextView panelTitle, panelBody;
    private boolean shown, busy;
    private long downAt;
    private boolean longFired;

    ScreenTranslator(AccessibilityService svc, WindowManager wm, ExecutorService worker) {
        this.svc = svc;
        this.wm = wm;
        this.worker = worker;
    }

    // ---------- the T button ----------

    void sync() {
        boolean want = Ui.prefs(svc).getBoolean(Ui.KEY_SCREEN_T, true) && !Ui.apiKey(svc).isEmpty() && !ownAppInFront();
        if (want && !shown) show();
        else if (!want && shown) hide();
    }

    /** Hide T on Speecher's own screens (settings, voice notes, interpreter): nothing to translate there. */
    private boolean ownAppInFront() {
        try {
            AccessibilityNodeInfo r = svc.getRootInActiveWindow();
            return r != null && svc.getPackageName().contentEquals(String.valueOf(r.getPackageName()));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void show() {
        button = Ui.text(svc, "", 15, 0xFFFFFFFF);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(button.getTypeface(), android.graphics.Typeface.BOLD);
        button.setBackground(Ui.round(svc, 0xCC26262D, 18));
        button.setAlpha(0.85f);
        button.setContentDescription("Speecher: תרגם את המסך");
        label();
        button.setOnTouchListener(this::onTouch);
        int size = Ui.dp(svc, 36);
        WindowManager.LayoutParams p = params(size, size);
        p.gravity = Gravity.TOP | Gravity.END;
        p.x = Ui.dp(svc, 6);
        p.y = Ui.dp(svc, 90);
        try {
            wm.addView(button, p);
            shown = true;
        } catch (RuntimeException e) {
            // the accessibility service is being turned off: no window token any more
        }
    }

    void hide() {
        hidePanel();
        if (shown) {
            wm.removeViewImmediate(button);
            shown = false;
        }
    }

    private void label() {
        if (button != null) button.setText("T" + Ui.langLetter(target()).toLowerCase());
    }

    private String target() {
        return Ui.prefs(svc).getString(Ui.KEY_SCREEN_TO, "he");
    }

    private boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downAt = System.currentTimeMillis();
                longFired = false;
                ui.postDelayed(longPress, 500);
                return true;
            case MotionEvent.ACTION_UP:
                ui.removeCallbacks(longPress);
                if (!longFired) translateScreen();
                return true;
            case MotionEvent.ACTION_CANCEL:
                ui.removeCallbacks(longPress);
                return true;
            default:
                return true;
        }
    }

    private final Runnable longPress = this::onLongPress;

    private void onLongPress() {
        longFired = true;
        String next = "he".equals(target()) ? "en" : "en".equals(target()) ? "es" : "he";
        Ui.prefs(svc).edit().putString(Ui.KEY_SCREEN_TO, next).apply();
        label();
        button.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        Toast.makeText(svc, "תרגום מסך ל" + name(next), Toast.LENGTH_SHORT).show();
    }

    // ---------- translating ----------

    private void translateScreen() {
        if (busy) return;
        String text = screenText();
        if (text.trim().isEmpty()) {
            Toast.makeText(svc, "לא מצאתי טקסט על המסך", Toast.LENGTH_SHORT).show();
            return;
        }
        translate(text, target());
    }

    private void translate(String text, String to) {
        busy = true;
        showPanel("מתרגם ל" + name(to) + "…", "", text);
        worker.execute(() -> {
            String out, title;
            try {
                out = GroqClient.translateScreen(text, to, Ui.apiKey(svc));
                title = "המסך ב" + name(to);
            } catch (GroqClient.GroqException e) {
                out = SpeecherIME.apiError(e);
                title = "התרגום נכשל";
            } catch (IOException | RuntimeException e) {
                out = "אין חיבור או ש-Groq לא ענה. נסה שוב.";
                title = "התרגום נכשל";
            }
            String o = out, t = title;
            ui.post(() -> {
                busy = false;
                if (panel != null) {
                    panelTitle.setText(t);
                    panelBody.setTextDirection("he".equals(to) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
                    panelBody.setText(o);
                }
            });
        });
    }

    /** Visible text of the app windows (not keyboards, system bars or our own overlays), top to bottom. */
    private String screenText() {
        List<AccessibilityWindowInfo> windows;
        try {
            windows = svc.getWindows();
        } catch (RuntimeException e) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        int total = 0;
        for (AccessibilityWindowInfo w : windows) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null || svc.getPackageName().contentEquals(String.valueOf(root.getPackageName()))) continue;
            ArrayDeque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
            stack.push(root);
            while (!stack.isEmpty() && total < MAX_CHARS) {
                AccessibilityNodeInfo n = stack.pop();
                if (!n.isVisibleToUser()) continue;
                CharSequence t = n.getText();
                if (t == null || t.length() == 0) t = n.getContentDescription();
                if (t != null) {
                    String s = t.toString().trim();
                    if (s.length() > 1 && (lines.isEmpty() || !lines.get(lines.size() - 1).equals(s))) {
                        lines.add(s);
                        total += s.length() + 1;
                    }
                }
                for (int i = n.getChildCount() - 1; i >= 0; i--) {
                    AccessibilityNodeInfo ch = n.getChild(i);
                    if (ch != null) stack.push(ch);
                }
            }
        }
        StringBuilder b = new StringBuilder();
        for (String s : lines) {
            if (b.length() + s.length() > MAX_CHARS) break;
            b.append(s).append('\n');
        }
        return b.toString();
    }

    // ---------- the panel ----------

    private void showPanel(String title, String body, String source) {
        hidePanel();
        panel = new LinearLayout(svc);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(svc, 0xFF16161A, 16);
        bg.setStroke(Ui.dp(svc, 1), Ui.BORDER);
        panel.setBackground(bg);
        int p = Ui.dp(svc, 14);
        panel.setPadding(p, p, p, p);

        LinearLayout head = new LinearLayout(svc);
        head.setGravity(Gravity.CENTER_VERTICAL);
        panelTitle = Ui.text(svc, title, 16, Ui.FG);
        panelTitle.setTypeface(panelTitle.getTypeface(), android.graphics.Typeface.BOLD);
        head.addView(panelTitle, new LinearLayout.LayoutParams(0, -2, 1));
        for (String lang : new String[]{"he", "en", "es"}) {
            TextView l = small(Ui.langLetter(lang));
            l.setOnClickListener(v -> {
                Ui.prefs(svc).edit().putString(Ui.KEY_SCREEN_TO, lang).apply();
                label();
                translate(source, lang);
            });
            head.addView(l);
        }
        TextView copy = small("⧉");
        copy.setOnClickListener(v -> {
            svc.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Speecher", panelBody.getText()));
            Toast.makeText(svc, "הועתק", Toast.LENGTH_SHORT).show();
        });
        head.addView(copy);
        TextView close = small("✕");
        close.setOnClickListener(v -> hidePanel());
        head.addView(close);
        panel.addView(head);

        ScrollView sv = new ScrollView(svc);
        panelBody = Ui.text(svc, body, 15, Ui.FG);
        panelBody.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        panelBody.setLineSpacing(0, 1.15f);
        sv.addView(panelBody);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = Ui.dp(svc, 10);
        panel.addView(sv, lp);

        Rect screen = wm.getCurrentWindowMetrics().getBounds();
        WindowManager.LayoutParams wp = params(screen.width() - Ui.dp(svc, 24), Math.round(screen.height() * 0.6f));
        wp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        wp.y = Ui.dp(svc, 80);
        try {
            wm.addView(panel, wp);
        } catch (RuntimeException e) {
            panel = null;
        }
    }

    void hidePanel() {
        if (panel != null) {
            wm.removeViewImmediate(panel);
            panel = null;
        }
    }

    private TextView small(String s) {
        TextView t = Ui.text(svc, s, 15, Ui.FG);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.keyBg(svc, Ui.KEY, Ui.KEY_PRESSED, 8));
        int size = Ui.dp(svc, 34);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMarginStart(Ui.dp(svc, 6));
        t.setLayoutParams(lp);
        return t;
    }

    private WindowManager.LayoutParams params(int w, int h) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        return p;
    }

    private static String name(String code) {
        return "en".equals(code) ? "אנגלית" : "es".equals(code) ? "ספרדית" : "עברית";
    }
}
