package com.gp3.bloodconnect.utils;

import android.location.Location;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * GeoUtils - Geospatial calculations for BloodConnect
 * Created by Shafa (Week 1 & 2) - Distance calculations and donor sorting
 */
public class GeoUtils {

    private static final double EARTH_RADIUS_KM = 6371.0;

    /**
     * Calculate distance between two GPS coordinates using the Haversine formula
     * Returns distance in kilometers
     */
    public static double calculateDistanceKm(double lat1, double lon1, double lat2, double lon2) {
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
     * Shows meters if < 1 km, otherwise km with 1 decimal
     */
    public static String formatDistance(double distanceKm) {
        if (distanceKm < 1.0) {
            int meters = (int) (distanceKm * 1000);
            return meters + " m away";
        } else {
            return String.format("%.1f km away", distanceKm);
        }
    }

    /**
     * Check if a location is within a given radius (in km)
     */
    public static boolean isWithinRadius(double userLat, double userLon,
                                         double targetLat, double targetLon,
                                         double radiusKm) {
        double distance = calculateDistanceKm(userLat, userLon, targetLat, targetLon);
        return distance <= radiusKm;
    }

    /**
     * Data class representing a nearby donor with distance info
     */
    public static class NearbyDonor {
        public String userId;
        public String fullName;
        public String bloodGroup;
        public String contactNumber;
        public double latitude;
        public double longitude;
        public double distanceKm;
        public boolean isAvailable;
        public String lastDonationDate;

        public NearbyDonor() {}
    }

    /**
     * Data class representing a blood bank / camp
     */
    public static class NearbyBloodBank {
        public String bankId;
        public String name;
        public String address;
        public String phone;
        public double latitude;
        public double longitude;
        public double distanceKm;
        public String operatingHours;

        public NearbyBloodBank() {}
    }

    /**
     * Sort a list of nearby donors by distance (closest first)
     */
    public static void sortDonorsByDistance(List<NearbyDonor> donors) {
        Collections.sort(donors, (d1, d2) -> Double.compare(d1.distanceKm, d2.distanceKm));
    }

    /**
     * Sort a list of blood banks by distance (closest first)
     */
    public static void sortBloodBanksByDistance(List<NearbyBloodBank> banks) {
        Collections.sort(banks, (b1, b2) -> Double.compare(b1.distanceKm, b2.distanceKm));
    }

    /**
     * Filter donors within a radius and calculate distances
     */
    public static List<NearbyDonor> filterDonorsWithinRadius(
            List<NearbyDonor> allDonors,
            double userLat, double userLon,
            double radiusKm) {

        List<NearbyDonor> nearby = new ArrayList<>();

        for (NearbyDonor donor : allDonors) {
            if (donor.latitude == 0.0 && donor.longitude == 0.0) continue;

            double dist = calculateDistanceKm(userLat, userLon, donor.latitude, donor.longitude);
            if (dist <= radiusKm) {
                donor.distanceKm = dist;
                nearby.add(donor);
            }
        }

        sortDonorsByDistance(nearby);
        return nearby;
    }
}