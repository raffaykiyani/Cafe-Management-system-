package com.example.cafemanagement.motion;

import android.content.Context;
import android.view.View;
import android.widget.ImageView;

import com.airbnb.lottie.LottieAnimationView;
import com.airbnb.lottie.LottieDrawable;

import java.io.IOException;
import java.util.Arrays;

/**
 * Optional Lottie hook that loads a JSON asset if present in src/main/assets/,
 * and safely falls back to a static drawable or hides cleanly when absent.
 */
public final class LottieHookHelper {

    private LottieHookHelper() {}

    public static void bindOptionalAsset(
            LottieAnimationView lottieView,
            ImageView fallbackView,
            String assetName,
            int fallbackDrawableRes
    ) {
        if (lottieView == null) return;
        Context ctx = lottieView.getContext();

        if (MotionPrefs.shouldReduceMotion(ctx) || !assetExists(ctx, assetName)) {
            lottieView.cancelAnimation();
            lottieView.setVisibility(View.GONE);
            if (fallbackView != null) {
                if (fallbackDrawableRes != 0) {
                    fallbackView.setImageResource(fallbackDrawableRes);
                }
                fallbackView.setVisibility(View.VISIBLE);
            }
            return;
        }

        if (fallbackView != null) {
            fallbackView.setVisibility(View.GONE);
        }
        lottieView.setVisibility(View.VISIBLE);
        lottieView.setAnimation(assetName);
        lottieView.setRepeatCount(LottieDrawable.INFINITE);
        lottieView.playAnimation();
    }

    private static boolean assetExists(Context context, String assetName) {
        if (assetName == null || assetName.isEmpty()) return false;
        try {
            String[] assets = context.getAssets().list("");
            return assets != null && Arrays.asList(assets).contains(assetName);
        } catch (IOException e) {
            return false;
        }
    }
}
