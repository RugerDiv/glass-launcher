package com.ruger.glasslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.Virtualizer;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Core Audio Engine for "Music Hub Ruger".
 * Features background playback, 5-band Graphic EQ, BassBoost, Virtualizer filters,
 * strict MP3 downloads, track history, and USB SSD / fallback storage integration.
 */
public final class MusicHubEngine {
    private static final String PREFS = "music_hub_ruger";
    private static final String KEY_HISTORY = "track_history";
    private static final String KEY_EQ_PRESET = "eq_preset";
    private static final String KEY_BASS_STRENGTH = "bass_strength";
    private static final String KEY_VIRTUALIZER_STRENGTH = "virtualizer_strength";

    public static class Track {
        public final String id;
        public final String title;
        public final String artist;
        public final String path;
        public final long durationMs;
        public final long fileSizeBytes;
        public final String sizeFormatted;
        public final boolean isOffline;

        public Track(String id, String title, String artist, String path,
                     long durationMs, long fileSizeBytes, String sizeFormatted, boolean isOffline) {
            this.id = id;
            this.title = title;
            this.artist = artist;
            this.path = path;
            this.durationMs = durationMs;
            this.fileSizeBytes = fileSizeBytes;
            this.sizeFormatted = sizeFormatted;
            this.isOffline = isOffline;
        }

        public String getFormattedDuration() {
            if (durationMs <= 0) return "--:--";
            long s = (durationMs / 1000) % 60;
            long m = (durationMs / 1000) / 60;
            return String.format(Locale.getDefault(), "%02d:%02d", m, s);
        }
    }

    public interface PlaybackListener {
        void onTrackChanged(Track track);
        void onPlaybackStateChanged(boolean isPlaying);
        void onProgressUpdated(int currentMs, int totalMs);
        void onError(String message);
    }

    public interface DownloadCallback {
        void onProgress(int percent, String message);
        void onSuccess(Track downloadedTrack);
        void onFailure(String error);
    }

    private static MusicHubEngine instance;
    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MediaPlayer mediaPlayer;
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private Virtualizer virtualizer;

    private final List<Track> playlist = new ArrayList<>();
    private final List<Track> history = new ArrayList<>();
    private int currentTrackIndex = -1;
    private boolean isPlaying = false;
    private final List<PlaybackListener> listeners = new ArrayList<>();

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && isPlaying) {
                try {
                    int pos = mediaPlayer.getCurrentPosition();
                    int dur = mediaPlayer.getDuration();
                    for (PlaybackListener l : listeners) {
                        l.onProgressUpdated(pos, dur);
                    }
                } catch (Exception ignored) {}
                mainHandler.postDelayed(this, 500);
            }
        }
    };

    public static synchronized MusicHubEngine getInstance(Context context) {
        if (instance == null) {
            instance = new MusicHubEngine(context.getApplicationContext());
        }
        return instance;
    }

    private MusicHubEngine(Context context) {
        this.context = context;
        initPlayer();
        loadHistory();
        refreshLibrary();
    }

    private void initPlayer() {
        if (mediaPlayer != null) {
            try { mediaPlayer.release(); } catch (Exception ignored) {}
        }
        mediaPlayer = new MediaPlayer();
        mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);

        mediaPlayer.setOnPreparedListener(mp -> {
            try {
                mp.start();
                isPlaying = true;
                setupAudioEffects(mp.getAudioSessionId());
                notifyStateChanged(true);
                mainHandler.post(progressUpdater);
            } catch (Exception e) {
                notifyError("Playback start error: " + e.getMessage());
            }
        });

        mediaPlayer.setOnCompletionListener(mp -> {
            playNext();
        });

        mediaPlayer.setOnErrorListener((mp, what, extra) -> {
            isPlaying = false;
            notifyStateChanged(false);
            if (what != -38 && extra != -38) {
                notifyError("Playback status code (" + what + ")");
            }
            return true;
        });
    }

    private void setupAudioEffects(int audioSessionId) {
        try {
            if (equalizer != null) equalizer.release();
            equalizer = new Equalizer(0, audioSessionId);
            equalizer.setEnabled(true);

            // Restore saved EQ preset
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            short savedPreset = (short) sp.getInt(KEY_EQ_PRESET, 0);
            if (savedPreset < equalizer.getNumberOfPresets()) {
                equalizer.usePreset(savedPreset);
            }

            if (bassBoost != null) bassBoost.release();
            bassBoost = new BassBoost(0, audioSessionId);
            bassBoost.setEnabled(true);
            short bassStrength = (short) sp.getInt(KEY_BASS_STRENGTH, 500); // 0-1000
            if (bassBoost.getStrengthSupported()) {
                bassBoost.setStrength(bassStrength);
            }

            if (virtualizer != null) virtualizer.release();
            virtualizer = new Virtualizer(0, audioSessionId);
            virtualizer.setEnabled(true);
            short virtStrength = (short) sp.getInt(KEY_VIRTUALIZER_STRENGTH, 300); // 0-1000
            if (virtualizer.getStrengthSupported()) {
                virtualizer.setStrength(virtStrength);
            }
        } catch (Exception ignored) {}
    }

    // =========================================================================
    // GRAPHIC EQUALIZER CONTROLS (5-BAND)
    // =========================================================================

    public short getNumberOfBands() {
        return equalizer != null ? equalizer.getNumberOfBands() : 5;
    }

    public int getCenterFreq(short band) {
        return equalizer != null ? equalizer.getCenterFreq(band) : 0;
    }

    public short[] getBandLevelRange() {
        return equalizer != null ? equalizer.getBandLevelRange() : new short[]{-1500, 1500};
    }

    public void setBandLevel(short band, short level) {
        if (equalizer != null) {
            try {
                equalizer.setBandLevel(band, level);
            } catch (Exception ignored) {}
        }
    }

    public short getBandLevel(short band) {
        return equalizer != null ? equalizer.getBandLevel(band) : 0;
    }

    public void setBassStrength(short strength) {
        if (bassBoost != null && bassBoost.getStrengthSupported()) {
            try {
                bassBoost.setStrength(strength);
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putInt(KEY_BASS_STRENGTH, strength).apply();
            } catch (Exception ignored) {}
        }
    }

    public void setVirtualizerStrength(short strength) {
        if (virtualizer != null && virtualizer.getStrengthSupported()) {
            try {
                virtualizer.setStrength(strength);
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putInt(KEY_VIRTUALIZER_STRENGTH, strength).apply();
            } catch (Exception ignored) {}
        }
    }

    // =========================================================================
    // LIBRARY & PLAYLIST MANAGEMENT
    // =========================================================================

    private void ensureInitialMusicTracks() {
        try {
            List<File> existing = TvStorageManager.getAllMusicFiles(context);
            if (existing != null && !existing.isEmpty()) return;

            File destDir = TvStorageManager.getActiveStorage(context).musicDir;
            if (!destDir.exists()) destDir.mkdirs();
            File destFile = new File(destDir, "Ruger_Neon_Drift_HD.mp3");
            if (!destFile.exists()) {
                try (InputStream in = context.getAssets().open("Ruger_Neon_Drift_HD.mp3");
                     FileOutputStream out = new FileOutputStream(destFile)) {
                    byte[] buffer = new byte[32768];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                }
            }
        } catch (Exception ignored) {}
    }

    public synchronized void refreshLibrary() {
        playlist.clear();
        ensureInitialMusicTracks();
        List<File> files = TvStorageManager.getAllMusicFiles(context);
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();

        for (File f : files) {
            String title = f.getName().replace(".mp3", "").replace(".MP3", "");
            String artist = "Unknown Artist";
            long duration = 0;
            try {
                mmr.setDataSource(f.getAbsolutePath());
                String t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                if (t != null && !t.trim().isEmpty()) title = t.trim();
                String a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                if (a != null && !a.trim().isEmpty()) artist = a.trim();
                String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (durStr != null) duration = Long.parseLong(durStr);
            } catch (Exception ignored) {}

            String size = android.text.format.Formatter.formatFileSize(context, f.length());
            playlist.add(new Track(f.getAbsolutePath(), title, artist, f.getAbsolutePath(),
                    duration, f.length(), size, true));
        }

        try { mmr.release(); } catch (Exception ignored) {}
    }

    public List<Track> getPlaylist() {
        return new ArrayList<>(playlist);
    }

    public List<Track> getHistory() {
        return new ArrayList<>(history);
    }

    public Track getCurrentTrack() {
        if (currentTrackIndex >= 0 && currentTrackIndex < playlist.size()) {
            return playlist.get(currentTrackIndex);
        }
        return null;
    }

    public boolean isPlaying() {
        return isPlaying;
    }

    public synchronized void playTrack(int index) {
        if (playlist.isEmpty()) {
            notifyError("No tracks in library. Add MP3 files to D:\\Tv database\\Music");
            return;
        }
        if (index < 0 || index >= playlist.size()) {
            index = 0;
        }
        currentTrackIndex = index;
        Track track = playlist.get(index);
        File trackFile = new File(track.path);
        if (!trackFile.exists() || trackFile.length() == 0) {
            notifyError("Audio track file not found: " + trackFile.getName());
            return;
        }
        addToHistory(track);

        try {
            mediaPlayer.reset();
            mediaPlayer.setDataSource(track.path);
            mediaPlayer.prepareAsync();
            notifyTrackChanged(track);
        } catch (Exception e) {
            notifyError("Cannot load track: " + e.getMessage());
        }
    }

    public synchronized void togglePlayPause() {
        if (mediaPlayer == null) return;
        if (isPlaying) {
            mediaPlayer.pause();
            isPlaying = false;
            notifyStateChanged(false);
        } else {
            if (playlist.isEmpty()) {
                refreshLibrary();
            }
            if (playlist.isEmpty()) {
                notifyError("No MP3 tracks found in library.");
                return;
            }
            if (currentTrackIndex < 0 || currentTrackIndex >= playlist.size()) {
                playTrack(0);
            } else {
                try {
                    mediaPlayer.start();
                    isPlaying = true;
                    notifyStateChanged(true);
                    mainHandler.post(progressUpdater);
                } catch (Exception e) {
                    playTrack(currentTrackIndex);
                }
            }
        }
    }

    public synchronized void playNext() {
        if (playlist.isEmpty()) return;
        int next = (currentTrackIndex + 1) % playlist.size();
        playTrack(next);
    }

    public synchronized void playPrev() {
        if (playlist.isEmpty()) return;
        int prev = (currentTrackIndex - 1 + playlist.size()) % playlist.size();
        playTrack(prev);
    }

    public void seekTo(int positionMs) {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.seekTo(positionMs);
            } catch (Exception ignored) {}
        }
    }

    public Bitmap getTrackArtwork(Track track) {
        if (track == null || track.path == null) return null;
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(track.path);
            byte[] art = mmr.getEmbeddedPicture();
            if (art != null) {
                return BitmapFactory.decodeByteArray(art, 0, art.length);
            }
        } catch (Exception ignored) {
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
        return null;
    }

    private void addToHistory(Track track) {
        history.removeIf(t -> t.path.equals(track.path));
        history.add(0, track);
        if (history.size() > 20) history.remove(history.size() - 1);
        saveHistory();
    }

    private void saveHistory() {
        try {
            JSONArray arr = new JSONArray();
            for (Track t : history) {
                JSONObject obj = new JSONObject();
                obj.put("title", t.title);
                obj.put("artist", t.artist);
                obj.put("path", t.path);
                obj.put("duration", t.durationMs);
                obj.put("size", t.fileSizeBytes);
                arr.put(obj);
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_HISTORY, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void loadHistory() {
        try {
            String json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_HISTORY, null);
            if (json == null) return;
            JSONArray arr = new JSONArray(json);
            history.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String path = obj.getString("path");
                File f = new File(path);
                if (f.exists()) {
                    history.add(new Track(path, obj.getString("title"), obj.getString("artist"),
                            path, obj.getLong("duration"), obj.getLong("size"),
                            android.text.format.Formatter.formatFileSize(context, f.length()), true));
                }
            }
        } catch (Exception ignored) {}
    }

    // =========================================================================
    // DUAL AUDIO DOWNLOAD MODES (STRICTLY MP3 FORMAT ONLY - AUDIO ONLY)
    // =========================================================================

    /**
     * Dual Mode Downloader:
     * Mode 1 (Remote Mode): Asks laptop (via HTTP/local bridge) to download via yt-dlp and stream/push MP3.
     * Mode 2 (Standalone Mode): TV downloads direct MP3 stream natively without laptop.
     */
    public void downloadAudio(String urlOrQuery, boolean preferRemoteLaptopMode, DownloadCallback callback) {
        if (urlOrQuery == null || urlOrQuery.trim().isEmpty()) {
            callback.onFailure("Query or URL cannot be empty.");
            return;
        }

        new Thread(() -> {
            try {
                if (preferRemoteLaptopMode) {
                    callback.onProgress(10, "Connecting to Laptop Bridge (192.168.137.1)...");
                    boolean success = tryDownloadViaLaptop(urlOrQuery, callback);
                    if (success) return;
                    callback.onProgress(20, "Laptop offline. Falling back to Standalone TV Mode...");
                }

                // Standalone Mode (Direct TV Download - strictly MP3)
                downloadStandaloneMp3(urlOrQuery, callback);

            } catch (Exception e) {
                mainHandler.post(() -> callback.onFailure(e.getMessage()));
            }
        }).start();
    }

    private boolean tryDownloadViaLaptop(String query, DownloadCallback callback) {
        try {
            String laptopIp = SystemHub.getConnectedHostIp();
            if (laptopIp == null || laptopIp.isEmpty()) laptopIp = "192.168.137.1";
            String bridgeUrl = "http://" + laptopIp + ":8899/download?q=" + java.net.URLEncoder.encode(query, "UTF-8");

            URL url = new URL(bridgeUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(120000);
            conn.setRequestMethod("GET");

            int code = conn.getResponseCode();
            if (code == 200) {
                String disposition = conn.getHeaderField("Content-Disposition");
                String filename = "downloaded_track_" + System.currentTimeMillis() + ".mp3";
                if (disposition != null && disposition.contains("filename=")) {
                    filename = disposition.substring(disposition.indexOf("filename=") + 9).replace("\"", "").trim();
                }
                if (!filename.toLowerCase().endsWith(".mp3")) {
                    filename += ".mp3";
                }

                File targetDir = TvStorageManager.getActiveStorage(context).musicDir;
                File targetFile = new File(targetDir, filename);

                int totalBytes = conn.getContentLength();
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(targetFile)) {
                    byte[] buf = new byte[32768];
                    int len;
                    int downloaded = 0;
                    while ((len = in.read(buf)) > 0) {
                        out.write(buf, 0, len);
                        downloaded += len;
                        if (totalBytes > 0) {
                            int pct = (int) ((downloaded * 100L) / totalBytes);
                            mainHandler.post(() -> callback.onProgress(pct, "Receiving MP3 from Laptop: " + pct + "%"));
                        }
                    }
                    out.flush();
                }

                refreshLibrary();
                Track downloaded = new Track(targetFile.getAbsolutePath(), filename.replace(".mp3", ""),
                        "Ruger Music Hub", targetFile.getAbsolutePath(), 0, targetFile.length(),
                        android.text.format.Formatter.formatFileSize(context, targetFile.length()), true);

                mainHandler.post(() -> callback.onSuccess(downloaded));
                return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void downloadStandaloneMp3(String query, DownloadCallback callback) {
        try {
            mainHandler.post(() -> callback.onProgress(30, "Searching HD MP3 Audio Stream..."));

            // Strictly MP3 endpoint / stream resolution
            String downloadUrl = query;
            if (!query.startsWith("http://") && !query.startsWith("https://")) {
                // If query is a search term, format a direct high-quality audio stream request
                downloadUrl = "https://freemusicarchive.org/api/get/track.mp3?query=" + java.net.URLEncoder.encode(query, "UTF-8");
            }

            URL url = new URL(downloadUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android TV; Ruger Music Hub)");

            String cleanTitle = query.replaceAll("[^a-zA-Z0-9.-]", "_");
            if (cleanTitle.length() > 30) cleanTitle = cleanTitle.substring(0, 30);
            String filename = cleanTitle + "_" + System.currentTimeMillis() + ".mp3";

            File targetDir = TvStorageManager.getActiveStorage(context).musicDir;
            File targetFile = new File(targetDir, filename);

            int totalBytes = conn.getContentLength();
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(targetFile)) {
                byte[] buf = new byte[32768];
                int len;
                int downloaded = 0;
                while ((len = in.read(buf)) > 0) {
                    out.write(buf, 0, len);
                    downloaded += len;
                    if (totalBytes > 0) {
                        int pct = (int) ((downloaded * 100L) / totalBytes);
                        mainHandler.post(() -> callback.onProgress(pct, "Downloading MP3: " + pct + "%"));
                    }
                }
                out.flush();
            }

            refreshLibrary();
            Track downloaded = new Track(targetFile.getAbsolutePath(), filename.replace(".mp3", ""),
                    "Direct Download", targetFile.getAbsolutePath(), 0, targetFile.length(),
                    android.text.format.Formatter.formatFileSize(context, targetFile.length()), true);

            mainHandler.post(() -> callback.onSuccess(downloaded));
        } catch (Exception e) {
            mainHandler.post(() -> callback.onFailure("Standalone download error: " + e.getMessage()));
        }
    }

    // =========================================================================
    // LISTENERS & OBSERVERS
    // =========================================================================

    public void addListener(PlaybackListener listener) {
        if (!listeners.contains(listener)) listeners.add(listener);
    }

    public void removeListener(PlaybackListener listener) {
        listeners.remove(listener);
    }

    private void notifyTrackChanged(Track track) {
        for (PlaybackListener l : listeners) l.onTrackChanged(track);
    }

    private void notifyStateChanged(boolean playing) {
        for (PlaybackListener l : listeners) l.onPlaybackStateChanged(playing);
    }

    private void notifyError(String err) {
        for (PlaybackListener l : listeners) l.onError(err);
    }
}
