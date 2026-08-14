package com.gp3.bloodconnect.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

/**
 * DatabaseMigration - Adds missing fields to existing users
 * Run once to update old users who don't have lastDonationDate
 */
public class DatabaseMigration {

    private static final String TAG = "DatabaseMigration";
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";
    private static final String PREF_NAME = "blood_connect_prefs";
    private static final String KEY_MIGRATION_DONE = "migration_v1_done";

    /**
     * Call this from MainActivity.onCreate()
     * It will only run once
     */
    public static void runMigration(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);

        // Check if migration already done
        if (prefs.getBoolean(KEY_MIGRATION_DONE, false)) {
            Log.d(TAG, "Migration already completed. Skipping.");
            return;
        }

        Log.d(TAG, "Running database migration...");

        DatabaseReference usersRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users");

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int updatedCount = 0;

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String odId = userSnap.getKey();
                    if (odId == null) continue;

                    // Add lastDonationDate if missing
                    if (!userSnap.hasChild("lastDonationDate")) {
                        usersRef.child(odId).child("lastDonationDate").setValue("");
                        updatedCount++;
                        Log.d(TAG, "Added lastDonationDate to user: " + odId);
                    }

                    // Add role if missing
                    if (!userSnap.hasChild("role")) {
                        usersRef.child(odId).child("role").setValue("Donor");
                        Log.d(TAG, "Added role to user: " + odId);
                    }

                    // Add isAvailable if missing
                    if (!userSnap.hasChild("isAvailable")) {
                        usersRef.child(odId).child("isAvailable").setValue(true);
                        Log.d(TAG, "Added isAvailable to user: " + odId);
                    }

                    // Add latitude if missing
                    if (!userSnap.hasChild("latitude")) {
                        usersRef.child(odId).child("latitude").setValue(0.0);
                        Log.d(TAG, "Added latitude to user: " + odId);
                    }

                    // Add longitude if missing
                    if (!userSnap.hasChild("longitude")) {
                        usersRef.child(odId).child("longitude").setValue(0.0);
                        Log.d(TAG, "Added longitude to user: " + odId);
                    }
                }

                Log.d(TAG, "Migration complete! Updated " + updatedCount + " users.");

                // Mark migration as done
                prefs.edit().putBoolean(KEY_MIGRATION_DONE, true).apply();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Migration failed: " + error.getMessage());
            }
        });
    }
}