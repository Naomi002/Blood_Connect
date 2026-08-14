package com.gp3.bloodconnect.utils;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.MainActivity;
import com.gp3.bloodconnect.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * NotificationHelper — Week 4 (Sinan)
 *
 * FIXES APPLIED:
 * 1. Uses Set<String> to track ALL shown notification IDs (not just last one)
 * 2. Shows local notification for EVERY new unread notification (not just latest)
 * 3. No time window check — works regardless of device clock issues
 * 4. Handles Android 13+ POST_NOTIFICATIONS permission gracefully
 */
public class NotificationHelper {

    private static final String TAG = "NotificationHelper";
    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    public static final String CHANNEL_BLOOD_REQUEST = "blood_request_channel";
    public static final String CHANNEL_DONATION_REMINDER = "donation_reminder_channel";
    public static final String CHANNEL_GENERAL = "general_channel";

    private static final int NOTIFY_ID_REQUEST_BASE = 1000;
    private static final int NOTIFY_ID_REMINDER = 2000;

    private static final String NOTIF_PREFS_NAME = "notif_prefs";
    // FIX: Changed from single String to StringSet to track ALL shown notifications
    private static final String KEY_SHOWN_NOTIF_IDS = "shown_notif_ids";
    private static final int MAX_STORED_IDS = 100;

    private final DatabaseReference notificationsRef;
    private final DatabaseReference usersRef;
    private final Context context;

    public NotificationHelper(Context context) {
        this.context = context;
        notificationsRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("notifications");
        usersRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users");
        createNotificationChannels();
    }

    public static class AppNotification {
        public String notificationId;
        public String recipientId;
        public String senderId;
        public String requestId;
        public String title;
        public String message;
        public String type;
        public String urgencyLevel;
        public boolean isRead = false;
        public long createdAt;

        public AppNotification() {}
    }

    public interface NotificationListCallback {
        void onSuccess(List<AppNotification> notifications);
        void onFailure(String error);
    }

    public interface CountCallback {
        void onCount(int count);
        void onError(String error);
    }

    public interface SimpleCallback {
        void onSuccess();
        void onFailure(String error);
    }

    // ═══════════════════════════════════════════════════════
    // 1. NOTIFICATION CHANNELS
    // ═══════════════════════════════════════════════════════

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;

            NotificationChannel requestChannel = new NotificationChannel(
                    CHANNEL_BLOOD_REQUEST, "Blood Requests",
                    NotificationManager.IMPORTANCE_HIGH);
            requestChannel.setDescription("Urgent blood request notifications");
            requestChannel.enableVibration(true);
            requestChannel.setVibrationPattern(new long[]{0, 500, 200, 500});
            manager.createNotificationChannel(requestChannel);

            NotificationChannel reminderChannel = new NotificationChannel(
                    CHANNEL_DONATION_REMINDER, "Donation Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT);
            reminderChannel.setDescription("Reminders when you are eligible to donate again");
            manager.createNotificationChannel(reminderChannel);

            NotificationChannel generalChannel = new NotificationChannel(
                    CHANNEL_GENERAL, "General",
                    NotificationManager.IMPORTANCE_DEFAULT);
            generalChannel.setDescription("General app notifications");
            manager.createNotificationChannel(generalChannel);

            Log.d(TAG, "Notification channels created");
        }
    }

    // ═══════════════════════════════════════════════════════
    // 2. NOTIFY COMPATIBLE DONORS
    // ═══════════════════════════════════════════════════════

    public void notifyCompatibleDonors(String bloodGroupNeeded, String hospitalName,
                                       String urgencyLevel, String requestId,
                                       double requestLat, double requestLon,
                                       double radiusKm) {
        String currentUserId = getCurrentUserId();

        List<String> compatibleGroups =
                BloodCompatibility.getCompatibleDonorGroups(bloodGroupNeeded);

        Log.d(TAG, "Notifying donors for " + bloodGroupNeeded
                + " — Compatible groups: " + compatibleGroups);

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int notifiedCount = 0;

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String odId = userSnap.getKey();
                    if (odId != null && odId.equals(currentUserId)) continue;

                    Boolean isAvailable = userSnap.child("isAvailable").getValue(Boolean.class);
                    if (isAvailable == null || !isAvailable) continue;

                    String role = userSnap.child("role").getValue(String.class);
                    if (!"Donor".equals(role)) continue;

                    String donorBloodGroup = userSnap.child("bloodGroup").getValue(String.class);
                    if (donorBloodGroup == null) continue;
                    if (!compatibleGroups.contains(donorBloodGroup.toUpperCase())) continue;

                    Double donorLat = userSnap.child("latitude").getValue(Double.class);
                    Double donorLon = userSnap.child("longitude").getValue(Double.class);

                    if (donorLat != null && donorLon != null
                            && donorLat != 0.0 && donorLon != 0.0
                            && requestLat != 0.0 && requestLon != 0.0) {
                        double distance = GeoUtils.calculateDistanceKm(
                                requestLat, requestLon, donorLat, donorLon);
                        if (distance > radiusKm) continue;
                    }

                    String lastDonation = userSnap.child("lastDonationDate")
                            .getValue(String.class);
                    if (!DonationAnalyticsHelper.isEligibleToday(lastDonation)) continue;

                    createNotificationForDonor(
                            odId, currentUserId, requestId,
                            bloodGroupNeeded, hospitalName,
                            urgencyLevel, donorBloodGroup);

                    notifiedCount++;
                }

                Log.d(TAG, "Notified " + notifiedCount + " compatible donors");
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error finding donors to notify: " + error.getMessage());
            }
        });
    }

    private void createNotificationForDonor(String donorId, String senderId,
                                            String requestId, String bloodGroupNeeded,
                                            String hospitalName, String urgencyLevel,
                                            String donorBloodGroup) {
        String notifId = notificationsRef.push().getKey();
        if (notifId == null) return;

        String urgencyPrefix = "";
        switch (urgencyLevel != null ? urgencyLevel.toLowerCase() : "normal") {
            case "critical": urgencyPrefix = "🔴 CRITICAL: "; break;
            case "urgent": urgencyPrefix = "🟠 URGENT: "; break;
            default: urgencyPrefix = "🟢 "; break;
        }

        String title = urgencyPrefix + bloodGroupNeeded + " Blood Needed";
        String message = hospitalName + " needs " + bloodGroupNeeded + " blood.\n"
                + "Your blood type (" + donorBloodGroup + ") is compatible.\n"
                + "Tap to view details and respond.";

        Map<String, Object> notifData = new HashMap<>();
        notifData.put("notificationId", notifId);
        notifData.put("recipientId", donorId);
        notifData.put("senderId", senderId != null ? senderId : "");
        notifData.put("requestId", requestId != null ? requestId : "");
        notifData.put("title", title);
        notifData.put("message", message);
        notifData.put("type", "blood_request");
        notifData.put("urgencyLevel", urgencyLevel != null ? urgencyLevel : "Normal");
        notifData.put("isRead", false);
        notifData.put("createdAt", System.currentTimeMillis());

        notificationsRef.child(notifId).setValue(notifData)
                .addOnSuccessListener(unused ->
                        Log.d(TAG, "Notification saved for donor: " + donorId))
                .addOnFailureListener(e ->
                        Log.e(TAG, "Failed to save notification: " + e.getMessage()));
    }

    // ═══════════════════════════════════════════════════════
    // 3. LOCAL ANDROID NOTIFICATION
    // ═══════════════════════════════════════════════════════

    public void showLocalNotification(String title, String message,
                                      String channelId, int notificationId) {
        try {
            // Check if notifications are enabled
            NotificationManagerCompat notifManager = NotificationManagerCompat.from(context);
            if (!notifManager.areNotificationsEnabled()) {
                Log.w(TAG, "Notifications are DISABLED by user or missing POST_NOTIFICATIONS permission");
                return;
            }

            Intent intent = new Intent(context, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            PendingIntent pendingIntent = PendingIntent.getActivity(
                    context, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            NotificationCompat.Builder builder = new NotificationCompat.Builder(
                    context, channelId)
                    .setSmallIcon(R.drawable.ic_blood_drop)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                    .setPriority(channelId.equals(CHANNEL_BLOOD_REQUEST)
                            ? NotificationCompat.PRIORITY_HIGH
                            : NotificationCompat.PRIORITY_DEFAULT)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true);

            if (channelId.equals(CHANNEL_BLOOD_REQUEST)) {
                builder.setVibrate(new long[]{0, 500, 200, 500});
            }

            notifManager.notify(notificationId, builder.build());
            Log.d(TAG, "Local notification SHOWN successfully. ID: " + notificationId);

        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException — need POST_NOTIFICATIONS permission: " + e.getMessage());
        } catch (Exception e) {
            Log.e(TAG, "Error showing local notification: " + e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════
    // 4. IN-APP NOTIFICATION INBOX
    // ═══════════════════════════════════════════════════════

    public void getMyNotifications(NotificationListCallback callback) {
        String userId = getCurrentUserId();
        if (userId == null) {
            callback.onFailure("Not logged in");
            return;
        }

        Query query = notificationsRef.orderByChild("recipientId").equalTo(userId);

        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<AppNotification> notifications = new ArrayList<>();

                for (DataSnapshot ds : snapshot.getChildren()) {
                    AppNotification notif = new AppNotification();
                    notif.notificationId = ds.child("notificationId").getValue(String.class);
                    notif.recipientId = ds.child("recipientId").getValue(String.class);
                    notif.senderId = ds.child("senderId").getValue(String.class);
                    notif.requestId = ds.child("requestId").getValue(String.class);
                    notif.title = ds.child("title").getValue(String.class);
                    notif.message = ds.child("message").getValue(String.class);
                    notif.type = ds.child("type").getValue(String.class);
                    notif.urgencyLevel = ds.child("urgencyLevel").getValue(String.class);
                    Boolean read = ds.child("isRead").getValue(Boolean.class);
                    notif.isRead = read != null && read;
                    Long time = ds.child("createdAt").getValue(Long.class);
                    notif.createdAt = time != null ? time : 0;
                    notifications.add(notif);
                }

                notifications.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
                callback.onSuccess(notifications);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onFailure("Error: " + error.getMessage());
            }
        });
    }

    public void getUnreadCount(CountCallback callback) {
        String userId = getCurrentUserId();
        if (userId == null) {
            callback.onError("Not logged in");
            return;
        }

        Query query = notificationsRef.orderByChild("recipientId").equalTo(userId);

        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int unread = 0;
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Boolean isRead = ds.child("isRead").getValue(Boolean.class);
                    if (isRead == null || !isRead) {
                        unread++;
                    }
                }
                callback.onCount(unread);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error.getMessage());
            }
        });
    }

    public void markAsRead(String notificationId, SimpleCallback callback) {
        if (notificationId == null) {
            if (callback != null) callback.onFailure("Invalid notification ID");
            return;
        }
        notificationsRef.child(notificationId).child("isRead").setValue(true)
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onFailure(e.getMessage());
                });
    }

    public void markAllAsRead(SimpleCallback callback) {
        String userId = getCurrentUserId();
        if (userId == null) {
            if (callback != null) callback.onFailure("Not logged in");
            return;
        }

        Query query = notificationsRef.orderByChild("recipientId").equalTo(userId);

        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Map<String, Object> updates = new HashMap<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Boolean isRead = ds.child("isRead").getValue(Boolean.class);
                    if (isRead == null || !isRead) {
                        updates.put(ds.getKey() + "/isRead", true);
                    }
                }
                if (updates.isEmpty()) {
                    if (callback != null) callback.onSuccess();
                    return;
                }
                notificationsRef.updateChildren(updates)
                        .addOnSuccessListener(unused -> {
                            if (callback != null) callback.onSuccess();
                        })
                        .addOnFailureListener(e -> {
                            if (callback != null) callback.onFailure(e.getMessage());
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (callback != null) callback.onFailure(error.getMessage());
            }
        });
    }

    public void deleteNotification(String notificationId, SimpleCallback callback) {
        if (notificationId == null) {
            if (callback != null) callback.onFailure("Invalid ID");
            return;
        }
        notificationsRef.child(notificationId).removeValue()
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onFailure(e.getMessage());
                });
    }

    // ═══════════════════════════════════════════════════════
    // 5. REAL-TIME LISTENER (COMPLETELY REDESIGNED)
    //
    // OLD APPROACH (broken):
    //   - Only tracked "latest" unread notification
    //   - Used time window (30s → 5min) to decide if "new enough"
    //   - Future timestamps caused timeDiff to always exceed window
    //   - Only stored 1 shown ID, so couldn't track multiple
    //
    // NEW APPROACH:
    //   - Tracks ALL shown notification IDs in a Set<String>
    //   - Shows local notification for EVERY unread not in the set
    //   - No time window at all — works with any timestamp
    //   - Cleans up old IDs to prevent SharedPreferences bloat
    // ═══════════════════════════════════════════════════════

    private ValueEventListener activeListener;
    private Query activeQuery;

    public void startListeningForNotifications(CountCallback countCallback) {
        String userId = getCurrentUserId();
        if (userId == null) {
            Log.w(TAG, "Cannot start listener: user not logged in");
            return;
        }

        // Stop any existing listener first
        stopListening();

        activeQuery = notificationsRef.orderByChild("recipientId").equalTo(userId);

        activeListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int unread = 0;
                List<AppNotification> unreadNotifications = new ArrayList<>();

                for (DataSnapshot ds : snapshot.getChildren()) {
                    Boolean isRead = ds.child("isRead").getValue(Boolean.class);
                    if (isRead == null || !isRead) {
                        unread++;

                        AppNotification notif = new AppNotification();
                        notif.notificationId = ds.child("notificationId").getValue(String.class);
                        notif.title = ds.child("title").getValue(String.class);
                        notif.message = ds.child("message").getValue(String.class);
                        notif.type = ds.child("type").getValue(String.class);
                        Long time = ds.child("createdAt").getValue(Long.class);
                        notif.createdAt = time != null ? time : 0;

                        if (notif.notificationId != null) {
                            unreadNotifications.add(notif);
                        }
                    }
                }

                Log.d(TAG, "Listener fired. Total unread: " + unread);

                // Update badge count
                countCallback.onCount(unread);

                // FIX: Show local notification for EVERY unread notification
                // that hasn't been shown before
                Set<String> alreadyShownIds = getShownNotificationIds();
                Log.d(TAG, "Already shown IDs count: " + alreadyShownIds.size());

                int newNotifCount = 0;

                for (AppNotification notif : unreadNotifications) {
                    if (!alreadyShownIds.contains(notif.notificationId)) {
                        // This is a NEW unread notification we haven't shown yet

                        String channel;
                        String defaultTitle;
                        if ("blood_request".equals(notif.type)) {
                            channel = CHANNEL_BLOOD_REQUEST;
                            defaultTitle = "New Blood Request";
                        } else {
                            channel = CHANNEL_GENERAL;
                            defaultTitle = "New Notification";
                        }

                        // Generate unique notification ID for Android
                        int androidNotifId = NOTIFY_ID_REQUEST_BASE +
                                Math.abs(notif.notificationId.hashCode() % 9000);

                        showLocalNotification(
                                notif.title != null ? notif.title : defaultTitle,
                                notif.message != null ? notif.message : "Tap to view details",
                                channel,
                                androidNotifId);

                        // Mark this notification as shown
                        addShownNotificationId(notif.notificationId);

                        newNotifCount++;
                        Log.d(TAG, "NEW local notification shown: " + notif.notificationId
                                + " | Title: " + notif.title);
                    }
                }

                if (newNotifCount == 0 && unread > 0) {
                    Log.d(TAG, "All " + unread + " unread notifications already shown locally");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Notification listener error: " + error.getMessage());
                countCallback.onError(error.getMessage());
            }
        };

        activeQuery.addValueEventListener(activeListener);
        Log.d(TAG, "Started real-time notification listener for user: " + userId);
    }

    public void stopListening() {
        if (activeQuery != null && activeListener != null) {
            activeQuery.removeEventListener(activeListener);
            activeQuery = null;
            activeListener = null;
            Log.d(TAG, "Stopped notification listener");
        }
    }

    // ═══════════════════════════════════════════════════════
    // 6. SHOWN NOTIFICATION TRACKING (REDESIGNED)
    //
    // Uses Set<String> instead of single String
    // Tracks ALL notification IDs that have been shown locally
    // Cleans up old IDs when set grows too large
    // ═══════════════════════════════════════════════════════

    private Set<String> getShownNotificationIds() {
        try {
            SharedPreferences prefs = context.getSharedPreferences(NOTIF_PREFS_NAME, Context.MODE_PRIVATE);
            Set<String> stored = prefs.getStringSet(KEY_SHOWN_NOTIF_IDS, null);
            if (stored != null) {
                // Return a mutable copy (getStringSet returns immutable set)
                return new HashSet<>(stored);
            }
            return new HashSet<>();
        } catch (Exception e) {
            Log.e(TAG, "Error reading shown notification IDs: " + e.getMessage());
            return new HashSet<>();
        }
    }

    private void addShownNotificationId(String notifId) {
        try {
            Set<String> shownIds = getShownNotificationIds();
            shownIds.add(notifId);

            // Prevent the set from growing forever
            // If too many IDs stored, clear the oldest ones
            if (shownIds.size() > MAX_STORED_IDS) {
                Log.d(TAG, "Clearing old shown notification IDs (had " + shownIds.size() + ")");
                // Keep only the most recent ones by clearing all and adding current
                // This is a simple approach — we lose history but prevent bloat
                Set<String> trimmed = new HashSet<>();
                int count = 0;
                for (String id : shownIds) {
                    trimmed.add(id);
                    count++;
                    if (count >= MAX_STORED_IDS / 2) break;
                }
                shownIds = trimmed;
            }

            context.getSharedPreferences(NOTIF_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet(KEY_SHOWN_NOTIF_IDS, shownIds)
                    .apply();

        } catch (Exception e) {
            Log.e(TAG, "Error saving shown notification ID: " + e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════
    // HELPER
    // ═══════════════════════════════════════════════════════

    private String getCurrentUserId() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }
}