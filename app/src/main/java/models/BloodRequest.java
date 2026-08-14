package com.gp3.bloodconnect.models;

public class BloodRequest {
    private String requestId;
    private String seekerId;
    private String requiredBloodGroup;
    private int unitsRequired;
    private double latitude;
    private double longitude;
    private String status;
    private long createdAt;

    // Empty constructor required for Firebase
    public BloodRequest() {
    }

    // Constructor with all fields
    public BloodRequest(String requestId, String seekerId, String requiredBloodGroup,
                        int unitsRequired, double latitude, double longitude,
                        String status, long createdAt) {
        this.requestId = requestId;
        this.seekerId = seekerId;
        this.requiredBloodGroup = requiredBloodGroup;
        this.unitsRequired = unitsRequired;
        this.latitude = latitude;
        this.longitude = longitude;
        this.status = status;
        this.createdAt = createdAt;
    }

    // Getters
    public String getRequestId() { return requestId; }
    public String getSeekerId() { return seekerId; }
    public String getRequiredBloodGroup() { return requiredBloodGroup; }
    public int getUnitsRequired() { return unitsRequired; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public String getStatus() { return status; }
    public long getCreatedAt() { return createdAt; }

    // Setters
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public void setSeekerId(String seekerId) { this.seekerId = seekerId; }
    public void setRequiredBloodGroup(String requiredBloodGroup) { this.requiredBloodGroup = requiredBloodGroup; }
    public void setUnitsRequired(int unitsRequired) { this.unitsRequired = unitsRequired; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public void setStatus(String status) { this.status = status; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}