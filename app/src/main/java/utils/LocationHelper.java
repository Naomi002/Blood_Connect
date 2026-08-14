package com.gp3.bloodconnect.utils;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/**
 * LocationHelper - Utility class for handling location operations
 * Created by Shafa (Week 1)
 * Week 5 (Shafa): Added GPS accuracy precision check — only accepts fixes
 *                  within ACCURACY_THRESHOLD_METERS; falls back gracefully.
 * Handles location permissions, getting current/last known location
 */
public class LocationHelper {

    private static final String TAG = "LocationHelper";
    public static final int LOCATION_PERMISSION_REQUEST_CODE = 1001;

    /**
     * Week 5 — GPS accuracy threshold.
     * Fixes with accuracy worse than this are flagged as imprecise.
     * 100 m is sufficient for the 20 km donor search radius.
     */
    public static final float ACCURACY_THRESHOLD_METERS = 100.0f;

    /** Accuracy level returned by getAccuracyLevel() */
    public enum AccuracyLevel {
        HIGH,    // <= 20 m  — GPS lock
        MEDIUM,  // <= 100 m — acceptable for search
        LOW      // >  100 m — imprecise, user should be warned
    }

    /**
     * Week 5 — Classify a raw accuracy value (metres) into HIGH / MEDIUM / LOW.
     * Mirrors the three tiers shown in the map UI.
     */
    public static AccuracyLevel getAccuracyLevel(float accuracyMeters) {
        if (accuracyMeters <= 20f)  return AccuracyLevel.HIGH;
        if (accuracyMeters <= 100f) return AccuracyLevel.MEDIUM;
        return AccuracyLevel.LOW;
    }

    /**
     * Week 5 — Returns true when the fix is precise enough for donor search.
     * Accepts HIGH and MEDIUM; rejects LOW (> 100 m).
     */
    public static boolean isPreciseEnough(float accuracyMeters) {
        return accuracyMeters <= ACCURACY_THRESHOLD_METERS;
    }

    /**
     * Week 5 — Human-readable accuracy summary for the map status bar.
     * Example: "GPS: ±45 m (Good)" or "GPS: ±250 m (Low — move outdoors)"
     */
    public static String formatAccuracySummary(float accuracyMeters) {
        AccuracyLevel level = getAccuracyLevel(accuracyMeters);
        int rounded = Math.round(accuracyMeters);
        switch (level) {
            case HIGH:   return "GPS: ±" + rounded + " m (Excellent)";
            case MEDIUM: return "GPS: ±" + rounded + " m (Good)";
            default:     return "GPS: ±" + rounded + " m (Low — move outdoors)";
        }
    }

    private final Context context;
    private final FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;

    /**
     * Interface for receiving location results
     */
    public interface LocationResultListener {
        void onLocationReceived(double latitude, double longitude);
        void onLocationError(String error);
    }

    /**
     * Constructor
     */
    public LocationHelper(Context context) {
        this.context = context;
        this.fusedLocationClient = LocationServices.getFusedLocationProviderClient(context);
    }

    /**
     * Check if location permissions are granted
     */
    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Request location permissions from the user
     */
    public void requestLocationPermission(Activity activity) {
        ActivityCompat.requestPermissions(activity,
                new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                },
                LOCATION_PERMISSION_REQUEST_CODE);
    }

    /**
     * Get the last known location (fast, may be null)
     * This is the method used by MapActivity and FindDonorActivity
     */
    public void getLastKnownLocation(LocationResultListener listener) {
        if (!hasLocationPermission()) {
            listener.onLocationError("Location permission not granted");
            return;
        }

        try {
            fusedLocationClient.getLastLocation()
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            float accuracy = location.getAccuracy();
                            Log.d(TAG, "Last known location: " + location.getLatitude()
                                    + ", " + location.getLongitude()
                                    + " | " + formatAccuracySummary(accuracy));

                            if (!isPreciseEnough(accuracy)) {
                                Log.w(TAG, "Low-accuracy fix (" + accuracy
                                        + " m) — requesting fresh location for better precision");
                                requestFreshLocation(listener);
                            } else {
                                listener.onLocationReceived(location.getLatitude(), location.getLongitude());
                            }
                        } else {
                            Log.d(TAG, "Last location is null, requesting fresh location...");
                            requestFreshLocation(listener);
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Failed to get last location: " + e.getMessage());
                        requestFreshLocation(listener);
                    });
        } catch (SecurityException e) {
            listener.onLocationError("Security exception: " + e.getMessage());
        }
    }

    /**
     * Get the current location (same as getLastKnownLocation but tries fresh if null)
     * Alternative method name for compatibility
     */
    public void getCurrentLocation(LocationResultListener listener) {
        getLastKnownLocation(listener);
    }

    /**
     * Request a fresh location update
     */
    private void requestFreshLocation(LocationResultListener listener) {
        if (!hasLocationPermission()) {
            listener.onLocationError("Location permission not granted");
            return;
        }

        LocationRequest locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 5000)
                .setMinUpdateIntervalMillis(2000)
                .setMaxUpdates(1)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location location = locationResult.getLastLocation();
                if (location != null) {
                    Log.d(TAG, "Fresh location: " + location.getLatitude()
                            + ", " + location.getLongitude()
                            + " | " + formatAccuracySummary(location.getAccuracy()));
                    listener.onLocationReceived(location.getLatitude(), location.getLongitude());
                } else {
                    listener.onLocationError("Could not get location");
                }
                stopLocationUpdates();
            }
        };

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest,
                    locationCallback, Looper.getMainLooper());
        } catch (SecurityException e) {
            listener.onLocationError("Security exception: " + e.getMessage());
        }
    }

    /**
     * Start continuous location updates
     */
    public void startLocationUpdates(LocationResultListener listener) {
        if (!hasLocationPermission()) {
            listener.onLocationError("Location permission not granted");
            return;
        }

        LocationRequest locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 10000)
                .setMinUpdateIntervalMillis(5000)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location location = locationResult.getLastLocation();
                if (location != null) {
                    listener.onLocationReceived(location.getLatitude(), location.getLongitude());
                }
            }
        };

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest,
                    locationCallback, Looper.getMainLooper());
        } catch (SecurityException e) {
            listener.onLocationError("Security exception: " + e.getMessage());
        }
    }

    /**
     * Stop receiving location updates
     */
    public void stopLocationUpdates() {
        if (locationCallback != null && fusedLocationClient != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
            locationCallback = null;
            Log.d(TAG, "Location updates stopped");
        }
    }

    /**
     * Calculate distance between two coordinates in kilometers using Haversine formula
     */
    public static double calculateDistanceKm(double lat1, double lon1, double lat2, double lon2) {
        final double EARTH_RADIUS_KM = 6371.0;

        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return EARTH_RADIUS_KM * c;
    }

    /**
     * Format distance for display
     */
    public static String formatDistance(double distanceKm) {
        if (distanceKm < 1.0) {
            int meters = (int) (distanceKm * 1000);
            return meters + " m away";
        } else {
            return String.format("%.1f km away", distanceKm);
        }
    }
}