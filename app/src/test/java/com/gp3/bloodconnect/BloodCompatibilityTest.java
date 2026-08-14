package com.gp3.bloodconnect;

import com.gp3.bloodconnect.utils.BloodCompatibility;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

/**
 * Unit Tests — BloodCompatibility Algorithm
 * Week 5: Data flow verification (Sinan)
 *
 * Validates that the compatibility map is medically correct:
 *   - O- is universal donor (can donate to all 8 groups)
 *   - AB+ is universal recipient (can receive from all 8 groups)
 *   - Each blood group only accepts its valid donors
 */
public class BloodCompatibilityTest {

    // ─────────────────────────────────────────────
    // 1. Universal Donor: O-
    // ─────────────────────────────────────────────

    @Test
    public void oNeg_canDonateToAllEightGroups() {
        String[] allGroups = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        for (String recipient : allGroups) {
            assertTrue(
                "O- should be compatible with " + recipient,
                BloodCompatibility.isCompatible("O-", recipient)
            );
        }
    }

    @Test
    public void oNeg_canDonateToCount_isEight() {
        List<String> canDonateTo = BloodCompatibility.getCanDonateTo("O-");
        assertEquals("O- should donate to exactly 8 groups", 8, canDonateTo.size());
    }

    // ─────────────────────────────────────────────
    // 2. Universal Recipient: AB+
    // ─────────────────────────────────────────────

    @Test
    public void abPos_canReceiveFromAllEightGroups() {
        String[] allGroups = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        for (String donor : allGroups) {
            assertTrue(
                "AB+ should accept " + donor,
                BloodCompatibility.isCompatible(donor, "AB+")
            );
        }
    }

    @Test
    public void abPos_compatibleDonorCount_isEight() {
        List<String> donors = BloodCompatibility.getCompatibleDonorGroups("AB+");
        assertEquals("AB+ should accept exactly 8 donor groups", 8, donors.size());
    }

    // ─────────────────────────────────────────────
    // 3. A+ compatibility
    // ─────────────────────────────────────────────

    @Test
    public void aPos_acceptsValidDonors() {
        assertTrue(BloodCompatibility.isCompatible("A+", "A+"));
        assertTrue(BloodCompatibility.isCompatible("A-", "A+"));
        assertTrue(BloodCompatibility.isCompatible("O+", "A+"));
        assertTrue(BloodCompatibility.isCompatible("O-", "A+"));
    }

    @Test
    public void aPos_rejectsInvalidDonors() {
        assertFalse(BloodCompatibility.isCompatible("B+", "A+"));
        assertFalse(BloodCompatibility.isCompatible("B-", "A+"));
        assertFalse(BloodCompatibility.isCompatible("AB+", "A+"));
        assertFalse(BloodCompatibility.isCompatible("AB-", "A+"));
    }

    @Test
    public void aPos_compatibleDonorCount_isFour() {
        assertEquals(4, BloodCompatibility.getCompatibleDonorGroups("A+").size());
    }

    // ─────────────────────────────────────────────
    // 4. A- compatibility
    // ─────────────────────────────────────────────

    @Test
    public void aNeg_acceptsOnlyANegAndONeg() {
        assertTrue(BloodCompatibility.isCompatible("A-", "A-"));
        assertTrue(BloodCompatibility.isCompatible("O-", "A-"));
    }

    @Test
    public void aNeg_rejectsPositiveGroups() {
        assertFalse(BloodCompatibility.isCompatible("A+", "A-"));
        assertFalse(BloodCompatibility.isCompatible("O+", "A-"));
        assertFalse(BloodCompatibility.isCompatible("B+", "A-"));
        assertFalse(BloodCompatibility.isCompatible("AB+", "A-"));
    }

    @Test
    public void aNeg_compatibleDonorCount_isTwo() {
        assertEquals(2, BloodCompatibility.getCompatibleDonorGroups("A-").size());
    }

    // ─────────────────────────────────────────────
    // 5. B+ compatibility
    // ─────────────────────────────────────────────

    @Test
    public void bPos_acceptsValidDonors() {
        assertTrue(BloodCompatibility.isCompatible("B+", "B+"));
        assertTrue(BloodCompatibility.isCompatible("B-", "B+"));
        assertTrue(BloodCompatibility.isCompatible("O+", "B+"));
        assertTrue(BloodCompatibility.isCompatible("O-", "B+"));
    }

    @Test
    public void bPos_rejectsAGroups() {
        assertFalse(BloodCompatibility.isCompatible("A+", "B+"));
        assertFalse(BloodCompatibility.isCompatible("A-", "B+"));
        assertFalse(BloodCompatibility.isCompatible("AB+", "B+"));
    }

    // ─────────────────────────────────────────────
    // 6. B- compatibility
    // ─────────────────────────────────────────────

    @Test
    public void bNeg_acceptsOnlyBNegAndONeg() {
        assertTrue(BloodCompatibility.isCompatible("B-", "B-"));
        assertTrue(BloodCompatibility.isCompatible("O-", "B-"));
        assertFalse(BloodCompatibility.isCompatible("B+", "B-"));
        assertFalse(BloodCompatibility.isCompatible("O+", "B-"));
    }

    @Test
    public void bNeg_compatibleDonorCount_isTwo() {
        assertEquals(2, BloodCompatibility.getCompatibleDonorGroups("B-").size());
    }

    // ─────────────────────────────────────────────
    // 7. AB- compatibility
    // ─────────────────────────────────────────────

    @Test
    public void abNeg_acceptsNegativeGroupsOnly() {
        assertTrue(BloodCompatibility.isCompatible("AB-", "AB-"));
        assertTrue(BloodCompatibility.isCompatible("A-", "AB-"));
        assertTrue(BloodCompatibility.isCompatible("B-", "AB-"));
        assertTrue(BloodCompatibility.isCompatible("O-", "AB-"));
    }

    @Test
    public void abNeg_rejectsPositiveGroups() {
        assertFalse(BloodCompatibility.isCompatible("AB+", "AB-"));
        assertFalse(BloodCompatibility.isCompatible("A+", "AB-"));
        assertFalse(BloodCompatibility.isCompatible("B+", "AB-"));
        assertFalse(BloodCompatibility.isCompatible("O+", "AB-"));
    }

    @Test
    public void abNeg_compatibleDonorCount_isFour() {
        assertEquals(4, BloodCompatibility.getCompatibleDonorGroups("AB-").size());
    }

    // ─────────────────────────────────────────────
    // 8. O+ compatibility
    // ─────────────────────────────────────────────

    @Test
    public void oPos_acceptsOPosAndONegOnly() {
        assertTrue(BloodCompatibility.isCompatible("O+", "O+"));
        assertTrue(BloodCompatibility.isCompatible("O-", "O+"));
        assertFalse(BloodCompatibility.isCompatible("A+", "O+"));
        assertFalse(BloodCompatibility.isCompatible("B+", "O+"));
        assertFalse(BloodCompatibility.isCompatible("AB+", "O+"));
    }

    @Test
    public void oPos_compatibleDonorCount_isTwo() {
        assertEquals(2, BloodCompatibility.getCompatibleDonorGroups("O+").size());
    }

    // ─────────────────────────────────────────────
    // 9. O- (most restricted recipient)
    // ─────────────────────────────────────────────

    @Test
    public void oNeg_asRecipient_onlyAcceptsONeg() {
        assertTrue(BloodCompatibility.isCompatible("O-", "O-"));
        assertFalse(BloodCompatibility.isCompatible("O+", "O-"));
        assertFalse(BloodCompatibility.isCompatible("A+", "O-"));
        assertFalse(BloodCompatibility.isCompatible("A-", "O-"));
        assertFalse(BloodCompatibility.isCompatible("B+", "O-"));
        assertFalse(BloodCompatibility.isCompatible("AB+", "O-"));
    }

    @Test
    public void oNeg_asRecipient_compatibleDonorCount_isOne() {
        assertEquals(1, BloodCompatibility.getCompatibleDonorGroups("O-").size());
    }

    // ─────────────────────────────────────────────
    // 10. Validation helpers
    // ─────────────────────────────────────────────

    @Test
    public void isValidBloodGroup_returnsTrue_forAllEight() {
        String[] valid = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        for (String group : valid) {
            assertTrue("Should be valid: " + group, BloodCompatibility.isValidBloodGroup(group));
        }
    }

    @Test
    public void isValidBloodGroup_returnsFalse_forInvalid() {
        assertFalse(BloodCompatibility.isValidBloodGroup("C+"));
        assertFalse(BloodCompatibility.isValidBloodGroup(""));
        assertFalse(BloodCompatibility.isValidBloodGroup("X"));
    }

    @Test
    public void getAllBloodGroups_returnsEightGroups() {
        assertEquals(8, BloodCompatibility.getAllBloodGroups().size());
    }

    // ─────────────────────────────────────────────
    // 11. Symmetry sanity check
    // ─────────────────────────────────────────────

    @Test
    public void compatibilityIsNotSymmetric_aPosAndBPos() {
        // A+ cannot donate to B+ and B+ cannot donate to A+
        assertFalse(BloodCompatibility.isCompatible("A+", "B+"));
        assertFalse(BloodCompatibility.isCompatible("B+", "A+"));
    }

    @Test
    public void oNeg_isUniversalDonor_butMostRestrictedRecipient() {
        // O- can donate to everyone, but can only receive from O-
        assertEquals(8, BloodCompatibility.getCanDonateTo("O-").size());
        assertEquals(1, BloodCompatibility.getCompatibleDonorGroups("O-").size());
    }
}
