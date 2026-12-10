package com.speecher.keyboard;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;

/**
 * Compresses a recording to AAC in an .m4a file (about 4 KB a second instead of 32 KB for WAV),
 * so uploads on mobile data are several times faster. Callers fall back to WAV if this throws.
 */
final class AacEncoder {
    private static final int RATE = GroqClient.SAMPLE_RATE;
    private static final int BIT_RATE = 32000;
    private static final long TIMEOUT_US = 10_000;

    private AacEncoder() {}

    static byte[] encode(Context c, byte[] pcm) throws IOException {
        if (pcm.length < RATE / 5) throw new IOException("too short to compress"); // < 0.1 s
        File f = File.createTempFile("speech", ".m4a", c.getCacheDir());
        MediaCodec codec = null;
        MediaMuxer mux = null;
        boolean muxStarted = false;
        try {
            MediaFormat fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1);
            fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            fmt.setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE);
            fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            mux = new MediaMuxer(f.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int track = -1, pos = 0, guard = 0;
            boolean inputDone = false;
            while (true) {
                if (++guard > 200_000) throw new IOException("encoder stalled");
                if (!inputDone) {
                    int in = codec.dequeueInputBuffer(TIMEOUT_US);
                    if (in >= 0) {
                        ByteBuffer b = codec.getInputBuffer(in);
                        b.clear();
                        int n = Math.min(b.remaining(), pcm.length - pos);
                        n -= n % 2;
                        long ptsUs = (pos / 2) * 1_000_000L / RATE;
                        if (n <= 0) {
                            codec.queueInputBuffer(in, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            b.put(pcm, pos, n);
                            codec.queueInputBuffer(in, 0, n, ptsUs, 0);
                            pos += n;
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = mux.addTrack(codec.getOutputFormat());
                    mux.start();
                    muxStarted = true;
                } else if (out >= 0) {
                    ByteBuffer ob = codec.getOutputBuffer(out);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size > 0 && muxStarted && ob != null) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        mux.writeSampleData(track, ob, info);
                    }
                    codec.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            codec.stop();
            mux.stop();
            muxStarted = false;
            mux.release();
            mux = null;
            byte[] data = Files.readAllBytes(f.toPath());
            if (data.length < 100) throw new IOException("empty m4a");
            return data;
        } catch (RuntimeException e) {
            throw new IOException("AAC encode failed", e);
        } finally {
            if (codec != null) codec.release();
            if (mux != null) {
                try {
                    if (muxStarted) mux.stop();
                } catch (RuntimeException ignored) {
                    // nothing was written
                }
                mux.release();
            }
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
