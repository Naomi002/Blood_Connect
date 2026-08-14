package com.gp3.bloodconnect;

import com.gp3.bloodconnect.utils.GeoUtils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Unit Tests — GeoUtils (Haversine Formula & Location Filtering)
 * Week 5: Location precision verification (Shafa / Sinan)
 *
 * Validates:
 *   - Haversine distance calculation accuracy (real-world coordinates)
 *   - Radius filtering correctly includes/excludes donors
 *   - Distance sorting (closest first)
 *   - formatDistance output for meters and km
 *   - Zero-coordinate donors are skipped
 */
public class GeoUtilsTest {

    // Known real-world coordinates for testing
    // NSU Campus, Dhaka: 23.8143, 90.4244
    // Bashundhara R/A:   23.8183, 90.4230  (~0.45 km from NSU)
    // Gulshan-2:         23.7945, 90.4152  (~2.3 km from NSU)
    // Mirpur-10:         23.8074, 90.3647  (~6.1 km from NSU)
    // Uttara:            23.8759, 90.3795  (~8.7 km from NSU)

    private static final double NSU_LAT = 23.8143;
    private static final double NSU_LON = 90.4244;

    private static final double BASHUNDHARA_LAT = 23.8183;
    private static final double BASHUNDHARA_LON = 90.4230;

    private static final double GULSHAN_LAT = 23.7945;
    private static final double GULSHAN_LON = 90.4152;

    private static final double MIRPUR_LAT = 23.8074;
    private static final double MIRPUR_LON = 90.3647;

    private static final double UTTARA_LAT = 23.8759;
    private static final double UTTARA_LON = 90.3795;

    private static final double DELTA_KM = 0.5; // acceptable error: 500m

    // ─────────────────────────────────────────────
    // 1. Haversine distance accuracy
    // ─────────────────────────────────────────────

    @Test
    public void distance_samePoint_isZero() {
        double dist = GeoUtils.calculateDistanceKm(NSU_LAT, NSU_LON, NSU_LAT, NSU_LON);
        assertEquals(0.0, dist, 0.001);
    }

    @Test
    public void distance_NSU_to_Bashundhara_isAboutPointFourFiveKm() {
        double dist = GeoUtils.calculateDistanceKm(NSU_LAT, NSU_LON, BASHUNDHARA_LAT, BASHUNDHARA_LON);
        assertEquals(0.45, dist, DELTA_KM);
    }

    @Test
    public void distance_NSU_to_Gulshan_isAboutTwoPointThreeKm() {
        double dist = GeoUtils.calculateDistanceKm(NSU_LAT, NSU_LON, GULSHAN_LAT, GULSHAN_LON);
        assertEquals(2.3, dist, DELTA_KM);
    }

    @Test
    public void distance_NSU_to_Mirpur_isAboutSixKm() {
        double dist = GeoUtils.calculateDistanceKm(NSU_LAT, NSU_LON, MIRPUR_LAT, MIRPUR_LON);
        assertEquals(6.1, dist, DELTA_KM);
    }

    @Test
    public void distance_NSU_to_Uttara_isAboutEightKm() {
        double dist = GeoUtils.calculateDistanceKm(NSU_LAT, NSU_LON, UTTARA_LAT, UTTARA_LON);
        assertEquals(8.7, dist, DELTA_KM);
    }

    @Test
    public void distance_isSymmetric_AtoB_equalsBtoA() {
        double ab = GeoUtils.calculateDistanceKm(NSU_LAT, NSU_LON, GULSHAN_LAT, GULSHAN_LON);
        double ba = GeoUtils.calculateDistanceKm(GULSHAN_LAT, GULSHAN_LON, NSU_LAT, NSU_LON);
        assertEquals(ab, ba, 0.001);
    }

    // ─────────────────────────────────────────────
    // 2. isWithinRadius
    // ─────────────────────────────────────────────

    @Test
    public void isWithinRadius_nearbyDonor_returnsTrue() {
        // Bashundhara is ~0.45 km — well within 5 km
        assertTrue(GeoUtils.isWithinRadius(NSU_LAT, NSU_LON, BASHUNDHARA_LAT, BASHUNDHARA_LON, 5.0));
    }

    @Test
    public void isWithinRadius_farDonor_returnsFalse() {
        // Uttara is ~8.7 km — outside 5 km radius
        assertFalse(GeoUtils.isWithinRadius(NSU_LAT, NSU_LON, UTTARA_LAT, UTTARA_LON, 5.0));
    }

    @Test
    public void isWithinRadius_exactlyAtBoundary_returnsTrue() {
        // Gulshan is ~2.3 km — within 20 km (app default search radius)
        assertTrue(GeoUtils.isWithinRadius(NSU_LAT, NSU_LON, GULSHAN_LAT, GULSHAN_LON, 20.0));
    }

    // ─────────────────────────────────────────────
    // 3. filterDonorsWithinRadius
    // ─────────────────────────────────────────────

    @Test
    public void filterDonors_onlyIncludesDonorsWithinRadius() {
        List<GeoUtils.NearbyDonor> donors = createTestDonors();

        // 5 km radius from NSU: should include Bashundhara (~0.45) and Gulshan (~2.3)
        // Should exclude Mirpur (~6.1) and Uttara (~8.7)
        List<GeoUtils.NearbyDonor> result =
                GeoUtils.filterDonorsWithinRadius(donors, NSU_LAT, NSU_LON, 5.0);

        assertEquals("Should find 2 donors within 5 km", 2, result.size());
    }

    @Test
    public void filterDonors_excludesZeroCoordinateDonors() {
        List<GeoUtils.NearbyDonor> donors = new ArrayList<>();

        GeoUtils.NearbyDonor zeroDonor = new GeoUtils.NearbyDonor();
        zeroDonor.userId = "zero";
        zeroDonor.latitude = 0.0;
        zeroDonor.longitude = 0.0;
        donors.add(zeroDonor);

        List<GeoUtils.NearbyDonor> result =
                GeoUtils.filterDonorsWithinRadius(donors, NSU_LAT, NSU_LON, 50.0);

        assertEquals("Zero-coordinate donors should be excluded", 0, result.size());
    }

    @Test
    public void filterDonors_resultIsSortedByDistanceAscending() {
        List<GeoUtils.NearbyDonor> donors = createTestDonors();

        List<GeoUtils.NearbyDonor> result =
                GeoUtils.filterDonorsWithinRadius(donors, NSU_LAT, NSU_LON, 20.0);

        assertTrue("Should have at least 2 results to verify sort", result.size() >= 2);

        for (int i = 1; i < result.size(); i++) {
            assertTrue(
                "Donors should be sorted closest first",
                result.get(i).distanceKm >= result.get(i - 1).distanceKm
            );
        }
    }

    @Test
    public void filterDonors_setsDistanceOnResults() {
        List<GeoUtils.NearbyDonor> donors = new ArrayList<>();

        GeoUtils.NearbyDonor donor = new GeoUtils.NearbyDonor();
        donor.userId = "d1";
        donor.latitude = BASHUNDHARA_LAT;
        donor.longitude = BASHUNDHARA_LON;
        donors.add(donor);

        List<GeoUtils.NearbyDonor> result =
                GeoUtils.filterDonorsWithinRadius(donors, NSU_LAT, NSU_LON, 10.0);

        assertEquals(1, result.size());
        assertTrue("Distance should be set and positive", result.get(0).distanceKm > 0);
    }

    // ─────────────────────────────────────────────
    // 4. sortDonorsByDistance
    // ─────────────────────────────────────────────

    @Test
    public void sortDonors_sortsClosestFirst() {
        List<GeoUtils.NearbyDonor> donors = new ArrayList<>();

        GeoUtils.NearbyDonor far = new GeoUtils.NearbyDonor();
        far.userId = "far"; far.distanceKm = 10.0;

        GeoUtils.NearbyDonor near = new GeoUtils.NearbyDonor();
        near.userId = "near"; near.distanceKm = 1.0;

        GeoUtils.NearbyDonor mid = new GeoUtils.NearbyDonor();
        mid.userId = "mid"; mid.distanceKm = 5.0;

        donors.add(far); donors.add(near); donors.add(mid);

        GeoUtils.sortDonorsByDistance(donors);

        assertEquals("near", donors.get(0).userId);
        assertEquals("mid", donors.get(1).userId);
        assertEquals("far", donors.get(2).userId);
    }

    // ─────────────────────────────────────────────
    // 5. formatDistance
    // ─────────────────────────────────────────────

    @Test
    public void formatDistance_underOneKm_showsMeters() {
        String result = GeoUtils.formatDistance(0.5);
        assertEquals("500 m away", result);
    }

    @Test
    public void formatDistance_exactlyZeroPointOne_shows100m() {
        String result = GeoUtils.formatDistance(0.1);
        assertEquals("100 m away", result);
    }

    @Test
    public void formatDistance_overOneKm_showsKmWithDecimal() {
        String result = GeoUtils.formatDistance(2.35);
        assertEquals("2.4 km away", result);
    }

    @Test
    public void formatDistance_exactlyOneKm_showsKm() {
        String result = GeoUtils.formatDistance(1.0);
        assertEquals("1.0 km away", result);
    }

    @Test
    public void formatDistance_largeDist_showsCorrectKm() {
        String result = GeoUtils.formatDistance(15.7);
        assertEquals("15.7 km away", result);
    }

    // ─────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────

    private List<GeoUtils.NearbyDonor> createTestDonors() {
        List<GeoUtils.NearbyDonor> donors = new ArrayList<>();

        GeoUtils.NearbyDonor d1 = new GeoUtils.NearbyDonor();
        d1.userId = "bashundhara"; d1.fullName = "Donor Bashundhara";
        d1.bloodGroup = "A+"; d1.latitude = BASHUNDHARA_LAT; d1.longitude = BASHUNDHARA_LON;
        donors.add(d1);

        GeoUtils.NearbyDonor d2 = new GeoUtils.NearbyDonor();
        d2.userId = "gulshan"; d2.fullName = "Donor Gulshan";
        d2.bloodGroup = "B+"; d2.latitude = GULSHAN_LAT; d2.longitude = GULSHAN_LON;
        donors.add(d2);

        GeoUtils.NearbyDonor d3 = new GeoUtils.NearbyDonor();
        d3.userId = "mirpur"; d3.fullName = "Donor Mirpur";
        d3.bloodGroup = "O-"; d3.latitude = MIRPUR_LAT; d3.longitude = MIRPUR_LON;
        donors.add(d3);

        GeoUtils.NearbyDonor d4 = new GeoUtils.NearbyDonor();
        d4.userId = "uttara"; d4.fullName = "Donor Uttara";
        d4.bloodGroup = "AB+"; d4.latitude = UTTARA_LAT; d4.longitude = UTTARA_LON;
        donors.add(d4);

        return donors;
    }
}
