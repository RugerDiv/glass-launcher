package com.ruger.glasslauncher;

import android.animation.TimeInterpolator;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Premium D-pad optimized UI for Glass Launcher.
 * Built with 100% crisp resolution-independent Vector icons (zero emojis).
 * Includes customizable motion blur travel speed, trail decay persistence,
 * acrylic blend diffusion, easing curves, and unclipped TV focus scaling.
 */
public final class LauncherUi {
    private static final int BACKGROUND = Color.rgb(14, 15, 23);
    private static final int TEXT = Color.rgb(246, 245, 250);
    private static final int MUTED = Color.rgb(180, 178, 195);
    private static final int ACCENT = Color.rgb(197, 182, 255);
    private static final int FOCUS_FILL = Color.rgb(46, 38, 72);
    private static final int GREEN_ACTIVE = Color.rgb(74, 222, 128);

    public static final String USER_NAME = "Ruger";

    private LauncherUi() {}

    /** Panel treatment styles. */
    public enum Style {
        FROSTED("Frosted"),
        CLEAR("Clear"),
        BLUR("Blur");

        private final String label;
        Style(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    /** Theme color tokens. */
    public static final class ThemePalette {
        public final int background;
        public final int surface;
        public final int surfaceBorder;
        public final int primaryText;
        public final int secondaryText;
        public final int accent;
        public final int focusSurface;
        public final int focusBorder;

        private ThemePalette(int background, int surface, int surfaceBorder,
                             int primaryText, int secondaryText, int accent,
                             int focusSurface, int focusBorder) {
            this.background = background;
            this.surface = surface;
            this.surfaceBorder = surfaceBorder;
            this.primaryText = primaryText;
            this.secondaryText = secondaryText;
            this.accent = accent;
            this.focusSurface = focusSurface;
            this.focusBorder = focusBorder;
        }
    }

    public static ThemePalette paletteFor(Style style) {
        Style safe = style == null ? Style.FROSTED : style;
        int surface;
        int border;
        switch (safe) {
            case CLEAR:
                surface = Color.argb(22, 240, 238, 252);
                border = Color.argb(90, 235, 230, 250);
                break;
            case BLUR:
                surface = Color.argb(140, 32, 33, 46);
                border = Color.argb(85, 235, 230, 250);
                break;
            case FROSTED:
            default:
                surface = Color.argb(58, 240, 237, 255);
                border = Color.argb(72, 235, 230, 250);
                break;
        }
        return new ThemePalette(BACKGROUND, surface, border, TEXT, MUTED, ACCENT, FOCUS_FILL, ACCENT);
    }

    /** Action listener dispatched back to Activity. */
    public interface Listener {
        void onOpenApp(String packageName, String displayName);
        void onOpenInput(String inputName);
        void onOpenAndroidSettings();
        void onOpenLauncherSettings();
        void onThemeSelected(Style style);
        void onCloseThemePicker();
        void onImportWallpaper();
        void onConfigureScreensaver();
        void onCloseSettings();
        void onSelectWallpaper(String path);
        void onCloseVideoPicker();
        void onOpenWifiSettings();
        void onVolumeChanged(int volumePercent);
        void onToggleMute();
        void onMotionBlurConfigChanged(boolean enabled, int amount, int blend, int speedMs, int decayMs, int focusScale, String curve);
        default void onMotionBlurConfigChanged(boolean enabled, int amount, int blend, int speedMs, int decayMs, int focusScale) {
            onMotionBlurConfigChanged(enabled, amount, blend, speedMs, decayMs, focusScale, "Fluid Decelerate");
        }
        default void onHdmiLabelChanged(int portIndex, String newLabel) {}
        default void onBootStartupChanged(String target) {}
        default void onOpenApkInstaller() {}
        default void onOpenAppDetails(String packageName) {}
        default void onOpenWebSearch(String query) {}
        default void onSidebarPositionChanged(String position) {}
        default void onSidebarAutoHideChanged(String autoHide) {}
        default void onProfileAvatarChanged(String avatar) {}
        default void onLauncherEmblemChanged(String emblem) {}
        default void onOpenMusicHub() {}
        default void onResetMotionBlur() {}
        default void onNavSoundProfileChanged(String profile) {}
        default void onApplyWallpaper(String path) { onSelectWallpaper(path); }
        void onSwitchToPc();
        default void onOpenThemePicker(Style selectedStyle) { onThemeSelected(selectedStyle); }
    }

    public static final class LaunchItem {
        public final String label;
        public final String packageName;
        public final String inputName;
        public final Drawable icon;
        public final String category;
        public final String title;
        public final boolean isPc;

        public LaunchItem(String label, String packageName, String inputName, Drawable icon) {
            this(label, packageName, inputName, icon, null, null, false);
        }

        public LaunchItem(String label, String packageName, String inputName,
                          Drawable icon, String category, String title) {
            this(label, packageName, inputName, icon, category, title, false);
        }

        public LaunchItem(String label, String packageName, String inputName,
                          Drawable icon, String category, String title, boolean isPc) {
            if (label == null || label.trim().isEmpty()) {
                throw new IllegalArgumentException("label must not be empty");
            }
            this.label = label;
            this.packageName = packageName;
            this.inputName = inputName;
            this.icon = icon;
            this.category = category;
            this.title = title;
            this.isPc = isPc;
        }
    }

    public static final class VideoItem {
        public final String label;
        public final String path;
        public final long size;

        public VideoItem(String label, String path, long size) {
            if (label == null || label.trim().isEmpty()) throw new IllegalArgumentException("label must not be empty");
            if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("path must not be empty");
            this.label = label;
            this.path = path;
            this.size = Math.max(0L, size);
        }
    }

    /** Motion blur & animation settings state holder. */
    public static final class MotionConfig {
        public boolean enabled;
        public int amount;      // 0 - 100 (smear passes & length)
        public int blend;       // 0 - 100 (diffusion / softness)
        public int speedMs;     // 80 - 350 ms (travel animation speed)
        public int decayMs;     // 100 - 600 ms (trail lingering duration)
        public int focusScale;  // 100 - 108 (1.00x - 1.08x)
        public String curve;    // "Fluid Decelerate", "Kinetic Spring", "Snappy"

        public MotionConfig(boolean enabled, int amount, int blend, int speedMs, int decayMs, int focusScale) {
            this(enabled, amount, blend, speedMs, decayMs, focusScale, "Fluid Decelerate");
        }

        public MotionConfig(boolean enabled, int amount, int blend, int speedMs, int decayMs, int focusScale, String curve) {
            this.enabled = enabled;
            this.amount = Math.max(0, Math.min(100, amount));
            this.blend = Math.max(0, Math.min(100, blend));
            this.speedMs = Math.max(70, Math.min(400, speedMs));
            this.decayMs = Math.max(100, Math.min(800, decayMs));
            this.focusScale = Math.max(100, Math.min(108, focusScale));
            this.curve = curve != null ? curve : "Fluid Decelerate";
        }
    }

    // =========================================================================
    // MAIN HOME SCREEN WITH PINNED HEADER, SIDEBAR, AND UNCLIPPED CONTAINERS
    // =========================================================================

    public static View createHome(Activity activity, Style style, Listener listener,
                                  List<LaunchItem> apps, List<LaunchItem> inputs,
                                  View wallpaperBackground, MotionConfig motionConfig) {
        requireHost(activity, listener);
        Style selected = style == null ? Style.FROSTED : style;
        ThemePalette palette = paletteFor(selected);
        final MotionConfig motion = motionConfig != null ? motionConfig :
                new MotionConfig(true, 65, 50, 160, 240, 104);

        // Root Screen Frame
        FrameLayout screen = createScreen(activity, selected, palette, wallpaperBackground);
        screen.setClipChildren(false);
        screen.setClipToPadding(false);

        // Motion Blur Hardware-Accelerated Overlay
        final MotionBlurOverlay motionOverlay = new MotionBlurOverlay(activity);
        motionOverlay.setConfig(motion.enabled, motion.amount, motion.blend,
                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
        screen.addView(motionOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Sidebar placement and auto-hide configuration
        android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);
        String sidebarPos = sp.getString("sidebar_position", "Left");
        String autoHide = sp.getString("sidebar_autohide", "Never");

        boolean isHorizontal = "Top".equalsIgnoreCase(sidebarPos) || "Bottom".equalsIgnoreCase(sidebarPos);
        boolean isTop = "Top".equalsIgnoreCase(sidebarPos);
        boolean isBottom = "Bottom".equalsIgnoreCase(sidebarPos);
        boolean isRight = "Right".equalsIgnoreCase(sidebarPos);
        boolean isLeft = !isTop && !isBottom && !isRight;

        FrameLayout mainContainer = new FrameLayout(activity);
        mainContainer.setClipChildren(false);
        mainContainer.setClipToPadding(false);
        screen.addView(mainContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Reference holders for focus handoffs
        final View[] activeContentTile = new View[1];
        final SidebarView[] sidebarHolder = new SidebarView[1];
        final LinearLayout[] inputRowRef = new LinearLayout[1];
        final LinearLayout[] appRowRef = new LinearLayout[1];

        // Sidebar Navigation Dock
        SidebarView sidebar = new SidebarView(activity, selected, palette, listener, () -> {
            if (activeContentTile[0] != null && sidebarHolder[0] != null && !sidebarHolder[0].containsView(activeContentTile[0])) {
                activeContentTile[0].requestFocus();
            } else if (inputRowRef[0] != null && inputRowRef[0].getChildCount() > 0) {
                inputRowRef[0].getChildAt(0).requestFocus();
            } else if (appRowRef[0] != null && appRowRef[0].getChildCount() > 0) {
                appRowRef[0].getChildAt(0).requestFocus();
            }
        }, sidebarPos);
        sidebarHolder[0] = sidebar;
        sidebar.setElevation(28f);

        // Main Area: Pinned Top Status Header + Scrollable Content
        LinearLayout mainArea = vertical(activity);
        mainArea.setClipChildren(false);
        mainArea.setClipToPadding(false);

        long autoHideDelayMs = "3 Seconds".equalsIgnoreCase(autoHide) ? 3000 :
                               "5 Seconds".equalsIgnoreCase(autoHide) ? 5000 :
                               "10 Seconds".equalsIgnoreCase(autoHide) ? 10000 : 0;

        FrameLayout.LayoutParams maParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);

        int sideShift = dp(activity, 160);
        int topShift = dp(activity, 58);

        if (isTop) {
            maParams.topMargin = topShift;
            if (autoHideDelayMs > 0) maParams.bottomMargin = -topShift;
        } else if (isBottom) {
            maParams.bottomMargin = topShift;
            if (autoHideDelayMs > 0) maParams.topMargin = -topShift;
        } else if (isRight) {
            maParams.rightMargin = sideShift;
            if (autoHideDelayMs > 0) maParams.leftMargin = -sideShift;
        } else {
            // Default Left
            maParams.leftMargin = sideShift;
            if (autoHideDelayMs > 0) maParams.rightMargin = -sideShift;
        }
        mainContainer.addView(mainArea, maParams);

        // Sidebar Dock Placement
        FrameLayout.LayoutParams sbParams;
        if (isHorizontal) {
            sbParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 52));
            sbParams.gravity = isTop ? Gravity.TOP : Gravity.BOTTOM;
            sbParams.setMargins(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8));
        } else {
            sbParams = new FrameLayout.LayoutParams(
                    dp(activity, 155), ViewGroup.LayoutParams.MATCH_PARENT);
            sbParams.gravity = isRight ? Gravity.END : Gravity.START;
            sbParams.setMargins(0, dp(activity, 10), 0, dp(activity, 10));
        }
        mainContainer.addView(sidebar, sbParams);

        Handler autoHideHandler = new Handler(Looper.getMainLooper());
        Runnable doHide = () -> {
            if (sidebar.hasFocus() || sidebar.containsView(screen.findFocus())) return;
            TimeInterpolator interpolator = new DecelerateInterpolator(1.8f);
            int animDuration = motion != null ? Math.max(140, motion.speedMs) : 220;

            if (isTop) {
                sidebar.animate().translationY(-topShift - dp(activity, 12)).alpha(0f)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
                mainArea.animate().translationY(-topShift)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
            } else if (isBottom) {
                sidebar.animate().translationY(topShift + dp(activity, 12)).alpha(0f)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
                mainArea.animate().translationY(topShift)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
            } else if (isRight) {
                sidebar.animate().translationX(sideShift + dp(activity, 12)).alpha(0f)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
                mainArea.animate().translationX(sideShift)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
            } else {
                sidebar.animate().translationX(-sideShift - dp(activity, 12)).alpha(0f)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
                mainArea.animate().translationX(-sideShift)
                        .setInterpolator(interpolator).setDuration(animDuration).start();
            }
        };

        Runnable doShow = () -> {
            autoHideHandler.removeCallbacks(doHide);
            TimeInterpolator interpolator = new DecelerateInterpolator(1.5f);
            int animDuration = motion != null ? Math.max(120, motion.speedMs - 30) : 180;
            sidebar.animate().translationX(0f).translationY(0f).alpha(1f)
                    .setInterpolator(interpolator).setDuration(animDuration).start();
            mainArea.animate().translationX(0f).translationY(0f)
                    .setInterpolator(interpolator).setDuration(animDuration).start();
        };

        if (autoHideDelayMs > 0) {
            screen.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
                if (newFocus != null && sidebar.containsView(newFocus)) {
                    doShow.run();
                } else if (newFocus != null) {
                    autoHideHandler.removeCallbacks(doHide);
                    autoHideHandler.postDelayed(doHide, autoHideDelayMs);
                }
            });
        }

        // PINNED TOP STATUS HEADER (Always visible, live clock, Wi-Fi IP, HDMI status, volume)
        View topHeader = createTopStatusHeader(activity, selected, palette, listener);
        topHeader.setElevation(14f);
        LinearLayout.LayoutParams thParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        thParams.setMargins(dp(activity, 20), dp(activity, 12), dp(activity, 28), dp(activity, 8));
        mainArea.addView(topHeader, thParams);

        // Scrollable Content Area below the header
        ScrollView contentScroll = new ScrollView(activity);
        contentScroll.setFillViewport(true);
        contentScroll.setClipToPadding(true);
        contentScroll.setClipChildren(true);
        mainArea.addView(contentScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            contentScroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                sp.edit().putInt("last_scroll_y", scrollY).apply();
                if (autoHideDelayMs > 0 && !sidebar.hasFocus() && !sidebar.containsView(screen.findFocus())) {
                    if (isTop || isBottom) {
                        if (scrollY > dp(activity, 30)) {
                            doHide.run();
                        } else if (scrollY <= dp(activity, 10)) {
                            doShow.run();
                        }
                    }
                }
            });
        } else {
            contentScroll.getViewTreeObserver().addOnScrollChangedListener(() -> {
                int scrollY = contentScroll.getScrollY();
                sp.edit().putInt("last_scroll_y", scrollY).apply();
                if (autoHideDelayMs > 0 && !sidebar.hasFocus() && !sidebar.containsView(screen.findFocus())) {
                    if (isTop || isBottom) {
                        if (scrollY > dp(activity, 30)) {
                            doHide.run();
                        } else if (scrollY <= dp(activity, 10)) {
                            doShow.run();
                        }
                    }
                }
            });
        }

        LinearLayout contentPage = vertical(activity);
        contentPage.setClipChildren(false);
        contentPage.setClipToPadding(false);
        contentScroll.addView(contentPage, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Main body content with ample padding
        LinearLayout content = vertical(activity);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        content.setPadding(dp(activity, 42), dp(activity, 14), dp(activity, 48), dp(activity, 48));
        contentPage.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Hero and PC Hub Banner
        View heroBanner = createHeroBanner(activity, selected, palette, listener, () -> sidebarHolder[0].requestActiveFocus());
        content.addView(heroBanner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Quick Controls Dock (Master volume, Wi-Fi switch, Hardware status)
        View quickDock = createQuickControlsDock(activity, selected, palette, listener, () -> sidebarHolder[0].requestActiveFocus());
        content.addView(quickDock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // SECTION 1: Inputs & HDMI Sources
        LinearLayout inputRow = addSectionRow(activity, content, palette, "Inputs & Sources", null);
        inputRowRef[0] = inputRow;
        boolean hasInput = false;
        if (inputs != null && !inputs.isEmpty()) {
            for (int i = 0; i < inputs.size(); i++) {
                LaunchItem item = inputs.get(i);
                if (item != null) {
                    hasInput = true;
                    boolean isFirst = (i == 0);
                    addLaunchTile(inputRow, activity, selected, palette, listener, item,
                            true, false, motion.focusScale, isFirst,
                            () -> sidebarHolder[0].requestActiveFocus());
                }
            }
        }
        if (!hasInput) {
            addLaunchTile(inputRow, activity, selected, palette, listener,
                    new LaunchItem("PC (HDMI 1)", null, "HW15", null, "Active Computer", "Connected PC • 4K HDR", true),
                    true, false, motion.focusScale, true, () -> sidebarHolder[0].requestActiveFocus());
            addLaunchTile(inputRow, activity, selected, palette, listener,
                    new LaunchItem("HDMI 2", null, "HW16", null, "Port 2", "Console / Streaming"),
                    true, false, motion.focusScale, false, null);
            addLaunchTile(inputRow, activity, selected, palette, listener,
                    new LaunchItem("HDMI 3 (eARC)", null, "HW17", null, "Audio eARC", "Soundbar / AVR"),
                    true, false, motion.focusScale, false, null);
        }

        // SECTION 2: Installed Apps
        LinearLayout appRow = addSectionRow(activity, content, palette, "Installed Apps", null);
        appRowRef[0] = appRow;
        if (apps != null) {
            for (int i = 0; i < apps.size(); i++) {
                LaunchItem item = apps.get(i);
                if (item != null) {
                    boolean isFirst = (i == 0);
                    addLaunchTile(appRow, activity, selected, palette, listener, item,
                            false, false, motion.focusScale, isFirst,
                            () -> sidebarHolder[0].requestActiveFocus());
                }
            }
        }
        // Add system Android settings tile at the end of apps
        addLaunchTile(appRow, activity, selected, palette, listener,
                new LaunchItem("Android Settings", null, null, null,
                        "System", "System preferences"), false, true, motion.focusScale,
                (apps == null || apps.isEmpty()), () -> sidebarHolder[0].requestActiveFocus());

        // Default focus to the first HDMI tile
        if (inputRow.getChildCount() > 0) {
            activeContentTile[0] = inputRow.getChildAt(0);
        } else if (appRow.getChildCount() > 0) {
            activeContentTile[0] = appRow.getChildAt(0);
        }

        // Restore last focused CONTENT tile and scroll position
        int savedScrollY = sp.getInt("last_scroll_y", 0);
        String savedContentTag = sp.getString("last_focused_content_tag", null);

        if (savedContentTag != null) {
            View target = content.findViewWithTag(savedContentTag);
            if (target != null) {
                activeContentTile[0] = target;
            }
        }

        if (savedScrollY > 0) {
            contentScroll.post(() -> contentScroll.scrollTo(0, savedScrollY));
        }

        // Track active focus for sidebar escape handoff and persistence
        setupFocusTracker(content, activeContentTile, sidebar, sp);

        // Wire global focus listener for Motion Blur tracking
        setupMotionBlurFocusObserver(screen, motionOverlay);

        if (activeContentTile[0] != null) {
            activeContentTile[0].post(activeContentTile[0]::requestFocus);
        }
        return screen;
    }

    private static void setupFocusTracker(ViewGroup root, View[] activeHolder,
                                          SidebarView sidebar, android.content.SharedPreferences sp) {
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            if (newFocus != null) {
                Object tag = newFocus.getTag();
                if (tag instanceof String && sp != null) {
                    sp.edit().putString("last_focused_tag", (String) tag).apply();
                }
                if (sidebar != null && !sidebar.containsView(newFocus)) {
                    activeHolder[0] = newFocus;
                    if (tag instanceof String && sp != null) {
                        sp.edit().putString("last_focused_content_tag", (String) tag).apply();
                    }
                }
            }
        });
    }

    /**
     * Watches focus changes across the entire screen and triggers the kinetic motion blur trail.
     */
    private static void setupMotionBlurFocusObserver(View root, MotionBlurOverlay overlay) {
        final Rect oldRect = new Rect();
        final Rect newRect = new Rect();
        final int[] loc = new int[2];
        final int[] overlayLoc = new int[2];

        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            if (oldFocus == null || newFocus == null || overlay == null) return;
            try {
                overlay.getLocationOnScreen(overlayLoc);

                oldFocus.getLocationOnScreen(loc);
                int ox = loc[0] - overlayLoc[0];
                int oy = loc[1] - overlayLoc[1];
                oldRect.set(ox, oy, ox + oldFocus.getWidth(), oy + oldFocus.getHeight());

                newFocus.getLocationOnScreen(loc);
                int nx = loc[0] - overlayLoc[0];
                int ny = loc[1] - overlayLoc[1];
                newRect.set(nx, ny, nx + newFocus.getWidth(), ny + newFocus.getHeight());

                overlay.onFocusTransition(new RectF(oldRect), new RectF(newRect));
            } catch (Exception ignored) {}
        });
    }

    // =========================================================================
    // TOP STATUS HEADER (PINNED, VECTOR ICONS, ZERO EMOJIS, ZERO SLOP)
    // =========================================================================

    private static View createTopStatusHeader(Activity activity, Style style,
                                              ThemePalette palette, Listener listener) {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 20), dp(activity, 4), dp(activity, 20), dp(activity, 4));

        // Floating Liquid Glass Bar matching active theme
        GradientDrawable headerBg = new GradientDrawable();
        headerBg.setCornerRadius(dp(activity, 16));
        headerBg.setColor(palette.surface);
        headerBg.setStroke(dp(activity, 1), palette.surfaceBorder);
        header.setBackground(headerBg);

        // Left: Clean TV Status & Brand
        LinearLayout brandBox = new LinearLayout(activity);
        brandBox.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(brandBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        TextView brand = text(activity, "GLASS TV", 13, palette.primaryText, true);
        brand.setLetterSpacing(0.16f);
        brandBox.addView(brand);

        View accentDot = new View(activity);
        accentDot.setBackground(createCircleDrawable(palette.accent));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(activity, 4), dp(activity, 4));
        dotParams.setMargins(dp(activity, 10), 0, dp(activity, 10), 0);
        brandBox.addView(accentDot, dotParams);

        TextView sysStatus = text(activity, "SYSTEM ACTIVE", 11, palette.secondaryText, false);
        sysStatus.setLetterSpacing(0.12f);
        brandBox.addView(sysStatus);

        // Right side status pills
        LinearLayout statusBox = new LinearLayout(activity);
        statusBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        header.addView(statusBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Wi-Fi / IP Pill (with Vector Wi-Fi icon)
        String ip = SystemHub.getTvIpAddress();
        LinearLayout ipPill = createVectorStatusPill(activity, style, palette,
                VectorGlyph.Type.WIFI, ip, palette.accent);
        ipPill.setFocusable(true);
        ipPill.setClickable(true);
        ipPill.setContentDescription("Wi-Fi IP " + ip + ". Click to open network settings.");
        ipPill.setOnClickListener(v -> listener.onOpenWifiSettings());
        statusBox.addView(ipPill);

        // Master Volume Pill (with Vector Volume icon)
        int vol = SystemHub.getVolumePercent(activity);
        LinearLayout volPill = createVectorStatusPill(activity, style, palette,
                VectorGlyph.Type.VOLUME, vol + "%", palette.primaryText);
        volPill.setFocusable(true);
        volPill.setClickable(true);
        volPill.setContentDescription("Volume " + vol + "%. Click to toggle mute.");
        volPill.setOnClickListener(v -> {
            listener.onToggleMute();
            boolean muted = SystemHub.isAudioMuted(activity);
            TextView label = (TextView) volPill.getChildAt(1);
            VectorGlyph glyph = (VectorGlyph) volPill.getChildAt(0);
            if (label != null) {
                label.setText(muted ? "Muted" : SystemHub.getVolumePercent(activity) + "%");
            }
            if (glyph != null) {
                glyph.setType(muted ? VectorGlyph.Type.VOLUME_MUTE : VectorGlyph.Type.VOLUME);
            }
        });
        statusBox.addView(volPill);

        // Live Clock
        TextView clock = text(activity, getFormattedTime(), 14, palette.primaryText, true);
        clock.setPadding(dp(activity, 14), 0, 0, 0);
        statusBox.addView(clock);

        // Clock auto-update
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable clockUpdater = new Runnable() {
            @Override
            public void run() {
                if (clock.isAttachedToWindow()) {
                    clock.setText(getFormattedTime());
                    handler.postDelayed(this, 30000);
                }
            }
        };
        handler.postDelayed(clockUpdater, 30000);

        return header;
    }

    private static String getFormattedTime() {
        return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date());
    }

    private static LinearLayout createVectorStatusPill(Context context, Style style,
                                                       ThemePalette palette, VectorGlyph.Type iconType,
                                                       String label, int color) {
        LinearLayout pill = new LinearLayout(context);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        pill.setBackground(panelDrawable(context, style, palette, false, 12));

        VectorGlyph icon = new VectorGlyph(context, iconType, color);
        pill.addView(icon, new LinearLayout.LayoutParams(dp(context, 15), dp(context, 15)));

        TextView text = text(context, " " + label, 12, color, true);
        pill.addView(text);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 30));
        params.leftMargin = dp(context, 8);
        pill.setLayoutParams(params);

        pill.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(panelDrawable(context, style, palette, hasFocus, 12));
            v.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(120).start();
        });
        return pill;
    }

    // =========================================================================
    // HERO BANNER (DEDICATED COMPUTER / PC HUB WITH VECTOR ICONS)
    // =========================================================================

    private static View createHeroBanner(Activity activity, Style style,
                                         ThemePalette palette, Listener listener,
                                         Runnable onLeftEscape) {
        LinearLayout banner = new LinearLayout(activity);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setClipChildren(false);
        banner.setClipToPadding(false);
        banner.setPadding(dp(activity, 26), dp(activity, 20), dp(activity, 26), dp(activity, 20));
        banner.setBackground(panelDrawable(activity, style, palette, false, 20));

        LinearLayout leftCopy = vertical(activity);
        leftCopy.setClipChildren(false);
        banner.addView(leftCopy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean isHdmiActive = SystemHub.isHdmi1Active(activity);
        String eyebrowText = isHdmiActive ? "COMPUTER CONNECTED  •  HDMI 1 ACTIVE SIGNAL" : "COMPUTER STANDBY  •  HDMI 1";
        int eyebrowColor = isHdmiActive ? GREEN_ACTIVE : palette.secondaryText;
        TextView eyebrow = text(activity, eyebrowText, 12, eyebrowColor, true);
        eyebrow.setLetterSpacing(0.12f);
        leftCopy.addView(eyebrow);

        TextView title = text(activity, "Good evening.", 30, palette.primaryText, true);
        title.setPadding(0, dp(activity, 4), 0, dp(activity, 4));
        leftCopy.addView(title);

        String hostIp = SystemHub.getConnectedHostIp();
        String displayInfo = SystemHub.getDisplaySummary(activity);
        TextView subtitle = text(activity,
                "PC Host: " + hostIp + "  |  " + displayInfo + "  |  Low Latency Mode Ready",
                13, palette.secondaryText, false);
        leftCopy.addView(subtitle);

        // Right Branding Emblem Badge (No redundant buttons)
        LinearLayout emblemBadge = new LinearLayout(activity);
        emblemBadge.setOrientation(LinearLayout.HORIZONTAL);
        emblemBadge.setGravity(Gravity.CENTER_VERTICAL);
        emblemBadge.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 18), dp(activity, 10));
        emblemBadge.setBackground(panelDrawable(activity, style, palette, false, 14));

        android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);
        String emblemChoice = sp.getString("launcher_emblem", "Projectivity Prism");

        VectorGlyph emblemGlyph = new VectorGlyph(activity, VectorGlyph.Type.EMBLEM, palette.accent);
        emblemBadge.addView(emblemGlyph, new LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24)));

        TextView badgeText = text(activity, emblemChoice.toUpperCase(Locale.ROOT), 12, palette.primaryText, true);
        badgeText.setLetterSpacing(0.1f);
        badgeText.setPadding(dp(activity, 10), 0, 0, 0);
        emblemBadge.addView(badgeText);

        banner.addView(emblemBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return banner;
    }

    // =========================================================================
    // QUICK CONTROLS DOCK (VOLUME, WI-FI SWITCH, HARDWARE STATUS)
    // =========================================================================

    private static View createQuickControlsDock(Activity activity, Style style,
                                                ThemePalette palette, Listener listener,
                                                Runnable onLeftEscape) {
        LinearLayout dock = new LinearLayout(activity);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setClipChildren(false);
        dock.setClipToPadding(false);
        dock.setPadding(0, dp(activity, 14), 0, dp(activity, 8));

        // Volume Controller Card (Fixed clipping, full button visibility)
        LinearLayout volCard = new LinearLayout(activity);
        volCard.setOrientation(LinearLayout.HORIZONTAL);
        volCard.setGravity(Gravity.CENTER_VERTICAL);
        volCard.setClipChildren(false);
        volCard.setClipToPadding(false);
        volCard.setPadding(dp(activity, 18), dp(activity, 8), dp(activity, 18), dp(activity, 8));
        volCard.setBackground(panelDrawable(activity, style, palette, false, 16));
        dock.addView(volCard, new LinearLayout.LayoutParams(dp(activity, 320), dp(activity, 60)));

        VectorGlyph volGlyph = new VectorGlyph(activity, VectorGlyph.Type.VOLUME, palette.accent);
        volCard.addView(volGlyph, new LinearLayout.LayoutParams(dp(activity, 18), dp(activity, 18)));

        TextView volLabel = text(activity, " Volume: " + SystemHub.getVolumePercent(activity) + "%",
                14, palette.primaryText, true);
        volCard.addView(volLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FocusIconButton volDown = new FocusIconButton(activity, style, palette,
                VectorGlyph.Type.MINUS, "", 104);
        volDown.setContentDescription("Volume down");
        volDown.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (onLeftEscape != null) { onLeftEscape.run(); return true; }
            }
            return false;
        });
        volDown.setOnClickListener(v -> {
            int newVol = SystemHub.adjustVolume(activity, -5);
            volLabel.setText(" Volume: " + newVol + "%");
            listener.onVolumeChanged(newVol);
        });
        volCard.addView(volDown, new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 34)));

        FocusIconButton volUp = new FocusIconButton(activity, style, palette,
                VectorGlyph.Type.PLUS, "", 104);
        volUp.setContentDescription("Volume up");
        LinearLayout.LayoutParams upParams = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 34));
        upParams.leftMargin = dp(activity, 8);
        volUp.setOnClickListener(v -> {
            int newVol = SystemHub.adjustVolume(activity, 5);
            volLabel.setText(" Volume: " + newVol + "%");
            listener.onVolumeChanged(newVol);
        });
        volCard.addView(volUp, upParams);

        // Network & Wi-Fi Card with Vector Wi-Fi Icon
        LinearLayout netCard = new LinearLayout(activity);
        netCard.setOrientation(LinearLayout.HORIZONTAL);
        netCard.setGravity(Gravity.CENTER_VERTICAL);
        netCard.setFocusable(true);
        netCard.setClickable(true);
        netCard.setPadding(dp(activity, 18), dp(activity, 10), dp(activity, 18), dp(activity, 10));
        netCard.setBackground(panelDrawable(activity, style, palette, false, 16));
        LinearLayout.LayoutParams netParams = new LinearLayout.LayoutParams(dp(activity, 350), dp(activity, 54));
        netParams.leftMargin = dp(activity, 14);
        dock.addView(netCard, netParams);

        VectorGlyph wifiGlyph = new VectorGlyph(activity, VectorGlyph.Type.WIFI, palette.accent);
        netCard.addView(wifiGlyph, new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22)));

        LinearLayout netCopy = vertical(activity);
        netCopy.setPadding(dp(activity, 10), 0, 0, 0);
        netCard.addView(netCopy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView netTitle = text(activity, "Wi-Fi: " + SystemHub.getWifiName(activity), 14, palette.primaryText, true);
        netTitle.setMaxLines(1);
        netTitle.setEllipsize(TextUtils.TruncateAt.END);
        netCopy.addView(netTitle);
        TextView netSub = text(activity, "TV IP: " + SystemHub.getTvIpAddress() + " • Click to Change",
                12, palette.secondaryText, false);
        netCopy.addView(netSub);

        netCard.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(panelDrawable(activity, style, palette, focused, 16));
            v.animate().scaleX(focused ? 1.03f : 1f).scaleY(focused ? 1.03f : 1f).setDuration(120).start();
        });
        netCard.setOnClickListener(v -> listener.onOpenWifiSettings());

        // System Resources Card with Vector Resources Chip Icon
        SystemHub.RamInfo ram = SystemHub.getRamInfo(activity);
        LinearLayout ramCard = new LinearLayout(activity);
        ramCard.setOrientation(LinearLayout.HORIZONTAL);
        ramCard.setGravity(Gravity.CENTER_VERTICAL);
        ramCard.setPadding(dp(activity, 18), dp(activity, 10), dp(activity, 18), dp(activity, 10));
        ramCard.setBackground(panelDrawable(activity, style, palette, false, 16));
        LinearLayout.LayoutParams ramParams = new LinearLayout.LayoutParams(0, dp(activity, 54), 1f);
        ramParams.leftMargin = dp(activity, 14);
        dock.addView(ramCard, ramParams);

        VectorGlyph chipGlyph = new VectorGlyph(activity, VectorGlyph.Type.RESOURCES, palette.accent);
        ramCard.addView(chipGlyph, new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22)));

        LinearLayout ramCopy = vertical(activity);
        ramCopy.setPadding(dp(activity, 10), 0, 0, 0);
        ramCard.addView(ramCopy, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView ramTitle = text(activity, "RAM: " + ram.getSummary(), 13, palette.primaryText, true);
        ramCopy.addView(ramTitle);
        TextView ramSub = text(activity, "Storage: " + SystemHub.getStorageInfo().getSummary(),
                12, palette.secondaryText, false);
        ramSub.setMaxLines(1);
        ramSub.setEllipsize(TextUtils.TruncateAt.END);
        ramCopy.addView(ramSub);

        // Install APK Quick Card
        LinearLayout apkCard = new LinearLayout(activity);
        apkCard.setOrientation(LinearLayout.HORIZONTAL);
        apkCard.setGravity(Gravity.CENTER_VERTICAL);
        apkCard.setFocusable(true);
        apkCard.setClickable(true);
        apkCard.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
        apkCard.setBackground(panelDrawable(activity, style, palette, false, 16));
        apkCard.setContentDescription("Open APK Installer to scan and install local APKs");
        apkCard.setOnClickListener(v -> listener.onOpenLauncherSettings());
        apkCard.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(panelDrawable(activity, style, palette, focused, 16));
            v.animate().scaleX(focused ? 1.04f : 1f).scaleY(focused ? 1.04f : 1f).setDuration(120).start();
        });
        LinearLayout.LayoutParams apkParams = new LinearLayout.LayoutParams(dp(activity, 160), dp(activity, 54));
        apkParams.leftMargin = dp(activity, 14);
        dock.addView(apkCard, apkParams);

        VectorGlyph apkGlyph = new VectorGlyph(activity, VectorGlyph.Type.PACKAGE, palette.accent);
        apkCard.addView(apkGlyph, new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20)));
        TextView apkLabel = text(activity, " Install APK", 13, palette.primaryText, true);
        apkCard.addView(apkLabel);

        // Google Search Quick Card
        LinearLayout searchCard = new LinearLayout(activity);
        searchCard.setOrientation(LinearLayout.HORIZONTAL);
        searchCard.setGravity(Gravity.CENTER_VERTICAL);
        searchCard.setFocusable(true);
        searchCard.setClickable(true);
        searchCard.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
        searchCard.setBackground(panelDrawable(activity, style, palette, false, 16));
        searchCard.setContentDescription("Search Google or browse the web");
        searchCard.setOnClickListener(v -> listener.onOpenWebSearch(""));
        searchCard.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(panelDrawable(activity, style, palette, focused, 16));
            v.animate().scaleX(focused ? 1.04f : 1f).scaleY(focused ? 1.04f : 1f).setDuration(120).start();
        });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(dp(activity, 160), dp(activity, 54));
        searchParams.leftMargin = dp(activity, 14);
        dock.addView(searchCard, searchParams);

        // Music Hub Ruger Quick Card
        LinearLayout musicCard = new LinearLayout(activity);
        musicCard.setOrientation(LinearLayout.HORIZONTAL);
        musicCard.setGravity(Gravity.CENTER_VERTICAL);
        musicCard.setFocusable(true);
        musicCard.setClickable(true);
        musicCard.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
        musicCard.setBackground(panelDrawable(activity, style, palette, false, 16));
        musicCard.setContentDescription("Open Music Hub Ruger with 3D WebGL Audio Engine and Graphic EQ");
        musicCard.setOnClickListener(v -> listener.onOpenMusicHub());
        musicCard.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(panelDrawable(activity, style, palette, focused, 16));
            v.animate().scaleX(focused ? 1.04f : 1f).scaleY(focused ? 1.04f : 1f).setDuration(120).start();
        });
        LinearLayout.LayoutParams musicParams = new LinearLayout.LayoutParams(dp(activity, 165), dp(activity, 54));
        musicParams.leftMargin = dp(activity, 14);
        dock.addView(musicCard, musicParams);

        VectorGlyph musicGlyph = new VectorGlyph(activity, VectorGlyph.Type.MUSIC, palette.accent);
        musicCard.addView(musicGlyph, new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20)));
        TextView musicLabel = text(activity, " Music Hub", 13, palette.primaryText, true);
        musicCard.addView(musicLabel);

        return dock;
    }

    // =========================================================================
    // SECTION BUILDER (70DP+ HEADROOM, ZERO CLIPPING ON FOCUS SCALE & SHADOWS)
    // =========================================================================

    private static LinearLayout addSectionRow(Activity activity, LinearLayout content,
                                              ThemePalette palette, String title, String subtitle) {
        LinearLayout section = vertical(activity);
        section.setClipChildren(false);
        section.setClipToPadding(false);
        section.setPadding(0, dp(activity, 16), 0, 0);
        content.addView(section, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout heading = new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setClipChildren(false);
        section.addView(heading, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 36)));

        TextView label = text(activity, title, 20, palette.primaryText, true);
        heading.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (subtitle != null) {
            TextView hint = text(activity, subtitle, 13, palette.secondaryText, false);
            hint.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            heading.addView(hint);
        }

        // Generous vertical room: 206dp height gives 70dp headroom over 136dp card!
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setClipChildren(false);
        scroll.setFillViewport(false);
        scroll.setFocusable(false);
        section.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 206)));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(dp(activity, 16), dp(activity, 32), dp(activity, 28), dp(activity, 34));
        scroll.addView(row, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        return row;
    }

    private static void addLaunchTile(LinearLayout row, Activity activity, Style style,
                                      ThemePalette palette, Listener listener,
                                      LaunchItem item, boolean input, boolean systemSettings,
                                      int focusScale, boolean isFirst, Runnable onLeftEscape) {
        VectorGlyph.Type glyphType;
        if (item.isPc) {
            glyphType = VectorGlyph.Type.PC;
        } else if (input) {
            String label = item.label != null ? item.label.toLowerCase(Locale.ROOT) : "";
            if (label.contains("playstation") || label.contains("switch") || label.contains("xbox") || label.contains("console")) {
                glyphType = VectorGlyph.Type.GAMEPAD;
            } else {
                glyphType = VectorGlyph.Type.HDMI;
            }
        } else if (systemSettings) {
            glyphType = VectorGlyph.Type.SETTINGS;
        } else {
            glyphType = VectorGlyph.Type.PLAY;
        }
        LaunchTile tile = new LaunchTile(activity, item, style, palette, glyphType, focusScale);

        String tileTag;
        if (item.isPc) {
            tileTag = "tile_pc";
        } else if (item.inputName != null) {
            tileTag = "tile_input_" + item.inputName;
        } else if (item.packageName != null) {
            tileTag = "tile_app_" + item.packageName;
        } else {
            tileTag = "tile_" + item.label;
        }
        tile.setTag(tileTag);

        StringBuilder desc = new StringBuilder(item.label);
        if (item.category != null) desc.append(". ").append(item.category);
        if (item.title != null) desc.append(". ").append(item.title);
        tile.setContentDescription(desc.toString());

        tile.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && isFirst) {
                    if (onLeftEscape != null) {
                        onLeftEscape.run();
                        return true;
                    }
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && input) {
                    if (onLeftEscape != null) {
                        onLeftEscape.run();
                        return true;
                    }
                }
            }
            return false;
        });

        tile.setOnClickListener(v -> {
            if (systemSettings) {
                listener.onOpenAndroidSettings();
            } else if (item.isPc) {
                listener.onSwitchToPc();
            } else if (input) {
                listener.onOpenInput(item.inputName == null ? item.label : item.inputName);
            } else {
                listener.onOpenApp(item.packageName, item.label);
            }
        });

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                dp(activity, 204), dp(activity, 136));
        if (row.getChildCount() > 0) {
            params.leftMargin = dp(activity, 16);
        }
        row.addView(tile, params);
    }

    // =========================================================================
    // SIDEBAR VIEW (VECTOR ICONS ONLY, ZERO EMOJIS, FLUID EXPAND/COLLAPSE)
    // =========================================================================

    public static final class SidebarView extends LinearLayout {
        private final Activity activity;
        private final Style style;
        private final ThemePalette palette;
        private final Listener listener;
        private final Runnable onFocusEscape;
        private final String sidebarPos;
        private final boolean isHorizontal;

        private final LinearLayout navItemsContainer;
        private final TextView profileName;
        private final TextView profileStatus;
        private final TextView brandText;

        public SidebarView(Activity activity, Style style, ThemePalette palette,
                           Listener listener, Runnable onFocusEscape) {
            this(activity, style, palette, listener, onFocusEscape, "Left");
        }

        public SidebarView(Activity activity, Style style, ThemePalette palette,
                           Listener listener, Runnable onFocusEscape, boolean isHorizontal) {
            this(activity, style, palette, listener, onFocusEscape, isHorizontal ? "Top" : "Left");
        }

        public SidebarView(Activity activity, Style style, ThemePalette palette,
                           Listener listener, Runnable onFocusEscape, String sidebarPos) {
            super(activity);
            this.activity = activity;
            this.style = style;
            this.palette = palette;
            this.listener = listener;
            this.onFocusEscape = onFocusEscape;
            this.sidebarPos = sidebarPos != null ? sidebarPos : "Left";
            this.isHorizontal = "Top".equalsIgnoreCase(this.sidebarPos) || "Bottom".equalsIgnoreCase(this.sidebarPos);

            setOrientation(isHorizontal ? HORIZONTAL : VERTICAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setClipChildren(false);
            setClipToPadding(false);

            // True Liquid Glass Dock Background matching active style and palette
            GradientDrawable dockBg = new GradientDrawable();
            dockBg.setColor(palette.surface);
            dockBg.setStroke(dp(activity, 1), palette.surfaceBorder);

            if (isHorizontal) {
                dockBg.setCornerRadius(dp(activity, 16));
                setBackground(dockBg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 50));
                lp.setMargins(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8));
                setLayoutParams(lp);
            } else {
                dockBg.setCornerRadii(new float[]{
                        0, 0,
                        dp(activity, 22), dp(activity, 22),
                        dp(activity, 22), dp(activity, 22),
                        0, 0
                });
                setBackground(dockBg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        dp(activity, 155), ViewGroup.LayoutParams.MATCH_PARENT);
                lp.setMargins(0, dp(activity, 12), 0, dp(activity, 12));
                setLayoutParams(lp);
            }

            android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);

            // Profile Header
            LinearLayout profileBox = new LinearLayout(activity);
            profileBox.setGravity(Gravity.CENTER_VERTICAL);
            profileBox.setPadding(dp(activity, 12), dp(activity, isHorizontal ? 6 : 12),
                    dp(activity, 12), dp(activity, isHorizontal ? 6 : 12));
            addView(profileBox, isHorizontal ?
                    new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT) :
                    new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 62)));

            // User-Uploaded Circular Avatar
            View avatar = createCircularAvatarView(activity, 38, palette);
            profileBox.addView(avatar);

            LinearLayout profileMeta = vertical(activity);
            profileMeta.setPadding(dp(activity, 10), 0, dp(activity, isHorizontal ? 14 : 0), 0);
            profileBox.addView(profileMeta, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            profileName = text(activity, USER_NAME, 13, palette.primaryText, true);
            profileMeta.addView(profileName);

            String tagline = sp.getString("profile_tagline", "PC Active");
            profileStatus = text(activity, tagline, 10, GREEN_ACTIVE, false);
            profileMeta.addView(profileStatus);

            // Nav Items container
            navItemsContainer = new LinearLayout(activity);
            navItemsContainer.setOrientation(isHorizontal ? HORIZONTAL : VERTICAL);
            navItemsContainer.setGravity(Gravity.CENTER_VERTICAL);
            navItemsContainer.setClipChildren(false);
            navItemsContainer.setClipToPadding(false);
            navItemsContainer.setPadding(dp(activity, 10), dp(activity, isHorizontal ? 4 : 12),
                    dp(activity, 10), dp(activity, isHorizontal ? 4 : 12));
            addView(navItemsContainer, isHorizontal ?
                    new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f) :
                    new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            addNavItem(VectorGlyph.Type.HOME, "Home", () -> {
                if (onFocusEscape != null) onFocusEscape.run();
            });
            addNavItem(VectorGlyph.Type.MUSIC, "Music Hub", listener::onOpenMusicHub);
            addNavItem(VectorGlyph.Type.PC, "PC / HDMI", listener::onSwitchToPc);
            addNavItem(VectorGlyph.Type.WIFI, "Network", listener::onOpenWifiSettings);
            addNavItem(VectorGlyph.Type.SETTINGS, "Settings", listener::onOpenLauncherSettings);

            // Bottom Brand
            brandText = text(activity, "GLASS TV", 11, palette.secondaryText, true);
            brandText.setLetterSpacing(0.12f);
            brandText.setGravity(Gravity.CENTER);
            brandText.setPadding(0, dp(activity, 14), 0, dp(activity, 14));
            if (!isHorizontal) {
                addView(brandText);
            }
        }

        public boolean containsView(View v) {
            if (v == null) return false;
            android.view.ViewParent p = v.getParent();
            while (p != null) {
                if (p == this) return true;
                p = p.getParent();
            }
            return false;
        }

        public void requestActiveFocus() {
            animate().translationX(0f).translationY(0f).alpha(1f).setDuration(160).start();
            if (navItemsContainer.getChildCount() > 0) {
                View first = navItemsContainer.getChildAt(0);
                first.requestFocus();
            }
        }

        private void addNavItem(VectorGlyph.Type iconType, String label, Runnable action) {
            LinearLayout item = new LinearLayout(activity);
            item.setOrientation(HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setFocusable(true);
            item.setClickable(true);
            item.setClipChildren(false);
            item.setClipToPadding(false);
            item.setTag("nav_" + iconType.name());
            item.setPadding(dp(activity, 14), dp(activity, isHorizontal ? 8 : 11),
                    dp(activity, 14), dp(activity, isHorizontal ? 8 : 11));
            item.setBackground(panelDrawable(activity, style, palette, false, 14));

            VectorGlyph glyph = new VectorGlyph(activity, iconType, palette.primaryText);
            item.addView(glyph, new LayoutParams(dp(activity, 18), dp(activity, 18)));

            TextView labelView = text(activity, label, 13, palette.primaryText, true);
            labelView.setPadding(dp(activity, 10), 0, 0, 0);
            if (isHorizontal) {
                item.addView(labelView, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                item.addView(labelView, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }

            item.setOnFocusChangeListener((v, hasFocus) -> {
                v.setBackground(panelDrawable(activity, style, palette, hasFocus, 14));
                v.animate().scaleX(hasFocus ? 1.04f : 1f).scaleY(hasFocus ? 1.04f : 1f).setDuration(120).start();
                glyph.setIconColor(hasFocus ? palette.accent : palette.primaryText);
            });

            item.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if ("Top".equalsIgnoreCase(sidebarPos) && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (onFocusEscape != null) { onFocusEscape.run(); return true; }
                    } else if ("Bottom".equalsIgnoreCase(sidebarPos) && keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                        if (onFocusEscape != null) { onFocusEscape.run(); return true; }
                    } else if ("Right".equalsIgnoreCase(sidebarPos) && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        if (onFocusEscape != null) { onFocusEscape.run(); return true; }
                    } else if (!"Right".equalsIgnoreCase(sidebarPos) && !"Top".equalsIgnoreCase(sidebarPos) && !"Bottom".equalsIgnoreCase(sidebarPos) && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        if (onFocusEscape != null) { onFocusEscape.run(); return true; }
                    }
                }
                return false;
            });

            item.setOnClickListener(v -> action.run());

            if (isHorizontal) {
                LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 44));
                params.rightMargin = dp(activity, 10);
                navItemsContainer.addView(item, params);
            } else {
                LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 50));
                params.bottomMargin = dp(activity, 6);
                navItemsContainer.addView(item, params);
            }
        }
    }

    // =========================================================================
    // FULL SETTINGS HUB (CUSTOMIZABLE PHYSICS, SPEED, TRAIL, DUAL PANE)
    // =========================================================================

    public static View createSettings(Activity activity, Style style, Listener listener,
                                      MotionConfig motionConfig) {
        return createSettings(activity, style, listener, motionConfig, null);
    }

    public static View createSettings(Activity activity, Style style, Listener listener,
                                      MotionConfig motionConfig, View wallpaperBackground) {
        requireHost(activity, listener);
        Style selected = style == null ? Style.FROSTED : style;
        ThemePalette palette = paletteFor(selected);
        final MotionConfig motion = motionConfig != null ? motionConfig :
                new MotionConfig(true, 65, 50, 160, 240, 104);

        FrameLayout screen = createScreen(activity, selected, palette, wallpaperBackground);
        screen.setClipChildren(false);
        screen.setClipToPadding(false);

        // Motion overlay for settings
        MotionBlurOverlay overlay = new MotionBlurOverlay(activity);
        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
        screen.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout page = vertical(activity);
        page.setClipChildren(false);
        page.setClipToPadding(false);
        screen.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Settings Header
        View settingsHeader = createSettingsHeader(activity, selected, palette, listener);
        settingsHeader.setElevation(14f);
        LinearLayout.LayoutParams shParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        shParams.setMargins(dp(activity, 36), dp(activity, 12), dp(activity, 36), dp(activity, 6));
        page.addView(settingsHeader, shParams);

        // Dual Pane: Left Category List + Right Detail Cards
        LinearLayout split = new LinearLayout(activity);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setClipChildren(true);
        split.setClipToPadding(true);
        page.addView(split, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Left Category Pane
        ScrollView leftScroll = new ScrollView(activity);
        leftScroll.setClipChildren(true);
        leftScroll.setClipToPadding(true);
        LinearLayout categoryList = vertical(activity);
        categoryList.setClipChildren(false);
        categoryList.setClipToPadding(false);
        categoryList.setPadding(dp(activity, 42), dp(activity, 18), dp(activity, 16), dp(activity, 28));
        leftScroll.addView(categoryList, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        split.addView(leftScroll, new LinearLayout.LayoutParams(dp(activity, 300), ViewGroup.LayoutParams.MATCH_PARENT));

        // Right Detail Pane
        ScrollView rightScroll = new ScrollView(activity);
        rightScroll.setClipChildren(true);
        rightScroll.setClipToPadding(true);
        LinearLayout detailContainer = vertical(activity);
        detailContainer.setClipChildren(false);
        detailContainer.setClipToPadding(false);
        detailContainer.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 52), dp(activity, 36));
        rightScroll.addView(detailContainer, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        split.addView(rightScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        final VectorGlyph.Type[] categoryIcons = {
                VectorGlyph.Type.SPEED,
                VectorGlyph.Type.HDMI,
                VectorGlyph.Type.HOME,
                VectorGlyph.Type.PACKAGE,
                VectorGlyph.Type.VOLUME,
                VectorGlyph.Type.WIFI,
                VectorGlyph.Type.RESOURCES,
                VectorGlyph.Type.USER,
                VectorGlyph.Type.THEME
        };

        final String[] categoryTitles = {
                "Motion Blur & Physics",
                "Inputs & HDMI",
                "Sidebar & Navigation",
                "APK Installer & Apps",
                "Audio & Master Sound",
                "Network & Wi-Fi",
                "System Resources",
                "Profile & Identity",
                "Themes & Wallpaper"
        };

        final View[] categoryViews = new View[categoryTitles.length];
        final int[] selectedCategory = {0};
        Runnable[] renderDetail = new Runnable[categoryTitles.length];

        Runnable returnToActiveCategory = () -> {
            if (categoryViews[selectedCategory[0]] != null) {
                categoryViews[selectedCategory[0]].requestFocus();
            }
        };

        // 0: Motion Blur & Physics (Full animation speed, trail lingering, blend controls)
        renderDetail[0] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Motion Blur & Physics Engine", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity,
                    "Customize animation travel speed, ghost trail evaporation time, smear passes, and blend softness.",
                    14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            // Motion Blur Enabled Toggle
            addToggleSetting(activity, detailContainer, style, palette,
                    "Enable Motion Blur", "Renders directional acrylic ghost trails when navigating.",
                    motion.enabled, returnToActiveCategory, newState -> {
                        motion.enabled = newState;
                        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // 1. Motion Blur Speed (Animation Travel Duration)
            addSliderSetting(activity, detailContainer, style, palette,
                    "Animation Travel Speed", "Transition duration (Fast 80ms - Fluid 160ms - Cinematic 350ms).",
                    motion.speedMs, 80, 350, " ms", returnToActiveCategory, val -> {
                        motion.speedMs = val;
                        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // 2. Trail Lingering Duration (Trail it leaves behind)
            addSliderSetting(activity, detailContainer, style, palette,
                    "Trail Lingering Duration", "How long the ghost trail persists before evaporating (100ms - 600ms).",
                    motion.decayMs, 100, 600, " ms", returnToActiveCategory, val -> {
                        motion.decayMs = val;
                        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // 3. Motion Blur Smear Passes / Intensity
            addSliderSetting(activity, detailContainer, style, palette,
                    "Motion Blur Smear Intensity", "Number of ghost passes and smear distance.",
                    motion.amount, 0, 100, "%", returnToActiveCategory, val -> {
                        motion.amount = val;
                        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // 4. Motion Blend & Acrylic Softness
            addSliderSetting(activity, detailContainer, style, palette,
                    "Motion Blend & Acrylic Softness", "Controls diffusion radius, alpha falloff, and glass softness.",
                    motion.blend, 0, 100, "%", returnToActiveCategory, val -> {
                        motion.blend = val;
                        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // 5. Focus Zoom Scale Slider
            addSliderSetting(activity, detailContainer, style, palette,
                    "Focus Zoom Scale", "Scale expansion when an item is selected (1.00x - 1.08x).",
                    motion.focusScale, 100, 108, "x", returnToActiveCategory, val -> {
                        motion.focusScale = val;
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // 6. Kinematic Motion Blur Easing Curve
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Animation Motion Curve", "Kinematic physics curve for navigation glide and hover responsiveness.",
                    new String[]{"Fluid Decelerate", "Kinetic Spring", "Snappy Linear"},
                    motion.curve, returnToActiveCategory, newCurve -> {
                        motion.curve = newCurve;
                        overlay.setConfig(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, palette.accent, motion.curve);
                        listener.onMotionBlurConfigChanged(motion.enabled, motion.amount, motion.blend,
                                motion.speedMs, motion.decayMs, motion.focusScale, motion.curve);
                    });

            // Live Test Button with Vector Speed Icon
            FocusIconButton testMotionBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.SPEED, "Test Motion Blur Physics", motion.focusScale);
            testMotionBtn.setContentDescription("Triggers an animated motion blur glide with current physics settings");
            testMotionBtn.setOnClickListener(v -> overlay.triggerTestMotion(screen.getWidth(), screen.getHeight()));
            testMotionBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(dp(activity, 280), dp(activity, 50));
            btnParams.topMargin = dp(activity, 14);
            detailContainer.addView(testMotionBtn, btnParams);

            // Reset to Default Button
            FocusIconButton resetMotionBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.RESET, "Reset Motion Blur to Default", motion.focusScale);
            resetMotionBtn.setContentDescription("Instantly restore all motion blur physics and animation settings to factory defaults");
            resetMotionBtn.setOnClickListener(v -> listener.onResetMotionBlur());
            resetMotionBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams rParams = new LinearLayout.LayoutParams(dp(activity, 280), dp(activity, 50));
            rParams.topMargin = dp(activity, 10);
            detailContainer.addView(resetMotionBtn, rParams);
        };

        // 1: Inputs & HDMI (Live hardware signal status from TvInputManager)
        renderDetail[1] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Display & HDMI Inputs", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity,
                    "Real-time hardware status, computer connection handshake, and display modes.",
                    14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            List<SystemHub.HdmiPortStatus> ports = SystemHub.getAllHdmiStatuses(activity);
            for (SystemHub.HdmiPortStatus st : ports) {
                String stateStr = st.isConnected ? "Connected (Active Signal)" :
                        st.isStandby ? "Connected (Standby)" : "Disconnected (No Cable)";
                addInfoRow(activity, detailContainer, style, palette,
                        "Port " + st.portNumber + " (" + st.label + ")", stateStr + "  |  " + st.summary);
            }

            addInfoRow(activity, detailContainer, style, palette, "Display Capabilities", SystemHub.getDisplaySummary(activity));
            addInfoRow(activity, detailContainer, style, palette, "Gaming & PC Mode", "Auto Low Latency (ALLM) Active • RGB 4:4:4");

            FocusIconButton switchPcBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.PC, "Switch to PC (HDMI 1)", motion.focusScale);
            switchPcBtn.setContentDescription("Switch video output to HDMI 1 computer");
            switchPcBtn.setOnClickListener(v -> listener.onSwitchToPc());
            switchPcBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams pcParams = new LinearLayout.LayoutParams(dp(activity, 250), dp(activity, 48));
            pcParams.topMargin = dp(activity, 14);
            detailContainer.addView(switchPcBtn, pcParams);

            FocusIconButton dispSettings = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.HDMI, "Open System Display Settings", motion.focusScale);
            dispSettings.setOnClickListener(v -> SystemHub.openDisplaySettings(activity));
            dispSettings.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams dispParams = new LinearLayout.LayoutParams(dp(activity, 270), dp(activity, 48));
            dispParams.topMargin = dp(activity, 10);
            dispParams.bottomMargin = dp(activity, 12);
            detailContainer.addView(dispSettings, dispParams);

            android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);
            String currentBoot = sp.getString("boot_startup", "Home Screen");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Default Boot Target", "Choose destination screen when TV is powered on.",
                    new String[]{"Home Screen", "Auto-switch to PC (HDMI 1)"},
                    currentBoot, returnToActiveCategory, newBoot -> {
                        listener.onBootStartupChanged(newBoot);
                    });

            String currentH2 = sp.getString("hdmi2_label", "Port 2");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "HDMI 2 Device Label", "Customize port 2 identity and tile icon.",
                    new String[]{"Port 2", "PlayStation 5", "Nintendo Switch", "Xbox Series X"},
                    currentH2, returnToActiveCategory, newH2 -> {
                        listener.onHdmiLabelChanged(2, newH2);
                    });

            String currentH3 = sp.getString("hdmi3_label", "Audio eARC");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "HDMI 3 (eARC) Label", "Customize port 3 audio/streaming identity.",
                    new String[]{"Audio eARC", "Soundbar", "Apple TV", "AV Receiver"},
                    currentH3, returnToActiveCategory, newH3 -> {
                        listener.onHdmiLabelChanged(3, newH3);
                    });
        };

        // 2: Sidebar & Navigation Options
        renderDetail[2] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Sidebar & Navigation Options", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Dock positioning, auto-hide delay, and navigation responsiveness.", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);
            String currentPos = sp.getString("sidebar_position", "Left");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Sidebar Placement", "Move the main navigation dock to your preferred screen edge.",
                    new String[]{"Left", "Top", "Right", "Bottom"},
                    currentPos, returnToActiveCategory, newPos -> {
                        listener.onSidebarPositionChanged(newPos);
                    });

            String currentAutoHide = sp.getString("sidebar_autohide", "Never");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Auto-Hide Delay", "Automatically slide the sidebar away when browsing content.",
                    new String[]{"Never", "3 Seconds", "5 Seconds", "10 Seconds"},
                    currentAutoHide, returnToActiveCategory, newDelay -> {
                        listener.onSidebarAutoHideChanged(newDelay);
                    });
        };

        // 3: APK Installer & Apps
        renderDetail[3] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "APK Installer & Applications", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Scan local/USB storage for APK packages and manage installed apps.", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            FocusIconButton scanApkBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.PACKAGE, "Scan Device & USB for APKs", motion.focusScale);
            scanApkBtn.setOnClickListener(v -> {
                List<SystemHub.ApkItem> apks = SystemHub.scanForApks(activity);
                if (apks.isEmpty()) {
                    Toast.makeText(activity, "No .apk files found in Downloads, Movies, or USB storage.", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(activity, "Found " + apks.size() + " APK installer packages.", Toast.LENGTH_SHORT).show();
                    renderDetail[3].run();
                }
            });
            scanApkBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams scanParams = new LinearLayout.LayoutParams(dp(activity, 320), dp(activity, 50));
            detailContainer.addView(scanApkBtn, scanParams);

            // Found APKs list
            List<SystemHub.ApkItem> foundApks = SystemHub.scanForApks(activity);
            if (!foundApks.isEmpty()) {
                TextView apkHeader = text(activity, "Discovered Packages (" + foundApks.size() + ")", 16, palette.accent, true);
                apkHeader.setPadding(0, dp(activity, 16), 0, dp(activity, 8));
                detailContainer.addView(apkHeader);

                for (SystemHub.ApkItem apk : foundApks) {
                    LinearLayout apkRow = new LinearLayout(activity);
                    apkRow.setOrientation(LinearLayout.HORIZONTAL);
                    apkRow.setGravity(Gravity.CENTER_VERTICAL);
                    apkRow.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
                    apkRow.setBackground(panelDrawable(activity, style, palette, false, 14));
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowParams.bottomMargin = dp(activity, 8);
                    detailContainer.addView(apkRow, rowParams);

                    VectorGlyph pkgIcon = new VectorGlyph(activity, VectorGlyph.Type.PACKAGE, palette.accent);
                    apkRow.addView(pkgIcon, new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20)));

                    LinearLayout meta = vertical(activity);
                    meta.setPadding(dp(activity, 12), 0, 0, 0);
                    apkRow.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView name = text(activity, apk.appName, 14, palette.primaryText, true);
                    meta.addView(name);
                    TextView info = text(activity, apk.packageName + " • " + apk.versionName + " • " + apk.sizeFormatted, 12, palette.secondaryText, false);
                    meta.addView(info);

                    FocusIconButton installBtn = new FocusIconButton(activity, style, palette,
                            VectorGlyph.Type.DOWNLOAD, "Install", motion.focusScale);
                    installBtn.setOnClickListener(v -> SystemHub.installApk(activity, apk.file));
                    apkRow.addView(installBtn, new LinearLayout.LayoutParams(dp(activity, 130), dp(activity, 42)));
                }
            }

            // Installed apps list with storage sizes
            TextView instHeader = text(activity, "Installed User Applications", 16, palette.accent, true);
            instHeader.setPadding(0, dp(activity, 20), 0, dp(activity, 8));
            detailContainer.addView(instHeader);

            PackageManager pm = activity.getPackageManager();
            List<ApplicationInfo> installed = pm.getInstalledApplications(0);
            for (ApplicationInfo ai : installed) {
                if (ai.packageName.equals(activity.getPackageName())) continue;
                boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                boolean isUpdated = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (!isSystem || isUpdated || ai.packageName.contains("vending") || ai.packageName.contains("youtube") || ai.packageName.contains("sendfilestotv")) {
                    SystemHub.AppDetail detail = SystemHub.getAppDetail(activity, ai.packageName);
                    if (detail == null) continue;

                    LinearLayout appRow = new LinearLayout(activity);
                    appRow.setOrientation(LinearLayout.HORIZONTAL);
                    appRow.setGravity(Gravity.CENTER_VERTICAL);
                    appRow.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
                    appRow.setBackground(panelDrawable(activity, style, palette, false, 14));
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowParams.bottomMargin = dp(activity, 8);
                    detailContainer.addView(appRow, rowParams);

                    LinearLayout meta = vertical(activity);
                    meta.setPadding(dp(activity, 8), 0, 0, 0);
                    appRow.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView name = text(activity, detail.label, 14, palette.primaryText, true);
                    meta.addView(name);
                    TextView info = text(activity, detail.packageName + " • " + detail.versionName + " • Size: " + detail.sizeFormatted, 12, palette.secondaryText, false);
                    meta.addView(info);

                    FocusIconButton infoBtn = new FocusIconButton(activity, style, palette,
                            VectorGlyph.Type.INFO, "App Info", motion.focusScale);
                    infoBtn.setOnClickListener(v -> listener.onOpenAppDetails(detail.packageName));
                    appRow.addView(infoBtn, new LinearLayout.LayoutParams(dp(activity, 130), dp(activity, 42)));
                }
            }
        };

        // 4: Audio & Master Sound
        renderDetail[4] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Audio & Master Sound", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Master volume, TV remote navigation sounds, and audio engine.", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            int curVol = SystemHub.getVolumePercent(activity);
            addSliderSetting(activity, detailContainer, style, palette,
                    "Master TV Volume", "Direct system stream volume control.",
                    curVol, 0, 100, "%", returnToActiveCategory, val -> {
                        SystemHub.setVolumePercent(activity, val);
                        listener.onVolumeChanged(val);
                    });

            addToggleSetting(activity, detailContainer, style, palette,
                    "Mute Master Audio", "Silences all TV and media output.",
                    SystemHub.isAudioMuted(activity), returnToActiveCategory,
                    newState -> listener.onToggleMute());

            // TV Remote Navigation Click Sound Profiles
            String currentSound = NavigationSoundEngine.getCurrentProfile(activity);
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Remote Menu Click Sound", "Tactile procedural sound feedback when navigating. Hovering/selecting plays a live preview.",
                    NavigationSoundEngine.PROFILES, currentSound, returnToActiveCategory, newSound -> {
                        listener.onNavSoundProfileChanged(newSound);
                    });

            FocusIconButton musicHubBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.MUSIC, "Open Music Hub Ruger (3D WebGL / EQ)", motion.focusScale);
            musicHubBtn.setOnClickListener(v -> listener.onOpenMusicHub());
            musicHubBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams mParams = new LinearLayout.LayoutParams(dp(activity, 380), dp(activity, 50));
            mParams.topMargin = dp(activity, 14);
            detailContainer.addView(musicHubBtn, mParams);
        };

        // 5: Network & Wi-Fi
        renderDetail[5] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Network & Wi-Fi", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Local IP address, connected host PC, and wireless controls.", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            addInfoRow(activity, detailContainer, style, palette, "TV IP Address", SystemHub.getTvIpAddress());
            addInfoRow(activity, detailContainer, style, palette, "Connected PC Host", SystemHub.getConnectedHostIp() + " (Active)");
            addInfoRow(activity, detailContainer, style, palette, "Wi-Fi Network", SystemHub.getWifiName(activity));

            FocusIconButton changeWifi = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.WIFI, "Change Wi-Fi Network", motion.focusScale);
            changeWifi.setContentDescription("Open system Wi-Fi picker to change network or password");
            changeWifi.setOnClickListener(v -> listener.onOpenWifiSettings());
            changeWifi.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams wParams = new LinearLayout.LayoutParams(dp(activity, 250), dp(activity, 48));
            wParams.topMargin = dp(activity, 14);
            detailContainer.addView(changeWifi, wParams);
        };

        // 6: System Resources & Storage
        renderDetail[6] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "System Resources & Storage", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Real-time hardware, memory, USB SSD storage, and sync status.", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            SystemHub.RamInfo ram = SystemHub.getRamInfo(activity);
            TvStorageManager.StorageTarget storage = TvStorageManager.getActiveStorage(activity);

            addInfoRow(activity, detailContainer, style, palette, "RAM Memory", ram.getSummary());
            addInfoRow(activity, detailContainer, style, palette, "Active Music / Wallpaper Storage", storage.displayLabel);
            addInfoRow(activity, detailContainer, style, palette, "Storage Space", storage.freeSpaceFormatted + " Free of " + storage.totalSpaceFormatted);
            addInfoRow(activity, detailContainer, style, palette, "TV Model", Build.MODEL + " (" + Build.MANUFACTURER + ")");
            addInfoRow(activity, detailContainer, style, palette, "Android Version", "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            addInfoRow(activity, detailContainer, style, palette, "System Uptime", SystemHub.getUptimeFormatted());

            FocusIconButton syncBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.STORAGE, "Trigger Auto-Sync to USB SSD", motion.focusScale);
            syncBtn.setContentDescription("Migrates all internal audio and wallpaper files to the connected USB SSD database");
            syncBtn.setOnClickListener(v -> {
                new Thread(() -> {
                    int migrated = TvStorageManager.autoSyncInternalToUsb(activity);
                    activity.runOnUiThread(() -> {
                        Toast.makeText(activity, "Auto-Sync Complete! Migrated " + migrated + " files to USB SSD.", Toast.LENGTH_SHORT).show();
                        renderDetail[6].run();
                    });
                }).start();
            });
            syncBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams syncParams = new LinearLayout.LayoutParams(dp(activity, 320), dp(activity, 48));
            syncParams.topMargin = dp(activity, 14);
            detailContainer.addView(syncBtn, syncParams);
        };

        // 7: Profile & Identity
        renderDetail[7] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Profile & Identity", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Personalization and setup ownership for " + USER_NAME + ".", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            addInfoRow(activity, detailContainer, style, palette, "Primary Profile", USER_NAME + " (Master)");
            addInfoRow(activity, detailContainer, style, palette, "Device Name", USER_NAME + "'s Workspace TV Hub");
            addInfoRow(activity, detailContainer, style, palette, "Computer Mode", "Primary Display Connected via HDMI 1");

            // Profile Picture Preview Card
            LinearLayout picCard = new LinearLayout(activity);
            picCard.setOrientation(LinearLayout.HORIZONTAL);
            picCard.setGravity(Gravity.CENTER_VERTICAL);
            picCard.setPadding(dp(activity, 18), dp(activity, 12), dp(activity, 18), dp(activity, 12));
            picCard.setBackground(panelDrawable(activity, style, palette, false, 16));
            LinearLayout.LayoutParams pcp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pcp.topMargin = dp(activity, 10);
            pcp.bottomMargin = dp(activity, 14);
            detailContainer.addView(picCard, pcp);

            View pAvatar = createCircularAvatarView(activity, 52, palette);
            picCard.addView(pAvatar);

            LinearLayout pMeta = vertical(activity);
            pMeta.setPadding(dp(activity, 16), 0, 0, 0);
            picCard.addView(pMeta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView pName = text(activity, USER_NAME + "'s Round Profile Picture", 15, palette.primaryText, true);
            pMeta.addView(pName);
            TextView pStatus = text(activity, "Active Round Picture (Maxim Glasses Cat)", 12, GREEN_ACTIVE, false);
            pMeta.addView(pStatus);

            android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);

            String currentAvatar = sp.getString("profile_avatar", "Modern 'R'");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Profile Avatar Badge", "Choose personal badge style displayed on the sidebar and status header.",
                    new String[]{"Modern 'R'", "Cyber Wolf", "Neon Pilot", "Master Shield"},
                    currentAvatar, returnToActiveCategory, newAvatar -> {
                        listener.onProfileAvatarChanged(newAvatar);
                    });

            String currentEmblem = sp.getString("launcher_emblem", "Projectivity Prism");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Launcher Emblem Logo", "Choose branding emblem displayed on the hero banner.",
                    new String[]{"Projectivity Prism", "Glass Diamond", "Minimal Crown", "Cyber Nexus"},
                    currentEmblem, returnToActiveCategory, newEmblem -> {
                        listener.onLauncherEmblemChanged(newEmblem);
                    });

            String currentTag = sp.getString("profile_tagline", "PC Active");
            addSegmentedSelector(activity, detailContainer, style, palette,
                    "Status Tagline", "Custom status indicator shown next to " + USER_NAME + ".",
                    new String[]{"PC Active", "Gaming Mode", "Creator Hub", "Cinematic 4K"},
                    currentTag, returnToActiveCategory, newTag -> {
                        sp.edit().putString("profile_tagline", newTag).apply();
                    });
        };

        // 8: Themes & Wallpaper Gallery
        renderDetail[8] = () -> {
            detailContainer.removeAllViews();
            TextView title = text(activity, "Themes & Wallpaper Gallery", 26, palette.primaryText, true);
            detailContainer.addView(title);
            TextView sub = text(activity, "Surface glass materials and live video wallpaper background.", 14, palette.secondaryText, false);
            sub.setPadding(0, dp(activity, 4), 0, dp(activity, 22));
            detailContainer.addView(sub);

            FocusIconButton themePicker = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.THEME, "Choose Glass Material (Frosted / Clear / Blur)", motion.focusScale);
            themePicker.setOnClickListener(v -> listener.onOpenThemePicker(selected));
            themePicker.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams tParams = new LinearLayout.LayoutParams(dp(activity, 420), dp(activity, 50));
            detailContainer.addView(themePicker, tParams);

            FocusIconButton wallpaperBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.VIDEO, "Import Video Wallpaper from File Picker", motion.focusScale);
            wallpaperBtn.setOnClickListener(v -> listener.onImportWallpaper());
            wallpaperBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams wParams = new LinearLayout.LayoutParams(dp(activity, 420), dp(activity, 50));
            wParams.topMargin = dp(activity, 10);
            detailContainer.addView(wallpaperBtn, wParams);

            FocusIconButton screensaverBtn = new FocusIconButton(activity, style, palette,
                    VectorGlyph.Type.PC, "Screensaver Options", motion.focusScale);
            screensaverBtn.setOnClickListener(v -> listener.onConfigureScreensaver());
            screensaverBtn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    returnToActiveCategory.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams sParams = new LinearLayout.LayoutParams(dp(activity, 420), dp(activity, 50));
            sParams.topMargin = dp(activity, 10);
            sParams.bottomMargin = dp(activity, 18);
            detailContainer.addView(screensaverBtn, sParams);

            // Wallpaper Gallery List
            TextView galleryHeader = text(activity, "Available Live Wallpapers in TV Database", 16, palette.accent, true);
            galleryHeader.setPadding(0, dp(activity, 10), 0, dp(activity, 8));
            detailContainer.addView(galleryHeader);

            List<File> wpFiles = new ArrayList<>();
            Set<String> seenWpNames = new HashSet<>();
            File movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
            File staged = new File(movies, "GlassLauncher");
            File tvDbWp = new File(Environment.getExternalStorageDirectory(), "Tv database" + File.separator + "wallpapers");
            TvStorageManager.StorageTarget activeStorage = TvStorageManager.getActiveStorage(activity);
            File usbWp = activeStorage.wallpaperDir;

            addUniqueWallpaperFiles(tvDbWp, wpFiles, seenWpNames);
            addUniqueWallpaperFiles(usbWp, wpFiles, seenWpNames);
            addUniqueWallpaperFiles(staged, wpFiles, seenWpNames);
            if (movies != null && movies.listFiles() != null) {
                for (File f : movies.listFiles()) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".mp4") && seenWpNames.add(f.getName())) {
                        wpFiles.add(f);
                    }
                }
            }

            android.content.SharedPreferences sp = activity.getSharedPreferences("glass_launcher", Activity.MODE_PRIVATE);
            String currentWpPath = sp.getString("wallpaper_path", "");

            if (wpFiles.isEmpty()) {
                TextView empty = text(activity, "No live wallpapers staged yet. Use the ADB push command below to sync.", 13, palette.secondaryText, false);
                detailContainer.addView(empty);
            } else {
                for (File wp : wpFiles) {
                    if (!wp.isFile() || wp.length() == 0) continue;
                    boolean isCurrent = wp.getAbsolutePath().equals(currentWpPath) ||
                            (currentWpPath != null && currentWpPath.endsWith(wp.getName()));
                    LinearLayout wpRow = new LinearLayout(activity);
                    wpRow.setOrientation(LinearLayout.HORIZONTAL);
                    wpRow.setGravity(Gravity.CENTER_VERTICAL);
                    wpRow.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
                    wpRow.setBackground(panelDrawable(activity, style, palette, false, 14));
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowParams.bottomMargin = dp(activity, 8);
                    detailContainer.addView(wpRow, rowParams);

                    VectorGlyph icon = new VectorGlyph(activity, VectorGlyph.Type.VIDEO, isCurrent ? GREEN_ACTIVE : palette.accent);
                    wpRow.addView(icon, new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20)));

                    LinearLayout meta = vertical(activity);
                    meta.setPadding(dp(activity, 12), 0, 0, 0);
                    wpRow.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView name = text(activity, wp.getName(), 14, palette.primaryText, true);
                    meta.addView(name);
                    String size = android.text.format.Formatter.formatFileSize(activity, wp.length());
                    TextView info = text(activity, "4K Video Wallpaper  •  " + size + (isCurrent ? "  •  ACTIVE WALLPAPER" : ""), 12, isCurrent ? GREEN_ACTIVE : palette.secondaryText, false);
                    meta.addView(info);

                    FocusIconButton applyBtn = new FocusIconButton(activity, style, palette,
                            VectorGlyph.Type.PLAY, isCurrent ? "Active" : "Apply Live Wallpaper", motion.focusScale);
                    applyBtn.setOnClickListener(v -> listener.onApplyWallpaper(wp.getAbsolutePath()));
                    wpRow.addView(applyBtn, new LinearLayout.LayoutParams(dp(activity, 210), dp(activity, 42)));
                }
            }

            // Sync instructions info row
            TextView syncInfo = text(activity, "How to sync live wallpapers via ADB:\n  adb push \"/path/to/wallpapers\" \"/sdcard/Tv database/wallpapers/\"\nWallpapers are automatically persisted in the TV database for instant switching even when laptop is disconnected.", 12, palette.secondaryText, false);
            syncInfo.setPadding(0, dp(activity, 16), 0, dp(activity, 24));
            detailContainer.addView(syncInfo);
        };

        // Build Left Category Buttons with Vector Glyphs
        for (int i = 0; i < categoryTitles.length; i++) {
            final int index = i;
            LinearLayout catItem = new LinearLayout(activity);
            catItem.setOrientation(LinearLayout.HORIZONTAL);
            catItem.setGravity(Gravity.CENTER_VERTICAL);
            catItem.setFocusable(true);
            catItem.setClickable(true);
            catItem.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 12));
            catItem.setBackground(panelDrawable(activity, style, palette, false, 14));

            VectorGlyph catGlyph = new VectorGlyph(activity, categoryIcons[i], palette.primaryText);
            catItem.addView(catGlyph, new LinearLayout.LayoutParams(dp(activity, 18), dp(activity, 18)));

            TextView catText = text(activity, " " + categoryTitles[i], 14, palette.primaryText, true);
            catItem.addView(catText);

            catItem.setOnFocusChangeListener((v, hasFocus) -> {
                v.setBackground(panelDrawable(activity, style, palette, hasFocus, 14));
                v.animate().scaleX(hasFocus ? 1.03f : 1f).scaleY(hasFocus ? 1.03f : 1f).setDuration(120).start();
                catGlyph.setIconColor(hasFocus ? palette.accent : palette.primaryText);
                if (hasFocus) {
                    selectedCategory[0] = index;
                    renderDetail[index].run();
                }
            });

            catItem.setOnClickListener(v -> {
                selectedCategory[0] = index;
                renderDetail[index].run();
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 52));
            if (i > 0) params.topMargin = dp(activity, 6);
            categoryList.addView(catItem, params);
            categoryViews[i] = catItem;
        }

        renderDetail[0].run();
        setupMotionBlurFocusObserver(screen, overlay);

        if (categoryViews[0] != null) {
            categoryViews[0].post(categoryViews[0]::requestFocus);
        }
        return screen;
    }

    private static View createSettingsHeader(Activity activity, Style style,
                                             ThemePalette palette, Listener listener) {
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 24), dp(activity, 4), dp(activity, 24), dp(activity, 4));

        GradientDrawable headerBg = new GradientDrawable();
        headerBg.setCornerRadius(dp(activity, 16));
        headerBg.setColor(palette.surface);
        headerBg.setStroke(dp(activity, 1), palette.surfaceBorder);
        header.setBackground(headerBg);

        TextView brand = text(activity, "GLASS  /  SETTINGS HUB", 14, palette.primaryText, true);
        brand.setLetterSpacing(0.14f);
        header.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FocusIconButton back = new FocusIconButton(activity, style, palette,
                VectorGlyph.Type.BACK, "Back to Home", 104);
        back.setContentDescription("Return to Glass launcher home");
        back.setOnClickListener(v -> listener.onCloseSettings());
        header.addView(back, new LinearLayout.LayoutParams(dp(activity, 145), dp(activity, 34)));

        return header;
    }

    // =========================================================================
    // SETTINGS ROW HELPERS (SLIDERS, TOGGLES, INFO ROWS)
    // =========================================================================

    public interface ValueConsumer<T> {
        void accept(T value);
    }

    private static void addSliderSetting(Activity activity, LinearLayout container,
                                         Style style, ThemePalette palette,
                                         String title, String subtitle,
                                         int initialValue, int min, int max, String unit,
                                         Runnable onLeftEscape,
                                         ValueConsumer<Integer> onChange) {
        LinearLayout card = vertical(activity);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(dp(activity, 20), dp(activity, 16), dp(activity, 20), dp(activity, 16));
        card.setBackground(panelDrawable(activity, style, palette, false, 16));

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView titleView = text(activity, title, 16, palette.primaryText, true);
        topRow.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final int[] cur = {initialValue};
        TextView valView = text(activity, cur[0] + unit, 16, palette.accent, true);
        topRow.addView(valView);

        TextView subView = text(activity, subtitle, 13, palette.secondaryText, false);
        subView.setPadding(0, dp(activity, 4), 0, dp(activity, 12));
        card.addView(subView);

        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(max - min);
        bar.setProgress(cur[0] - min);
        bar.setProgressDrawable(createSliderProgressDrawable(palette.focusSurface, palette.accent));
        card.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 10)));

        TextView hint = text(activity, "◀ Use Left / Right to Adjust ▶", 12, palette.secondaryText, false);
        hint.setPadding(0, dp(activity, 8), 0, 0);
        card.addView(hint);

        card.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int step = (max - min) > 50 ? 5 : 1;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    if (cur[0] <= min && onLeftEscape != null) {
                        onLeftEscape.run();
                        return true;
                    }
                    cur[0] = Math.max(min, cur[0] - step);
                    bar.setProgress(cur[0] - min);
                    valView.setText(cur[0] + unit);
                    onChange.accept(cur[0]);
                    return true;
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    cur[0] = Math.min(max, cur[0] + step);
                    bar.setProgress(cur[0] - min);
                    valView.setText(cur[0] + unit);
                    onChange.accept(cur[0]);
                    return true;
                }
            }
            return false;
        });

        card.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(panelDrawable(activity, style, palette, hasFocus, 16));
            v.animate().scaleX(hasFocus ? 1.02f : 1f).scaleY(hasFocus ? 1.02f : 1f).setDuration(120).start();
        });

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(activity, 10);
        container.addView(card, params);
    }

    private static void addToggleSetting(Activity activity, LinearLayout container,
                                         Style style, ThemePalette palette,
                                         String title, String subtitle,
                                         boolean initialChecked,
                                         Runnable onLeftEscape,
                                         ValueConsumer<Boolean> onToggle) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(activity, 20), dp(activity, 14), dp(activity, 20), dp(activity, 14));
        row.setBackground(panelDrawable(activity, style, palette, false, 16));

        LinearLayout copy = vertical(activity);
        row.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = text(activity, title, 16, palette.primaryText, true);
        copy.addView(titleView);

        TextView subView = text(activity, subtitle, 13, palette.secondaryText, false);
        subView.setPadding(0, dp(activity, 4), 0, 0);
        copy.addView(subView);

        final boolean[] state = {initialChecked};
        TextView badge = text(activity, state[0] ? "ON" : "OFF", 13,
                state[0] ? GREEN_ACTIVE : palette.secondaryText, true);
        badge.setPadding(dp(activity, 14), dp(activity, 6), dp(activity, 14), dp(activity, 6));
        badge.setBackground(panelDrawable(activity, style, palette, false, 10));
        row.addView(badge);

        row.setOnClickListener(v -> {
            state[0] = !state[0];
            badge.setText(state[0] ? "ON" : "OFF");
            badge.setTextColor(state[0] ? GREEN_ACTIVE : palette.secondaryText);
            onToggle.accept(state[0]);
        });

        row.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (onLeftEscape != null) {
                    onLeftEscape.run();
                    return true;
                }
            }
            return false;
        });

        row.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(panelDrawable(activity, style, palette, hasFocus, 16));
            v.animate().scaleX(hasFocus ? 1.02f : 1f).scaleY(hasFocus ? 1.02f : 1f).setDuration(120).start();
        });

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(activity, 10);
        container.addView(row, params);
    }

    private static void addInfoRow(Activity activity, LinearLayout container,
                                   Style style, ThemePalette palette,
                                   String label, String value) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 20), dp(activity, 13), dp(activity, 20), dp(activity, 13));
        row.setBackground(panelDrawable(activity, style, palette, false, 14));

        TextView labelView = text(activity, label, 14, palette.secondaryText, false);
        row.addView(labelView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueView = text(activity, value, 14, palette.primaryText, true);
        row.addView(valueView);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(activity, 8);
        container.addView(row, params);
    }

    private static void addSegmentedSelector(Activity activity, LinearLayout container,
                                            Style style, ThemePalette palette,
                                            String title, String subtitle,
                                            String[] options, String currentOption,
                                            Runnable onLeftEscape,
                                            ValueConsumer<String> onSelected) {
        LinearLayout card = vertical(activity);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setPadding(dp(activity, 20), dp(activity, 14), dp(activity, 20), dp(activity, 14));
        card.setBackground(panelDrawable(activity, style, palette, false, 16));

        TextView titleView = text(activity, title, 16, palette.primaryText, true);
        card.addView(titleView);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subView = text(activity, subtitle, 13, palette.secondaryText, false);
            subView.setPadding(0, dp(activity, 4), 0, dp(activity, 12));
            card.addView(subView);
        } else {
            titleView.setPadding(0, 0, 0, dp(activity, 10));
        }

        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(dp(activity, 2), dp(activity, 2), dp(activity, 2), dp(activity, 2));

        final String[] active = { currentOption != null ? currentOption : options[0] };
        final TextView[] btnViews = new TextView[options.length];

        for (int i = 0; i < options.length; i++) {
            final int index = i;
            final String opt = options[i];
            final boolean isSelected = opt.equalsIgnoreCase(active[0]);

            TextView btn = text(activity, opt, 13,
                    isSelected ? Color.rgb(18, 19, 28) : palette.primaryText, true);
            btn.setGravity(Gravity.CENTER);
            btn.setFocusable(true);
            btn.setClickable(true);
            btn.setPadding(dp(activity, 18), dp(activity, 8), dp(activity, 18), dp(activity, 8));

            GradientDrawable normalBg = new GradientDrawable();
            normalBg.setCornerRadius(dp(activity, 10));
            normalBg.setColor(isSelected ? palette.accent : Color.argb(40, 255, 255, 255));
            if (!isSelected) {
                normalBg.setStroke(dp(activity, 1), Color.argb(35, 255, 255, 255));
            }
            btn.setBackground(normalBg);

            btn.setOnFocusChangeListener((v, hasFocus) -> {
                boolean sel = opt.equalsIgnoreCase(active[0]);
                GradientDrawable d = new GradientDrawable();
                d.setCornerRadius(dp(activity, 10));
                if (hasFocus) {
                    d.setColor(sel ? palette.accent : Color.argb(80, 255, 255, 255));
                    d.setStroke(dp(activity, 2), palette.accent);
                    v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(120).start();
                } else {
                    d.setColor(sel ? palette.accent : Color.argb(40, 255, 255, 255));
                    if (!sel) d.setStroke(dp(activity, 1), Color.argb(35, 255, 255, 255));
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                }
                v.setBackground(d);
            });

            btn.setOnClickListener(v -> {
                active[0] = opt;
                onSelected.accept(opt);
                for (int j = 0; j < options.length; j++) {
                    boolean sel = options[j].equalsIgnoreCase(active[0]);
                    TextView tv = btnViews[j];
                    if (tv != null) {
                        tv.setTextColor(sel ? Color.rgb(18, 19, 28) : palette.primaryText);
                        GradientDrawable d = new GradientDrawable();
                        d.setCornerRadius(dp(activity, 10));
                        d.setColor(sel ? palette.accent : Color.argb(40, 255, 255, 255));
                        if (!sel) d.setStroke(dp(activity, 1), Color.argb(35, 255, 255, 255));
                        tv.setBackground(d);
                    }
                }
            });

            btn.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT && index == 0) {
                    if (onLeftEscape != null) {
                        onLeftEscape.run();
                        return true;
                    }
                }
                return false;
            });

            btnViews[i] = btn;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 38));
            if (i > 0) p.leftMargin = dp(activity, 10);
            row.addView(btn, p);
        }

        scroll.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(activity, 10);
        container.addView(card, params);
    }

    // =========================================================================
    // THEME & VIDEO PICKERS
    // =========================================================================

    public static View createThemePicker(Activity activity, Style selectedStyle, Listener listener) {
        requireHost(activity, listener);
        Style selected = selectedStyle == null ? Style.FROSTED : selectedStyle;
        ThemePalette palette = paletteFor(selected);
        FrameLayout screen = createScreen(activity, selected, palette);

        LinearLayout page = vertical(activity);
        screen.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 24), dp(activity, 4), dp(activity, 24), dp(activity, 4));
        GradientDrawable headerBg = new GradientDrawable();
        headerBg.setCornerRadius(dp(activity, 16));
        headerBg.setColor(palette.surface);
        headerBg.setStroke(dp(activity, 1), palette.surfaceBorder);
        header.setBackground(headerBg);
        header.setElevation(14f);

        TextView brand = text(activity, "GLASS  /  SURFACES", 14, palette.primaryText, true);
        brand.setLetterSpacing(0.14f);
        header.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FocusIconButton back = new FocusIconButton(activity, selected, palette,
                VectorGlyph.Type.BACK, "Back to Settings", 104);
        back.setOnClickListener(v -> listener.onCloseThemePicker());
        header.addView(back, new LinearLayout.LayoutParams(dp(activity, 150), dp(activity, 34)));

        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        hp.setMargins(dp(activity, 36), dp(activity, 12), dp(activity, 36), dp(activity, 6));
        page.addView(header, hp);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = vertical(activity);
        content.setPadding(dp(activity, 42), dp(activity, 26), dp(activity, 48), dp(activity, 36));
        scroll.addView(content);

        content.addView(text(activity, "Choose Your Surface Material", 32, palette.primaryText, true));
        TextView intro = text(activity, "Select the visual glass density applied to tiles, panels, and sidebars.",
                15, palette.secondaryText, false);
        intro.setPadding(0, dp(activity, 6), 0, dp(activity, 26));
        content.addView(intro);

        LinearLayout options = new LinearLayout(activity);
        content.addView(options, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 260)));
        addStyleOption(activity, options, Style.FROSTED, selected, listener);
        addStyleOption(activity, options, Style.CLEAR, selected, listener);
        addStyleOption(activity, options, Style.BLUR, selected, listener);

        View selectedOption = options.getChildAt(selected.ordinal());
        if (selectedOption != null) selectedOption.post(selectedOption::requestFocus);
        return screen;
    }

    private static void addStyleOption(Activity activity, LinearLayout row, Style option,
                                       Style selected, Listener listener) {
        ThemePalette palette = paletteFor(option);
        boolean isSelected = option == selected;
        LinearLayout card = vertical(activity);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(dp(activity, 18), dp(activity, 18), dp(activity, 18), dp(activity, 16));
        card.setBackground(panelDrawable(activity, option, palette, isSelected, 18));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (row.getChildCount() != 0) cardParams.leftMargin = dp(activity, 16);
        row.addView(card, cardParams);

        card.addView(new MaterialPreview(activity, option),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 96)));

        TextView label = text(activity, option.getLabel(), 20, palette.primaryText, true);
        label.setPadding(0, dp(activity, 10), 0, dp(activity, 4));
        card.addView(label);

        TextView state = text(activity, isSelected ? "● ACTIVE THEME" : "SELECT",
                12, isSelected ? palette.accent : palette.secondaryText, true);
        card.addView(state);

        card.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(panelDrawable(activity, option, palette, hasFocus, 18));
            v.animate().scaleX(hasFocus ? 1.03f : 1f).scaleY(hasFocus ? 1.03f : 1f).setDuration(120).start();
        });
        card.setOnClickListener(v -> listener.onThemeSelected(option));
    }

    public static View createVideoPicker(Activity activity, Style style, Listener listener,
                                         List<VideoItem> videos) {
        requireHost(activity, listener);
        Style selected = style == null ? Style.FROSTED : style;
        ThemePalette palette = paletteFor(selected);
        FrameLayout screen = createScreen(activity, selected, palette, null);

        LinearLayout page = vertical(activity);
        screen.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 24), dp(activity, 4), dp(activity, 24), dp(activity, 4));
        GradientDrawable headerBg = new GradientDrawable();
        headerBg.setCornerRadius(dp(activity, 16));
        headerBg.setColor(palette.surface);
        headerBg.setStroke(dp(activity, 1), palette.surfaceBorder);
        header.setBackground(headerBg);
        header.setElevation(14f);

        TextView brand = text(activity, "GLASS  /  WALLPAPERS", 14, palette.primaryText, true);
        brand.setLetterSpacing(0.14f);
        header.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FocusIconButton back = new FocusIconButton(activity, selected, palette,
                VectorGlyph.Type.BACK, "Back to Settings", 104);
        back.setOnClickListener(v -> listener.onCloseVideoPicker());
        header.addView(back, new LinearLayout.LayoutParams(dp(activity, 150), dp(activity, 34)));

        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        hp.setMargins(dp(activity, 36), dp(activity, 12), dp(activity, 36), dp(activity, 6));
        page.addView(header, hp);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = vertical(activity);
        content.setPadding(dp(activity, 42), dp(activity, 26), dp(activity, 48), dp(activity, 36));
        scroll.addView(content);

        content.addView(text(activity, "Choose Wallpaper Video", 32, palette.primaryText, true));
        TextView intro = text(activity, "Select a video from Movies or Movies/GlassLauncher on this TV.",
                15, palette.secondaryText, false);
        intro.setPadding(0, dp(activity, 6), 0, dp(activity, 22));
        content.addView(intro);

        LinearLayout entries = vertical(activity);
        content.addView(entries);

        boolean hasVideo = false;
        if (videos != null) {
            for (VideoItem video : videos) {
                if (video == null) continue;
                hasVideo = true;
                addVideoRow(activity, entries, selected, palette, video, listener);
            }
        }
        if (!hasVideo) {
            TextView empty = text(activity, "No video files found in Movies/ or Movies/GlassLauncher/.",
                    15, palette.secondaryText, false);
            empty.setPadding(0, dp(activity, 10), 0, 0);
            entries.addView(empty);
        }

        View first = hasVideo ? entries.getChildAt(0) : back;
        if (first != null) first.post(first::requestFocus);
        return screen;
    }

    private static void addVideoRow(Activity activity, LinearLayout parent, Style style,
                                    ThemePalette palette, VideoItem video, Listener listener) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 12));
        row.setBackground(panelDrawable(activity, style, palette, false, 16));

        VectorGlyph playGlyph = new VectorGlyph(activity, VectorGlyph.Type.PLAY, palette.accent);
        row.addView(playGlyph, new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36)));

        LinearLayout details = vertical(activity);
        details.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
        row.addView(details, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView label = text(activity, video.label, 17, palette.primaryText, true);
        details.addView(label);
        TextView path = text(activity, video.path, 12, palette.secondaryText, false);
        details.addView(path);

        TextView size = text(activity, Formatter.formatFileSize(activity, video.size), 14, palette.accent, true);
        row.addView(size);

        row.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(panelDrawable(activity, style, palette, hasFocus, 16));
            v.animate().scaleX(hasFocus ? 1.02f : 1f).scaleY(hasFocus ? 1.02f : 1f).setDuration(120).start();
        });
        row.setOnClickListener(v -> listener.onSelectWallpaper(video.path));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 72));
        if (parent.getChildCount() != 0) params.topMargin = dp(activity, 8);
        parent.addView(row, params);
    }

    public static View createWallpaperProgress(Activity activity, Style style) {
        Style selected = style == null ? Style.FROSTED : style;
        ThemePalette palette = paletteFor(selected);
        FrameLayout screen = createScreen(activity, selected, palette);

        LinearLayout panel = vertical(activity);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(activity, 34), dp(activity, 30), dp(activity, 34), dp(activity, 30));
        panel.setBackground(panelDrawable(activity, selected, palette, false, 20));

        ProgressBar progress = new ProgressBar(activity);
        progress.setIndeterminate(true);
        panel.addView(progress, new LinearLayout.LayoutParams(dp(activity, 46), dp(activity, 46)));

        TextView title = text(activity, "Preparing Wallpaper", 22, palette.primaryText, true);
        title.setPadding(0, dp(activity, 14), 0, 0);
        panel.addView(title);

        TextView sub = text(activity, "Copying video to local storage...", 14, palette.secondaryText, false);
        sub.setPadding(0, dp(activity, 6), 0, 0);
        panel.addView(sub);

        screen.addView(panel, new FrameLayout.LayoutParams(
                dp(activity, 380), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return screen;
    }

    // =========================================================================
    // DRAWABLES, TILES & VECTOR BUTTONS (FREE-FLOATING, ZERO CLIPPING)
    // =========================================================================

    public static FrameLayout createScreen(Activity activity, Style style,
                                           ThemePalette palette, View wallpaperBackground) {
        FrameLayout frame = new FrameLayout(activity);
        frame.setBackgroundColor(palette.background);
        if (wallpaperBackground != null) {
            if (wallpaperBackground.getParent() instanceof ViewGroup) {
                ((ViewGroup) wallpaperBackground.getParent()).removeView(wallpaperBackground);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    if (style == Style.BLUR) {
                        wallpaperBackground.setRenderEffect(
                                android.graphics.RenderEffect.createBlurEffect(
                                        dp(activity, 24), dp(activity, 24), Shader.TileMode.CLAMP));
                    } else {
                        wallpaperBackground.setRenderEffect(null);
                    }
                } catch (RuntimeException ignored) {}
            }
            frame.addView(wallpaperBackground, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        frame.addView(new AmbientBackground(activity, style, wallpaperBackground != null),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return frame;
    }

    public static FrameLayout createScreen(Activity activity, Style style, ThemePalette palette) {
        return createScreen(activity, style, palette, null);
    }

    public static GradientDrawable panelDrawable(Context context, Style style,
                                                 ThemePalette palette, boolean focused,
                                                 int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(context, radiusDp));
        shape.setColor(focused ? palette.focusSurface : palette.surface);
        shape.setStroke(dp(context, focused ? 3 : 1),
                focused ? palette.focusBorder : palette.surfaceBorder);
        return shape;
    }

    private static Drawable createCircleDrawable(int color) {
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(color);
        return circle;
    }

    public static View createCircularAvatarView(Context context, int sizeDp, ThemePalette palette) {
        int sizePx = dp(context, sizeDp);
        FrameLayout frame = new FrameLayout(context);
        frame.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));

        ImageView img = new ImageView(context);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);

        try {
            Bitmap bmp = BitmapFactory.decodeResource(context.getResources(), R.drawable.ruger_avatar);
            if (bmp != null) {
                Bitmap circular = getCircularBitmapWithRim(bmp, sizePx, palette.accent);
                if (circular != null) {
                    img.setImageBitmap(circular);
                    frame.addView(img, new FrameLayout.LayoutParams(sizePx, sizePx));
                    return frame;
                }
            }
        } catch (Throwable ignored) {}

        TextView fallback = text(context, "R", Math.max(10, sizeDp / 2), palette.primaryText, true);
        fallback.setGravity(Gravity.CENTER);
        fallback.setBackground(createCircleDrawable(palette.focusSurface));
        frame.addView(fallback, new FrameLayout.LayoutParams(sizePx, sizePx));
        return frame;
    }

    public static Bitmap getCircularBitmapWithRim(Bitmap src, int targetSize, int rimColor) {
        if (src == null || targetSize <= 0) return null;
        try {
            Bitmap output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);

            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            int srcW = src.getWidth();
            int srcH = src.getHeight();
            int minDim = Math.min(srcW, srcH);
            int xOffset = (srcW - minDim) / 2;
            int yOffset = (srcH - minDim) / 2;

            Bitmap cropped = Bitmap.createBitmap(src, xOffset, yOffset, minDim, minDim);
            BitmapShader shader = new BitmapShader(cropped, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            float scale = (float) targetSize / minDim;
            matrix.setScale(scale, scale);
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);

            float r = targetSize / 2f;
            float strokeWidth = Math.max(1.5f, targetSize * 0.045f);
            canvas.drawCircle(r, r, r - strokeWidth, paint);

            Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeWidth);
            rimPaint.setColor(rimColor);
            canvas.drawCircle(r, r, r - strokeWidth / 2f, rimPaint);

            return output;
        } catch (Throwable e) {
            return null;
        }
    }

    private static Drawable createSliderProgressDrawable(int trackColor, int fillColor) {
        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(10f);
        track.setColor(trackColor);

        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(10f);
        fill.setColor(fillColor);

        android.graphics.drawable.ClipDrawable clip = new android.graphics.drawable.ClipDrawable(
                fill, Gravity.LEFT, android.graphics.drawable.ClipDrawable.HORIZONTAL);

        return new android.graphics.drawable.LayerDrawable(new Drawable[]{track, clip});
    }

    public static TextView text(Context context, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(sp);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setIncludeFontPadding(false);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static LinearLayout vertical(Activity activity) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private static void requireHost(Activity activity, Listener listener) {
        if (activity == null) throw new IllegalArgumentException("activity must not be null");
        if (listener == null) throw new IllegalArgumentException("listener must not be null");
    }

    /** Focusable Button with embedded vector glyph and text (Zero emojis) */
    public static class FocusIconButton extends LinearLayout {
        public FocusIconButton(Context context, Style style, ThemePalette palette,
                               VectorGlyph.Type glyphType, String text, int focusScale) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER);
            setFocusable(true);
            setClickable(true);
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8));
            setBackground(panelDrawable(context, style, palette, false, 14));

            VectorGlyph glyph = null;
            if (glyphType != null) {
                glyph = new VectorGlyph(context, glyphType, palette.primaryText);
                addView(glyph, new LayoutParams(dp(context, 18), dp(context, 18)));
            }

            if (text != null && !text.isEmpty()) {
                TextView label = text(context, (glyphType != null ? " " : "") + text, 14, palette.primaryText, true);
                addView(label);
            }

            final VectorGlyph finalGlyph = glyph;
            float scale = focusScale / 100f;
            setOnFocusChangeListener((v, hasFocus) -> {
                v.setBackground(panelDrawable(context, style, palette, hasFocus, 14));
                v.animate().scaleX(hasFocus ? scale : 1f).scaleY(hasFocus ? scale : 1f).setDuration(120).start();
                v.setElevation(hasFocus ? dp(context, 10) : 0);
                if (finalGlyph != null) {
                    finalGlyph.setIconColor(hasFocus ? palette.accent : palette.primaryText);
                }
            });
        }
    }

    public static class LaunchTile extends LinearLayout {
        public LaunchTile(Context context, LaunchItem item, Style style,
                          ThemePalette palette, VectorGlyph.Type glyphType, int focusScale) {
            super(context);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
            setFocusable(true);
            setClickable(true);
            setClipChildren(false);
            setClipToPadding(false);
            setBackground(panelDrawable(context, style, palette, false, 18));

            if (item.category != null && !item.category.trim().isEmpty()) {
                TextView cat = text(context, item.category.toUpperCase(), 10,
                        item.isPc ? GREEN_ACTIVE : palette.accent, true);
                cat.setLetterSpacing(0.08f);
                cat.setMaxLines(1);
                cat.setEllipsize(TextUtils.TruncateAt.END);
                addView(cat);
            }

            if (glyphType == VectorGlyph.Type.PLAY && item.icon != null) {
                ImageView img = new ImageView(context);
                img.setImageDrawable(item.icon);
                img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                addView(img, new LayoutParams(dp(context, 36), dp(context, 36)));
            } else {
                VectorGlyph glyph = new VectorGlyph(context, glyphType,
                        item.isPc ? GREEN_ACTIVE : palette.accent);
                addView(glyph, new LayoutParams(dp(context, 36), dp(context, 36)));
            }

            TextView name = text(context, item.label, 15, palette.primaryText, true);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(0, dp(context, 4), 0, 0);
            addView(name);

            if (item.title != null && !item.title.trim().isEmpty()) {
                TextView title = text(context, item.title, 11, palette.secondaryText, false);
                title.setMaxLines(1);
                title.setEllipsize(TextUtils.TruncateAt.END);
                addView(title);
            }

            float scale = Math.max(1.01f, focusScale / 100f);
            setOnFocusChangeListener((v, hasFocus) -> {
                v.setBackground(panelDrawable(context, style, palette, hasFocus, 18));
                v.animate().scaleX(hasFocus ? scale : 1f).scaleY(hasFocus ? scale : 1f).setDuration(130).start();
                v.setElevation(hasFocus ? dp(context, 12) : 0);
            });
        }
    }

    private static class MaterialPreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Style style;

        MaterialPreview(Context context, Style style) {
            super(context);
            this.style = style;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            paint.setShader(new RadialGradient(w * .78f, h * .16f, h * 1.05f,
                    new int[]{Color.rgb(75, 68, 102), Color.rgb(32, 33, 46), Color.rgb(20, 21, 30)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0, 0, w, h, dp(getContext(), 12), dp(getContext(), 12), paint);
            paint.setShader(null);

            int fillAlpha = style == Style.CLEAR ? 20 : style == Style.BLUR ? 140 : 70;
            paint.setColor(Color.argb(fillAlpha, 238, 235, 250));
            RectF panel = new RectF(w * .1f, h * .18f, w * .9f, h * .82f);
            canvas.drawRoundRect(panel, dp(getContext(), 10), dp(getContext(), 10), paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.argb(160, 235, 230, 250));
            paint.setStrokeWidth(dp(getContext(), 1));
            canvas.drawRoundRect(panel, dp(getContext(), 10), dp(getContext(), 10), paint);
        }
    }

    private static void addUniqueWallpaperFiles(File dir, List<File> list, Set<String> seen) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".mp4"));
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.length() > 0) {
                    String norm = f.getName().toLowerCase().replaceAll("[^a-z0-9]", "");
                    String sizeKey = "sz_" + f.length();
                    if (!seen.contains(norm) && !seen.contains(sizeKey) && !seen.contains(f.getName())) {
                        seen.add(norm);
                        seen.add(sizeKey);
                        seen.add(f.getName());
                        list.add(f);
                    }
                }
            }
        }
    }

    private static class AmbientBackground extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Style style;
        private final boolean hasWallpaper;

        AmbientBackground(Context context, Style style, boolean hasWallpaper) {
            super(context);
            this.style = style;
            this.hasWallpaper = hasWallpaper;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth(), height = getHeight();
            if (!hasWallpaper) {
                paint.setShader(new RadialGradient(width * .8f, height * .22f,
                        Math.max(width, height) * .75f,
                        new int[]{Color.rgb(55, 46, 76), Color.rgb(28, 28, 40), Color.rgb(15, 16, 24)},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, width, height, paint);
                paint.setShader(null);
            } else {
                canvas.drawColor(Color.argb(205, 12, 13, 20));
            }

            int orbAlpha = style == Style.BLUR ? 52 : style == Style.CLEAR ? 22 : 36;
            paint.setColor(Color.argb(orbAlpha, 204, 190, 236));
            canvas.drawCircle(width * .82f, height * .22f, Math.min(width, height) * .22f, paint);
            paint.setColor(Color.argb(orbAlpha / 2, 142, 128, 180));
            canvas.drawCircle(width * .12f, height * .82f, Math.min(width, height) * .25f, paint);
        }
    }
}
