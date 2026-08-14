package com.gp3.bloodconnect.models;

public class Notification {
    private String notificationId;
    private String donorId;
    private String requestId;
    private String message;
    private String responseStatus;
    private long sentAt;

    // Empty constructor required for Firebase
    public Notification() {
    }

    // Constructor with all fields
    public Notification(String notificationId, String donorId, String requestId,
                        String message, String responseStatus, long sentAt) {
        this.notificationId = notificationId;
        this.donorId = donorId;
        this.requestId = requestId;
        this.message = message;
        this.responseStatus = responseStatus;
        this.sentAt = sentAt;
    }

    // Getters
    public String getNotificationId() { return notificationId; }
    public String getDonorId() { return donorId; }
    public String getRequestId() { return requestId; }
    public String getMessage() { return message; }
    public String getResponseStatus() { return responseStatus; }
    public long getSentAt() { return sentAt; }

    // Setters
    public void setNotificationId(String notificationId) { this.notificationId = notificationId; }
    public void setDonorId(String donorId) { this.donorId = donorId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public void setMessage(String message) { this.message = message; }
    public void setResponseStatus(String responseStatus) { this.responseStatus = responseStatus; }
    public void setSentAt(long sentAt) { this.sentAt = sentAt; }
}