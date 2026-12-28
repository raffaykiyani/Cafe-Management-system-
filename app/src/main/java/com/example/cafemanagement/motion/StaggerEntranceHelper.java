package com.example.cafemanagement.motion;

import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

/**
 * Lightweight staggered 2.5D entrance:
 * translationY 24dp -> 0dp, rotationX 6° -> 0°, alpha 0f -> 1f, 40ms stagger, 260ms duration.
 */
public final class StaggerEntranceHelper {

    private StaggerEntranceHelper() {}

    public static void animateChildren(ViewGroup container) {
        if (container == null) return;
        if (MotionPrefs.shouldReduceMotion(container.getContext())) return;

        float d = container.getResources().getDisplayMetrics().density;
        float startY = 24f * d;
        DecelerateInterpolator interp = new DecelerateInterpolator();

        int index = 0;
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;

            MotionPrefs.applyCameraDistance(child);
            child.setTranslationY(startY);
            child.setRotationX(6f);
            child.setAlpha(0f);

            child.animate()
                    .translationY(0f)
                    .rotationX(0f)
                    .alpha(1f)
                    .setDuration(260)
                    .setStartDelay(index * 40L)
                    .setInterpolator(interp)
                    .start();
            index++;
        }
    }
}
