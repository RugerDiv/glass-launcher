package com.ruger.glasslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * High-precision resolution-independent vector glyph renderer for Glass Launcher.
 * Replaces all emojis with crisp, modern, minimalist TV console icons.
 */
public final class VectorGlyph extends View {
    public enum Type {
        HOME,
        PC,
        HDMI,
        GAMEPAD,
        WIFI,
        VOLUME,
        VOLUME_MUTE,
        SETTINGS,
        USER,
        SPEED,
        TRAIL,
        RESOURCES,
        THEME,
        VIDEO,
        BACK,
        MINUS,
        PLUS,
        PLAY,
        SEARCH,
        PACKAGE,
        INFO,
        EMBLEM,
        WEB,
        MUSIC,
        EQUALIZER,
        DOWNLOAD,
        STORAGE,
        RESET,
        PAUSE,
        NEXT,
        PREV
    }

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private Type type = Type.HOME;
    private int iconColor = Color.rgb(246, 245, 250);
    private int accentColor = Color.rgb(197, 182, 255);
    private boolean filled = false;

    public VectorGlyph(Context context, Type type) {
        super(context);
        this.type = type;
        init();
    }

    public VectorGlyph(Context context, Type type, int color) {
        super(context);
        this.type = type;
        this.iconColor = color;
        init();
    }

    private void init() {
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setType(Type type) {
        this.type = type;
        invalidate();
    }

    public void setIconColor(int color) {
        this.iconColor = color;
        invalidate();
    }

    public void setAccentColor(int color) {
        this.accentColor = color;
        invalidate();
    }

    public void setFilled(boolean filled) {
        this.filled = filled;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w / 2f;
        float cy = h / 2f;
        float size = Math.min(w, h);
        float s = size / 24f; // Scale relative to standard 24x24 grid

        strokePaint.setColor(iconColor);
        strokePaint.setStrokeWidth(Math.max(1.5f, 1.8f * s));
        fillPaint.setColor(iconColor);

        path.reset();

        switch (type) {
            case HOME:
                // Minimal roof & house body
                path.moveTo(cx - 8f * s, cy + 1f * s);
                path.lineTo(cx, cy - 7f * s);
                path.lineTo(cx + 8f * s, cy + 1f * s);
                canvas.drawPath(path, strokePaint);

                path.reset();
                path.moveTo(cx - 6f * s, cy + 1f * s);
                path.lineTo(cx - 6f * s, cy + 8f * s);
                path.lineTo(cx + 6f * s, cy + 8f * s);
                path.lineTo(cx + 6f * s, cy + 1f * s);
                canvas.drawPath(path, strokePaint);

                // Door outline
                path.reset();
                path.moveTo(cx - 2f * s, cy + 8f * s);
                path.lineTo(cx - 2f * s, cy + 4f * s);
                path.lineTo(cx + 2f * s, cy + 4f * s);
                path.lineTo(cx + 2f * s, cy + 8f * s);
                canvas.drawPath(path, strokePaint);
                break;

            case PC:
                // Modern ultra-wide monitor
                rect.set(cx - 9.5f * s, cy - 7.5f * s, cx + 9.5f * s, cy + 3.5f * s);
                canvas.drawRoundRect(rect, 2f * s, 2f * s, strokePaint);

                // Screen glow line
                strokePaint.setStrokeWidth(1.2f * s);
                canvas.drawLine(cx - 7f * s, cy + 1f * s, cx + 7f * s, cy + 1f * s, strokePaint);
                strokePaint.setStrokeWidth(1.8f * s);

                // Stand neck & base
                canvas.drawLine(cx, cy + 3.5f * s, cx, cy + 7.5f * s, strokePaint);
                canvas.drawLine(cx - 5.5f * s, cy + 7.5f * s, cx + 5.5f * s, cy + 7.5f * s, strokePaint);
                break;

            case HDMI:
                // Cable connector / trapezoid port
                path.moveTo(cx - 8f * s, cy - 6f * s);
                path.lineTo(cx + 8f * s, cy - 6f * s);
                path.lineTo(cx + 8f * s, cy + 2f * s);
                path.lineTo(cx + 5f * s, cy + 6f * s);
                path.lineTo(cx - 5f * s, cy + 6f * s);
                path.lineTo(cx - 8f * s, cy + 2f * s);
                path.close();
                canvas.drawPath(path, strokePaint);

                // Inner pin slots
                canvas.drawLine(cx - 4f * s, cy - 2f * s, cx + 4f * s, cy - 2f * s, strokePaint);
                canvas.drawLine(cx - 3f * s, cy + 1f * s, cx + 3f * s, cy + 1f * s, strokePaint);
                break;

            case GAMEPAD:
                // Modern console gamepad silhouette
                rect.set(cx - 8.5f * s, cy - 4.5f * s, cx + 8.5f * s, cy + 5.5f * s);
                canvas.drawRoundRect(rect, 4.5f * s, 4.5f * s, strokePaint);

                // D-pad cross on left
                canvas.drawLine(cx - 5.5f * s, cy + 0.5f * s, cx - 2.5f * s, cy + 0.5f * s, strokePaint);
                canvas.drawLine(cx - 4f * s, cy - 1f * s, cx - 4f * s, cy + 2f * s, strokePaint);

                // Action buttons on right (diamond dots)
                fillPaint.setColor(iconColor);
                canvas.drawCircle(cx + 4f * s, cy - 1f * s, 0.9f * s, fillPaint);
                canvas.drawCircle(cx + 4f * s, cy + 2f * s, 0.9f * s, fillPaint);
                canvas.drawCircle(cx + 2.5f * s, cy + 0.5f * s, 0.9f * s, fillPaint);
                canvas.drawCircle(cx + 5.5f * s, cy + 0.5f * s, 0.9f * s, fillPaint);
                break;

            case WIFI:
                // 3 concentric Wi-Fi arcs + center dot
                strokePaint.setStrokeWidth(1.7f * s);
                // Outer arc
                rect.set(cx - 8.5f * s, cy - 6.5f * s, cx + 8.5f * s, cy + 10.5f * s);
                canvas.drawArc(rect, 225, 90, false, strokePaint);
                // Middle arc
                rect.set(cx - 5.5f * s, cy - 3.5f * s, cx + 5.5f * s, cy + 7.5f * s);
                canvas.drawArc(rect, 225, 90, false, strokePaint);
                // Inner arc
                rect.set(cx - 2.8f * s, cy - 0.8f * s, cx + 2.8f * s, cy + 4.8f * s);
                canvas.drawArc(rect, 225, 90, false, strokePaint);
                // Base dot
                canvas.drawCircle(cx, cy + 5f * s, 1.4f * s, fillPaint);
                break;

            case VOLUME:
                // Speaker body
                path.moveTo(cx - 8f * s, cy - 3f * s);
                path.lineTo(cx - 5f * s, cy - 3f * s);
                path.lineTo(cx - 1f * s, cy - 7f * s);
                path.lineTo(cx - 1f * s, cy + 7f * s);
                path.lineTo(cx - 5f * s, cy + 3f * s);
                path.lineTo(cx - 8f * s, cy + 3f * s);
                path.close();
                canvas.drawPath(path, strokePaint);

                // Sound waves
                rect.set(cx - 4f * s, cy - 4f * s, cx + 4f * s, cy + 4f * s);
                canvas.drawArc(rect, 315, 90, false, strokePaint);
                rect.set(cx - 7f * s, cy - 7f * s, cx + 7f * s, cy + 7f * s);
                canvas.drawArc(rect, 315, 90, false, strokePaint);
                break;

            case VOLUME_MUTE:
                // Speaker body
                path.moveTo(cx - 8f * s, cy - 3f * s);
                path.lineTo(cx - 5f * s, cy - 3f * s);
                path.lineTo(cx - 1f * s, cy - 7f * s);
                path.lineTo(cx - 1f * s, cy + 7f * s);
                path.lineTo(cx - 5f * s, cy + 3f * s);
                path.lineTo(cx - 8f * s, cy + 3f * s);
                path.close();
                canvas.drawPath(path, strokePaint);

                // X mark
                canvas.drawLine(cx + 3f * s, cy - 3f * s, cx + 7f * s, cy + 3f * s, strokePaint);
                canvas.drawLine(cx + 7f * s, cy - 3f * s, cx + 3f * s, cy + 3f * s, strokePaint);
                break;

            case SETTINGS:
                // Precision Cogwheel
                canvas.drawCircle(cx, cy, 3.5f * s, strokePaint);
                for (int i = 0; i < 6; i++) {
                    double angle = Math.PI * i / 3.0;
                    float x1 = cx + (float) Math.cos(angle) * 5.5f * s;
                    float y1 = cy + (float) Math.sin(angle) * 5.5f * s;
                    float x2 = cx + (float) Math.cos(angle) * 8.5f * s;
                    float y2 = cy + (float) Math.sin(angle) * 8.5f * s;
                    canvas.drawLine(x1, y1, x2, y2, strokePaint);
                }
                break;

            case USER:
                // Minimal silhouette head & shoulders
                canvas.drawCircle(cx, cy - 3.5f * s, 3.5f * s, strokePaint);
                rect.set(cx - 7.5f * s, cy + 1f * s, cx + 7.5f * s, cy + 14f * s);
                canvas.drawArc(rect, 195, 150, false, strokePaint);
                break;

            case SPEED:
                // Speedometer / kinetic velocity streak
                rect.set(cx - 8f * s, cy - 6f * s, cx + 8f * s, cy + 10f * s);
                canvas.drawArc(rect, 140, 260, false, strokePaint);
                // Needle pointing fast right
                canvas.drawLine(cx, cy + 2f * s, cx + 5f * s, cy - 4f * s, strokePaint);
                canvas.drawCircle(cx, cy + 2f * s, 1.5f * s, fillPaint);
                break;

            case TRAIL:
                // Motion blur trail lines
                canvas.drawLine(cx - 8f * s, cy - 4f * s, cx + 7f * s, cy - 4f * s, strokePaint);
                strokePaint.setStrokeWidth(2.5f * s);
                canvas.drawLine(cx - 5f * s, cy, cx + 8f * s, cy, strokePaint);
                strokePaint.setStrokeWidth(1.6f * s);
                canvas.drawLine(cx - 7f * s, cy + 4f * s, cx + 4f * s, cy + 4f * s, strokePaint);
                break;

            case RESOURCES:
                // Microchip with pins
                rect.set(cx - 5.5f * s, cy - 5.5f * s, cx + 5.5f * s, cy + 5.5f * s);
                canvas.drawRoundRect(rect, 1.5f * s, 1.5f * s, strokePaint);
                // Center core
                rect.set(cx - 2.5f * s, cy - 2.5f * s, cx + 2.5f * s, cy + 2.5f * s);
                canvas.drawRect(rect, fillPaint);
                // Pins
                for (int i = -1; i <= 1; i++) {
                    float offset = i * 3f * s;
                    canvas.drawLine(cx + offset, cy - 8f * s, cx + offset, cy - 5.5f * s, strokePaint);
                    canvas.drawLine(cx + offset, cy + 5.5f * s, cx + offset, cy + 8f * s, strokePaint);
                    canvas.drawLine(cx - 8f * s, cy + offset, cx - 5.5f * s, cy + offset, strokePaint);
                    canvas.drawLine(cx + 5.5f * s, cy + offset, cx + 8f * s, cy + offset, strokePaint);
                }
                break;

            case THEME:
                // Layered glass panels
                rect.set(cx - 7f * s, cy - 7f * s, cx + 3f * s, cy + 3f * s);
                canvas.drawRoundRect(rect, 2f * s, 2f * s, strokePaint);
                rect.set(cx - 3f * s, cy - 3f * s, cx + 7f * s, cy + 7f * s);
                canvas.drawRoundRect(rect, 2f * s, 2f * s, strokePaint);
                break;

            case VIDEO:
                // Film frame / play box
                rect.set(cx - 8f * s, cy - 6f * s, cx + 8f * s, cy + 6f * s);
                canvas.drawRoundRect(rect, 2.5f * s, 2.5f * s, strokePaint);
                // Center play triangle
                path.moveTo(cx - 2f * s, cy - 3f * s);
                path.lineTo(cx + 3.5f * s, cy);
                path.lineTo(cx - 2f * s, cy + 3f * s);
                path.close();
                canvas.drawPath(path, fillPaint);
                break;

            case BACK:
                // Minimal arrow left
                path.moveTo(cx + 3f * s, cy - 6f * s);
                path.lineTo(cx - 3.5f * s, cy);
                path.lineTo(cx + 3f * s, cy + 6f * s);
                canvas.drawPath(path, strokePaint);
                canvas.drawLine(cx - 3f * s, cy, cx + 6f * s, cy, strokePaint);
                break;

            case MINUS:
                canvas.drawLine(cx - 5f * s, cy, cx + 5f * s, cy, strokePaint);
                break;

            case PLUS:
                canvas.drawLine(cx - 5f * s, cy, cx + 5f * s, cy, strokePaint);
                canvas.drawLine(cx, cy - 5f * s, cx, cy + 5f * s, strokePaint);
                break;

            case SEARCH:
                // Minimal magnifying glass
                canvas.drawCircle(cx - 2f * s, cy - 2f * s, 5f * s, strokePaint);
                canvas.drawLine(cx + 1.8f * s, cy + 1.8f * s, cx + 7.5f * s, cy + 7.5f * s, strokePaint);
                break;

            case PACKAGE:
                // Isometric package cube / APK box
                path.moveTo(cx, cy - 7f * s);
                path.lineTo(cx + 7f * s, cy - 3f * s);
                path.lineTo(cx, cy + 1f * s);
                path.lineTo(cx - 7f * s, cy - 3f * s);
                path.close();
                canvas.drawPath(path, strokePaint);
                // Lower box sides
                path.reset();
                path.moveTo(cx - 7f * s, cy - 3f * s);
                path.lineTo(cx - 7f * s, cy + 4f * s);
                path.lineTo(cx, cy + 8f * s);
                path.lineTo(cx + 7f * s, cy + 4f * s);
                path.lineTo(cx + 7f * s, cy - 3f * s);
                canvas.drawPath(path, strokePaint);
                // Center vertical crease
                canvas.drawLine(cx, cy + 1f * s, cx, cy + 8f * s, strokePaint);
                break;

            case INFO:
                canvas.drawCircle(cx, cy, 7.5f * s, strokePaint);
                canvas.drawCircle(cx, cy - 3.2f * s, 1.1f * s, fillPaint);
                canvas.drawLine(cx, cy - 0.5f * s, cx, cy + 4.2f * s, strokePaint);
                break;

            case EMBLEM:
                // Projectivity geometric diamond prism
                path.moveTo(cx, cy - 8.5f * s);
                path.lineTo(cx + 7.5f * s, cy);
                path.lineTo(cx, cy + 8.5f * s);
                path.lineTo(cx - 7.5f * s, cy);
                path.close();
                canvas.drawPath(path, strokePaint);
                // Interior faceted shard
                canvas.drawLine(cx - 4f * s, cy - 2f * s, cx + 4f * s, cy + 2f * s, strokePaint);
                canvas.drawLine(cx, cy - 8.5f * s, cx, cy + 8.5f * s, strokePaint);
                break;

            case WEB:
                // Globe with latitude & longitude lines
                canvas.drawCircle(cx, cy, 7.5f * s, strokePaint);
                canvas.drawLine(cx - 7.5f * s, cy, cx + 7.5f * s, cy, strokePaint);
                rect.set(cx - 3.8f * s, cy - 7.5f * s, cx + 3.8f * s, cy + 7.5f * s);
                canvas.drawOval(rect, strokePaint);
                break;

            case MUSIC:
                // Double eighth note with crossbeam
                path.reset();
                path.moveTo(cx - 4.5f * s, cy + 3.5f * s);
                path.lineTo(cx - 4.5f * s, cy - 5.5f * s);
                path.lineTo(cx + 4.5f * s, cy - 7.5f * s);
                path.lineTo(cx + 4.5f * s, cy + 1.5f * s);
                canvas.drawPath(path, strokePaint);
                // Thick crossbeam
                fillPaint.setColor(iconColor);
                rect.set(cx - 5f * s, cy - 7.5f * s, cx + 5f * s, cy - 4f * s);
                canvas.drawRect(rect, fillPaint);
                // Left note head
                canvas.drawCircle(cx - 5.5f * s, cy + 3.5f * s, 2.5f * s, fillPaint);
                // Right note head
                canvas.drawCircle(cx + 3.5f * s, cy + 1.5f * s, 2.5f * s, fillPaint);
                break;

            case EQUALIZER:
                // Spectrum vertical audio bars
                fillPaint.setColor(iconColor);
                canvas.drawRoundRect(new RectF(cx - 7f * s, cy - 1f * s, cx - 4.5f * s, cy + 7f * s), 1f * s, 1f * s, fillPaint);
                canvas.drawRoundRect(new RectF(cx - 3.5f * s, cy - 6.5f * s, cx - 1f * s, cy + 7f * s), 1f * s, 1f * s, fillPaint);
                canvas.drawRoundRect(new RectF(cx + 0f * s, cy - 4f * s, cx + 2.5f * s, cy + 7f * s), 1f * s, 1f * s, fillPaint);
                canvas.drawRoundRect(new RectF(cx + 3.5f * s, cy - 7.5f * s, cx + 6f * s, cy + 7f * s), 1f * s, 1f * s, fillPaint);
                break;

            case DOWNLOAD:
                // Down arrow with receiving base tray
                canvas.drawLine(cx, cy - 7f * s, cx, cy + 2f * s, strokePaint);
                path.reset();
                path.moveTo(cx - 4f * s, cy - 1.5f * s);
                path.lineTo(cx, cy + 2.5f * s);
                path.lineTo(cx + 4f * s, cy - 1.5f * s);
                canvas.drawPath(path, strokePaint);
                // Base tray
                path.reset();
                path.moveTo(cx - 7f * s, cy + 3.5f * s);
                path.lineTo(cx - 7f * s, cy + 6.5f * s);
                path.lineTo(cx + 7f * s, cy + 6.5f * s);
                path.lineTo(cx + 7f * s, cy + 3.5f * s);
                canvas.drawPath(path, strokePaint);
                break;

            case STORAGE:
                // External USB SSD Drive
                rect.set(cx - 6f * s, cy - 7f * s, cx + 6f * s, cy + 7f * s);
                canvas.drawRoundRect(rect, 2f * s, 2f * s, strokePaint);
                // Drive connector / notch
                rect.set(cx - 3.5f * s, cy - 9f * s, cx + 3.5f * s, cy - 7f * s);
                canvas.drawRect(rect, strokePaint);
                // Activity LED dot
                fillPaint.setColor(accentColor);
                canvas.drawCircle(cx, cy + 4f * s, 1.2f * s, fillPaint);
                // Partition line
                canvas.drawLine(cx - 4f * s, cy, cx + 4f * s, cy, strokePaint);
                break;

            case RESET:
                // Circular refresh arrow
                rect.set(cx - 6.5f * s, cy - 6.5f * s, cx + 6.5f * s, cy + 6.5f * s);
                canvas.drawArc(rect, 40, 290, false, strokePaint);
                // Arrow head
                path.reset();
                path.moveTo(cx + 3f * s, cy - 7f * s);
                path.lineTo(cx + 7f * s, cy - 6f * s);
                path.lineTo(cx + 6f * s, cy - 2f * s);
                canvas.drawPath(path, strokePaint);
                break;

            case PAUSE:
                fillPaint.setColor(iconColor);
                canvas.drawRoundRect(new RectF(cx - 5f * s, cy - 6f * s, cx - 1.5f * s, cy + 6f * s), 1f * s, 1f * s, fillPaint);
                canvas.drawRoundRect(new RectF(cx + 1.5f * s, cy - 6f * s, cx + 5f * s, cy + 6f * s), 1f * s, 1f * s, fillPaint);
                break;

            case NEXT:
                // Double forward play triangles + stop bar
                path.reset();
                path.moveTo(cx - 6f * s, cy - 5f * s);
                path.lineTo(cx - 1f * s, cy);
                path.lineTo(cx - 6f * s, cy + 5f * s);
                path.close();
                path.moveTo(cx - 1f * s, cy - 5f * s);
                path.lineTo(cx + 4f * s, cy);
                path.lineTo(cx - 1f * s, cy + 5f * s);
                path.close();
                fillPaint.setColor(iconColor);
                canvas.drawPath(path, fillPaint);
                canvas.drawRect(new RectF(cx + 4.5f * s, cy - 5f * s, cx + 6.5f * s, cy + 5f * s), fillPaint);
                break;

            case PREV:
                // Back bar + double reverse play triangles
                path.reset();
                path.moveTo(cx + 6f * s, cy - 5f * s);
                path.lineTo(cx + 1f * s, cy);
                path.lineTo(cx + 6f * s, cy + 5f * s);
                path.close();
                path.moveTo(cx + 1f * s, cy - 5f * s);
                path.lineTo(cx - 4f * s, cy);
                path.lineTo(cx + 1f * s, cy + 5f * s);
                path.close();
                fillPaint.setColor(iconColor);
                canvas.drawPath(path, fillPaint);
                canvas.drawRect(new RectF(cx - 6.5f * s, cy - 5f * s, cx - 4.5f * s, cy + 5f * s), fillPaint);
                break;

            case PLAY:
            default:
                path.moveTo(cx - 3.5f * s, cy - 5.5f * s);
                path.lineTo(cx + 5.5f * s, cy);
                path.lineTo(cx - 3.5f * s, cy + 5.5f * s);
                path.close();
                canvas.drawPath(path, fillPaint);
                break;
        }
    }
}
