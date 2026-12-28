package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.example.cafemanagement.motion.LottieHookHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;

/**
 * Specialty Coffee Hero Splash Screen.
 * Stays on the hero screen until the user taps Continue / Get It Now / Sign In.
 */
public class SplashActivity extends AppCompatActivity {

    public static final String EXTRA_FROM_SPLASH_CONTINUE = "extra_from_splash_continue";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ApiClient.init(this);
        SessionManager session = SessionManager.getInstance(this);
        boolean hasActiveSession = session.hasSession()
                && !session.isAccessTokenExpired()
                && FirebaseAuth.getInstance().getCurrentUser() != null;

        setContentView(R.layout.activity_splash);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        LottieHookHelper.bindOptionalAsset(
                findViewById(R.id.lottieSplashEspresso),
                findViewById(R.id.imgSplashEspressoFallback),
                "login_espresso.json",
                R.drawable.ic_coffee_cup
        );

        MaterialButton btnPrimary = findViewById(R.id.btnSplashGetStarted);
        TextView btnDirectLogin = findViewById(R.id.btnSplashSignInDirect);

        if (hasActiveSession) {
            btnPrimary.setText("Continue");
            btnDirectLogin.setVisibility(View.GONE);
            btnPrimary.setOnClickListener(v -> {
                Intent intent = new Intent(SplashActivity.this, LoginActivity.class);
                intent.putExtra(EXTRA_FROM_SPLASH_CONTINUE, true);
                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            });
        } else {
            btnPrimary.setText("Get It Now");
            btnDirectLogin.setVisibility(View.VISIBLE);
            btnPrimary.setOnClickListener(v -> {
                startActivity(new Intent(SplashActivity.this, OnboardingActivity.class));
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            });
            btnDirectLogin.setOnClickListener(v -> {
                startActivity(new Intent(SplashActivity.this, LoginActivity.class));
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            });
        }
    }
}
