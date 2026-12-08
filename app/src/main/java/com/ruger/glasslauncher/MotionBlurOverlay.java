package com.ruger.glasslauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * Advanced Hardware-Accelerated Motion Blur & Kinetic Ghost Trail Engine.
 * Features customizable travel speed, trail decay persistence, smear intensity,
 * and acrylic blend diffusion.
 */
public final class MotionBlurOverlay extends View {
    private final Paint blurPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean blurEnabled = true;
    private int blurAmount = 65;      // 0 - 100 (smear intensity / steps)
    private int blurBlend = 50;       // 0 - 100 (diffusion / softness)
    private int travelSpeed = 160;    // 80 - 350 ms (animation transition speed)
    private int trailDecay = 240;     // 100 - 600 ms (trail lingering duration)
    private int accentColor = Color.rgb(197, 182, 255);
    private String motionCurve = "Fluid Decelerate";

    private final RectF startRect = new RectF();
    private final RectF targetRect = new RectF();
    private final RectF currentRect = new RectF();

    private float travelProgress = 1f;
    private float decayProgress = 1f;

    private ValueAnimator travelAnimator;
    private ValueAnimator decayAnimator;

    public MotionBlurOverlay(Context context) {
        super(context);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        blurPaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.STROKE);
    }

    public void setConfig(boolean enabled, int amount, int blend, int speedMs, int decayMs, int accent) {
        setConfig(enabled, amount, blend, speedMs, decayMs, accent, this.motionCurve);
    }

    public void setConfig(boolean enabled, int amount, int blend, int speedMs, int decayMs, int accent, String curve) {
        this.blurEnabled = enabled;
        this.blurAmount = Math.max(0, Math.min(100, amount));
        this.blurBlend = Math.max(0, Math.min(100, blend));
        this.travelSpeed = Math.max(70, Math.min(400, speedMs));
        this.trailDecay = Math.max(100, Math.min(800, decayMs));
        this.accentColor = accent;
        if (curve != null && !curve.trim().isEmpty()) {
            this.motionCurve = curve;
        }
        invalidate();
    }

    public boolean isBlurEnabled() { return blurEnabled; }
    public int getBlurAmount() { return blurAmount; }
    public int getBlurBlend() { return blurBlend; }
    public int getTravelSpeed() { return travelSpeed; }
    public int getTrailDecay() { return trailDecay; }
    public String getMotionCurve() { return motionCurve; }

    /**
     * Triggers a kinetic motion blur trail between two screen rects.
     */
    public void onFocusTransition(RectF from, RectF to) {
        if (!blurEnabled || blurAmount <= 0 || from == null || to == null) return;

        float dx = to.centerX() - from.centerX();
        float dy = to.centerY() - from.centerY();
        float distance = (float) Math.hypot(dx, dy);
        if (distance < 14f) return;

        if (travelAnimator != null && travelAnimator.isRunning()) {
            travelAnimator.cancel();
        }
        if (decayAnimator != null && decayAnimator.isRunning()) {
            decayAnimator.cancel();
        }

        startRect.set(from);
        targetRect.set(to);
        currentRect.set(from);
        travelProgress = 0f;
        decayProgress = 0f;

        // Primary travel motion
        travelAnimator = ValueAnimator.ofFloat(0f, 1f);
        travelAnimator.setDuration(travelSpeed);

        TimeInterpolator interpolator;
        if ("Kinetic Spring".equalsIgnoreCase(motionCurve)) {
            interpolator = new OvershootInterpolator(1.4f);
        } else if ("Snappy Linear".equalsIgnoreCase(motionCurve)) {
            interpolator = new AccelerateDecelerateInterpolator();
        } else {
            interpolator = new DecelerateInterpolator(1.6f);
        }
        travelAnimator.setInterpolator(interpolator);
        travelAnimator.addUpdateListener(anim -> {
            travelProgress = (float) anim.getAnimatedValue();
            invalidate();
        });
        travelAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                travelProgress = 1f;
                startTrailDecay();
            }
        });
        travelAnimator.start();
    }

    private void startTrailDecay() {
        decayAnimator = ValueAnimator.ofFloat(0f, 1f);
        decayAnimator.setDuration(trailDecay);
        decayAnimator.setInterpolator(new DecelerateInterpolator(1.2f));
        decayAnimator.addUpdateListener(anim -> {
            decayProgress = (float) anim.getAnimatedValue();
            invalidate();
        });
        decayAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                decayProgress = 1f;
                invalidate();
            }
        });
        decayAnimator.start();
    }

    /**
     * Interactive trigger for testing motion physics in Settings.
     */
    public void triggerTestMotion(int width, int height) {
        RectF from = new RectF(width * 0.15f, height * 0.40f, width * 0.40f, height * 0.60f);
        RectF to = new RectF(width * 0.55f, height * 0.40f, width * 0.80f, height * 0.60f);
        onFocusTransition(from, to);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!blurEnabled || blurAmount <= 0) return;
        if (travelProgress >= 1f && decayProgress >= 1f) return;

        // Overall trail visibility factor
        float trailFade = 1f - (decayProgress * 0.85f + travelProgress * 0.15f);
        if (trailFade <= 0.01f) return;

        // Steps scale with blur amount (3 to 8 passes)
        int steps = Math.max(3, Math.round(3 + (blurAmount / 100f) * 5f));

        float cornerRadius = 24f;
        int baseAlpha = Math.round((blurBlend / 100f) * 80f + 35f);

        int r = Color.red(accentColor);
        int g = Color.green(accentColor);
        int b = Color.blue(accentColor);

        for (int i = 0; i < steps; i++) {
            float stepFactor = (float) i / (steps - 1);
            // Smeared interpolation along trajectory
            float t = travelProgress + (1f - travelProgress) * (stepFactor * (blurAmount / 100f) * 0.7f);
            t = Math.min(1f, Math.max(0f, t));

            float left = startRect.left + (targetRect.left - startRect.left) * t;
            float top = startRect.top + (targetRect.top - startRect.top) * t;
            float right = startRect.right + (targetRect.right - startRect.right) * t;
            float bottom = startRect.bottom + (targetRect.bottom - startRect.bottom) * t;

            currentRect.set(left, top, right, bottom);

            int alpha = Math.round(baseAlpha * trailFade * (1f - stepFactor * 0.65f));
            if (alpha <= 0) continue;

            // Translucent glass ghost fill
            blurPaint.setColor(Color.argb(Math.min(150, alpha), (r + 255) / 2, (g + 255) / 2, (b + 255) / 2));
            canvas.drawRoundRect(currentRect, cornerRadius, cornerRadius, blurPaint);

            // Kinetic luminous edge streak
            glowPaint.setColor(Color.argb(Math.min(220, (int) (alpha * 1.5f)), 255, 255, 255));
            glowPaint.setStrokeWidth(Math.max(1.5f, 3.2f * (1f - stepFactor)));
            canvas.drawRoundRect(currentRect, cornerRadius, cornerRadius, glowPaint);
        }
    }
}
