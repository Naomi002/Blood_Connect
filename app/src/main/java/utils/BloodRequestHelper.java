package com.gp3.bloodconnect.utils;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BloodRequestHelper - Complete CRUD for blood requests
 * Created by: Fatin Sadab Sinan (Week 3)
 *
 * Firebase schema: bloodRequests/{requestId}/
 *   requestId, seekerId, seekerName, bloodGroupNeeded,
 *   hospitalName, hospitalAddress, bagsNeeded,
 *   urgencyLevel (Critical/Urgent/Normal),
 *   latitude, longitude, status (Active/Fulfilled/Cancelled),
 *   contactNumber, notes, createdAt, fulfilledBy
 *
 * Usage by Nabila (RequestFragment):
 *   BloodRequestHelper helper = new BloodRequestHelper();
 *   helper.createRequest(...);
 *   helper.getActiveRequests(...);
 *
 * Usage by Shafa (MapFragment):
 *   helper.getActiveRequestsNearby(lat, lon, radius, callback);
 */
public class BloodRequestHelper {

    private static final String TAG = "BloodRequestHelper";
    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private final DatabaseReference requestsRef;
    private final DatabaseReference usersRef;

    public BloodRequestHelper() {
        FirebaseDatabase database = FirebaseDatabase.getInstance(DATABASE_URL);
        requestsRef = database.getReference("bloodRequests");
        usersRef = database.getReference("users");
    }

    // ─── Callbacks ──────────────────────────────────────────

    public interface CreateCallback {
        void onSuccess(String requestId);
        void onFailure(String error);
    }

    public interface RequestListCallback {
        void onSuccess(List<BloodRequest> requests);
        void onFailure(String error);
    }

    public interface SimpleCallback {
        void onSuccess(String message);
        void onFailure(String error);
    }

    // ─── Data Model ─────────────────────────────────────────

    public static class BloodRequest {
        public String requestId;
        public String seekerId;
        public String seekerName;
        public String bloodGroupNeeded;
        public String hospitalName;
        public String hospitalAddress;
        public int bagsNeeded;
        public String urgencyLevel;     // "Critical", "Urgent", "Normal"
        public double latitude;
        public double longitude;
        public String status;           // "Active", "Fulfilled", "Cancelled"
        public String contactNumber;
        public String notes;
        public long createdAt;
        public String fulfilledBy;

        // Calculated field (not stored in DB)
        public double distanceKm;

        public BloodRequest() {}

        /**
         * Returns time ago string (e.g., "5 mins ago", "2 hours ago")
         */
        public String getTimeAgo() {
            long now = System.currentTimeMillis();
            long diff = now - createdAt;

            long seconds = diff / 1000;
            long minutes = seconds / 60;
            long hours = minutes / 60;
            long days = hours / 24;

            if (days > 0) return days + (days == 1 ? " day ago" : " days ago");
            if (hours > 0) return hours + (hours == 1 ? " hour ago" : " hours ago");
            if (minutes > 0) return minutes + (minutes == 1 ? " min ago" : " mins ago");
            return "Just now";
        }

        /**
         * Returns urgency sort priority (Critical=0, Urgent=1, Normal=2)
         */
        public int getUrgencyPriority() {
            if ("Critical".equalsIgnoreCase(urgencyLevel)) return 0;
            if ("Urgent".equalsIgnoreCase(urgencyLevel)) return 1;
            return 2;
        }
    }

    // ─── CREATE ─────────────────────────────────────────────

    /**
     * Create a new blood request
     * Automatically fills seekerId and seekerName from current user
     */
    public void createRequest(String bloodGroupNeeded, String hospitalName,
                              String hospitalAddress, int bagsNeeded,
                              String urgencyLevel, double latitude, double longitude,
                              String contactNumber, String notes,
                              CreateCallback callback) {

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            callback.onFailure("User not logged in");
            return;
        }

        String seekerId = currentUser.getUid();

        // Get seeker's name from profile
        usersRef.child(seekerId).child("fullName")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String seekerName = snapshot.getValue(String.class);
                        if (seekerName == null) seekerName = "Unknown";

                        String requestId = requestsRef.push().getKey();
                        if (requestId == null) {
                            callback.onFailure("Failed to generate request ID");
                            return;
                        }

                        Map<String, Object> request = new HashMap<>();
                        request.put("requestId", requestId);
                        request.put("seekerId", seekerId);
                        request.put("seekerName", seekerName);
                        request.put("bloodGroupNeeded", bloodGroupNeeded);
                        request.put("hospitalName", hospitalName);
                        request.put("hospitalAddress", hospitalAddress != null ? hospitalAddress : "");
                        request.put("bagsNeeded", bagsNeeded);
                        request.put("urgencyLevel", urgencyLevel);
                        request.put("latitude", latitude);
                        request.put("longitude", longitude);
                        request.put("contactNumber", contactNumber != null ? contactNumber : "");
                        request.put("notes", notes != null ? notes : "");
                        request.put("status", "Active");
                        request.put("createdAt", System.currentTimeMillis());
                        request.put("fulfilledBy", "");

                        requestsRef.child(requestId).setValue(request)
                                .addOnSuccessListener(unused -> {
                                    Log.d(TAG, "Request created: " + requestId);
                                    callback.onSuccess(requestId);
                                })
                                .addOnFailureListener(e -> {
                                    Log.e(TAG, "Failed to create request: " + e.getMessage());
                                    callback.onFailure(e.getMessage());
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onFailure(error.getMessage());
                    }
                });
    }

    // ─── READ ───────────────────────────────────────────────

    /**
     * Get all active blood requests (sorted by urgency then time)
     * Used by Nabila in RequestFragment
     */
    public void getActiveRequests(RequestListCallback callback) {
        requestsRef.orderByChild("status").equalTo("Active")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<BloodRequest> requests = parseRequests(snapshot);

                        // Sort: Critical first, then Urgent, then Normal
                        // Within same urgency, newest first
                        requests.sort((a, b) -> {
                            int urgencyCompare = Integer.compare(a.getUrgencyPriority(), b.getUrgencyPriority());
                            if (urgencyCompare != 0) return urgencyCompare;
                            return Long.compare(b.createdAt, a.createdAt);
                        });

                        callback.onSuccess(requests);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onFailure(error.getMessage());
                    }
                });
    }

    /**
     * Get active requests near a location (sorted by distance)
     * Used by Shafa in MapFragment
     */
    public void getActiveRequestsNearby(double userLat, double userLon,
                                        double radiusKm,
                                        RequestListCallback callback) {
        getActiveRequests(new RequestListCallback() {
            @Override
            public void onSuccess(List<BloodRequest> requests) {
                List<BloodRequest> nearbyRequests = new ArrayList<>();

                for (BloodRequest req : requests) {
                    if (req.latitude == 0.0 && req.longitude == 0.0) continue;

                    double dist = GeoUtils.calculateDistanceKm(
                            userLat, userLon, req.latitude, req.longitude);

                    if (dist <= radiusKm) {
                        req.distanceKm = dist;
                        nearbyRequests.add(req);
                    }
                }

                // Sort by distance
                nearbyRequests.sort((a, b) -> Double.compare(a.distanceKm, b.distanceKm));

                callback.onSuccess(nearbyRequests);
            }

            @Override
            public void onFailure(String error) {
                callback.onFailure(error);
            }
        });
    }

    /**
     * Get requests created by the current user
     */
    public void getMyRequests(RequestListCallback callback) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            callback.onFailure("Not logged in");
            return;
        }

        requestsRef.orderByChild("seekerId").equalTo(currentUser.getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<BloodRequest> requests = parseRequests(snapshot);

                        // Sort newest first
                        requests.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));

                        callback.onSuccess(requests);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onFailure(error.getMessage());
                    }
                });
    }

    // ─── UPDATE ─────────────────────────────────────────────

    /**
     * Mark a request as Fulfilled
     */
    public void fulfillRequest(String requestId, String donorId, SimpleCallback callback) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "Fulfilled");
        updates.put("fulfilledBy", donorId != null ? donorId : "");

        requestsRef.child(requestId).updateChildren(updates)
                .addOnSuccessListener(unused -> callback.onSuccess("Request marked as fulfilled"))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    /**
     * Cancel a request
     */
    public void cancelRequest(String requestId, SimpleCallback callback) {
        requestsRef.child(requestId).child("status").setValue("Cancelled")
                .addOnSuccessListener(unused -> callback.onSuccess("Request cancelled"))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    // ─── DELETE ─────────────────────────────────────────────

    /**
     * Permanently delete a request
     */
    public void deleteRequest(String requestId, SimpleCallback callback) {
        requestsRef.child(requestId).removeValue()
                .addOnSuccessListener(unused -> callback.onSuccess("Request deleted"))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    // ─── HELPER: Parse DataSnapshot → List<BloodRequest> ───

    private List<BloodRequest> parseRequests(DataSnapshot snapshot) {
        List<BloodRequest> requests = new ArrayList<>();

        for (DataSnapshot ds : snapshot.getChildren()) {
            BloodRequest req = new BloodRequest();
            req.requestId = ds.child("requestId").getValue(String.class);
            req.seekerId = ds.child("seekerId").getValue(String.class);
            req.seekerName = ds.child("seekerName").getValue(String.class);
            req.bloodGroupNeeded = ds.child("bloodGroupNeeded").getValue(String.class);
            req.hospitalName = ds.child("hospitalName").getValue(String.class);
            req.hospitalAddress = ds.child("hospitalAddress").getValue(String.class);
            req.urgencyLevel = ds.child("urgencyLevel").getValue(String.class);
            req.contactNumber = ds.child("contactNumber").getValue(String.class);
            req.notes = ds.child("notes").getValue(String.class);
            req.status = ds.child("status").getValue(String.class);
            req.fulfilledBy = ds.child("fulfilledBy").getValue(String.class);

            Integer bags = ds.child("bagsNeeded").getValue(Integer.class);
            req.bagsNeeded = bags != null ? bags : 1;

            Double lat = ds.child("latitude").getValue(Double.class);
            Double lon = ds.child("longitude").getValue(Double.class);
            req.latitude = lat != null ? lat : 0.0;
            req.longitude = lon != null ? lon : 0.0;

            Long createdAt = ds.child("createdAt").getValue(Long.class);
            req.createdAt = createdAt != null ? createdAt : 0L;

            if (req.requestId != null) {
                requests.add(req);
            }
        }

        return requests;
    }
}