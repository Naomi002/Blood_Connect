package com.gp3.bloodconnect;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.DonationAnalyticsHelper;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class ProfileFragment extends Fragment {

    private static final String TAG = "ProfileFragment";
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private TextView tvName, tvBlood, tvEmail, tvPhone, tvProfileRole, tvProfileStatus;
    private TextView tvLastDonationProfile, tvEligibilityProfile, tvDonationCount;
    private Button btnLogout, btnSwitchRole, btnRecordDonation;
    private SwitchCompat switchAvailable;
    private View availabilityCard, cardDonationInfo;

    private FirebaseAuth mAuth;
    private DatabaseReference usersRef;

    private DonationAnalyticsHelper analyticsHelper;

    private String currentRole = "Donor";
    private String currentUserId = "";
    private boolean isLoadingData = false;

    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_profile_fragment, container, false);

        try {
            mAuth = FirebaseAuth.getInstance();
            usersRef = FirebaseDatabase.getInstance(DATABASE_URL).getReference("users");
            analyticsHelper = new DonationAnalyticsHelper();

            initViews(view);
            setupClickListeners(view);
            loadUserData();

        } catch (Exception e) {
            Log.e(TAG, "Error initializing ProfileFragment: " + e.getMessage());
        }

        return view;
    }

    private void initViews(View view) {
        tvName = view.findViewById(R.id.tvProfileName);
        tvBlood = view.findViewById(R.id.tvProfileBlood);
        tvEmail = view.findViewById(R.id.tvProfileEmail);
        tvPhone = view.findViewById(R.id.tvProfilePhone);
        tvProfileRole = view.findViewById(R.id.tvProfileRole);
        tvProfileStatus = view.findViewById(R.id.tvProfileStatus);
        tvLastDonationProfile = view.findViewById(R.id.tvLastDonationProfile);
        tvEligibilityProfile = view.findViewById(R.id.tvEligibilityProfile);
        tvDonationCount = view.findViewById(R.id.tvDonationCount);
        btnLogout = view.findViewById(R.id.btnLogout);
        btnSwitchRole = view.findViewById(R.id.btnSwitchRole);
        btnRecordDonation = view.findViewById(R.id.btnRecordDonation);
        switchAvailable = view.findViewById(R.id.switchAvailable);
        availabilityCard = view.findViewById(R.id.cardAvailability);
        cardDonationInfo = view.findViewById(R.id.cardDonationInfo);
    }

    private void setupClickListeners(View root) {
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> {
                mAuth.signOut();
                Toast.makeText(getActivity(), "Logged out", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(getActivity(), LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                if (getActivity() != null) getActivity().finish();
            });
        }

        if (btnSwitchRole != null) {
            btnSwitchRole.setOnClickListener(v -> showRoleSwitchDialog());
        }

        if (btnRecordDonation != null) {
            btnRecordDonation.setOnClickListener(v -> showRecordDonationDialog());
        }

        // About screen — tag lookup on the inflated root view
        View aboutBtn = root.findViewWithTag("btnAbout");
        if (aboutBtn != null) {
            aboutBtn.setOnClickListener(v ->
                    startActivity(new Intent(getActivity(), AboutActivity.class)));
        }

        if (switchAvailable != null) {
            switchAvailable.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isLoadingData || currentUserId.isEmpty()) return;
                updateAvailability(isChecked);
            });
        }
    }

    private void loadUserData() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        currentUserId = currentUser.getUid();
        isLoadingData = true;

        usersRef.child(currentUserId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    if (!snapshot.exists() || !isAdded()) return;

                    String fullName = snapshot.child("fullName").getValue(String.class);
                    String bloodGroup = snapshot.child("bloodGroup").getValue(String.class);
                    String email = snapshot.child("email").getValue(String.class);
                    String phone = snapshot.child("contactNumber").getValue(String.class);
                    String role = snapshot.child("role").getValue(String.class);
                    Boolean isAvailable = snapshot.child("isAvailable").getValue(Boolean.class);

                    currentRole = role != null ? role : "Donor";

                    if (tvName != null) tvName.setText(fullName != null ? fullName : "User");
                    if (tvBlood != null) tvBlood.setText(bloodGroup != null ? bloodGroup : "N/A");
                    if (tvEmail != null) tvEmail.setText(email != null ? email : "N/A");
                    if (tvPhone != null) tvPhone.setText(phone != null ? phone : "N/A");
                    if (tvProfileRole != null) tvProfileRole.setText(currentRole);

                    loadEligibilityFromLastDonationDate();
                    updateUIForRole(currentRole, isAvailable);

                } catch (Exception e) {
                    Log.e(TAG, "Error loading user data: " + e.getMessage());
                } finally {
                    isLoadingData = false;
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                isLoadingData = false;
                Log.e(TAG, "Database error: " + error.getMessage());
            }
        });
    }

    // FIX: Direct eligibility calculation from lastDonationDate field
    // This is simpler and more reliable than using analyticsHelper
    // which queries donationRecords and can have timing issues
    private void loadEligibilityFromLastDonationDate() {
        usersRef.child(currentUserId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;

                String lastDonationDate = snapshot.child("lastDonationDate").getValue(String.class);

                // Last donation display
                if (tvLastDonationProfile != null) {
                    if (lastDonationDate != null && !lastDonationDate.isEmpty()) {
                        tvLastDonationProfile.setText(formatDateForDisplay(lastDonationDate));
                    } else {
                        tvLastDonationProfile.setText("None");
                    }
                }

                // Eligibility calculation
                if (tvEligibilityProfile != null && getContext() != null) {
                    if (lastDonationDate == null || lastDonationDate.isEmpty()) {
                        // Never donated before
                        tvEligibilityProfile.setText("✓ Eligible to donate");
                        tvEligibilityProfile.setTextColor(getResources().getColor(R.color.emerald));
                    } else {
                        try {
                            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                            Date lastDonation = sdf.parse(lastDonationDate);

                            if (lastDonation != null) {
                                long daysSince = TimeUnit.DAYS.convert(
                                        new Date().getTime() - lastDonation.getTime(),
                                        TimeUnit.MILLISECONDS);

                                if (daysSince >= 90) {
                                    // 90+ days since last donation
                                    tvEligibilityProfile.setText("✓ Eligible to donate");
                                    tvEligibilityProfile.setTextColor(getResources().getColor(R.color.emerald));
                                } else {
                                    // Less than 90 days
                                    int daysRemaining = (int) (90 - daysSince);
                                    tvEligibilityProfile.setText("⏳ Wait " + daysRemaining + " more days");
                                    tvEligibilityProfile.setTextColor(getResources().getColor(R.color.warning_amber));
                                }
                            } else {
                                tvEligibilityProfile.setText("✓ Eligible to donate");
                                tvEligibilityProfile.setTextColor(getResources().getColor(R.color.emerald));
                            }
                        } catch (ParseException e) {
                            tvEligibilityProfile.setText("✓ Eligible to donate");
                            tvEligibilityProfile.setTextColor(getResources().getColor(R.color.emerald));
                        }
                    }
                }

                // Donation count from donationRecords
                loadDonationCount();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error loading eligibility: " + error.getMessage());
            }
        });
    }

    private void loadDonationCount() {
        DatabaseReference donationsRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("donationRecords");

        donationsRef.orderByChild("donorId").equalTo(currentUserId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!isAdded()) return;

                        int count = (int) snapshot.getChildrenCount();
                        if (tvDonationCount != null) {
                            tvDonationCount.setText(count + " donations recorded");
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Error loading count: " + error.getMessage());
                    }
                });
    }

    private void updateUIForRole(String role, Boolean isAvailable) {
        if (getContext() == null) return;

        if (role.equals("Donor")) {
            if (availabilityCard != null) availabilityCard.setVisibility(View.VISIBLE);
            if (cardDonationInfo != null) cardDonationInfo.setVisibility(View.VISIBLE);
            if (switchAvailable != null) {
                switchAvailable.setChecked(isAvailable != null && isAvailable);
            }
            if (tvProfileStatus != null) {
                boolean available = isAvailable != null && isAvailable;
                tvProfileStatus.setText(available ? "Active" : "Inactive");
                tvProfileStatus.setTextColor(available ?
                        getResources().getColor(R.color.emerald) :
                        getResources().getColor(R.color.unavailable));
            }
            if (btnSwitchRole != null) btnSwitchRole.setText("Switch to Seeker");
        } else {
            if (availabilityCard != null) availabilityCard.setVisibility(View.GONE);
            if (cardDonationInfo != null) cardDonationInfo.setVisibility(View.GONE);
            if (tvProfileStatus != null) {
                tvProfileStatus.setText("Seeker");
                tvProfileStatus.setTextColor(getResources().getColor(R.color.info_blue));
            }
            if (btnSwitchRole != null) btnSwitchRole.setText("Switch to Donor");
        }
    }

    private void updateAvailability(boolean isAvailable) {
        usersRef.child(currentUserId).child("isAvailable").setValue(isAvailable)
                .addOnSuccessListener(unused -> {
                    if (tvProfileStatus != null && getContext() != null) {
                        tvProfileStatus.setText(isAvailable ? "Active" : "Inactive");
                        tvProfileStatus.setTextColor(isAvailable ?
                                getResources().getColor(R.color.emerald) :
                                getResources().getColor(R.color.unavailable));
                    }
                    if (getActivity() != null) {
                        Toast.makeText(getActivity(),
                                isAvailable ? "You are now available" : "You are now unavailable",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to update: " + e.getMessage());
                });
    }

    private void showRoleSwitchDialog() {
        if (getContext() == null) return;

        String newRole = currentRole.equals("Donor") ? "Seeker" : "Donor";
        String message = currentRole.equals("Donor") ?
                "Switch to Seeker mode?\n\nYou won't appear in donor listings."
                : "Switch to Donor mode?\n\nYou'll appear when others need blood.";

        new AlertDialog.Builder(requireContext())
                .setTitle("Switch Role")
                .setMessage(message)
                .setPositiveButton("Switch to " + newRole, (dialog, which) -> switchRole(newRole))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void switchRole(String newRole) {
        if (currentUserId.isEmpty()) return;

        usersRef.child(currentUserId).child("role").setValue(newRole)
                .addOnSuccessListener(unused -> {
                    if (newRole.equals("Seeker")) {
                        usersRef.child(currentUserId).child("isAvailable").setValue(false);
                    }
                    currentRole = newRole;
                    if (getActivity() != null) {
                        Toast.makeText(getActivity(),
                                "You are now a " + newRole + "!",
                                Toast.LENGTH_SHORT).show();
                    }
                    loadUserData();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to switch role: " + e.getMessage());
                });
    }

    private void showRecordDonationDialog() {
        if (getContext() == null) return;

        String[] options = {
                "I donated today",
                "I donated on a different date",
                "Cancel"
        };

        new AlertDialog.Builder(requireContext())
                .setTitle("Record Blood Donation")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        checkEligibilityAndRecord(dateFormat.format(new Date()));
                    } else if (which == 1) {
                        showDatePicker();
                    }
                })
                .show();
    }

    private void showDatePicker() {
        if (getContext() == null) return;

        Calendar calendar = Calendar.getInstance();

        DatePickerDialog datePickerDialog = new DatePickerDialog(
                requireContext(),
                (view, year, month, dayOfMonth) -> {
                    Calendar selectedDate = Calendar.getInstance();
                    selectedDate.set(year, month, dayOfMonth);

                    if (selectedDate.getTime().after(new Date())) {
                        Toast.makeText(getActivity(),
                                "Cannot select a future date!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    String dateStr = dateFormat.format(selectedDate.getTime());
                    checkEligibilityAndRecord(dateStr);
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        );

        datePickerDialog.getDatePicker().setMaxDate(System.currentTimeMillis());

        Calendar minDate = Calendar.getInstance();
        minDate.add(Calendar.YEAR, -2);
        datePickerDialog.getDatePicker().setMinDate(minDate.getTimeInMillis());

        datePickerDialog.show();
    }

    private void checkEligibilityAndRecord(String donationDate) {
        analyticsHelper.checkEligibility(currentUserId, donationDate,
                new DonationAnalyticsHelper.EligibilityCallback() {
                    @Override
                    public void onResult(DonationAnalyticsHelper.EligibilityCheckResult result) {
                        if (!isAdded()) return;

                        if (!result.canDonate) {
                            new AlertDialog.Builder(requireContext())
                                    .setTitle("Cannot Record")
                                    .setMessage(result.warningMessage)
                                    .setPositiveButton("OK", null)
                                    .show();
                        } else if (result.hasWarning) {
                            new AlertDialog.Builder(requireContext())
                                    .setTitle("Warning")
                                    .setMessage(result.warningMessage)
                                    .setPositiveButton("Record Anyway", (d, w) ->
                                            recordDonationSafely(donationDate))
                                    .setNegativeButton("Cancel", null)
                                    .show();
                        } else {
                            recordDonationSafely(donationDate);
                        }
                    }

                    @Override
                    public void onError(String error) {
                        if (!isAdded()) return;
                        recordDonationSafely(donationDate);
                    }
                });
    }

    private void recordDonationSafely(String donationDate) {
        if (currentUserId.isEmpty()) {
            Toast.makeText(getActivity(), "Error: User not found", Toast.LENGTH_SHORT).show();
            return;
        }

        if (btnRecordDonation != null) {
            btnRecordDonation.setEnabled(false);
            btnRecordDonation.setText("Saving...");
        }

        analyticsHelper.recordDonationSafely(currentUserId, donationDate, "", "",
                new DonationAnalyticsHelper.RecordCallback() {
                    @Override
                    public void onSuccess(String message) {
                        if (!isAdded()) return;
                        resetRecordButton();
                        Toast.makeText(getActivity(),
                                "✓ Donation recorded: " + formatDateForDisplay(donationDate),
                                Toast.LENGTH_SHORT).show();
                        loadUserData();
                    }

                    @Override
                    public void onError(String error) {
                        if (!isAdded()) return;
                        resetRecordButton();
                        Toast.makeText(getActivity(),
                                "Failed: " + error,
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void resetRecordButton() {
        if (btnRecordDonation != null) {
            btnRecordDonation.setEnabled(true);
            btnRecordDonation.setText("Record Donation");
        }
    }

    private String formatDateForDisplay(String dateStr) {
        try {
            SimpleDateFormat inputFormat =
                    new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat outputFormat =
                    new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
            Date date = inputFormat.parse(dateStr);
            return date != null ? outputFormat.format(date) : dateStr;
        } catch (ParseException e) {
            return dateStr;
        }
    }
}