package com.gp3.bloodconnect.models;

public class User {
    private String userId;
    private String fullName;
    private String email;
    private String contactNumber;
    private String role;
    private String bloodGroup;
    private double latitude;
    private double longitude;
    private boolean isAvailable;
    private String lastDonationDate;

    // Empty constructor required for Firebase
    public User() {
    }

    // Constructor with all fields
    public User(String userId, String fullName, String email, String contactNumber,
                String role, String bloodGroup, double latitude, double longitude,
                boolean isAvailable, String lastDonationDate) {
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.contactNumber = contactNumber;
        this.role = role;
        this.bloodGroup = bloodGroup;
        this.latitude = latitude;
        this.longitude = longitude;
        this.isAvailable = isAvailable;
        this.lastDonationDate = lastDonationDate;
    }

    // Getters
    public String getUserId() { return userId; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getContactNumber() { return contactNumber; }
    public String getRole() { return role; }
    public String getBloodGroup() { return bloodGroup; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public boolean isAvailable() { return isAvailable; }
    public String getLastDonationDate() { return lastDonationDate; }

    // Setters
    public void setUserId(String userId) { this.userId = userId; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setEmail(String email) { this.email = email; }
    public void setContactNumber(String contactNumber) { this.contactNumber = contactNumber; }
    public void setRole(String role) { this.role = role; }
    public void setBloodGroup(String bloodGroup) { this.bloodGroup = bloodGroup; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public void setAvailable(boolean available) { isAvailable = available; }
    public void setLastDonationDate(String lastDonationDate) { this.lastDonationDate = lastDonationDate; }
}