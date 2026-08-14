package com.gp3.bloodconnect.models;

public class BloodInventory {
    private String inventoryId;
    private String bankId;
    private String bloodGroup;
    private int unitsAvailable;
    private long lastUpdated;

    // Empty constructor required for Firebase
    public BloodInventory() {
    }

    // Constructor with all fields
    public BloodInventory(String inventoryId, String bankId, String bloodGroup,
                          int unitsAvailable, long lastUpdated) {
        this.inventoryId = inventoryId;
        this.bankId = bankId;
        this.bloodGroup = bloodGroup;
        this.unitsAvailable = unitsAvailable;
        this.lastUpdated = lastUpdated;
    }

    // Getters
    public String getInventoryId() { return inventoryId; }
    public String getBankId() { return bankId; }
    public String getBloodGroup() { return bloodGroup; }
    public int getUnitsAvailable() { return unitsAvailable; }
    public long getLastUpdated() { return lastUpdated; }

    // Setters
    public void setInventoryId(String inventoryId) { this.inventoryId = inventoryId; }
    public void setBankId(String bankId) { this.bankId = bankId; }
    public void setBloodGroup(String bloodGroup) { this.bloodGroup = bloodGroup; }
    public void setUnitsAvailable(int unitsAvailable) { this.unitsAvailable = unitsAvailable; }
    public void setLastUpdated(long lastUpdated) { this.lastUpdated = lastUpdated; }
}