package com.speecher.keyboard;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * The APK is installed by hand, so Android never updates it. Once a day this asks GitHub for the
 * latest release and remembers it; the settings screen and the floating mic then offer the update.
 */
final class UpdateChecker {
    static final String REPO = "yakiravidar/speecher-android";
    static final String APK_URL = "https://github.com/" + REPO + "/releases/latest/download/Speecher.apk";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String KEY_LATEST = "update_latest", KEY_CHECKED = "update_checked_at";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private UpdateChecker() {}

    /** Network call: run on a worker thread. force=true ignores the once-a-day limit. */
    static void check(Context c, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - Ui.prefs(c).getLong(KEY_CHECKED, 0) < DAY_MS) return;
        Ui.prefs(c).edit().putLong(KEY_CHECKED, now).apply();
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(API).openConnection();
            h.setConnectTimeout(10000);
            h.setReadTimeout(10000);
            h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setRequestProperty("User-Agent", GroqClient.USER_AGENT);
            try {
                if (h.getResponseCode() != 200) return;
                try (InputStream in = h.getInputStream()) {
                    Object j = Json.parse(new String(readAll(in), StandardCharsets.UTF_8));
                    Object tag = j instanceof Map ? ((Map<?, ?>) j).get("tag_name") : null;
                    if (tag != null) Ui.prefs(c).edit().putString(KEY_LATEST, tag.toString()).apply();
                }
            } finally {
                h.disconnect();
            }
        } catch (Exception ignored) {
            // offline or GitHub unreachable: try again tomorrow
        }
    }

    /** The newer version's tag (e.g. "v1.2") if one is available, else null. No network. */
    static String available(Context c) {
        String latest = Ui.prefs(c).getString(KEY_LATEST, null);
        return latest != null && newer(latest, current(c)) ? latest : null;
    }

    static String current(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "0";
        }
    }

    /** "v1.10" > "1.9"; anything unparsable counts as 0. */
    static boolean newer(String a, String b) {
        String[] x = a.replaceAll("^[vV]", "").split("\\."), y = b.replaceAll("^[vV]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        return o.toByteArray();
    }
}
