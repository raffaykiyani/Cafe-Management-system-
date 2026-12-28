package com.example.cafemanagement.motion;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.example.cafemanagement.admin.SpatialFloorMapView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;

/**
 * Coordinates 2.5D/3D tilt, zoom, pan, Z-elevation, glow ring pulse, and
 * portrait BottomSheet parallax stacking for the Spatial Floor Map.
 */
public final class FloorMapMotionHelper {

    private static final float MAX_TILT_DEG = 5.0f;

    private final SpatialFloorMapView floorMap;
    private final View inspectorCard;
    private ValueAnimator pulseAnimator;
    private BottomSheetBehavior.BottomSheetCallback sheetCallback;
    private BottomSheetBehavior<?> boundSheetBehavior;
    private boolean reducedMotion;

    public FloorMapMotionHelper(SpatialFloorMapView floorMap, View inspectorCard) {
        this.floorMap = floorMap;
        this.inspectorCard = inspectorCard;
        if (floorMap != null) {
            MotionPrefs.applyCameraDistance(floorMap);
            this.reducedMotion = MotionPrefs.shouldReduceMotion(floorMap.getContext());
        }
        if (inspectorCard != null) {
            MotionPrefs.applyCameraDistance(inspectorCard);
        }
    }

    public void focusOnPin(SpatialFloorMapView.ZonePin pin) {
        if (floorMap == null || pin == null) return;
        reducedMotion = MotionPrefs.shouldReduceMotion(floorMap.getContext());
        if (reducedMotion) {
            resetMapTransformImmediate();
            return;
        }

        float dxNorm = pin.normX - 0.5f;
        float dyNorm = pin.normY - 0.45f;

        float targetRotY = clamp(dxNorm * 10f, -MAX_TILT_DEG, MAX_TILT_DEG);
        float targetRotX = clamp(-dyNorm * 10f, -MAX_TILT_DEG, MAX_TILT_DEG);
        float targetPanX = -dxNorm * floorMap.getWidth() * 0.08f;
        float targetPanY = -dyNorm * floorMap.getHeight() * 0.08f;

        floorMap.animate()
                .rotationX(targetRotX)
                .rotationY(targetRotY)
                .scaleX(1.06f)
                .scaleY(1.06f)
                .translationX(targetPanX)
                .translationY(targetPanY)
                .setDuration(280)
                .setInterpolator(new FastOutSlowInInterpolator())
                .start();

        if (inspectorCard != null) {
            float d = inspectorCard.getResources().getDisplayMetrics().density;
            inspectorCard.animate()
                    .translationZ(10f * d)
                    .scaleX(1.01f)
                    .scaleY(1.01f)
                    .setDuration(180)
                    .withEndAction(() -> inspectorCard.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .translationZ(4f * d)
                            .setDuration(200)
                            .start())
                    .start();
        }
    }

    public void startPulse() {
        if (floorMap == null) return;
        reducedMotion = MotionPrefs.shouldReduceMotion(floorMap.getContext());
        if (reducedMotion) {
            floorMap.setPulseFactor(0.5f);
            return;
        }
        if (pulseAnimator != null) {
            if (!pulseAnimator.isRunning()) pulseAnimator.start();
            return;
        }
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
        pulseAnimator.setDuration(1300);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setInterpolator(new DecelerateInterpolator());
        pulseAnimator.addUpdateListener(anim -> {
            if (floorMap != null && floorMap.isAttachedToWindow()) {
                floorMap.setPulseFactor((float) anim.getAnimatedValue());
            }
        });
        pulseAnimator.start();
    }

    public void pausePulse() {
        if (pulseAnimator != null && pulseAnimator.isRunning()) {
            pulseAnimator.pause();
        }
    }

    public void attachBottomSheetParallax(BottomSheetBehavior<?> behavior, View scrimView) {
        if (behavior == null || floorMap == null) return;
        detachBottomSheetParallax();
        boundSheetBehavior = behavior;
        sheetCallback = new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                    pausePulse();
                } else if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                    startPulse();
                }
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                float offset = Math.max(0f, Math.min(1f, slideOffset));
                if (!MotionPrefs.shouldReduceMotion(floorMap.getContext())) {
                    float scale = 1.0f - (0.05f * offset);
                    float d = floorMap.getResources().getDisplayMetrics().density;
                    floorMap.setScaleX(scale);
                    floorMap.setScaleY(scale);
                    floorMap.setTranslationY(-18f * d * offset);
                }
                if (scrimView != null) {
                    scrimView.setAlpha(0.55f * offset);
                }
            }
        };
        behavior.addBottomSheetCallback(sheetCallback);
    }

    private void detachBottomSheetParallax() {
        if (boundSheetBehavior != null && sheetCallback != null) {
            boundSheetBehavior.removeBottomSheetCallback(sheetCallback);
        }
        boundSheetBehavior = null;
        sheetCallback = null;
    }

    private void resetMapTransformImmediate() {
        floorMap.setRotationX(0f);
        floorMap.setRotationY(0f);
        floorMap.setScaleX(1f);
        floorMap.setScaleY(1f);
        floorMap.setTranslationX(0f);
        floorMap.setTranslationY(0f);
    }

    public void release() {
        detachBottomSheetParallax();
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        if (floorMap != null) {
            floorMap.animate().cancel();
        }
        if (inspectorCard != null) {
            inspectorCard.animate().cancel();
        }
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }
}
