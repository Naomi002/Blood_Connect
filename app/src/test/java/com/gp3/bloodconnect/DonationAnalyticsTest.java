package com.gp3.bloodconnect;

import com.gp3.bloodconnect.utils.DonationAnalyticsHelper;

import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import static org.junit.Assert.*;

/**
 * Unit Tests — DonationAnalyticsHelper (Static Utility Methods)
 * Week 5: Data flow verification — donation safety logic (Sinan)
 *
 * Tests the static methods that don't require Firebase:
 *   - isEligibleToday: 90-day rule enforcement
 *   - getDaysUntilEligible: countdown to next eligible date
 *   - getEligibilityProgress: progress percentage (0–100)
 *
 * Note: getDonorAnalytics / checkEligibility require Firebase and are tested
 * via integration (emulator) not unit tests.
 */
public class DonationAnalyticsTest {

    private static final SimpleDateFormat SDF =
            new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    // ─────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────

    /** Returns a date string N days before today */
    private String daysAgo(int days) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -days);
        return SDF.format(cal.getTime());
    }

    /** Returns a date string N days from today (future) */
    private String daysFromNow(int days) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, days);
        return SDF.format(cal.getTime());
    }

    // ─────────────────────────────────────────────
    // 1. isEligibleToday
    // ─────────────────────────────────────────────

    @Test
    public void isEligibleToday_nullDate_returnsTrue() {
        assertTrue(DonationAnalyticsHelper.isEligibleToday(null));
    }

    @Test
    public void isEligibleToday_emptyDate_returnsTrue() {
        assertTrue(DonationAnalyticsHelper.isEligibleToday(""));
    }

    @Test
    public void isEligibleToday_exactlyNinetyDaysAgo_returnsTrue() {
        // 90 days ago = just reached the threshold
        assertTrue(DonationAnalyticsHelper.isEligibleToday(daysAgo(90)));
    }

    @Test
    public void isEligibleToday_moreThanNinetyDaysAgo_returnsTrue() {
        assertTrue(DonationAnalyticsHelper.isEligibleToday(daysAgo(120)));
        assertTrue(DonationAnalyticsHelper.isEligibleToday(daysAgo(365)));
    }

    @Test
    public void isEligibleToday_lessThanNinetyDaysAgo_returnsFalse() {
        assertFalse(DonationAnalyticsHelper.isEligibleToday(daysAgo(89)));
        assertFalse(DonationAnalyticsHelper.isEligibleToday(daysAgo(1)));
        assertFalse(DonationAnalyticsHelper.isEligibleToday(daysAgo(45)));
    }

    @Test
    public void isEligibleToday_donatedToday_returnsFalse() {
        assertFalse(DonationAnalyticsHelper.isEligibleToday(daysAgo(0)));
    }

    @Test
    public void isEligibleToday_futureDate_returnsTrue() {
        // Future last donation = system handles gracefully, treated as eligible
        assertTrue(DonationAnalyticsHelper.isEligibleToday(daysFromNow(5)));
    }

    @Test
    public void isEligibleToday_invalidDateString_returnsTrue() {
        // Malformed date = safe default = eligible
        assertTrue(DonationAnalyticsHelper.isEligibleToday("not-a-date"));
        assertTrue(DonationAnalyticsHelper.isEligibleToday("2024-13-45"));
    }

    // ─────────────────────────────────────────────
    // 2. getDaysUntilEligible
    // ─────────────────────────────────────────────

    @Test
    public void getDaysUntilEligible_nullDate_returnsZero() {
        assertEquals(0, DonationAnalyticsHelper.getDaysUntilEligible(null));
    }

    @Test
    public void getDaysUntilEligible_emptyDate_returnsZero() {
        assertEquals(0, DonationAnalyticsHelper.getDaysUntilEligible(""));
    }

    @Test
    public void getDaysUntilEligible_alreadyEligible_returnsZero() {
        assertEquals(0, DonationAnalyticsHelper.getDaysUntilEligible(daysAgo(90)));
        assertEquals(0, DonationAnalyticsHelper.getDaysUntilEligible(daysAgo(200)));
    }

    @Test
    public void getDaysUntilEligible_donatedToday_returnsNinety() {
        int days = DonationAnalyticsHelper.getDaysUntilEligible(daysAgo(0));
        assertEquals(90, days);
    }

    @Test
    public void getDaysUntilEligible_donatedFortyFiveDaysAgo_returnsFortyFive() {
        int days = DonationAnalyticsHelper.getDaysUntilEligible(daysAgo(45));
        assertEquals(45, days);
    }

    @Test
    public void getDaysUntilEligible_donatedEightyNineDaysAgo_returnsOne() {
        int days = DonationAnalyticsHelper.getDaysUntilEligible(daysAgo(89));
        assertEquals(1, days);
    }

    @Test
    public void getDaysUntilEligible_isNeverNegative() {
        // Already eligible — should return 0, not negative
        int days = DonationAnalyticsHelper.getDaysUntilEligible(daysAgo(365));
        assertTrue("Days until eligible should never be negative", days >= 0);
    }

    // ─────────────────────────────────────────────
    // 3. getEligibilityProgress (0 = just donated, 100 = fully eligible)
    // ─────────────────────────────────────────────

    @Test
    public void getEligibilityProgress_nullDate_returnsHundred() {
        assertEquals(100, DonationAnalyticsHelper.getEligibilityProgress(null));
    }

    @Test
    public void getEligibilityProgress_emptyDate_returnsHundred() {
        assertEquals(100, DonationAnalyticsHelper.getEligibilityProgress(""));
    }

    @Test
    public void getEligibilityProgress_fullyEligible_returnsHundred() {
        assertEquals(100, DonationAnalyticsHelper.getEligibilityProgress(daysAgo(90)));
        assertEquals(100, DonationAnalyticsHelper.getEligibilityProgress(daysAgo(180)));
    }

    @Test
    public void getEligibilityProgress_donatedToday_returnsZero() {
        assertEquals(0, DonationAnalyticsHelper.getEligibilityProgress(daysAgo(0)));
    }

    @Test
    public void getEligibilityProgress_fortyFiveDaysAgo_isAboutFiftyPercent() {
        int progress = DonationAnalyticsHelper.getEligibilityProgress(daysAgo(45));
        // 45/90 = 50%
        assertEquals(50, progress, 2); // allow ±2% for date rounding
    }

    @Test
    public void getEligibilityProgress_ninetyDaysAgo_isHundredPercent() {
        int progress = DonationAnalyticsHelper.getEligibilityProgress(daysAgo(90));
        assertEquals(100, progress);
    }

    @Test
    public void getEligibilityProgress_isAlwaysBetweenZeroAndHundred() {
        int[] testDays = {0, 1, 30, 45, 60, 89, 90, 120, 365};
        for (int d : testDays) {
            int progress = DonationAnalyticsHelper.getEligibilityProgress(daysAgo(d));
            assertTrue("Progress should be >= 0 for " + d + " days ago", progress >= 0);
            assertTrue("Progress should be <= 100 for " + d + " days ago", progress <= 100);
        }
    }

    // ─────────────────────────────────────────────
    // 4. Constants sanity check
    // ─────────────────────────────────────────────

    @Test
    public void minDonationGapDays_isNinety() {
        assertEquals(90, DonationAnalyticsHelper.MIN_DONATION_GAP_DAYS);
    }

    @Test
    public void maxDonationsPerYear_isFour() {
        assertEquals(4, DonationAnalyticsHelper.MAX_DONATIONS_PER_YEAR);
    }

    // ─────────────────────────────────────────────
    // 5. Cross-method consistency
    // ─────────────────────────────────────────────

    @Test
    public void whenEligible_daysUntilIsZero_andProgressIsHundred() {
        String eligibleDate = daysAgo(100);
        assertTrue(DonationAnalyticsHelper.isEligibleToday(eligibleDate));
        assertEquals(0, DonationAnalyticsHelper.getDaysUntilEligible(eligibleDate));
        assertEquals(100, DonationAnalyticsHelper.getEligibilityProgress(eligibleDate));
    }

    @Test
    public void whenNotEligible_daysUntilIsPositive_andProgressIsUnderHundred() {
        String recentDate = daysAgo(30);
        assertFalse(DonationAnalyticsHelper.isEligibleToday(recentDate));
        assertTrue(DonationAnalyticsHelper.getDaysUntilEligible(recentDate) > 0);
        assertTrue(DonationAnalyticsHelper.getEligibilityProgress(recentDate) < 100);
    }
}
