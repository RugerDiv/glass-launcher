package com.ruger.glasslauncher;

import android.service.dreams.DreamService;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import java.io.File;

public final class WallpaperDreamService extends DreamService
        implements TextureView.SurfaceTextureListener {
    private TextureView textureView;
    private MediaPlayer mediaPlayer;
    private Surface surface;
    private boolean dreaming;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        textureView = new TextureView(this);
        textureView.setOpaque(false);
        textureView.setSurfaceTextureListener(this);
        setContentView(textureView);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        dreaming = true;
        startPlayerIfReady();
    }

    @Override
    public void onDreamingStopped() {
        dreaming = false;
        releasePlayer();
        super.onDreamingStopped();
    }

    @Override
    public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture texture,
                                          int width, int height) {
        surface = new Surface(texture);
        startPlayerIfReady();
    }

    @Override
    public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture texture,
                                            int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture texture) {
        releasePlayer();
        if (surface != null) {
            surface.release();
            surface = null;
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture texture) {
    }

    private void startPlayerIfReady() {
        if (!dreaming || surface == null || mediaPlayer != null) return;
        String path = getSharedPreferences(MainActivity.PREFERENCES, MODE_PRIVATE)
                .getString(MainActivity.WALLPAPER_PATH, null);
        if (path == null || !new File(path).isFile()) return;

        MediaPlayer player = new MediaPlayer();
        mediaPlayer = player;
        try {
            player.setDataSource(path);
            player.setSurface(surface);
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(prepared -> {
                if (dreaming && mediaPlayer == prepared) prepared.start();
            });
            player.setOnErrorListener((failed, what, extra) -> {
                Log.e("GlassLauncherDream", "Wallpaper playback failed: " + what + "/" + extra);
                releasePlayer();
                return true;
            });
            player.prepareAsync();
        } catch (Exception exception) {
            Log.e("GlassLauncherDream", "Could not start wallpaper playback.", exception);
            releasePlayer();
        }
    }

    private void releasePlayer() {
        if (mediaPlayer == null) return;
        mediaPlayer.setOnPreparedListener(null);
        mediaPlayer.setOnErrorListener(null);
        mediaPlayer.release();
        mediaPlayer = null;
    }
}
