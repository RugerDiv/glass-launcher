package com.ruger.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

import java.util.HashMap;
import java.util.Map;

/**
 * Procedural low-latency system navigation sound synthesizer.
 * Provides crisp TV remote feedback without any external audio asset dependencies.
 */
public final class NavigationSoundEngine {
    public static final String PREF_KEY = "nav_sound_profile";
    public static final String[] PROFILES = {"Off", "Futuristic", "Click", "Soft", "Retro"};

    private static final int SAMPLE_RATE = 44100;
    private static final Map<String, AudioTrack> tracks = new HashMap<>();
    private static boolean initialized = false;

    private NavigationSoundEngine() {}

    public static synchronized void init() {
        if (initialized) return;
        try {
            tracks.put("Click", createStaticTrack(generateClickPcm()));
            tracks.put("Futuristic", createStaticTrack(generateFuturisticPcm()));
            tracks.put("Soft", createStaticTrack(generateSoftPcm()));
            tracks.put("Retro", createStaticTrack(generateRetroPcm()));
            initialized = true;
        } catch (Exception ignored) {}
    }

    public static void play(Context context) {
        if (context == null) return;
        SharedPreferences sp = context.getSharedPreferences("glass_launcher", Context.MODE_PRIVATE);
        String profile = sp.getString(PREF_KEY, "Futuristic");
        preview(context, profile);
    }

    public static void preview(Context context, String profile) {
        if (profile == null || "Off".equalsIgnoreCase(profile)) return;
        init();
        AudioTrack track = tracks.get(profile);
        if (track != null) {
            try {
                track.pause();
                track.reloadStaticData();
                track.play();
            } catch (Exception ignored) {}
        }
    }

    public static String getCurrentProfile(Context context) {
        if (context == null) return "Futuristic";
        SharedPreferences sp = context.getSharedPreferences("glass_launcher", Context.MODE_PRIVATE);
        return sp.getString(PREF_KEY, "Futuristic");
    }

    public static void setProfile(Context context, String profile) {
        if (context == null || profile == null) return;
        SharedPreferences sp = context.getSharedPreferences("glass_launcher", Context.MODE_PRIVATE);
        sp.edit().putString(PREF_KEY, profile).apply();
        preview(context, profile);
    }

    private static AudioTrack createStaticTrack(short[] pcm) {
        int bufferSize = pcm.length * 2;
        AudioTrack track;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
        } else {
            track = new AudioTrack(AudioManager.STREAM_SYSTEM, SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize, AudioTrack.MODE_STATIC);
        }
        track.write(pcm, 0, pcm.length);
        return track;
    }

    /**
     * Crisp mechanical click (8ms, 3200Hz damped burst).
     */
    private static short[] generateClickPcm() {
        int length = (int) (SAMPLE_RATE * 0.008);
        short[] buffer = new short[length];
        for (int i = 0; i < length; i++) {
            double t = (double) i / SAMPLE_RATE;
            double decay = Math.exp(-t * 800.0);
            double wave = Math.sin(2.0 * Math.PI * 3200.0 * t);
            buffer[i] = (short) (wave * decay * 28000);
        }
        return buffer;
    }

    /**
     * Futuristic electronic chirp (22ms, exponential sweep from 880Hz to 1850Hz).
     */
    private static short[] generateFuturisticPcm() {
        int length = (int) (SAMPLE_RATE * 0.022);
        short[] buffer = new short[length];
        double phase = 0;
        for (int i = 0; i < length; i++) {
            double fraction = (double) i / length;
            double freq = 880.0 + (1850.0 - 880.0) * Math.pow(fraction, 1.8);
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double env = Math.sin(Math.PI * fraction);
            buffer[i] = (short) (Math.sin(phase) * env * 24000);
        }
        return buffer;
    }

    /**
     * Smooth acoustic water drop / soft tap (28ms, 460Hz warm sine).
     */
    private static short[] generateSoftPcm() {
        int length = (int) (SAMPLE_RATE * 0.028);
        short[] buffer = new short[length];
        for (int i = 0; i < length; i++) {
            double t = (double) i / SAMPLE_RATE;
            double fraction = (double) i / length;
            double env = Math.sin(Math.PI * Math.pow(fraction, 0.7));
            double wave = Math.sin(2.0 * Math.PI * 460.0 * t);
            buffer[i] = (short) (wave * env * 22000);
        }
        return buffer;
    }

    /**
     * Retro 8-bit arcade arpeggio (C5 523Hz for 14ms -> G5 784Hz for 16ms).
     */
    private static short[] generateRetroPcm() {
        int length = (int) (SAMPLE_RATE * 0.030);
        short[] buffer = new short[length];
        int split = (int) (SAMPLE_RATE * 0.014);
        for (int i = 0; i < length; i++) {
            double freq = i < split ? 523.25 : 783.99;
            double t = (double) i / SAMPLE_RATE;
            double decay = 1.0 - ((double) i / length) * 0.6;
            double wave = Math.sin(2.0 * Math.PI * freq * t) > 0 ? 1.0 : -1.0;
            buffer[i] = (short) (wave * decay * 18000);
        }
        return buffer;
    }
}
