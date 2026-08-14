package com.gp3.bloodconnect.utils;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Donation Helper - Records donations & enforces 90-day gap
 * Created by: Fatin Sadab Sinan
 */
public class DonationHelper {

    private static final int MINIMUM_GAP_DAYS = 90;
    private static final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private DatabaseReference usersRef;
    private DatabaseReference donationsRef;

    public DonationHelper() {
        FirebaseDatabase database = FirebaseDatabase.getInstance(DATABASE_URL);
        usersRef = database.getReference("users");
        donationsRef = database.getReference("donationRecords");
    }

    public interface EligibilityCallback {
        void onResult(boolean isEligible, String message, int daysRemaining);
    }

    public interface DonationCallback {
        void onSuccess(String message);
        void onFailure(String error);
    }

    public void checkEligibility(String odId, EligibilityCallback callback) {
        usersRef.child(odId).child("lastDonationDate")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String lastDate = snapshot.getValue(String.class);

                        if (lastDate == null || lastDate.isEmpty()) {
                            callback.onResult(true, "Eligible! No previous donation.", 0);
                            return;
                        }

                        try {
                            Date lastDonation = dateFormat.parse(lastDate);
                            long diffMillis = new Date().getTime() - lastDonation.getTime();
                            long daysSince = TimeUnit.DAYS.convert(diffMillis, TimeUnit.MILLISECONDS);

                            if (daysSince >= MINIMUM_GAP_DAYS) {
                                callback.onResult(true, "Eligible! Last donation: " + daysSince + " days ago.", 0);
                            } else {
                                int remaining = (int) (MINIMUM_GAP_DAYS - daysSince);
                                callback.onResult(false, "Wait " + remaining + " more days.", remaining);
                            }
                        } catch (ParseException e) {
                            callback.onResult(true, "Eligible.", 0);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onResult(false, "Error: " + error.getMessage(), -1);
                    }
                });
    }

    public void recordDonation(String odId, String requestId, String bankId, DonationCallback callback) {
        checkEligibility(odId, (isEligible, message, daysRemaining) -> {
            if (!isEligible) {
                callback.onFailure("Cannot donate: " + message);
                return;
            }

            String recordId = donationsRef.push().getKey();
            String todayDate = dateFormat.format(new Date());

            Map<String, Object> record = new HashMap<>();
            record.put("recordId", recordId);
            record.put("donorId", odId);
            record.put("requestId", requestId != null ? requestId : "");
            record.put("bankId", bankId != null ? bankId : "");
            record.put("donationDate", todayDate);

            donationsRef.child(recordId).setValue(record)
                    .addOnSuccessListener(unused -> {
                        usersRef.child(odId).child("lastDonationDate").setValue(todayDate);
                        usersRef.child(odId).child("isAvailable").setValue(false);
                        callback.onSuccess("Donation recorded: " + todayDate);
                    })
                    .addOnFailureListener(e -> callback.onFailure("Failed: " + e.getMessage()));
        });
    }

    public static String getTodayDate() {
        return dateFormat.format(new Date());
    }
}