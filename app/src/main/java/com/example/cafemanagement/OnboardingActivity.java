package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.button.MaterialButton;

/**
 * Dark Espresso ViewPager2 Onboarding Carousel leading into LoginActivity.
 */
public class OnboardingActivity extends AppCompatActivity {

    private static class Slide {
        final String tag;
        final String title;
        final String body;
        final int iconRes;

        Slide(String tag, String title, String body, int iconRes) {
            this.tag = tag;
            this.title = title;
            this.body = body;
            this.iconRes = iconRes;
        }
    }

    private final Slide[] slides = new Slide[]{
            new Slide(
                    "CAFE CORNER",
                    "Smart Cafe Operations",
                    "Manage live orders, barista queues, and table turns from one dark-roast console.",
                    R.drawable.ic_coffee_cup
            ),
            new Slide(
                    "ON-DEVICE VISION",
                    "Real-Time Table Detection",
                    "Track table occupancy live with CameraX and YOLOv8 without waiting on desktop setups.",
                    R.drawable.ic_table
            ),
            new Slide(
                    "ROLE-SCOPED AI",
                    "Intelligent Shift Insights",
                    "Ask Cafe House AI for live forecasts, station queues, and instant shift handovers.",
                    R.drawable.ic_ai_sparkle
            )
    };

    private ViewPager2 viewPager;
    private LinearLayout layoutDots;
    private MaterialButton btnNext;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        viewPager = findViewById(R.id.viewPagerOnboarding);
        layoutDots = findViewById(R.id.layoutOnboardingDots);
        btnNext = findViewById(R.id.btnOnboardingNext);

        viewPager.setAdapter(new SlideAdapter());
        renderDots(0);

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                renderDots(position);
                btnNext.setText(position == slides.length - 1 ? "Get Started" : "Next");
            }
        });

        findViewById(R.id.btnOnboardingSkip).setOnClickListener(v -> goToLogin());
        btnNext.setOnClickListener(v -> {
            int cur = viewPager.getCurrentItem();
            if (cur < slides.length - 1) {
                viewPager.setCurrentItem(cur + 1, true);
            } else {
                goToLogin();
            }
        });
    }

    private void renderDots(int activeIndex) {
        layoutDots.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < slides.length; i++) {
            View dot = new View(this);
            boolean active = (i == activeIndex);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(99f * d);
            bg.setColor(Color.parseColor(active ? "#C88A4B" : "#3A2B24"));
            dot.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    (int) ((active ? 22 : 8) * d),
                    (int) (8 * d)
            );
            lp.setMarginEnd((int) (6 * d));
            dot.setLayoutParams(lp);
            layoutDots.addView(dot);
        }
    }

    private void goToLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private class SlideAdapter extends RecyclerView.Adapter<SlideAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_onboarding_slide, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Slide s = slides[position];
            h.txtTag.setText(s.tag);
            h.txtTitle.setText(s.title);
            h.txtBody.setText(s.body);
            h.img.setImageResource(s.iconRes);
        }

        @Override
        public int getItemCount() {
            return slides.length;
        }

        class VH extends RecyclerView.ViewHolder {
            final ImageView img;
            final TextView txtTag, txtTitle, txtBody;

            VH(@NonNull View v) {
                super(v);
                img = v.findViewById(R.id.imgOnboardingSlide);
                txtTag = v.findViewById(R.id.txtOnboardingTag);
                txtTitle = v.findViewById(R.id.txtOnboardingTitle);
                txtBody = v.findViewById(R.id.txtOnboardingBody);
            }
        }
    }
}
