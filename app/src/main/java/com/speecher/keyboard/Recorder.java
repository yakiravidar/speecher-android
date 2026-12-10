package com.speecher.keyboard;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;

/** Records 16 kHz mono 16-bit PCM from the microphone on its own thread. */
final class Recorder {
    interface Listener {
        /** level 0..1, called on the recording thread about 20 times a second. */
        void onLevel(float level);
        /** Called on the recording thread if the hard time limit is reached. */
        void onLimit();
    }

    static final int MAX_SECONDS = 600; // 10 minutes, well under Groq's 25 MB upload limit

    private final ByteArrayOutputStream pcm = new ByteArrayOutputStream(32000 * 30);
    private AudioRecord rec;
    private Thread thread;
    private volatile boolean running;

    @SuppressLint("MissingPermission") // checked by the caller
    void start(Listener l) throws IllegalStateException {
        int rate = GroqClient.SAMPLE_RATE;
        int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int size = Math.max(min, rate); // >= 0.5 s buffer
        AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
        if (r.getState() != AudioRecord.STATE_INITIALIZED) {
            r.release();
            throw new IllegalStateException("microphone unavailable");
        }
        r.startRecording();
        if (r.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
            r.release();
            throw new IllegalStateException("microphone busy");
        }
        rec = r;
        running = true;
        thread = new Thread(() -> loop(l), "speecher-rec");
        thread.start();
    }

    private void loop(Listener l) {
        byte[] buf = new byte[1600]; // 50 ms
        int limit = MAX_SECONDS * 32000;
        while (running) {
            int n = rec.read(buf, 0, buf.length);
            if (n <= 0) continue;
            synchronized (pcm) {
                pcm.write(buf, 0, n);
            }
            double sum = 0;
            for (int i = 0; i + 1 < n; i += 2) {
                short s = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8));
                sum += (double) s * s;
            }
            double rms = Math.sqrt(sum / Math.max(1, n / 2)) / 32768.0;
            // speech is roughly 0.01..0.3 rms; map to 0..1 on a log-ish scale
            float level = (float) Math.max(0, Math.min(1, (Math.log10(rms + 1e-5) + 3.2) / 2.6));
            l.onLevel(level);
            if (pcm.size() >= limit) {
                running = false;
                l.onLimit();
            }
        }
    }

    /** Stops and returns everything recorded. Safe to call more than once. */
    byte[] stop() {
        running = false;
        if (thread != null) {
            try {
                thread.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
        if (rec != null) {
            try {
                rec.stop();
            } catch (IllegalStateException ignored) {
                // already stopped
            }
            rec.release();
            rec = null;
        }
        synchronized (pcm) {
            byte[] out = pcm.toByteArray();
            pcm.reset();
            return out;
        }
    }
}
