package com.gp3.bloodconnect.models;

public class BloodBank {
    private String bankId;
    private String name;
    private String contactNumber;
    private String address;
    private double latitude;
    private double longitude;

    // Empty constructor required for Firebase
    public BloodBank() {
    }

    // Constructor with all fields
    public BloodBank(String bankId, String name, String contactNumber,
                     String address, double latitude, double longitude) {
        this.bankId = bankId;
        this.name = name;
        this.contactNumber = contactNumber;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    // Getters
    public String getBankId() { return bankId; }
    public String getName() { return name; }
    public String getContactNumber() { return contactNumber; }
    public String getAddress() { return address; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }

    // Setters
    public void setBankId(String bankId) { this.bankId = bankId; }
    public void setName(String name) { this.name = name; }
    public void setContactNumber(String contactNumber) { this.contactNumber = contactNumber; }
    public void setAddress(String address) { this.address = address; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
}