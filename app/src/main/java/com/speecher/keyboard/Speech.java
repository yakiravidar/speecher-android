package com.speecher.keyboard;

import android.content.Context;
import android.util.Log;

import java.io.IOException;

/**
 * The one path every feature uses: compress -> transcribe (with the personal dictionary)
 * -> translate if asked, otherwise add punctuation. Runs on a worker thread.
 */
final class Speech {
    private static final String TAG = "Speecher";

    private Speech() {}

    /** A recording from the microphone (16 kHz mono PCM). translateTo: "he"/"en"/"es" or null. */
    static GroqClient.Result fromPcm(Context c, byte[] pcm, String translateTo) throws IOException {
        GroqClient.Upload u;
        try {
            u = new GroqClient.Upload(AacEncoder.encode(c, pcm), "speech.m4a", "audio/mp4", pcm.length / 32000.0);
        } catch (IOException e) {
            Log.w(TAG, "compression failed, sending WAV", e);
            u = GroqClient.Upload.wav(pcm);
        }
        try {
            return finish(c, GroqClient.transcribe(u, Ui.apiKey(c), dictionary(c)), translateTo);
        } catch (GroqClient.GroqException e) {
            if (e.code != 400 || u.name.endsWith(".wav")) throw e;
            Log.w(TAG, "Groq refused the m4a, retrying as WAV", e);   // never lose a dictation to compression
            return finish(c, GroqClient.transcribe(GroqClient.Upload.wav(pcm), Ui.apiKey(c), dictionary(c)), translateTo);
        }
    }

    /** An audio file shared from another app (e.g. a WhatsApp voice note). */
    static GroqClient.Result fromFile(Context c, GroqClient.Upload u, String translateTo) throws IOException {
        return finish(c, GroqClient.transcribe(u, Ui.apiKey(c), dictionary(c)), translateTo);
    }

    static GroqClient.Result finish(Context c, GroqClient.Result res, String translateTo) {
        if (res.text.isEmpty()) return res;
        String key = Ui.apiKey(c);
        if (translateTo != null && !translateTo.equals(res.language)) {
            try {
                res.text = GroqClient.translate(res.text, translateTo, key);
                res.language = translateTo;
                return res;   // the translation is already punctuated
            } catch (IOException e) {
                Log.w(TAG, "translate failed", e);
                res.translateFailed = true;
            }
        }
        if (Ui.prefs(c).getBoolean(Ui.KEY_PUNCTUATION, true)) res.text = GroqClient.punctuate(res.text, key);
        return res;
    }

    /** The user's own words, one per line, sent to Whisper as spelling hints. */
    static String dictionary(Context c) {
        String raw = Ui.prefs(c).getString(Ui.KEY_DICTIONARY, "");
        StringBuilder b = new StringBuilder();
        for (String w : raw.split("\n")) {
            if (w.trim().isEmpty()) continue;
            if (b.length() > 0) b.append(", ");
            b.append(w.trim());
        }
        return b.length() == 0 ? null : b.toString();
    }
}
