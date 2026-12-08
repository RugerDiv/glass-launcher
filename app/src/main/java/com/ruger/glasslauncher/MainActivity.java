package com.ruger.glasslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MainActivity extends Activity implements LauncherUi.Listener {
    public static final String PREFERENCES = "glass_launcher";
    public static final String WALLPAPER_PATH = "wallpaper_path";
    private static final String THEME_KEY = "theme";
    private static final String MOTION_BLUR_ENABLED_KEY = "motion_blur_enabled";
    private static final String MOTION_BLUR_AMOUNT_KEY = "motion_blur_amount";
    private static final String MOTION_BLUR_BLEND_KEY = "motion_blur_blend";
    private static final String MOTION_BLUR_SPEED_KEY = "motion_blur_speed";
    private static final String MOTION_TRAIL_DECAY_KEY = "motion_trail_decay";
    private static final String FOCUS_SCALE_KEY = "focus_scale";
    private static final String MOTION_BLUR_CURVE_KEY = "motion_blur_curve";
    private static final String HDMI2_LABEL_KEY = "hdmi2_label";
    private static final String HDMI3_LABEL_KEY = "hdmi3_label";
    private static final String BOOT_STARTUP_KEY = "boot_startup";

    private static final int PICK_WALLPAPER = 41;
    private static final int REQUEST_READ_VIDEO = 42;
    private static final long MAX_WALLPAPER_BYTES = 1024L * 1024L * 1024L;

    public static final String DEFAULT_PC_INPUT_ID = "com.tcl.tvinput/.TvPassThroughService/HW15";

    private enum Page { HOME, SETTINGS, THEMES, VIDEO_PICKER, IMPORTING }

    private LauncherUi.Style selectedStyle = LauncherUi.Style.FROSTED;
    private LauncherUi.MotionConfig motionConfig;
    private Page page = Page.HOME;
    private TextureView wallpaperView;
    private MediaPlayer wallpaperPlayer;
    private Surface wallpaperSurface;
    private boolean returningFromStop;
    private boolean importingWallpaper;

    private TvInputManager tvInputManager;
    private final TvInputManager.TvInputCallback tvInputCallback = new TvInputManager.TvInputCallback() {
        @Override
        public void onInputStateChanged(String inputId, int state) {
            runOnUiThread(() -> {
                if (page == Page.HOME) showHome();
            });
        }
        @Override
        public void onInputAdded(String inputId) {
            runOnUiThread(() -> {
                if (page == Page.HOME) showHome();
            });
        }
        @Override
        public void onInputRemoved(String inputId) {
            runOnUiThread(() -> {
                if (page == Page.HOME) showHome();
            });
        }
    };

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent != null ? intent.getAction() : null;
            if (Intent.ACTION_MEDIA_MOUNTED.equals(action)) {
                new Thread(() -> {
                    int migrated = TvStorageManager.autoSyncInternalToUsb(MainActivity.this);
                    runOnUiThread(() -> {
                        TvStorageManager.StorageTarget target = TvStorageManager.getActiveStorage(MainActivity.this);
                        String msg = "USB SSD Connected  |  Mapped to " + target.displayLabel;
                        if (migrated > 0) msg += "  |  Auto-synced " + migrated + " audio tracks";
                        Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                        if (page == Page.HOME) showHome();
                    });
                }).start();
            } else if (Intent.ACTION_MEDIA_UNMOUNTED.equals(action) || Intent.ACTION_MEDIA_EJECT.equals(action)) {
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "USB Storage Disconnected  |  Using TV Internal Storage Fallback", Toast.LENGTH_SHORT).show();
                    if (page == Page.HOME) showHome();
                });
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE);
        try {
            selectedStyle = LauncherUi.Style.valueOf(
                    preferences.getString(THEME_KEY, LauncherUi.Style.FROSTED.name()));
        } catch (IllegalArgumentException exception) {
            selectedStyle = LauncherUi.Style.FROSTED;
        }

        boolean blurEnabled = preferences.getBoolean(MOTION_BLUR_ENABLED_KEY, true);
        int blurAmount = preferences.getInt(MOTION_BLUR_AMOUNT_KEY, 65);
        int blurBlend = preferences.getInt(MOTION_BLUR_BLEND_KEY, 50);
        int blurSpeed = preferences.getInt(MOTION_BLUR_SPEED_KEY, 160);
        int trailDecay = preferences.getInt(MOTION_TRAIL_DECAY_KEY, 240);
        int focusScale = preferences.getInt(FOCUS_SCALE_KEY, 104);
        String blurCurve = preferences.getString(MOTION_BLUR_CURVE_KEY, "Fluid Decelerate");
        motionConfig = new LauncherUi.MotionConfig(blurEnabled, blurAmount, blurBlend, blurSpeed, trailDecay, focusScale, blurCurve);

        tvInputManager = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tvInputManager != null) {
            try {
                tvInputManager.registerCallback(tvInputCallback, new Handler(Looper.getMainLooper()));
            } catch (Exception ignored) {}
        }

        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_MEDIA_MOUNTED);
            filter.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
            filter.addAction(Intent.ACTION_MEDIA_EJECT);
            filter.addDataScheme("file");
            registerReceiver(usbReceiver, filter);
        } catch (Exception ignored) {}

        NavigationSoundEngine.init();

        String bootStartup = preferences.getString(BOOT_STARTUP_KEY, "Home Screen");
        if ("Auto-switch to PC (HDMI 1)".equalsIgnoreCase(bootStartup) && savedInstanceState == null) {
            onSwitchToPc();
        }

        showHome();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (returningFromStop) {
            returningFromStop = false;
            renderCurrentPage();
        }
    }

    @Override
    protected void onStop() {
        returningFromStop = true;
        releaseWallpaper();
        wallpaperView = null;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (tvInputManager != null) {
            try { tvInputManager.unregisterCallback(tvInputCallback); } catch (Exception ignored) {}
        }
        try { unregisterReceiver(usbReceiver); } catch (Exception ignored) {}
        releaseWallpaper();
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN ||
                    code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                NavigationSoundEngine.play(this);
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (page != Page.HOME) {
            showHome();
            return;
        }
        // TV launcher remains on home screen
    }

    private void renderCurrentPage() {
        if (page == Page.SETTINGS) showSettings();
        else if (page == Page.THEMES) showThemes();
        else if (page == Page.VIDEO_PICKER) showVideoPicker();
        else if (page == Page.IMPORTING) showWallpaperProgress();
        else showHome();
    }

    private void showHome() {
        page = Page.HOME;
        View background = createWallpaperView();
        View home = LauncherUi.createHome(this, selectedStyle, this,
                discoverApps(), discoverInputs(), background, motionConfig);
        setContentView(home);
    }

    private void showSettings() {
        page = Page.SETTINGS;
        View background = createWallpaperView();
        setContentView(LauncherUi.createSettings(this, selectedStyle, this, motionConfig, background));
    }

    private void showThemes() {
        page = Page.THEMES;
        setContentView(LauncherUi.createThemePicker(this, selectedStyle, this));
    }

    private List<LauncherUi.LaunchItem> discoverApps() {
        PackageManager packageManager = getPackageManager();
        Map<String, LauncherUi.LaunchItem> apps = new LinkedHashMap<>();
        addAppsForCategory(packageManager, Intent.CATEGORY_LEANBACK_LAUNCHER, apps);
        addAppsForCategory(packageManager, Intent.CATEGORY_LAUNCHER, apps);
        apps.remove(getPackageName());

        // Ensure Google Play Store is always present if installed
        if (!apps.containsKey("com.android.vending")) {
            try {
                ApplicationInfo ai = packageManager.getApplicationInfo("com.android.vending", 0);
                apps.put("com.android.vending", new LauncherUi.LaunchItem(
                        "Google Play Store", "com.android.vending", null, ai.loadIcon(packageManager)));
            } catch (Exception ignored) {}
        }

        List<LauncherUi.LaunchItem> result = new ArrayList<>(apps.values());
        Collections.sort(result, Comparator.comparing(item -> item.label.toString(),
                String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private boolean isAppAllowed(String packageName, ApplicationInfo appInfo) {
        if (packageName == null || packageName.equals(getPackageName())) return false;
        String pkg = packageName.toLowerCase(Locale.ROOT);

        // Explicit blocklist: TCL bloatware, stubs, broken partner demos, and user debloated apps
        if (pkg.contains("tcl.") || pkg.contains("shahid") || pkg.contains("osn")
                || pkg.contains("exhibit") || pkg.contains("partnercustomizer")
                || pkg.contains("waterfall") || pkg.contains("esticker")
                || pkg.contains("partnersetup") || pkg.contains("hotelmenu")
                || pkg.contains("safetyguard") || pkg.contains("airplay")
                || pkg.contains("magiconnect") || pkg.contains("guard")
                || pkg.contains("channelplus") || pkg.contains("tclhome")
                || pkg.contains("disney") || pkg.contains("stream")
                || pkg.contains("hbo") || pkg.contains("wbd")) {
            return false;
        }

        // Approved essential working apps
        if (pkg.contains("vending") // Google Play Store
                || pkg.contains("youtube") // YouTube & YouTube TV
                || pkg.contains("sendfilestotv") // Send Files to TV
                || pkg.contains("browser") || pkg.contains("chrome") || pkg.contains("firefox")) {
            return true;
        }

        // User-installed applications
        if (appInfo != null) {
            boolean isSystem = (appInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean isUpdatedSystem = (appInfo.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
            if (!isSystem || isUpdatedSystem) {
                return true;
            }
        }
        return false;
    }

    private void addAppsForCategory(PackageManager packageManager, String category,
                                    Map<String, LauncherUi.LaunchItem> apps) {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(category);
        List<ResolveInfo> activities = packageManager.queryIntentActivities(query, 0);
        for (ResolveInfo resolveInfo : activities) {
            if (resolveInfo.activityInfo == null) continue;
            String packageName = resolveInfo.activityInfo.packageName;
            ApplicationInfo appInfo = resolveInfo.activityInfo.applicationInfo;
            if (!isAppAllowed(packageName, appInfo)) continue;
            if (apps.containsKey(packageName)) continue;
            CharSequence label = resolveInfo.loadLabel(packageManager);
            apps.put(packageName, new LauncherUi.LaunchItem(
                    label == null ? packageName : label.toString(), packageName, null,
                    resolveInfo.loadIcon(packageManager)));
        }
    }

    private List<LauncherUi.LaunchItem> discoverInputs() {
        List<LauncherUi.LaunchItem> result = new ArrayList<>();
        TvInputManager inputManager = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        SharedPreferences prefs = getSharedPreferences(PREFERENCES, MODE_PRIVATE);
        String hdmi2Custom = prefs.getString(HDMI2_LABEL_KEY, "Port 2");
        String hdmi3Custom = prefs.getString(HDMI3_LABEL_KEY, "Audio eARC");
        boolean hasPcInput = false;

        if (inputManager != null) {
            try {
                for (TvInputInfo input : inputManager.getTvInputList()) {
                    if (!input.isPassthroughInput()) continue;
                    String id = input.getId();
                    CharSequence rawLabel = input.loadLabel(this);
                    String labelStr = rawLabel != null ? rawLabel.toString() : id;
                    int state = inputManager.getInputState(id);

                    if (id.contains("HW15") || id.toLowerCase(Locale.ROOT).contains("hdmi1")) {
                        hasPcInput = true;
                        boolean isConn = (state == TvInputManager.INPUT_STATE_CONNECTED);
                        boolean isStby = (state == TvInputManager.INPUT_STATE_CONNECTED_STANDBY);
                        String sub = isConn ? "Connected • Active Signal (" + SystemHub.getDisplaySummary(this) + ")" :
                                     isStby ? "Connected • Standby Mode" : "No Signal • Port Disconnected";
                        result.add(0, new LauncherUi.LaunchItem(
                                "PC (HDMI 1)", null, id, null,
                                "Active Computer", sub, true));
                    } else if (id.contains("HW16") || id.toLowerCase(Locale.ROOT).contains("hdmi2")) {
                        String sub = (state == 0) ? "Active Signal" : (state == 1) ? "Standby" : "Disconnected";
                        result.add(new LauncherUi.LaunchItem(
                                hdmi2Custom, null, id, null,
                                "HDMI 2", sub));
                    } else if (id.contains("HW17") || id.toLowerCase(Locale.ROOT).contains("hdmi3")) {
                        String sub = (state == 0) ? "Audio eARC Active" : (state == 1) ? "Audio Standby" : "Disconnected";
                        result.add(new LauncherUi.LaunchItem(
                                hdmi3Custom, null, id, null,
                                "HDMI 3 (eARC)", sub));
                    } else if (id.contains("HW2") || id.toLowerCase(Locale.ROOT).contains("tuner")) {
                        result.add(new LauncherUi.LaunchItem(
                                "Live TV", null, id, null,
                                "Broadcast", "Antenna / Cable Channels"));
                    } else {
                        result.add(new LauncherUi.LaunchItem(
                                labelStr, null, id, null,
                                "Input", id));
                    }
                }
            } catch (SecurityException ignored) {}
        }

        if (!hasPcInput) {
            SystemHub.HdmiPortStatus st1 = SystemHub.getHdmiStatus(this, 1);
            result.add(0, new LauncherUi.LaunchItem(
                    "PC (HDMI 1)", null, DEFAULT_PC_INPUT_ID, null,
                    "Active Computer", st1.summary, true));
        }
        if (result.size() < 2) {
            result.add(new LauncherUi.LaunchItem(
                    hdmi2Custom, null, "com.tcl.tvinput/.TvPassThroughService/HW16", null,
                    "Port 2", "Console / External"));
            result.add(new LauncherUi.LaunchItem(
                    hdmi3Custom, null, "com.tcl.tvinput/.TvPassThroughService/HW17", null,
                    "HDMI 3 (eARC)", "Soundbar / AVR"));
        }
        return result;
    }

    private View createWallpaperView() {
        String path = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
                .getString(WALLPAPER_PATH, null);
        if (path == null || !new File(path).isFile()) return null;

        wallpaperView = new TextureView(this);
        wallpaperView.setOpaque(false);
        wallpaperView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                wallpaperSurface = new Surface(texture);
                startWallpaper(path);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {}

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                releaseWallpaper();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
        });
        return wallpaperView;
    }

    private void startWallpaper(String path) {
        if (wallpaperSurface == null || wallpaperPlayer != null) return;
        MediaPlayer player = new MediaPlayer();
        wallpaperPlayer = player;
        try {
            player.setDataSource(path);
            player.setSurface(wallpaperSurface);
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            player.setOnPreparedListener(prepared -> {
                if (wallpaperPlayer == prepared) prepared.start();
            });
            player.setOnErrorListener((failed, what, extra) -> {
                releaseWallpaper();
                Toast.makeText(this, "The selected wallpaper video could not be played.",
                        Toast.LENGTH_LONG).show();
                return true;
            });
            player.prepareAsync();
        } catch (IOException | IllegalArgumentException exception) {
            releaseWallpaper();
            Toast.makeText(this, "The selected wallpaper video could not be opened.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void releaseWallpaper() {
        if (wallpaperPlayer != null) {
            wallpaperPlayer.setOnPreparedListener(null);
            wallpaperPlayer.setOnErrorListener(null);
            wallpaperPlayer.release();
            wallpaperPlayer = null;
        }
        if (wallpaperSurface != null) {
            wallpaperSurface.release();
            wallpaperSurface = null;
        }
    }

    @Override
    public void onOpenApp(String packageName, String displayName) {
        PackageManager packageManager = getPackageManager();
        Intent launch = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            launch = packageManager.getLeanbackLaunchIntentForPackage(packageName);
        }
        if (launch == null) {
            launch = packageManager.getLaunchIntentForPackage(packageName);
        }
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
                return;
            } catch (Exception ignored) {}
        }

        // Fallback: direct intent
        Intent direct = new Intent(Intent.ACTION_MAIN);
        direct.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        direct.setPackage(packageName);
        direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(direct);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, displayName + " is not currently available.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onOpenInput(String inputName) {
        try {
            Uri channelUri = TvContract.buildChannelUriForPassthroughInput(inputName);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW, channelUri);
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(viewIntent);
            return;
        } catch (Exception ignored) {}

        try {
            // Direct OEM Intent for TCL Hardware HDMI PassThrough
            Intent tclIntent = new Intent("tcl.sys.intent.action.TV");
            tclIntent.setData(TvContract.buildChannelUriForPassthroughInput(inputName));
            tclIntent.setComponent(new ComponentName("com.tcl.tv", "com.tcl.player.TVActivity"));
            tclIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(tclIntent);
            return;
        } catch (Exception ignored) {}

        Intent input = new Intent(this, TvInputActivity.class);
        input.putExtra(TvInputActivity.EXTRA_INPUT_ID, inputName);
        try {
            startActivity(input);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, "Could not open TV input: " + inputName, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSwitchToPc() {
        onOpenInput(DEFAULT_PC_INPUT_ID);
    }

    @Override
    public void onOpenWifiSettings() {
        SystemHub.openWifiSettings(this);
    }

    @Override
    public void onVolumeChanged(int volumePercent) {
        SystemHub.setVolumePercent(this, volumePercent);
    }

    @Override
    public void onToggleMute() {
        SystemHub.toggleMute(this);
    }

    @Override
    public void onMotionBlurConfigChanged(boolean enabled, int amount, int blend,
                                         int speedMs, int decayMs, int focusScale) {
        onMotionBlurConfigChanged(enabled, amount, blend, speedMs, decayMs, focusScale,
                motionConfig != null ? motionConfig.curve : "Fluid Decelerate");
    }

    @Override
    public void onMotionBlurConfigChanged(boolean enabled, int amount, int blend,
                                         int speedMs, int decayMs, int focusScale, String curve) {
        motionConfig = new LauncherUi.MotionConfig(enabled, amount, blend, speedMs, decayMs, focusScale, curve);
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putBoolean(MOTION_BLUR_ENABLED_KEY, enabled)
                .putInt(MOTION_BLUR_AMOUNT_KEY, amount)
                .putInt(MOTION_BLUR_BLEND_KEY, blend)
                .putInt(MOTION_BLUR_SPEED_KEY, speedMs)
                .putInt(MOTION_TRAIL_DECAY_KEY, decayMs)
                .putInt(FOCUS_SCALE_KEY, focusScale)
                .putString(MOTION_BLUR_CURVE_KEY, curve)
                .apply();
    }

    @Override
    public void onHdmiLabelChanged(int portIndex, String newLabel) {
        String key = portIndex == 2 ? HDMI2_LABEL_KEY : HDMI3_LABEL_KEY;
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString(key, newLabel)
                .apply();
    }

    @Override
    public void onBootStartupChanged(String target) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString(BOOT_STARTUP_KEY, target)
                .apply();
    }

    @Override
    public void onOpenApkInstaller() {
        showSettings();
    }

    @Override
    public void onOpenAppDetails(String packageName) {
        SystemHub.openAppInfo(this, packageName);
    }

    @Override
    public void onOpenWebSearch(String query) {
        SystemHub.openWebSearch(this, query);
    }

    @Override
    public void onSidebarPositionChanged(String position) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString("sidebar_position", position)
                .apply();
        if (page == Page.HOME) showHome();
    }

    @Override
    public void onSidebarAutoHideChanged(String autoHide) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString("sidebar_autohide", autoHide)
                .apply();
    }

    @Override
    public void onProfileAvatarChanged(String avatar) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString("profile_avatar", avatar)
                .apply();
        if (page == Page.HOME) showHome();
    }

    @Override
    public void onLauncherEmblemChanged(String emblem) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString("launcher_emblem", emblem)
                .apply();
        if (page == Page.HOME) showHome();
    }

    @Override
    public void onOpenMusicHub() {
        Intent intent = new Intent(this, MusicHubActivity.class);
        startActivity(intent);
    }

    @Override
    public void onResetMotionBlur() {
        onMotionBlurConfigChanged(true, 55, 40, 150, 280, 104, "Fluid Decelerate");
        Toast.makeText(this, "Motion blur physics reset to factory defaults.", Toast.LENGTH_SHORT).show();
        if (page == Page.SETTINGS) showSettings();
    }

    @Override
    public void onNavSoundProfileChanged(String profile) {
        NavigationSoundEngine.setProfile(this, profile);
    }

    @Override
    public void onApplyWallpaper(String path) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString(WALLPAPER_PATH, path)
                .apply();
        Toast.makeText(this, "Live Wallpaper Applied!", Toast.LENGTH_SHORT).show();
        releaseWallpaper();
        if (page == Page.SETTINGS) showSettings();
        else if (page == Page.HOME) showHome();
    }

    @Override
    public void onOpenAndroidSettings() {
        openIntent(new Intent(Settings.ACTION_SETTINGS), "Android settings are unavailable.");
    }

    @Override
    public void onOpenLauncherSettings() {
        page = Page.SETTINGS;
        showSettings();
    }

    @Override
    public void onThemeSelected(LauncherUi.Style style) {
        selectedStyle = style;
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putString(THEME_KEY, style.name()).apply();
        showThemes();
    }

    @Override
    public void onCloseThemePicker() {
        showSettings();
    }

    @Override
    public void onImportWallpaper() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("video/*");
        ComponentName handler = picker.resolveActivity(getPackageManager());
        if (handler == null
                || "com.android.tv.frameworkpackagestubs".equals(handler.getPackageName())) {
            requestVideoAccess();
            return;
        }
        try {
            startActivityForResult(picker, PICK_WALLPAPER);
        } catch (ActivityNotFoundException exception) {
            requestVideoAccess();
        }
    }

    @Override
    public void onSelectWallpaper(String path) {
        importWallpaper(path);
    }

    @Override
    public void onCloseVideoPicker() {
        showSettings();
    }

    @Override
    public void onConfigureScreensaver() {
        Intent settings = new Intent(Settings.ACTION_DREAM_SETTINGS);
        if (settings.resolveActivity(getPackageManager()) != null) {
            openIntent(settings, "Screensaver settings are unavailable.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Screensaver Unavailable")
                .setMessage("This TV does not expose Android's screensaver picker. Glass video screensaver is installed, but the TV's Ambient mode only offers Google's built-in source.")
                .setPositiveButton("OK", null)
                .show();
    }

    @Override
    public void onCloseSettings() {
        showHome();
    }

    private void openIntent(Intent intent, String errorMessage) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_WALLPAPER || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        importWallpaper(data.getData());
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_READ_VIDEO) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showVideoPicker();
        } else {
            Toast.makeText(this, "Storage access is needed to choose a staged wallpaper video.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void requestVideoAccess() {
        if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            showVideoPicker();
        } else {
            requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},
                    REQUEST_READ_VIDEO);
        }
    }

    private void showVideoPicker() {
        page = Page.VIDEO_PICKER;
        List<LauncherUi.VideoItem> videos = new ArrayList<>();
        File movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
        addVideosFromDirectory(movies, videos);
        addVideosFromDirectory(new File(movies, "GlassLauncher"), videos);
        Collections.sort(videos, Comparator.comparing(item -> item.label,
                String.CASE_INSENSITIVE_ORDER));
        setContentView(LauncherUi.createVideoPicker(this, selectedStyle, this, videos));
    }

    private void addVideosFromDirectory(File directory, List<LauncherUi.VideoItem> videos) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (!file.isFile() || file.length() <= 0 || file.length() > MAX_WALLPAPER_BYTES
                    || !isVideoName(file.getName())) continue;
            videos.add(new LauncherUi.VideoItem(file.getName(), file.getAbsolutePath(),
                    file.length()));
        }
    }

    private boolean isVideoName(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        return lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v")
                || lowerName.endsWith(".webm") || lowerName.endsWith(".mov")
                || lowerName.endsWith(".mkv");
    }

    private void importWallpaper(Uri uri) {
        importWallpaper(() -> {
            InputStream input = getContentResolver().openInputStream(uri);
            if (input == null) throw new IOException("The selected video could not be opened.");
            return input;
        });
    }

    private void importWallpaper(String path) {
        importWallpaper(() -> {
            File source = new File(path).getCanonicalFile();
            File movies = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_MOVIES).getCanonicalFile();
            File staged = new File(movies, "GlassLauncher").getCanonicalFile();
            File parent = source.getParentFile();
            if (!movies.equals(parent) && !staged.equals(parent)) {
                throw new IOException("Choose a video from Movies or Movies/GlassLauncher.");
            }
            if (!source.isFile() || !isVideoName(source.getName())
                    || source.length() <= 0 || source.length() > MAX_WALLPAPER_BYTES) {
                throw new IOException("The selected file is not a supported video.");
            }
            return new FileInputStream(source);
        });
    }

    private void validateVideo(File file) throws IOException {
        MediaMetadataRetriever metadata = new MediaMetadataRetriever();
        try {
            metadata.setDataSource(file.getAbsolutePath());
            String hasVideo = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO);
            String duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (!"yes".equalsIgnoreCase(hasVideo) || duration == null
                    || Long.parseLong(duration) <= 0) {
                throw new IOException("The selected file does not contain a playable video.");
            }
        } catch (RuntimeException exception) {
            throw new IOException("The selected video could not be validated.", exception);
        } finally {
            metadata.release();
        }
    }

    private void importWallpaper(InputSource source) {
        if (importingWallpaper) return;
        importingWallpaper = true;
        page = Page.IMPORTING;
        showWallpaperProgress();
        Thread worker = new Thread(() -> {
            File temporary = new File(getFilesDir(), "wallpaper.pending");
            File destination = new File(getFilesDir(), "wallpaper-video");
            try {
                copyVideo(source.open(), temporary);
                validateVideo(temporary);
                try {
                    Files.move(temporary.toPath(), destination.toPath(),
                            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
                    Files.move(temporary.toPath(), destination.toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                }
                getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                        .putString(WALLPAPER_PATH, destination.getAbsolutePath()).apply();
                runOnUiThread(() -> {
                    importingWallpaper = false;
                    if (isFinishing() || isDestroyed()) return;
                    showHome();
                    Toast.makeText(this, "Wallpaper saved and applied to the home screen.",
                            Toast.LENGTH_LONG).show();
                });
            } catch (IOException exception) {
                temporary.delete();
                runOnUiThread(() -> {
                    importingWallpaper = false;
                    if (isFinishing() || isDestroyed()) return;
                    showVideoPicker();
                    Toast.makeText(this, "Could not import wallpaper: " + exception.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
            }
        }, "wallpaper-import");
        worker.start();
    }

    private void showWallpaperProgress() {
        setContentView(LauncherUi.createWallpaperProgress(this, selectedStyle));
    }

    private void copyVideo(InputStream input, File target) throws IOException {
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        try (InputStream source = input;
             OutputStream output = new java.io.FileOutputStream(target, false)) {
            int count;
            while ((count = source.read(buffer)) != -1) {
                total += count;
                if (total > MAX_WALLPAPER_BYTES) {
                    throw new IOException("The video is larger than the 1 GiB limit.");
                }
                output.write(buffer, 0, count);
            }
            if (total == 0) throw new IOException("The selected video is empty.");
        } catch (IOException exception) {
            target.delete();
            throw exception;
        }
    }

    private interface InputSource {
        InputStream open() throws IOException;
    }
}
