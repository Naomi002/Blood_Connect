package com.gp3.bloodconnect.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;

/**
 * UIAnimationHelper - Makes the app feel ALIVE!
 * Provides reusable animations for views
 */
public class UIAnimationHelper {

    /**
     * Animate a number counting up (e.g., "0" → "15")
     */
    public static void animateCountUp(TextView textView, int startVal, int endVal,
                                      long duration, String suffix) {
        ValueAnimator animator = ValueAnimator.ofInt(startVal, endVal);
        animator.setDuration(duration);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            int value = (int) animation.getAnimatedValue();
            textView.setText(value + (suffix != null ? suffix : ""));
        });
        animator.start();
    }

    /**
     * Animate a number counting up (no suffix)
     */
    public static void animateCountUp(TextView textView, int startVal, int endVal,
                                      long duration) {
        animateCountUp(textView, startVal, endVal, duration, null);
    }

    /**
     * Fade in a view with slide up
     */
    public static void fadeInUp(View view, long delay) {
        view.setAlpha(0f);
        view.setTranslationY(60f);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(600)
                .setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    /**
     * Scale bounce animation (for cards/buttons appearing)
     */
    public static void scaleBounce(View view, long delay) {
        view.setScaleX(0.8f);
        view.setScaleY(0.8f);
        view.setAlpha(0f);
        view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(500)
                .setStartDelay(delay)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .start();
    }

    /**
     * Continuous pulse animation (for "available" indicator)
     */
    public static void startPulse(View view) {
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 1f, 1.3f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 1f, 1.3f, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 1f, 0.5f, 1f);

        scaleX.setDuration(1500);
        scaleY.setDuration(1500);
        alpha.setDuration(1500);

        scaleX.setRepeatCount(ValueAnimator.INFINITE);
        scaleY.setRepeatCount(ValueAnimator.INFINITE);
        alpha.setRepeatCount(ValueAnimator.INFINITE);

        scaleX.start();
        scaleY.start();
        alpha.start();
    }

    /**
     * Continuous floating animation (for icons)
     */
    public static void startFloat(View view) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(view, "translationY", 0f, -12f, 0f);
        animator.setDuration(2500);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.start();
    }

    /**
     * Button press animation
     */
    public static void setupButtonPress(View button) {
        button.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(200)
                            .setInterpolator(new OvershootInterpolator(2f)).start();
                    break;
            }
            return false;
        });
    }

    /**
     * Stagger animate children of a ViewGroup
     */
    public static void staggerChildren(android.view.ViewGroup parent, long staggerDelay) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            fadeInUp(child, i * staggerDelay);
        }
    }

    /**
     * Shimmer text effect (makes text glow briefly)
     */
    public static void glowText(TextView textView) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(textView, "alpha", 0.6f, 1f, 0.6f, 1f);
        animator.setDuration(2000);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.start();
    }

    /**
     * Rotate animation for loading indicators
     */
    public static ObjectAnimator startRotation(View view) {
        ObjectAnimator rotation = ObjectAnimator.ofFloat(view, "rotation", 0f, 360f);
        rotation.setDuration(1000);
        rotation.setRepeatCount(ValueAnimator.INFINITE);
        rotation.setInterpolator(new AccelerateDecelerateInterpolator());
        rotation.start();
        return rotation;
    }

    /**
     * Shake animation (for errors)
     */
    public static void shake(View view) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(view, "translationX",
                0, 25, -25, 25, -25, 15, -15, 6, -6, 0);
        animator.setDuration(600);
        animator.start();
    }
}