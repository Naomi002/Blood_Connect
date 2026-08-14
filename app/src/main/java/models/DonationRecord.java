package com.gp3.bloodconnect.models;

public class DonationRecord {
    private String recordId;
    private String donorId;
    private String requestId;
    private String bankId;
    private String donationDate;

    // Empty constructor required for Firebase
    public DonationRecord() {
    }

    // Constructor with all fields
    public DonationRecord(String recordId, String donorId, String requestId,
                          String bankId, String donationDate) {
        this.recordId = recordId;
        this.donorId = donorId;
        this.requestId = requestId;
        this.bankId = bankId;
        this.donationDate = donationDate;
    }

    // Getters
    public String getRecordId() { return recordId; }
    public String getDonorId() { return donorId; }
    public String getRequestId() { return requestId; }
    public String getBankId() { return bankId; }
    public String getDonationDate() { return donationDate; }

    // Setters
    public void setRecordId(String recordId) { this.recordId = recordId; }
    public void setDonorId(String donorId) { this.donorId = donorId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public void setBankId(String bankId) { this.bankId = bankId; }
    public void setDonationDate(String donationDate) { this.donationDate = donationDate; }
}