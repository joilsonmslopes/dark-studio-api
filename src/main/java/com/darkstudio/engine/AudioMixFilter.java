package com.darkstudio.engine;

import java.util.Locale;

public final class AudioMixFilter {
    private static final String FORMAT = "aresample=44100,aformat=channel_layouts=stereo";
    private static final String LIMIT = "alimiter=limit=0.95:level=0:latency=1[aout]";

    private AudioMixFilter() {}

    public static String build(int voiceIndex, boolean withMusic, double duration) {
        String voice = String.format(Locale.ROOT,
                "[%d:a]%s,volume=0.9,apad,atrim=duration=%.9f", voiceIndex, FORMAT, duration);
        if (!withMusic) {
            return voice + "," + LIMIT;
        }

        double fadeIn = Math.min(0.6, duration / 2);
        double fadeOut = Math.min(1.5, duration - fadeIn);
        return voice + ",asplit=2[voice][trigger];"
                + String.format(Locale.ROOT,
                        "[%d:a]%s,atrim=duration=%.9f,volume=0.18,"
                                + "afade=t=in:d=%.9f,afade=t=out:st=%.9f:d=%.9f[music];",
                        voiceIndex + 1, FORMAT, duration, fadeIn, duration - fadeOut, fadeOut)
                + "[music][trigger]sidechaincompress=threshold=0.035:ratio=6:"
                + "attack=15:release=350:detection=rms[ducked];"
                + "[voice][ducked]amix=inputs=2:duration=first:normalize=0," + LIMIT;
    }
}
