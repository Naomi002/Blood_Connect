package com.gp3.bloodconnect.utils;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * DonationAnalyticsHelper — Week 4 (Sinan)
 *
 * Centralized analytics logic for donation records.
 *   1. Calculate donation statistics (total, yearly, monthly, streaks)
 *   2. Enforce safe time gaps between donations (90-day rule)
 *   3. Achievement/badge system based on donation history
 *   4. Next eligible date calculation
 *   5. Donation frequency and trend analysis
 *   6. Atomic safe recording (donationRecords + user lastDonationDate together)
 */
public class DonationAnalyticsHelper {

    private static final String TAG = "DonationAnalytics";
    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    public static final int MIN_DONATION_GAP_DAYS = 90;
    public static final int MAX_DONATIONS_PER_YEAR = 4;

    private final DatabaseReference donationsRef;
    private final DatabaseReference usersRef;
    private final SimpleDateFormat dateFormat;

    public DonationAnalyticsHelper() {
        donationsRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("donationRecords");
        usersRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users");
        dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    }

    // ═══════════════════════════════════════════════════════
    // DATA CLASSES
    // ═══════════════════════════════════════════════════════

    public static class DonorAnalytics {
        public int totalDonations = 0;
        public int donationsThisYear = 0;
        public int donationsThisMonth = 0;
        public int currentStreak = 0;
        public int longestStreak = 0;
        public String lastDonationDate = null;
        public String nextEligibleDate = null;
        public boolean isCurrentlyEligible = true;
        public int daysUntilEligible = 0;
        public int daysSinceLastDonation = -1;
        public String achievementBadge = "New";
        public String achievementEmoji = "🆕";
        public int remainingDonationsThisYear = MAX_DONATIONS_PER_YEAR;
        public List<MonthlyCount> monthlyTrend = new ArrayList<>();
        public double averageDaysBetweenDonations = 0;
        public int livesSaved = 0;
        public EligibilityStatus eligibilityStatus = EligibilityStatus.ELIGIBLE;
    }

    public static class MonthlyCount {
        public String monthLabel;
        public int count;

        public MonthlyCount(String monthLabel, int count) {
            this.monthLabel = monthLabel;
            this.count = count;
        }
    }

    public enum EligibilityStatus {
        ELIGIBLE,
        TOO_SOON,
        MAX_YEARLY_REACHED,
        ELIGIBLE_FIRST_TIME
    }

    public static class EligibilityCheckResult {
        public boolean canDonate = true;
        public boolean hasWarning = false;
        public String warningMessage = "";
        public EligibilityStatus status = EligibilityStatus.ELIGIBLE;
        public int daysSinceLastDonation = -1;
        public int daysUntilEligible = 0;
    }

    // ═══════════════════════════════════════════════════════
    // CALLBACKS
    // ═══════════════════════════════════════════════════════

    public interface AnalyticsCallback {
        void onAnalyticsReady(DonorAnalytics analytics);
        void onError(String error);
    }

    public interface EligibilityCallback {
        void onResult(EligibilityCheckResult result);
        void onError(String error);
    }

    public interface RecordCallback {
        void onSuccess(String message);
        void onError(String error);
    }

    // ═══════════════════════════════════════════════════════
    // 1. FULL ANALYTICS
    // ═══════════════════════════════════════════════════════

    public void getDonorAnalytics(String donorId, AnalyticsCallback callback) {
        if (donorId == null || donorId.isEmpty()) {
            callback.onError("Invalid donor ID");
            return;
        }

        Query query = donationsRef.orderByChild("donorId").equalTo(donorId);

        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    DonorAnalytics analytics = computeAnalytics(snapshot);
                    callback.onAnalyticsReady(analytics);
                } catch (Exception e) {
                    Log.e(TAG, "Error computing analytics: " + e.getMessage());
                    callback.onError("Failed to compute analytics: " + e.getMessage());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError("Database error: " + error.getMessage());
            }
        });
    }

    private DonorAnalytics computeAnalytics(DataSnapshot snapshot) {
        DonorAnalytics analytics = new DonorAnalytics();

        List<Date> donationDates = new ArrayList<>();
        Date now = new Date();
        Calendar calNow = Calendar.getInstance();
        int currentYear = calNow.get(Calendar.YEAR);
        int currentMonth = calNow.get(Calendar.MONTH);

        for (DataSnapshot ds : snapshot.getChildren()) {
            String dateStr = ds.child("donationDate").getValue(String.class);
            if (dateStr != null && !dateStr.isEmpty()) {
                try {
                    Date date = dateFormat.parse(dateStr);
                    if (date != null) {
                        donationDates.add(date);
                    }
                } catch (ParseException e) {
                    Log.w(TAG, "Skipping invalid date: " + dateStr);
                }
            }
        }

        Collections.sort(donationDates);

        analytics.totalDonations = donationDates.size();
        analytics.livesSaved = analytics.totalDonations * 3;

        if (donationDates.isEmpty()) {
            analytics.eligibilityStatus = EligibilityStatus.ELIGIBLE_FIRST_TIME;
            analytics.isCurrentlyEligible = true;
            analytics.remainingDonationsThisYear = MAX_DONATIONS_PER_YEAR;
            analytics.achievementBadge = "New";
            analytics.achievementEmoji = "🆕";
            return analytics;
        }

        for (Date d : donationDates) {
            Calendar cal = Calendar.getInstance();
            cal.setTime(d);
            if (cal.get(Calendar.YEAR) == currentYear) {
                analytics.donationsThisYear++;
                if (cal.get(Calendar.MONTH) == currentMonth) {
                    analytics.donationsThisMonth++;
                }
            }
        }

        analytics.remainingDonationsThisYear =
                Math.max(0, MAX_DONATIONS_PER_YEAR - analytics.donationsThisYear);

        Date lastDonation = donationDates.get(donationDates.size() - 1);
        analytics.lastDonationDate = dateFormat.format(lastDonation);

        long diffMillis = now.getTime() - lastDonation.getTime();
        analytics.daysSinceLastDonation =
                (int) TimeUnit.DAYS.convert(diffMillis, TimeUnit.MILLISECONDS);

        // FIX: Handle future dates - if last donation is in the future,
        // treat it as if user hasn't donated yet (eligible now)
        if (analytics.daysSinceLastDonation < 0) {
            Log.w(TAG, "Last donation date is in the future: " + analytics.lastDonationDate
                    + ". Treating as eligible now.");
            analytics.daysSinceLastDonation = 0;
            analytics.isCurrentlyEligible = true;
            analytics.eligibilityStatus = EligibilityStatus.ELIGIBLE;
            analytics.daysUntilEligible = 0;
        } else if (analytics.donationsThisYear >= MAX_DONATIONS_PER_YEAR) {
            analytics.isCurrentlyEligible = false;
            analytics.eligibilityStatus = EligibilityStatus.MAX_YEARLY_REACHED;
            Calendar nextYear = Calendar.getInstance();
            nextYear.set(currentYear + 1, Calendar.JANUARY, 1);
            analytics.daysUntilEligible = (int) TimeUnit.DAYS.convert(
                    nextYear.getTimeInMillis() - now.getTime(), TimeUnit.MILLISECONDS);
        } else if (analytics.daysSinceLastDonation < MIN_DONATION_GAP_DAYS) {
            analytics.isCurrentlyEligible = false;
            analytics.eligibilityStatus = EligibilityStatus.TOO_SOON;
            analytics.daysUntilEligible =
                    MIN_DONATION_GAP_DAYS - analytics.daysSinceLastDonation;
            Calendar nextEligible = Calendar.getInstance();
            nextEligible.setTime(lastDonation);
            nextEligible.add(Calendar.DAY_OF_YEAR, MIN_DONATION_GAP_DAYS);
            analytics.nextEligibleDate = dateFormat.format(nextEligible.getTime());
        } else {
            analytics.isCurrentlyEligible = true;
            analytics.eligibilityStatus = EligibilityStatus.ELIGIBLE;
            analytics.daysUntilEligible = 0;
        }

        analytics.currentStreak = calculateCurrentStreak(donationDates);
        analytics.longestStreak = calculateLongestStreak(donationDates);

        if (donationDates.size() >= 2) {
            long totalGapDays = 0;
            for (int i = 1; i < donationDates.size(); i++) {
                long gap = donationDates.get(i).getTime() -
                        donationDates.get(i - 1).getTime();
                totalGapDays += TimeUnit.DAYS.convert(gap, TimeUnit.MILLISECONDS);
            }
            analytics.averageDaysBetweenDonations =
                    (double) totalGapDays / (donationDates.size() - 1);
        }

        analytics.monthlyTrend = calculateMonthlyTrend(donationDates);
        assignAchievementBadge(analytics);

        return analytics;
    }

    // ═══════════════════════════════════════════════════════
    // 2. ELIGIBILITY CHECK
    // ═══════════════════════════════════════════════════════

    public void checkEligibility(String donorId, String proposedDateStr,
                                 EligibilityCallback callback) {
        if (donorId == null || donorId.isEmpty()) {
            callback.onError("Invalid donor ID");
            return;
        }

        Date proposedDate;
        try {
            proposedDate = dateFormat.parse(proposedDateStr);
            if (proposedDate == null) {
                callback.onError("Invalid date format");
                return;
            }
        } catch (ParseException e) {
            callback.onError("Cannot parse date: " + proposedDateStr);
            return;
        }

        if (proposedDate.after(new Date())) {
            EligibilityCheckResult result = new EligibilityCheckResult();
            result.canDonate = false;
            result.hasWarning = true;
            result.warningMessage = "Cannot record a future donation date.";
            callback.onResult(result);
            return;
        }

        final Date finalProposedDate = proposedDate;

        Query query = donationsRef.orderByChild("donorId").equalTo(donorId);
        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                EligibilityCheckResult result = new EligibilityCheckResult();

                List<Date> existingDates = new ArrayList<>();
                int donationsInProposedYear = 0;

                Calendar proposedCal = Calendar.getInstance();
                proposedCal.setTime(finalProposedDate);
                int proposedYear = proposedCal.get(Calendar.YEAR);

                for (DataSnapshot ds : snapshot.getChildren()) {
                    String dateStr = ds.child("donationDate").getValue(String.class);
                    if (dateStr != null) {
                        try {
                            Date d = dateFormat.parse(dateStr);
                            if (d != null) {
                                existingDates.add(d);
                                Calendar cal = Calendar.getInstance();
                                cal.setTime(d);
                                if (cal.get(Calendar.YEAR) == proposedYear) {
                                    donationsInProposedYear++;
                                }
                            }
                        } catch (ParseException ignored) {}
                    }
                }

                if (donationsInProposedYear >= MAX_DONATIONS_PER_YEAR) {
                    result.canDonate = false;
                    result.hasWarning = true;
                    result.status = EligibilityStatus.MAX_YEARLY_REACHED;
                    result.warningMessage = "You have already donated "
                            + donationsInProposedYear + " times in " + proposedYear
                            + ".\nMaximum " + MAX_DONATIONS_PER_YEAR
                            + " donations per year is recommended for safety.";
                    callback.onResult(result);
                    return;
                }

                if (!existingDates.isEmpty()) {
                    Collections.sort(existingDates);

                    long minGapDays = Long.MAX_VALUE;
                    Date closestDate = null;

                    for (Date d : existingDates) {
                        long gapDays = Math.abs(TimeUnit.DAYS.convert(
                                finalProposedDate.getTime() - d.getTime(),
                                TimeUnit.MILLISECONDS));
                        if (gapDays < minGapDays) {
                            minGapDays = gapDays;
                            closestDate = d;
                        }
                    }

                    result.daysSinceLastDonation = (int) minGapDays;

                    if (minGapDays < MIN_DONATION_GAP_DAYS && minGapDays >= 0) {
                        int remaining = (int) (MIN_DONATION_GAP_DAYS - minGapDays);
                        result.canDonate = true;
                        result.hasWarning = true;
                        result.status = EligibilityStatus.TOO_SOON;
                        result.daysUntilEligible = remaining;
                        result.warningMessage = "⚠️ Only " + minGapDays
                                + " days since your nearest donation ("
                                + dateFormat.format(closestDate) + ").\n\n"
                                + "Medical recommendation: Wait at least "
                                + MIN_DONATION_GAP_DAYS + " days between donations.\n\n"
                                + remaining + " more days recommended.\n\n"
                                + "Record anyway?";
                    }
                }

                callback.onResult(result);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError("Database error: " + error.getMessage());
            }
        });
    }

    // ═══════════════════════════════════════════════════════
    // 3. SAFE RECORDING (atomic update)
    // ═══════════════════════════════════════════════════════

    public void recordDonationSafely(String donorId, String donationDate,
                                     String bankId, String requestId,
                                     RecordCallback callback) {
        if (donorId == null || donorId.isEmpty()) {
            callback.onError("Invalid donor ID");
            return;
        }

        String recordId = donationsRef.push().getKey();
        if (recordId == null) {
            callback.onError("Failed to generate record ID");
            return;
        }

        Map<String, Object> donationRecord = new HashMap<>();
        donationRecord.put("recordId", recordId);
        donationRecord.put("donorId", donorId);
        donationRecord.put("donationDate", donationDate);
        donationRecord.put("bankId", bankId != null ? bankId : "");
        donationRecord.put("requestId", requestId != null ? requestId : "");
        donationRecord.put("createdAt", System.currentTimeMillis());

        Map<String, Object> updates = new HashMap<>();
        updates.put("donationRecords/" + recordId, donationRecord);
        updates.put("users/" + donorId + "/lastDonationDate", donationDate);

        FirebaseDatabase.getInstance(DATABASE_URL).getReference()
                .updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    Log.d(TAG, "Donation recorded atomically: " + recordId);
                    callback.onSuccess("Donation recorded successfully!");
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to record donation: " + e.getMessage());
                    callback.onError("Failed to save: " + e.getMessage());
                });
    }

    // ═══════════════════════════════════════════════════════
    // 4. STREAK CALCULATIONS
    // ═══════════════════════════════════════════════════════

    private int calculateCurrentStreak(List<Date> sortedDates) {
        if (sortedDates.isEmpty()) return 0;

        Calendar now = Calendar.getInstance();
        int currentQuarter = getQuarterIndex(now);

        Calendar lastDonCal = Calendar.getInstance();
        lastDonCal.setTime(sortedDates.get(sortedDates.size() - 1));
        int lastDonQuarter = getQuarterIndex(lastDonCal);

        if (currentQuarter - lastDonQuarter > 1) return 0;

        Map<Integer, Boolean> quarterMap = new HashMap<>();
        for (Date d : sortedDates) {
            Calendar cal = Calendar.getInstance();
            cal.setTime(d);
            quarterMap.put(getQuarterIndex(cal), true);
        }

        int streak = 0;
        int checkQuarter = lastDonQuarter;

        while (quarterMap.containsKey(checkQuarter)) {
            streak++;
            checkQuarter--;
        }

        return streak;
    }

    private int calculateLongestStreak(List<Date> sortedDates) {
        if (sortedDates.isEmpty()) return 0;

        Map<Integer, Boolean> quarterMap = new HashMap<>();
        int minQuarter = Integer.MAX_VALUE;
        int maxQuarter = Integer.MIN_VALUE;

        for (Date d : sortedDates) {
            Calendar cal = Calendar.getInstance();
            cal.setTime(d);
            int qi = getQuarterIndex(cal);
            quarterMap.put(qi, true);
            minQuarter = Math.min(minQuarter, qi);
            maxQuarter = Math.max(maxQuarter, qi);
        }

        int longest = 0;
        int current = 0;

        for (int q = minQuarter; q <= maxQuarter; q++) {
            if (quarterMap.containsKey(q)) {
                current++;
                longest = Math.max(longest, current);
            } else {
                current = 0;
            }
        }

        return longest;
    }

    private int getQuarterIndex(Calendar cal) {
        return cal.get(Calendar.YEAR) * 4 + (cal.get(Calendar.MONTH) / 3);
    }

    // ═══════════════════════════════════════════════════════
    // 5. MONTHLY TREND
    // ═══════════════════════════════════════════════════════

    private List<MonthlyCount> calculateMonthlyTrend(List<Date> sortedDates) {
        List<MonthlyCount> trend = new ArrayList<>();

        String[] monthNames = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
                "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

        Calendar cal = Calendar.getInstance();
        int currentYear = cal.get(Calendar.YEAR);
        int currentMonth = cal.get(Calendar.MONTH);

        Map<String, Integer> countMap = new HashMap<>();
        for (Date d : sortedDates) {
            Calendar dc = Calendar.getInstance();
            dc.setTime(d);
            String key = dc.get(Calendar.YEAR) + "-" + dc.get(Calendar.MONTH);
            countMap.put(key, countMap.getOrDefault(key, 0) + 1);
        }

        for (int i = 11; i >= 0; i--) {
            int month = currentMonth - i;
            int year = currentYear;
            while (month < 0) {
                month += 12;
                year--;
            }

            String key = year + "-" + month;
            String label = monthNames[month] + " " + year;
            int count = countMap.getOrDefault(key, 0);
            trend.add(new MonthlyCount(label, count));
        }

        return trend;
    }

    // ═══════════════════════════════════════════════════════
    // 6. ACHIEVEMENT BADGES
    // ═══════════════════════════════════════════════════════

    private void assignAchievementBadge(DonorAnalytics analytics) {
        int total = analytics.totalDonations;

        if (total >= 50) {
            analytics.achievementBadge = "Legendary";
            analytics.achievementEmoji = "👑";
        } else if (total >= 25) {
            analytics.achievementBadge = "Platinum";
            analytics.achievementEmoji = "💎";
        } else if (total >= 15) {
            analytics.achievementBadge = "Gold";
            analytics.achievementEmoji = "🥇";
        } else if (total >= 10) {
            analytics.achievementBadge = "Champion";
            analytics.achievementEmoji = "🏆";
        } else if (total >= 5) {
            analytics.achievementBadge = "Regular";
            analytics.achievementEmoji = "⭐";
        } else if (total >= 3) {
            analytics.achievementBadge = "Rising";
            analytics.achievementEmoji = "🌟";
        } else if (total >= 1) {
            analytics.achievementBadge = "Beginner";
            analytics.achievementEmoji = "💪";
        } else {
            analytics.achievementBadge = "New";
            analytics.achievementEmoji = "🆕";
        }
    }

    // ═══════════════════════════════════════════════════════
    // 7. STATIC UTILITY METHODS
    // ═══════════════════════════════════════════════════════

    public static boolean isEligibleToday(String lastDonationDate) {
        if (lastDonationDate == null || lastDonationDate.isEmpty()) return true;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date lastDonation = sdf.parse(lastDonationDate);
            if (lastDonation == null) return true;
            long daysSince = TimeUnit.DAYS.convert(
                    new Date().getTime() - lastDonation.getTime(),
                    TimeUnit.MILLISECONDS);
            return daysSince >= MIN_DONATION_GAP_DAYS;
        } catch (ParseException e) {
            return true;
        }
    }

    public static int getDaysUntilEligible(String lastDonationDate) {
        if (lastDonationDate == null || lastDonationDate.isEmpty()) return 0;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date lastDonation = sdf.parse(lastDonationDate);
            if (lastDonation == null) return 0;
            long daysSince = TimeUnit.DAYS.convert(
                    new Date().getTime() - lastDonation.getTime(),
                    TimeUnit.MILLISECONDS);
            if (daysSince >= MIN_DONATION_GAP_DAYS) return 0;
            return (int) (MIN_DONATION_GAP_DAYS - daysSince);
        } catch (ParseException e) {
            return 0;
        }
    }

    public static int getEligibilityProgress(String lastDonationDate) {
        if (lastDonationDate == null || lastDonationDate.isEmpty()) return 100;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date lastDonation = sdf.parse(lastDonationDate);
            if (lastDonation == null) return 100;
            long daysSince = TimeUnit.DAYS.convert(
                    new Date().getTime() - lastDonation.getTime(),
                    TimeUnit.MILLISECONDS);
            if (daysSince >= MIN_DONATION_GAP_DAYS) return 100;
            return (int) ((daysSince * 100) / MIN_DONATION_GAP_DAYS);
        } catch (ParseException e) {
            return 100;
        }
    }
}