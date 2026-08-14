package com.gp3.bloodconnect.utils;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Database Helper - Shared utility for all teammates
 * Created by: Fatin Sadab Sinan
 *
 * Week 2: Basic CRUD operations
 * Week 3 (Fatin): Enhanced getCompatibleDonors() with proper compatibility matching,
 *                  added blood request CRUD methods
 */
public class DatabaseHelper {

    private static final String TAG = "DatabaseHelper";
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private DatabaseReference usersRef;
    private DatabaseReference requestsRef;
    private DatabaseReference banksRef;
    private DatabaseReference donationsRef;

    public DatabaseHelper() {
        FirebaseDatabase database = FirebaseDatabase.getInstance(DATABASE_URL);
        usersRef = database.getReference("users");
        requestsRef = database.getReference("bloodRequests");
        banksRef = database.getReference("bloodBanks");
        donationsRef = database.getReference("donationRecords");
    }

    // ─── Callbacks ──────────────────────────────────────────

    public interface UsersCallback {
        void onSuccess(List<Map<String, Object>> users);
        void onFailure(String error);
    }

    public interface SimpleCallback {
        void onSuccess(String message);
        void onFailure(String error);
    }

    public interface RequestCallback {
        void onSuccess(String requestId);
        void onFailure(String error);
    }

    public interface RequestListCallback {
        void onSuccess(List<Map<String, Object>> requests);
        void onFailure(String error);
    }

    // ─── Current User ───────────────────────────────────────

    public String getCurrentUserId() {
        return FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getUid() : null;
    }

    // ─── DONOR SEARCH (Week 3: Now uses compatibility) ─────

    /**
     * Week 3 (Fatin): Enhanced to use BloodCompatibility algorithm
     * Returns all available donors whose blood group is compatible
     * with the recipient's blood group (not just exact match)
     *
     * Example: recipientBloodGroup = "B+"
     * Returns donors with: B+, B-, O+, O-
     */
    public void getCompatibleDonors(String recipientBloodGroup, UsersCallback callback) {
        List<String> compatibleGroups = BloodCompatibility.getCompatibleDonorGroups(recipientBloodGroup);

        String currentUserId = getCurrentUserId();

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<Map<String, Object>> donors = new ArrayList<>();

                for (DataSnapshot ds : snapshot.getChildren()) {
                    // Skip current user
                    String odId = ds.getKey();
                    if (odId != null && odId.equals(currentUserId)) continue;

                    Boolean available = ds.child("isAvailable").getValue(Boolean.class);
                    String bloodGroup = ds.child("bloodGroup").getValue(String.class);
                    String role = ds.child("role").getValue(String.class);

                    // Must be available donor with compatible blood group
                    if (available == null || !available) continue;
                    if (role != null && !role.equalsIgnoreCase("Donor")) continue;
                    if (bloodGroup == null) continue;
                    if (!compatibleGroups.contains(bloodGroup.toUpperCase())) continue;

                    Map<String, Object> donor = new HashMap<>();
                    donor.put("userId", odId);
                    donor.put("fullName", ds.child("fullName").getValue(String.class));
                    donor.put("bloodGroup", bloodGroup);
                    donor.put("contactNumber", ds.child("contactNumber").getValue(String.class));
                    donor.put("email", ds.child("email").getValue(String.class));

                    Double lat = ds.child("latitude").getValue(Double.class);
                    Double lon = ds.child("longitude").getValue(Double.class);
                    donor.put("latitude", lat != null ? lat : 0.0);
                    donor.put("longitude", lon != null ? lon : 0.0);

                    // Week 3: Include whether this is exact or compatible match
                    boolean isExactMatch = bloodGroup.equalsIgnoreCase(recipientBloodGroup);
                    donor.put("isExactMatch", isExactMatch);
                    donor.put("matchType", isExactMatch ? "Exact Match" : "Compatible");

                    donors.add(donor);
                }

                callback.onSuccess(donors);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onFailure(error.getMessage());
            }
        });
    }

    /**
     * Week 3 (Fatin): Get compatible donors sorted by distance from a location
     * Combines compatibility matching + geospatial filtering
     */
    public void getCompatibleDonorsNearby(String recipientBloodGroup,
                                          double seekerLat, double seekerLon,
                                          double radiusKm,
                                          UsersCallback callback) {
        getCompatibleDonors(recipientBloodGroup, new UsersCallback() {
            @Override
            public void onSuccess(List<Map<String, Object>> users) {
                List<Map<String, Object>> nearbyDonors = new ArrayList<>();

                for (Map<String, Object> donor : users) {
                    double lat = donor.get("latitude") != null ? (double) donor.get("latitude") : 0.0;
                    double lon = donor.get("longitude") != null ? (double) donor.get("longitude") : 0.0;

                    if (lat == 0.0 && lon == 0.0) continue;

                    double distKm = GeoUtils.calculateDistanceKm(seekerLat, seekerLon, lat, lon);

                    if (distKm <= radiusKm) {
                        donor.put("distanceKm", distKm);
                        donor.put("distanceText", GeoUtils.formatDistance(distKm));
                        nearbyDonors.add(donor);
                    }
                }

                // Sort by distance (closest first)
                nearbyDonors.sort((a, b) -> {
                    double distA = (double) a.getOrDefault("distanceKm", 999.0);
                    double distB = (double) b.getOrDefault("distanceKm", 999.0);
                    return Double.compare(distA, distB);
                });

                callback.onSuccess(nearbyDonors);
            }

            @Override
            public void onFailure(String error) {
                callback.onFailure(error);
            }
        });
    }

    // ─── BLOOD REQUEST CRUD (Week 3 — Fatin) ───────────────

    /**
     * Week 3 (Fatin): Create a new blood request
     * Saves to bloodRequests/ node in Firebase
     */
    public void createBloodRequest(String seekerId, String seekerName,
                                   String bloodGroupNeeded, String hospitalName,
                                   String hospitalAddress, int bagsNeeded,
                                   String urgencyLevel, double latitude, double longitude,
                                   String contactNumber, String notes,
                                   RequestCallback callback) {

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
        request.put("hospitalAddress", hospitalAddress);
        request.put("bagsNeeded", bagsNeeded);
        request.put("urgencyLevel", urgencyLevel);
        request.put("latitude", latitude);
        request.put("longitude", longitude);
        request.put("contactNumber", contactNumber);
        request.put("notes", notes);
        request.put("status", "Active");
        request.put("createdAt", System.currentTimeMillis());
        request.put("fulfilledBy", "");

        requestsRef.child(requestId).setValue(request)
                .addOnSuccessListener(unused -> callback.onSuccess(requestId))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    /**
     * Week 3 (Fatin): Get all active blood requests
     */
    public void getActiveRequests(RequestListCallback callback) {
        requestsRef.orderByChild("status").equalTo("Active")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<Map<String, Object>> requests = new ArrayList<>();

                        for (DataSnapshot ds : snapshot.getChildren()) {
                            Map<String, Object> request = new HashMap<>();
                            request.put("requestId", ds.child("requestId").getValue(String.class));
                            request.put("seekerId", ds.child("seekerId").getValue(String.class));
                            request.put("seekerName", ds.child("seekerName").getValue(String.class));
                            request.put("bloodGroupNeeded", ds.child("bloodGroupNeeded").getValue(String.class));
                            request.put("hospitalName", ds.child("hospitalName").getValue(String.class));
                            request.put("hospitalAddress", ds.child("hospitalAddress").getValue(String.class));
                            request.put("urgencyLevel", ds.child("urgencyLevel").getValue(String.class));
                            request.put("contactNumber", ds.child("contactNumber").getValue(String.class));
                            request.put("notes", ds.child("notes").getValue(String.class));
                            request.put("status", ds.child("status").getValue(String.class));

                            Integer bags = ds.child("bagsNeeded").getValue(Integer.class);
                            request.put("bagsNeeded", bags != null ? bags : 1);

                            Double lat = ds.child("latitude").getValue(Double.class);
                            Double lon = ds.child("longitude").getValue(Double.class);
                            request.put("latitude", lat != null ? lat : 0.0);
                            request.put("longitude", lon != null ? lon : 0.0);

                            Long createdAt = ds.child("createdAt").getValue(Long.class);
                            request.put("createdAt", createdAt != null ? createdAt : 0L);

                            request.put("fulfilledBy", ds.child("fulfilledBy").getValue(String.class));

                            requests.add(request);
                        }

                        // Sort by createdAt descending (newest first)
                        requests.sort((a, b) -> {
                            long timeA = (long) a.getOrDefault("createdAt", 0L);
                            long timeB = (long) b.getOrDefault("createdAt", 0L);
                            return Long.compare(timeB, timeA);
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
     * Week 3 (Fatin): Get requests by a specific seeker
     */
    public void getMyRequests(String seekerId, RequestListCallback callback) {
        requestsRef.orderByChild("seekerId").equalTo(seekerId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<Map<String, Object>> requests = new ArrayList<>();

                        for (DataSnapshot ds : snapshot.getChildren()) {
                            Map<String, Object> request = new HashMap<>();
                            request.put("requestId", ds.child("requestId").getValue(String.class));
                            request.put("bloodGroupNeeded", ds.child("bloodGroupNeeded").getValue(String.class));
                            request.put("hospitalName", ds.child("hospitalName").getValue(String.class));
                            request.put("hospitalAddress", ds.child("hospitalAddress").getValue(String.class));
                            request.put("urgencyLevel", ds.child("urgencyLevel").getValue(String.class));
                            request.put("bagsNeeded", ds.child("bagsNeeded").getValue(Integer.class));
                            request.put("status", ds.child("status").getValue(String.class));
                            request.put("contactNumber", ds.child("contactNumber").getValue(String.class));
                            request.put("notes", ds.child("notes").getValue(String.class));

                            Long createdAt = ds.child("createdAt").getValue(Long.class);
                            request.put("createdAt", createdAt != null ? createdAt : 0L);

                            requests.add(request);
                        }

                        requests.sort((a, b) -> {
                            long timeA = (long) a.getOrDefault("createdAt", 0L);
                            long timeB = (long) b.getOrDefault("createdAt", 0L);
                            return Long.compare(timeB, timeA);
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
     * Week 3 (Fatin): Update request status (Active → Fulfilled / Cancelled)
     */
    public void updateRequestStatus(String requestId, String newStatus,
                                    String fulfilledByDonorId,
                                    SimpleCallback callback) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", newStatus);
        if (fulfilledByDonorId != null && !fulfilledByDonorId.isEmpty()) {
            updates.put("fulfilledBy", fulfilledByDonorId);
        }

        requestsRef.child(requestId).updateChildren(updates)
                .addOnSuccessListener(unused -> callback.onSuccess("Request " + newStatus))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    /**
     * Week 3 (Fatin): Delete a blood request
     */
    public void deleteRequest(String requestId, SimpleCallback callback) {
        requestsRef.child(requestId).removeValue()
                .addOnSuccessListener(unused -> callback.onSuccess("Request deleted"))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    // ─── EXISTING METHODS (unchanged) ───────────────────────

    public void updateAvailability(String odId, boolean isAvailable, SimpleCallback callback) {
        usersRef.child(odId).child("isAvailable").setValue(isAvailable)
                .addOnSuccessListener(unused -> callback.onSuccess("Updated"))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }

    public void updateUserLocation(String odId, double lat, double lng, SimpleCallback callback) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("latitude", lat);
        updates.put("longitude", lng);
        usersRef.child(odId).updateChildren(updates)
                .addOnSuccessListener(unused -> callback.onSuccess("Location updated"))
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }
}