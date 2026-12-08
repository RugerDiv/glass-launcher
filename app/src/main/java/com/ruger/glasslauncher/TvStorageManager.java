package com.ruger.glasslauncher;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.text.format.Formatter;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * High-performance TV Storage Manager with USB SSD auto-detection,
 * external drive mapping ("D:\Tv database"), internal fallback, and auto-sync.
 */
public final class TvStorageManager {
    public static final String FOLDER_TV_DATABASE = "Tv database";
    public static final String SUBFOLDER_MUSIC = "Music";
    public static final String SUBFOLDER_WALLPAPERS = "wallpapers";

    public static class StorageTarget {
        public final boolean isExternalUsb;
        public final File rootDir;
        public final File musicDir;
        public final File wallpaperDir;
        public final String displayLabel;
        public final String freeSpaceFormatted;
        public final String totalSpaceFormatted;

        public StorageTarget(boolean isExternalUsb, File rootDir, File musicDir,
                             File wallpaperDir, String displayLabel,
                             String freeSpaceFormatted, String totalSpaceFormatted) {
            this.isExternalUsb = isExternalUsb;
            this.rootDir = rootDir;
            this.musicDir = musicDir;
            this.wallpaperDir = wallpaperDir;
            this.displayLabel = displayLabel;
            this.freeSpaceFormatted = freeSpaceFormatted;
            this.totalSpaceFormatted = totalSpaceFormatted;
        }
    }

    public interface SyncCallback {
        void onSyncComplete(int filesMigrated, String targetPath);
        void onSyncError(String error);
    }

    private TvStorageManager() {}

    /**
     * Resolves the primary storage target.
     * Prefers mounted external USB SSD ("D:\Tv database"), falls back to internal TV storage.
     */
    public static StorageTarget getActiveStorage(Context context) {
        File usbRoot = findMountedUsbDrive(context);
        File root;
        boolean isUsb;
        String label;

        if (usbRoot != null && usbRoot.canWrite()) {
            root = new File(usbRoot, FOLDER_TV_DATABASE);
            isUsb = true;
            label = "External USB SSD (D:\\Tv database)";
        } else {
            root = new File(Environment.getExternalStorageDirectory(), FOLDER_TV_DATABASE);
            isUsb = false;
            label = "TV Internal Storage (Fallback Mode)";
        }

        File musicDir = new File(root, SUBFOLDER_MUSIC);
        File wallpaperDir = new File(root, SUBFOLDER_WALLPAPERS);

        if (!musicDir.exists()) musicDir.mkdirs();
        if (!wallpaperDir.exists()) wallpaperDir.mkdirs();

        long free = root.getFreeSpace();
        long total = root.getTotalSpace();
        String freeStr = Formatter.formatFileSize(context, free);
        String totalStr = Formatter.formatFileSize(context, total);

        return new StorageTarget(isUsb, root, musicDir, wallpaperDir, label, freeStr, totalStr);
    }

    /**
     * Detects external mounted USB drives via StorageManager and standard mount points.
     */
    public static File findMountedUsbDrive(Context context) {
        // 1. Android StorageManager StorageVolumes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && context != null) {
            try {
                StorageManager sm = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
                if (sm != null) {
                    List<StorageVolume> volumes = sm.getStorageVolumes();
                    for (StorageVolume vol : volumes) {
                        if (vol.isRemovable() && Environment.MEDIA_MOUNTED.equals(vol.getState())) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                File dir = vol.getDirectory();
                                if (dir != null && dir.exists() && dir.canWrite()) return dir;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        // 2. getExternalFilesDirs secondary entries
        if (context != null) {
            try {
                File[] externalFiles = context.getExternalFilesDirs(null);
                if (externalFiles != null && externalFiles.length > 1) {
                    for (int i = 1; i < externalFiles.length; i++) {
                        File f = externalFiles[i];
                        if (f != null && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(f))) {
                            // Extract mount root (e.g., /storage/XXXX-XXXX)
                            File current = f;
                            while (current != null && current.getParentFile() != null &&
                                    !"storage".equalsIgnoreCase(current.getParentFile().getName())) {
                                current = current.getParentFile();
                            }
                            if (current != null && current.exists() && current.canWrite()) {
                                return current;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        // 3. Scan /storage directory directly
        try {
            File storageDir = new File("/storage");
            if (storageDir.exists() && storageDir.isDirectory()) {
                File[] mounts = storageDir.listFiles();
                if (mounts != null) {
                    for (File m : mounts) {
                        String name = m.getName();
                        if (!"emulated".equalsIgnoreCase(name) &&
                                !"self".equalsIgnoreCase(name) &&
                                !"knox-emulated".equalsIgnoreCase(name) &&
                                m.isDirectory() && m.canWrite()) {
                            return m;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        // 4. Scan /mnt/media_rw
        try {
            File mediaRw = new File("/mnt/media_rw");
            if (mediaRw.exists() && mediaRw.isDirectory()) {
                File[] mounts = mediaRw.listFiles();
                if (mounts != null) {
                    for (File m : mounts) {
                        if (m.isDirectory() && m.canWrite()) return m;
                    }
                }
            }
        } catch (Exception ignored) {}

        return null;
    }

    /**
     * Auto-sync: Migrates all audio files from internal fallback storage to external USB SSD
     * as soon as the drive is reconnected.
     */
    public static int autoSyncInternalToUsb(Context context) {
        File usbRoot = findMountedUsbDrive(context);
        if (usbRoot == null || !usbRoot.canWrite()) return 0;

        File internalMusic = new File(Environment.getExternalStorageDirectory(),
                FOLDER_TV_DATABASE + File.separator + SUBFOLDER_MUSIC);
        File usbMusic = new File(usbRoot,
                FOLDER_TV_DATABASE + File.separator + SUBFOLDER_MUSIC);

        if (!usbMusic.exists()) usbMusic.mkdirs();
        if (!internalMusic.exists() || !internalMusic.isDirectory()) return 0;

        File[] files = internalMusic.listFiles((dir, name) -> name.toLowerCase().endsWith(".mp3"));
        if (files == null || files.length == 0) return 0;

        int migrated = 0;
        for (File src : files) {
            File dst = new File(usbMusic, src.getName());
            if (copyFile(src, dst)) {
                src.delete();
                migrated++;
            }
        }

        // Also sync wallpapers if present
        File internalWallpapers = new File(Environment.getExternalStorageDirectory(),
                FOLDER_TV_DATABASE + File.separator + SUBFOLDER_WALLPAPERS);
        File usbWallpapers = new File(usbRoot,
                FOLDER_TV_DATABASE + File.separator + SUBFOLDER_WALLPAPERS);
        if (internalWallpapers.exists() && internalWallpapers.isDirectory()) {
            if (!usbWallpapers.exists()) usbWallpapers.mkdirs();
            File[] wpFiles = internalWallpapers.listFiles();
            if (wpFiles != null) {
                for (File wp : wpFiles) {
                    File dst = new File(usbWallpapers, wp.getName());
                    copyFile(wp, dst);
                }
            }
        }

        return migrated;
    }

    private static boolean copyFile(File src, File dst) {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
            out.flush();
            return dst.length() == src.length();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Scans and returns all local .mp3 files across both active storage and fallback.
     */
    public static List<File> getAllMusicFiles(Context context) {
        List<File> list = new ArrayList<>();
        Set<String> seenNames = new HashSet<>();

        StorageTarget active = getActiveStorage(context);
        scanMp3Dir(active.musicDir, list, seenNames);

        // Also check internal directory if active is USB (to show any pending files)
        if (active.isExternalUsb) {
            File internalMusic = new File(Environment.getExternalStorageDirectory(),
                    FOLDER_TV_DATABASE + File.separator + SUBFOLDER_MUSIC);
            scanMp3Dir(internalMusic, list, seenNames);
        }

        Collections.sort(list, (f1, f2) -> Long.compare(f2.lastModified(), f1.lastModified()));
        return list;
    }

    private static void scanMp3Dir(File dir, List<File> list, Set<String> seenNames) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".mp3"));
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.length() > 0 && seenNames.add(f.getName())) {
                    list.add(f);
                }
            }
        }
    }
}
