package com.gp3.bloodconnect;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.DonationAnalyticsHelper;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class HistoryFragment extends Fragment {

    private static final String TAG = "HistoryFragment";
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private TextView tvTotalLives;
    private TextView tvHistoryLastDonation;
    private TextView tvHistoryNextEligible;
    private TextView tvHistoryStreak;
    private RecyclerView rvDonationTimeline;
    private LinearLayout layoutEmptyState;
    private View layoutStats;

    private List<DonationRecord> donationRecords = new ArrayList<>();
    private DonationTimelineAdapter timelineAdapter;
    private DonationAnalyticsHelper analyticsHelper;

    private ValueEventListener donationListener;
    private Query donationQuery;
    private ValueEventListener statsListener;
    private Query statsQuery;
    private ValueEventListener userListener;
    private DatabaseReference userRef;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_history_fragment, container, false);

        analyticsHelper = new DonationAnalyticsHelper();

        initViews(view);
        loadDonationHistory();

        return view;
    }

    private void initViews(View view) {
        tvTotalLives = view.findViewById(R.id.tvTotalLives);
        tvHistoryLastDonation = view.findViewById(R.id.tvHistoryLastDonation);
        tvHistoryNextEligible = view.findViewById(R.id.tvHistoryNextEligible);
        tvHistoryStreak = view.findViewById(R.id.tvHistoryStreak);
        rvDonationTimeline = view.findViewById(R.id.rvDonationTimeline);
        layoutEmptyState = view.findViewById(R.id.layoutEmptyState);
        layoutStats = view.findViewById(R.id.layoutStats);

        timelineAdapter = new DonationTimelineAdapter(donationRecords);
        if (rvDonationTimeline != null) {
            rvDonationTimeline.setLayoutManager(new LinearLayoutManager(getContext()));
            rvDonationTimeline.setAdapter(timelineAdapter);
            rvDonationTimeline.setNestedScrollingEnabled(false);
        }
    }

    private void loadDonationHistory() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;

        String odId = currentUser.getUid();

        // Load eligibility directly from user's lastDonationDate
        // This avoids the bug in DonationAnalyticsHelper where future dates
        // cause negative daysSince leading to "274 days remaining"
        loadEligibilityDirectly(odId);

        // Load donation count and badge from donationRecords
        loadStatsFromRecords(odId);

        // Load donation records for timeline
        loadDonationRecords(odId);
    }

    // FIX: Calculate eligibility directly from users/{uid}/lastDonationDate
    // instead of using DonationAnalyticsHelper which has a bug with future dates
    //
    // ROOT CAUSE OF 274 DAYS BUG:
    // DonationAnalyticsHelper.computeAnalytics() does:
    //   daysSinceLastDonation = now - lastDonation (negative if future date, e.g. -184)
    //   daysUntilEligible = 90 - daysSinceLastDonation = 90 - (-184) = 274
    //
    // FIX: Calculate daysSince ourselves with a guard for negative values
    private void loadEligibilityDirectly(String odId) {
        if (userRef != null && userListener != null) {
            userRef.removeEventListener(userListener);
        }

        userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users").child(odId);

        userListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;

                String lastDonationDate = snapshot.child("lastDonationDate").getValue(String.class);

                // Last donation display
                if (tvHistoryLastDonation != null) {
                    if (lastDonationDate != null && !lastDonationDate.isEmpty()) {
                        tvHistoryLastDonation.setText(formatDateForDisplay(lastDonationDate));
                    } else {
                        tvHistoryLastDonation.setText("Never");
                    }
                }

                // Eligibility calculation
                if (tvHistoryNextEligible != null && getContext() != null) {
                    if (lastDonationDate == null || lastDonationDate.isEmpty()) {
                        // Never donated
                        tvHistoryNextEligible.setText("✓ Eligible Now!");
                        tvHistoryNextEligible.setTextColor(getResources().getColor(R.color.emerald));
                    } else {
                        try {
                            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                            Date lastDonation = sdf.parse(lastDonationDate);

                            if (lastDonation != null) {
                                long daysSince = TimeUnit.DAYS.convert(
                                        new Date().getTime() - lastDonation.getTime(),
                                        TimeUnit.MILLISECONDS);

                                // FIX: Handle future dates (negative daysSince)
                                // If lastDonationDate is in the future (device clock was wrong),
                                // treat it as if donated today (0 days ago)
                                if (daysSince < 0) {
                                    daysSince = 0;
                                }

                                if (daysSince >= 90) {
                                    tvHistoryNextEligible.setText("✓ Eligible Now!");
                                    tvHistoryNextEligible.setTextColor(getResources().getColor(R.color.emerald));
                                } else {
                                    int daysRemaining = (int) (90 - daysSince);
                                    tvHistoryNextEligible.setText("⏳ Wait " + daysRemaining + " more days");
                                    tvHistoryNextEligible.setTextColor(getResources().getColor(R.color.warning_amber));
                                }
                            } else {
                                tvHistoryNextEligible.setText("✓ Eligible Now!");
                                tvHistoryNextEligible.setTextColor(getResources().getColor(R.color.emerald));
                            }
                        } catch (ParseException e) {
                            tvHistoryNextEligible.setText("✓ Eligible Now!");
                            tvHistoryNextEligible.setTextColor(getResources().getColor(R.color.emerald));
                        }
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error loading user data: " + error.getMessage());
            }
        };

        userRef.addValueEventListener(userListener);
    }

    // Load total donations, lives saved, and badge from donationRecords
    private void loadStatsFromRecords(String odId) {
        DatabaseReference donationsRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("donationRecords");

        if (statsQuery != null && statsListener != null) {
            statsQuery.removeEventListener(statsListener);
        }

        statsQuery = donationsRef.orderByChild("donorId").equalTo(odId);

        statsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;

                int totalDonations = (int) snapshot.getChildrenCount();
                int livesSaved = totalDonations * 3;

                // Lives saved
                if (tvTotalLives != null) {
                    tvTotalLives.setText(String.valueOf(livesSaved));
                }

                // Achievement badge
                if (tvHistoryStreak != null) {
                    String badge;
                    String emoji;

                    if (totalDonations >= 50) {
                        badge = "Legendary"; emoji = "👑";
                    } else if (totalDonations >= 25) {
                        badge = "Platinum"; emoji = "💎";
                    } else if (totalDonations >= 15) {
                        badge = "Gold"; emoji = "🥇";
                    } else if (totalDonations >= 10) {
                        badge = "Champion"; emoji = "🏆";
                    } else if (totalDonations >= 5) {
                        badge = "Regular"; emoji = "⭐";
                    } else if (totalDonations >= 3) {
                        badge = "Rising"; emoji = "🌟";
                    } else if (totalDonations >= 1) {
                        badge = "Beginner"; emoji = "💪";
                    } else {
                        badge = "New"; emoji = "🆕";
                    }

                    tvHistoryStreak.setText(emoji + " " + badge);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error loading stats: " + error.getMessage());
            }
        };

        statsQuery.addValueEventListener(statsListener);
    }

    private void loadDonationRecords(String odId) {
        DatabaseReference donationsRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("donationRecords");

        if (donationQuery != null && donationListener != null) {
            donationQuery.removeEventListener(donationListener);
        }

        donationQuery = donationsRef.orderByChild("donorId").equalTo(odId);

        donationListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;

                donationRecords.clear();

                for (DataSnapshot ds : snapshot.getChildren()) {
                    DonationRecord record = new DonationRecord();
                    record.recordId = ds.child("recordId").getValue(String.class);
                    record.donationDate = ds.child("donationDate").getValue(String.class);
                    record.bankId = ds.child("bankId").getValue(String.class);
                    record.requestId = ds.child("requestId").getValue(String.class);
                    donationRecords.add(record);
                }

                Collections.sort(donationRecords, (a, b) -> {
                    if (a.donationDate == null) return 1;
                    if (b.donationDate == null) return -1;
                    return b.donationDate.compareTo(a.donationDate);
                });

                timelineAdapter.notifyDataSetChanged();

                long count = donationRecords.size();
                if (count == 0) {
                    if (layoutEmptyState != null) layoutEmptyState.setVisibility(View.VISIBLE);
                    if (rvDonationTimeline != null) rvDonationTimeline.setVisibility(View.GONE);
                } else {
                    if (layoutEmptyState != null) layoutEmptyState.setVisibility(View.GONE);
                    if (rvDonationTimeline != null) rvDonationTimeline.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error loading history: " + error.getMessage());
            }
        };

        donationQuery.addValueEventListener(donationListener);
    }

    private String formatDateForDisplay(String dateStr) {
        try {
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat outputFormat = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
            Date date = inputFormat.parse(dateStr);
            return date != null ? outputFormat.format(date) : dateStr;
        } catch (ParseException e) {
            return dateStr;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (donationQuery != null && donationListener != null) {
            donationQuery.removeEventListener(donationListener);
            donationQuery = null;
            donationListener = null;
        }

        if (statsQuery != null && statsListener != null) {
            statsQuery.removeEventListener(statsListener);
            statsQuery = null;
            statsListener = null;
        }

        if (userRef != null && userListener != null) {
            userRef.removeEventListener(userListener);
            userRef = null;
            userListener = null;
        }
    }

    static class DonationRecord {
        String recordId;
        String donationDate;
        String bankId;
        String requestId;
    }

    private class DonationTimelineAdapter
            extends RecyclerView.Adapter<DonationTimelineAdapter.TimelineViewHolder> {

        private final List<DonationRecord> records;

        DonationTimelineAdapter(List<DonationRecord> records) {
            this.records = records;
        }

        @NonNull
        @Override
        public TimelineViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_donation_timeline, parent, false);
            return new TimelineViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull TimelineViewHolder holder, int position) {
            DonationRecord record = records.get(position);

            holder.tvDate.setText(formatDateForDisplay(
                    record.donationDate != null ? record.donationDate : "Unknown"));
            holder.tvDonationNumber.setText("Donation #" + (records.size() - position));

            if (record.donationDate != null) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                    Date donDate = sdf.parse(record.donationDate);
                    if (donDate != null) {
                        long daysAgo = TimeUnit.DAYS.convert(
                                new Date().getTime() - donDate.getTime(),
                                TimeUnit.MILLISECONDS);

                        if (daysAgo < 0) {
                            holder.tvDaysAgo.setText("Today");
                        } else if (daysAgo == 0) {
                            holder.tvDaysAgo.setText("Today");
                        } else if (daysAgo == 1) {
                            holder.tvDaysAgo.setText("Yesterday");
                        } else {
                            holder.tvDaysAgo.setText(daysAgo + " days ago");
                        }
                    }
                } catch (ParseException e) {
                    holder.tvDaysAgo.setText("");
                }
            }

            if (position == records.size() - 1) {
                holder.viewTimelineBottom.setVisibility(View.INVISIBLE);
            } else {
                holder.viewTimelineBottom.setVisibility(View.VISIBLE);
            }
        }

        @Override
        public int getItemCount() {
            return records.size();
        }

        class TimelineViewHolder extends RecyclerView.ViewHolder {
            TextView tvDate, tvDonationNumber, tvDaysAgo;
            View viewTimelineBottom, viewTimelineDot;

            TimelineViewHolder(@NonNull View itemView) {
                super(itemView);
                tvDate = itemView.findViewById(R.id.tvTimelineDate);
                tvDonationNumber = itemView.findViewById(R.id.tvDonationNumber);
                tvDaysAgo = itemView.findViewById(R.id.tvDaysAgo);
                viewTimelineBottom = itemView.findViewById(R.id.viewTimelineBottom);
                viewTimelineDot = itemView.findViewById(R.id.viewTimelineDot);
            }
        }
    }
}