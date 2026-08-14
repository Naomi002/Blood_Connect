package com.gp3.bloodconnect;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * SplashActivity — Week 6 (Nabila Nawrose Naomi)
 *
 * Polished launch screen:
 *   1. Fades in the BloodConnect logo and tagline
 *   2. Checks Firebase auth state after the animation
 *   3. Routes to MainActivity (logged-in) or LoginActivity (not logged-in)
 *
 * Total visible time: ~2 seconds — enough to feel premium, fast enough not to annoy.
 */
public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DURATION_MS = 2000;
    private static final long ANIM_DURATION_MS   = 700;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        View logo       = findViewById(R.id.ivSplashLogo);
        View appName    = findViewById(R.id.tvSplashAppName);
        View tagline    = findViewById(R.id.tvSplashTagline);
        View groupBadge = findViewById(R.id.tvSplashGroupBadge);

        // Start all views invisible
        logo.setAlpha(0f);
        appName.setAlpha(0f);
        tagline.setAlpha(0f);
        groupBadge.setAlpha(0f);

        // Logo: scale in + fade in
        ObjectAnimator logoScaleX = ObjectAnimator.ofFloat(logo, "scaleX", 0.5f, 1f);
        ObjectAnimator logoScaleY = ObjectAnimator.ofFloat(logo, "scaleY", 0.5f, 1f);
        ObjectAnimator logoAlpha  = ObjectAnimator.ofFloat(logo, "alpha",  0f,   1f);
        logoScaleX.setDuration(ANIM_DURATION_MS);
        logoScaleY.setDuration(ANIM_DURATION_MS);
        logoAlpha.setDuration(ANIM_DURATION_MS);
        logoScaleX.setInterpolator(new AccelerateDecelerateInterpolator());
        logoScaleY.setInterpolator(new AccelerateDecelerateInterpolator());

        // Text: slide up + fade in, staggered
        ObjectAnimator nameTranslate = ObjectAnimator.ofFloat(appName,  "translationY", 40f, 0f);
        ObjectAnimator nameAlpha     = ObjectAnimator.ofFloat(appName,  "alpha",         0f,  1f);
        ObjectAnimator tagTranslate  = ObjectAnimator.ofFloat(tagline,  "translationY", 40f, 0f);
        ObjectAnimator tagAlpha      = ObjectAnimator.ofFloat(tagline,  "alpha",         0f,  1f);
        ObjectAnimator badgeAlpha    = ObjectAnimator.ofFloat(groupBadge, "alpha",       0f,  1f);

        nameTranslate.setDuration(ANIM_DURATION_MS);
        nameAlpha.setDuration(ANIM_DURATION_MS);
        tagTranslate.setDuration(ANIM_DURATION_MS);
        tagAlpha.setDuration(ANIM_DURATION_MS);
        badgeAlpha.setDuration(ANIM_DURATION_MS);

        AnimatorSet logoSet = new AnimatorSet();
        logoSet.playTogether(logoScaleX, logoScaleY, logoAlpha);

        AnimatorSet textSet = new AnimatorSet();
        textSet.playTogether(nameTranslate, nameAlpha, tagTranslate, tagAlpha, badgeAlpha);
        textSet.setStartDelay(300); // stagger text after logo

        AnimatorSet fullSet = new AnimatorSet();
        fullSet.playTogether(logoSet, textSet);
        fullSet.start();

        // After splash duration, route to correct screen
        new Handler(Looper.getMainLooper()).postDelayed(this::navigateNext, SPLASH_DURATION_MS);
    }

    private void navigateNext() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        Intent intent;
        if (currentUser != null) {
            intent = new Intent(this, MainActivity.class);
        } else {
            intent = new Intent(this, LoginActivity.class);
        }
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
