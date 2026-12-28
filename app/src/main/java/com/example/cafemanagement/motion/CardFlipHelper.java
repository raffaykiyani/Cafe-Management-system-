package com.example.cafemanagement.motion;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

/**
 * Hardware-accelerated press micro-tilt (±4.5°) and 180° Y-axis 3D card flip helper.
 */
public final class CardFlipHelper {

    private static final float MAX_TILT_DEG = 4.5f;

    private CardFlipHelper() {}

    @SuppressLint("ClickableViewAccessibility")
    public static void attachMicroTilt(View card) {
        if (card == null) return;
        MotionPrefs.applyCameraDistance(card);
        card.setOnTouchListener((v, event) -> {
            if (MotionPrefs.shouldReduceMotion(v.getContext())) {
                return false;
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                float w = Math.max(1f, v.getWidth());
                float h = Math.max(1f, v.getHeight());
                float nx = ((event.getX() / w) - 0.5f) * 2f;
                float ny = ((event.getY() / h) - 0.5f) * 2f;
                float rx = Math.max(-MAX_TILT_DEG, Math.min(MAX_TILT_DEG, -ny * MAX_TILT_DEG));
                float ry = Math.max(-MAX_TILT_DEG, Math.min(MAX_TILT_DEG, nx * MAX_TILT_DEG));
                v.animate()
                        .rotationX(rx)
                        .rotationY(ry)
                        .scaleX(0.985f)
                        .scaleY(0.985f)
                        .setDuration(90)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate()
                        .rotationX(0f)
                        .rotationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(160)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }
            return false;
        });
    }

    public static void flip(View container, View frontView, View backView, boolean showBack) {
        if (container == null || frontView == null || backView == null) return;

        if (MotionPrefs.shouldReduceMotion(container.getContext())) {
            frontView.setVisibility(showBack ? View.GONE : View.VISIBLE);
            backView.setVisibility(showBack ? View.VISIBLE : View.GONE);
            container.setRotationY(0f);
            return;
        }

        MotionPrefs.applyCameraDistance(container);
        container.animate().cancel();

        ObjectAnimator out = ObjectAnimator.ofFloat(container, View.ROTATION_Y, 0f, 90f);
        out.setDuration(150);
        out.setInterpolator(new FastOutSlowInInterpolator());
        out.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                frontView.setVisibility(showBack ? View.GONE : View.VISIBLE);
                backView.setVisibility(showBack ? View.VISIBLE : View.GONE);
                container.setRotationY(-90f);
                ObjectAnimator in = ObjectAnimator.ofFloat(container, View.ROTATION_Y, -90f, 0f);
                in.setDuration(180);
                in.setInterpolator(new FastOutSlowInInterpolator());
                in.start();
            }
        });
        out.start();
    }
}
