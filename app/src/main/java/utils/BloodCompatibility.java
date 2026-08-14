package com.gp3.bloodconnect.utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Blood Group Compatibility Algorithm
 * Created by: Fatin Sadab Sinan
 *
 * Medical Rules:
 * - O- is universal donor (can donate to everyone)
 * - AB+ is universal recipient (can receive from everyone)
 */
public class BloodCompatibility {

    private static final Map<String, List<String>> compatibilityMap = new HashMap<>();

    static {
        // AB+ can receive from ALL (Universal Recipient)
        List<String> abPos = new ArrayList<>();
        abPos.add("AB+"); abPos.add("AB-"); abPos.add("A+"); abPos.add("A-");
        abPos.add("B+"); abPos.add("B-"); abPos.add("O+"); abPos.add("O-");
        compatibilityMap.put("AB+", abPos);

        // AB- can receive from: AB-, A-, B-, O-
        List<String> abNeg = new ArrayList<>();
        abNeg.add("AB-"); abNeg.add("A-"); abNeg.add("B-"); abNeg.add("O-");
        compatibilityMap.put("AB-", abNeg);

        // A+ can receive from: A+, A-, O+, O-
        List<String> aPos = new ArrayList<>();
        aPos.add("A+"); aPos.add("A-"); aPos.add("O+"); aPos.add("O-");
        compatibilityMap.put("A+", aPos);

        // A- can receive from: A-, O-
        List<String> aNeg = new ArrayList<>();
        aNeg.add("A-"); aNeg.add("O-");
        compatibilityMap.put("A-", aNeg);

        // B+ can receive from: B+, B-, O+, O-
        List<String> bPos = new ArrayList<>();
        bPos.add("B+"); bPos.add("B-"); bPos.add("O+"); bPos.add("O-");
        compatibilityMap.put("B+", bPos);

        // B- can receive from: B-, O-
        List<String> bNeg = new ArrayList<>();
        bNeg.add("B-"); bNeg.add("O-");
        compatibilityMap.put("B-", bNeg);

        // O+ can receive from: O+, O-
        List<String> oPos = new ArrayList<>();
        oPos.add("O+"); oPos.add("O-");
        compatibilityMap.put("O+", oPos);

        // O- can receive from: O- only (Universal Donor)
        List<String> oNeg = new ArrayList<>();
        oNeg.add("O-");
        compatibilityMap.put("O-", oNeg);
    }

    public static List<String> getCompatibleDonorGroups(String recipientBloodGroup) {
        List<String> compatible = compatibilityMap.get(recipientBloodGroup.toUpperCase());
        return compatible != null ? new ArrayList<>(compatible) : new ArrayList<>();
    }

    public static boolean isCompatible(String donorBloodGroup, String recipientBloodGroup) {
        return getCompatibleDonorGroups(recipientBloodGroup).contains(donorBloodGroup.toUpperCase());
    }

    public static List<String> getCanDonateTo(String donorBloodGroup) {
        List<String> canDonateTo = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : compatibilityMap.entrySet()) {
            if (entry.getValue().contains(donorBloodGroup.toUpperCase())) {
                canDonateTo.add(entry.getKey());
            }
        }
        return canDonateTo;
    }

    public static List<String> getAllBloodGroups() {
        List<String> groups = new ArrayList<>();
        groups.add("A+"); groups.add("A-"); groups.add("B+"); groups.add("B-");
        groups.add("AB+"); groups.add("AB-"); groups.add("O+"); groups.add("O-");
        return groups;
    }

    public static boolean isValidBloodGroup(String bloodGroup) {
        return compatibilityMap.containsKey(bloodGroup.toUpperCase());
    }
}