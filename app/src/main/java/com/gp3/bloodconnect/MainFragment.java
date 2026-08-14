package com.gp3.bloodconnect;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.UIAnimationHelper;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class MainFragment extends Fragment {

    private static final String TAG = "MainFragment";
    private FirebaseAuth mAuth;
    private DatabaseReference usersRef;
    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_dash_fragment, container, false);

        mAuth = FirebaseAuth.getInstance();
        usersRef = FirebaseDatabase.getInstance(DATABASE_URL).getReference("users");

        setupButtons(view);
        loadDashboardData(view);
        runEntryAnimations(view);

        return view;
    }

    private void setupButtons(View view) {
        Button btnFindDonor = view.findViewById(R.id.btnFindDonor);
        Button btnNearbyCamps = view.findViewById(R.id.btnNearbyCamps);

        if (btnFindDonor != null) {
            btnFindDonor.setOnClickListener(v ->
                    startActivity(new Intent(getActivity(), FindDonorActivity.class)));
        }

        if (btnNearbyCamps != null) {
            btnNearbyCamps.setOnClickListener(v -> {
                Intent intent = new Intent(getActivity(), MapActivity.class);
                intent.putExtra("mode", "camps");
                startActivity(intent);
            });
        }

        CardView cardLastDonation = view.findViewById(R.id.cardLastDonation);
        if (cardLastDonation != null) {
            cardLastDonation.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    BottomNavigationView bottomNav =
                            getActivity().findViewById(R.id.bottomNavigation);
                    if (bottomNav != null) {
                        bottomNav.setSelectedItemId(R.id.nav_history);
                    }
                }
            });
        }
    }

    private void runEntryAnimations(View view) {
        CardView cardEligibility = view.findViewById(R.id.cardEligibility);
        LinearLayout statsContainer = view.findViewById(R.id.statsContainer);
        CardView cardLastDonation = view.findViewById(R.id.cardLastDonation);
        LinearLayout actionsContainer = view.findViewById(R.id.actionsContainer);

        if (cardEligibility != null) UIAnimationHelper.fadeInUp(cardEligibility, 100);
        if (statsContainer != null) UIAnimationHelper.fadeInUp(statsContainer, 250);
        if (cardLastDonation != null) UIAnimationHelper.fadeInUp(cardLastDonation, 400);
        if (actionsContainer != null) UIAnimationHelper.fadeInUp(actionsContainer, 550);

        View statusDot = view.findViewById(R.id.statusDot);
        if (statusDot != null) UIAnimationHelper.startPulse(statusDot);

        ImageView ivHero = view.findViewById(R.id.ivHeroIcon);
        if (ivHero != null) UIAnimationHelper.startFloat(ivHero);
    }

    private void loadDashboardData(View view) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String odId = currentUser.getUid();

        usersRef.child(odId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || !isAdded()) return;

                String bloodGroup = snapshot.child("bloodGroup").getValue(String.class);
                String fullName = snapshot.child("fullName").getValue(String.class);
                String lastDonationDate = snapshot.child("lastDonationDate").getValue(String.class);
                String role = snapshot.child("role").getValue(String.class);
                Boolean isAvailable = snapshot.child("isAvailable").getValue(Boolean.class);

                // Greeting
                TextView tvGreeting = view.findViewById(R.id.tvGreeting);
                if (tvGreeting != null && fullName != null) {
                    String firstName = fullName.split(" ")[0];
                    tvGreeting.setText("Hello, " + firstName + " 👋");
                }

                // Blood type
                TextView tvBloodType = view.findViewById(R.id.tvBloodType);
                if (tvBloodType != null && bloodGroup != null) {
                    tvBloodType.setText(bloodGroup);
                }

                // Role badge
                TextView tvRoleBadge = view.findViewById(R.id.tvRoleBadge);
                if (tvRoleBadge != null && role != null) {
                    tvRoleBadge.setText(role.equals("Donor") ? "Active Donor" : "Blood Seeker");
                }

                // Status dot color
                View statusDot = view.findViewById(R.id.statusDot);
                if (statusDot != null) {
                    statusDot.setVisibility(View.VISIBLE);
                    if (isAvailable != null && isAvailable) {
                        statusDot.setBackgroundResource(R.drawable.dot_pulse_green);
                    } else {
                        statusDot.setBackgroundResource(R.drawable.dot_pulse_red);
                    }
                }

                // FIX: Eligibility calculation directly from lastDonationDate
                updateEligibilityStatus(view, lastDonationDate);

                // Last donation text
                TextView tvLastDonation = view.findViewById(R.id.tvLastDonationDash);
                if (tvLastDonation != null) {
                    if (lastDonationDate != null && !lastDonationDate.isEmpty()) {
                        tvLastDonation.setText("Last donated: "
                                + formatDateShort(lastDonationDate));
                    } else {
                        tvLastDonation.setText("No donations yet · Tap to view");
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error: " + error.getMessage());
            }
        });

        // Donation count with animated counter
        DatabaseReference donationsRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("donationRecords");

        donationsRef.orderByChild("donorId").equalTo(odId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!isAdded()) return;
                        int count = (int) snapshot.getChildrenCount();
                        TextView tvLivesSaved = view.findViewById(R.id.tvLivesSaved);
                        if (tvLivesSaved != null) {
                            UIAnimationHelper.animateCountUp(tvLivesSaved, 0, count, 1000);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });

        // Nearby donor count
        loadNearbyDonorCount(view, odId);
    }

    // FIX: Simplified eligibility calculation
    // Uses lastDonationDate string directly instead of analytics helper
    // This avoids any issues with donation record timestamps
    private void updateEligibilityStatus(View view, String lastDonationDate) {
        TextView tvEligibility = view.findViewById(R.id.tvEligibility);
        TextView tvEligibilityDetail = view.findViewById(R.id.tvEligibilityDetail);
        CircularProgressIndicator progress = view.findViewById(R.id.progressEligibility);
        ImageView ivIcon = view.findViewById(R.id.ivEligibilityIcon);

        if (tvEligibility == null || !isAdded()) return;

        // Case 1: Never donated
        if (lastDonationDate == null || lastDonationDate.isEmpty()) {
            setEligibleUI(tvEligibility, tvEligibilityDetail, progress, ivIcon,
                    "Eligible Now", "You can donate blood today", 100);
            return;
        }

        // Case 2: Has a last donation date - calculate days since
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date lastDonation = sdf.parse(lastDonationDate);
            if (lastDonation == null) {
                setEligibleUI(tvEligibility, tvEligibilityDetail, progress, ivIcon,
                        "Eligible Now", "You can donate blood today", 100);
                return;
            }

            long daysSince = TimeUnit.DAYS.convert(
                    new Date().getTime() - lastDonation.getTime(),
                    TimeUnit.MILLISECONDS);

            // FIX: Handle negative daysSince (future date in lastDonationDate)
            if (daysSince < 0) {
                // lastDonationDate is in the future somehow - treat as just donated
                daysSince = 0;
            }

            if (daysSince >= 90) {
                // Case 2a: 90+ days since last donation - eligible
                setEligibleUI(tvEligibility, tvEligibilityDetail, progress, ivIcon,
                        "Eligible Now", daysSince + " days since last donation", 100);
            } else {
                // Case 2b: Less than 90 days - not yet eligible
                int remaining = (int) (90 - daysSince);
                int progressVal = (int) ((daysSince / 90.0) * 100);

                tvEligibility.setText(remaining + " Days Left");
                tvEligibility.setTextColor(
                        getResources().getColor(R.color.warning_amber));

                if (tvEligibilityDetail != null) {
                    tvEligibilityDetail.setText(
                            "⏳ Wait " + remaining + " more days");
                }
                if (progress != null) {
                    progress.setProgress(progressVal);
                    progress.setIndicatorColor(new int[]{
                            getResources().getColor(R.color.warning_amber)});
                }
                if (ivIcon != null) {
                    ivIcon.setColorFilter(
                            getResources().getColor(R.color.warning_amber));
                }
            }
        } catch (ParseException e) {
            setEligibleUI(tvEligibility, tvEligibilityDetail, progress, ivIcon,
                    "Eligible Now", "You can donate blood today", 100);
        }
    }

    private void setEligibleUI(TextView tvEligibility, TextView tvDetail,
                               CircularProgressIndicator progress,
                               ImageView ivIcon,
                               String title, String detail, int progressVal) {
        if (!isAdded()) return;

        tvEligibility.setText(title);
        tvEligibility.setTextColor(getResources().getColor(R.color.emerald));

        if (tvDetail != null) tvDetail.setText(detail);

        if (progress != null) {
            progress.setProgress(progressVal);
            progress.setIndicatorColor(new int[]{
                    getResources().getColor(R.color.emerald)});
        }

        if (ivIcon != null) {
            ivIcon.setColorFilter(getResources().getColor(R.color.emerald));
        }
    }

    private void loadNearbyDonorCount(View view, String currentUserId) {
        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                int count = 0;
                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String uid = userSnap.getKey();
                    if (uid != null && uid.equals(currentUserId)) continue;

                    Boolean isAvailable = userSnap.child("isAvailable").getValue(Boolean.class);
                    String role = userSnap.child("role").getValue(String.class);

                    if (isAvailable != null && isAvailable && "Donor".equals(role)) {
                        count++;
                    }
                }

                TextView tvNearby = view.findViewById(R.id.tvNearbyCount);
                if (tvNearby != null) {
                    UIAnimationHelper.animateCountUp(tvNearby, 0, count, 1200);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private String formatDateShort(String dateStr) {
        try {
            SimpleDateFormat in =
                    new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat out =
                    new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
            Date date = in.parse(dateStr);
            return date != null ? out.format(date) : dateStr;
        } catch (ParseException e) {
            return dateStr;
        }
    }
}