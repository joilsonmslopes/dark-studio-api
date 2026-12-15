package com.darkstudio.engine;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AudioMixFilterTest {
    private float[] mix(boolean music, double seconds) throws Exception {
        // The left channel contains only music. Voice on the right triggers stereo ducking.
        var command = new ArrayList<>(List.of("ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi",
                "-i", "aevalsrc=0|0.6*sin(2*PI*440*t)*between(t\\,1\\,2):s=48000:d=3"));
        if (music) {
            command.addAll(List.of("-f", "lavfi", "-i", "sine=frequency=880:sample_rate=32000:duration=6"));
        }
        command.addAll(List.of("-filter_complex", AudioMixFilter.build(0, music, seconds),
                "-map", "[aout]", "-f", "f32le", "-"));
        var process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        byte[] bytes = process.getInputStream().readAllBytes();
        assertEquals(0, process.waitFor());
        var buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] samples = new float[buffer.remaining()];
        buffer.get(samples);
        assertEquals(Math.round(seconds * 44100) * 2, samples.length, 2);
        return samples;
    }

    private double peak(float[] audio, double start, int channel) {
        double max = 0;
        int offset = (int) (start * 44100) * 2;
        for (int i = offset + channel; i < offset + 2 * 441; i += 2) {
            max = Math.max(max, Math.abs(audio[i]));
        }
        return max;
    }

    @Test
    void ducksAndRecoversMusicWithFades() throws Exception {
        float[] mix = mix(true, 5);
        double baseline = peak(mix, 0.8, 0);
        assertTrue(baseline > 0.01);
        assertTrue(peak(mix, 1.7, 0) < baseline * 0.5);
        assertTrue(peak(mix, 3.4, 0) > baseline * 0.9);
        assertTrue(peak(mix, 0, 0) < baseline * 0.1);
        assertTrue(peak(mix, 4.98, 0) < baseline * 0.1);
        assertTrue(peak(mix, 1.7, 1) > 0.5);
    }

    @Test
    void supportsShortVideosAndVoiceOnly() throws Exception {
        assertTrue(peak(mix(true, 0.2), 0.1, 0) > 0.01);
        float[] voice = mix(false, 4);
        assertEquals(0, peak(voice, 1.7, 0));
        assertEquals(0.54, peak(voice, 1.7, 1), 0.01);
        assertEquals(0, peak(voice, 3.5, 1));
    }
}
