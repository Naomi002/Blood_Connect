package com.gp3.bloodconnect;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.NotificationHelper;
import com.gp3.bloodconnect.utils.NotificationHelper.AppNotification;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class NotificationFragment extends Fragment {

    private static final String TAG = "NotificationFragment";

    private RecyclerView rvNotifications;
    private LinearLayout layoutEmptyNotifications;
    private ImageView ivEmptyIcon;
    private TextView tvEmptyTitle, tvEmptySubtitle;
    private TextView tvNotifCount;
    private Button btnMarkAllRead;
    private Button btnFilterAll, btnFilterUnread, btnFilterRequests;

    private NotificationHelper notificationHelper;
    private NotificationAdapter adapter;
    private List<AppNotification> allNotifications = new ArrayList<>();
    private List<AppNotification> displayedNotifications = new ArrayList<>();
    private String currentFilter = "All";

    private ValueEventListener realtimeListener;
    private Query realtimeQuery;

    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_notifications, container, false);

        notificationHelper = new NotificationHelper(requireContext());

        initViews(view);
        setupClickListeners();
        startRealtimeListener();

        return view;
    }

    private void initViews(View view) {
        rvNotifications = view.findViewById(R.id.rvNotifications);
        layoutEmptyNotifications = view.findViewById(R.id.layoutEmptyNotifications);
        ivEmptyIcon = view.findViewById(R.id.ivEmptyIcon);
        tvEmptyTitle = view.findViewById(R.id.tvEmptyTitle);
        tvEmptySubtitle = view.findViewById(R.id.tvEmptySubtitle);
        tvNotifCount = view.findViewById(R.id.tvNotifCount);
        btnMarkAllRead = view.findViewById(R.id.btnMarkAllRead);
        btnFilterAll = view.findViewById(R.id.btnFilterAll);
        btnFilterUnread = view.findViewById(R.id.btnFilterUnread);
        btnFilterRequests = view.findViewById(R.id.btnFilterRequests);

        adapter = new NotificationAdapter(displayedNotifications);
        rvNotifications.setLayoutManager(new LinearLayoutManager(getContext()));
        rvNotifications.setAdapter(adapter);
        rvNotifications.setNestedScrollingEnabled(false);
    }

    private void setupClickListeners() {
        if (btnMarkAllRead != null) {
            btnMarkAllRead.setOnClickListener(v -> {
                notificationHelper.markAllAsRead(new NotificationHelper.SimpleCallback() {
                    @Override
                    public void onSuccess() {
                        if (getActivity() != null) {
                            Toast.makeText(getActivity(),
                                    "All notifications marked as read",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(String error) {
                        if (getActivity() != null) {
                            Toast.makeText(getActivity(),
                                    "Error: " + error,
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            });
        }

        if (btnFilterAll != null)
            btnFilterAll.setOnClickListener(v -> applyFilter("All"));
        if (btnFilterUnread != null)
            btnFilterUnread.setOnClickListener(v -> applyFilter("Unread"));
        if (btnFilterRequests != null)
            btnFilterRequests.setOnClickListener(v -> applyFilter("Requests"));
    }

    private void startRealtimeListener() {
        String userId = FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getUid() : null;

        if (userId == null) {
            Log.e(TAG, "❌ User is null - not logged in");
            showEmptyState("Not logged in", "Please sign in to view notifications");
            return;
        }

        Log.d(TAG, "✅ Starting notification listener for userId: " + userId);

        DatabaseReference notifRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("notifications");

        realtimeQuery = notifRef.orderByChild("recipientId").equalTo(userId);
        Log.d(TAG, "📡 Query: notifications where recipientId == " + userId);

        realtimeListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;

                Log.d(TAG, "📬 onDataChange called - snapshot exists: " + snapshot.exists());
                Log.d(TAG, "📬 Total children in snapshot: " + snapshot.getChildrenCount());

                allNotifications.clear();

                for (DataSnapshot ds : snapshot.getChildren()) {
                    Log.d(TAG, "🔍 Processing notification key: " + ds.getKey());
                    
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

                    Log.d(TAG, "📝 Notification details - ID: " + notif.notificationId + 
                            ", recipientId: " + notif.recipientId + 
                            ", title: " + notif.title + 
                            ", type: " + notif.type + 
                            ", isRead: " + notif.isRead);

                    if (notif.notificationId != null) {
                        allNotifications.add(notif);
                        Log.d(TAG, "✅ Added notification to list");
                    } else {
                        Log.e(TAG, "❌ Skipped notification - null ID");
                    }
                }

                Log.d(TAG, "📊 Total notifications loaded: " + allNotifications.size());

                allNotifications.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));

                applyFilter(currentFilter);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "❌ Error loading notifications: " + error.getMessage());
                Log.e(TAG, "❌ Error details: " + error.getDetails());
            }
        };

        realtimeQuery.addValueEventListener(realtimeListener);
    }

    private void applyFilter(String filter) {
        currentFilter = filter;

        Log.d(TAG, "🔍 Applying filter: " + filter);
        Log.d(TAG, "🔍 All notifications count: " + allNotifications.size());

        resetFilterButtons();
        switch (filter) {
            case "All":      setActiveButton(btnFilterAll); break;
            case "Unread":   setActiveButton(btnFilterUnread); break;
            case "Requests": setActiveButton(btnFilterRequests); break;
        }

        displayedNotifications.clear();

        int unreadCount = 0;

        for (AppNotification notif : allNotifications) {
            if (!notif.isRead) unreadCount++;

            boolean passes = false;
            switch (filter) {
                case "All":
                    passes = true;
                    break;
                case "Unread":
                    passes = !notif.isRead;
                    break;
                case "Requests":
                    passes = "blood_request".equals(notif.type);
                    break;
            }

            if (passes) {
                displayedNotifications.add(notif);
                Log.d(TAG, "✅ Notification passed filter: " + notif.title);
            }
        }

        Log.d(TAG, "📊 Displayed notifications count: " + displayedNotifications.size());
        Log.d(TAG, "📊 Unread count: " + unreadCount);

        adapter.notifyDataSetChanged();

        if (tvNotifCount != null) {
            if (unreadCount > 0) {
                tvNotifCount.setText(unreadCount + " unread");
                tvNotifCount.setVisibility(View.VISIBLE);
            } else {
                tvNotifCount.setText("All read ✓");
                tvNotifCount.setVisibility(View.VISIBLE);
            }
        }

        if (btnMarkAllRead != null) {
            btnMarkAllRead.setVisibility(unreadCount > 0 ? View.VISIBLE : View.GONE);
        }

        if (displayedNotifications.isEmpty()) {
            if (filter.equals("Unread")) {
                showEmptyState("All caught up! ✓", "You've read all your notifications");
            } else if (filter.equals("Requests")) {
                showEmptyState("No blood requests", "You'll be notified when someone needs your blood type");
            } else {
                showEmptyState("No notifications yet", "You'll be notified when someone nearby needs blood");
            }
            if (rvNotifications != null) rvNotifications.setVisibility(View.GONE);
        } else {
            if (layoutEmptyNotifications != null) layoutEmptyNotifications.setVisibility(View.GONE);
            if (rvNotifications != null) rvNotifications.setVisibility(View.VISIBLE);
        }
    }

    private void showEmptyState(String title, String subtitle) {
        if (layoutEmptyNotifications != null) layoutEmptyNotifications.setVisibility(View.VISIBLE);
        if (tvEmptyTitle != null) tvEmptyTitle.setText(title);
        if (tvEmptySubtitle != null) tvEmptySubtitle.setText(subtitle);
    }

    private void resetFilterButtons() {
        Button[] buttons = {btnFilterAll, btnFilterUnread, btnFilterRequests};
        for (Button btn : buttons) {
            if (btn != null) {
                btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFE0E0E0));
                btn.setTextColor(0xFF757575);
            }
        }
    }

    private void setActiveButton(Button btn) {
        if (btn != null) {
            btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFB22222));
            btn.setTextColor(0xFFFFFFFF);
        }
    }

    private void onNotificationTapped(AppNotification notif) {
        if (!notif.isRead) {
            notificationHelper.markAsRead(notif.notificationId, null);
        }

        if ("blood_request".equals(notif.type) && getActivity() instanceof MainActivity) {
            BottomNavigationView bottomNav =
                    getActivity().findViewById(R.id.bottomNavigation);
            if (bottomNav != null) {
                bottomNav.setSelectedItemId(R.id.nav_request);
            }
        }
    }

    private void onNotificationLongPressed(AppNotification notif) {
        if (getContext() == null) return;

        String[] options = {
                notif.isRead ? "Mark as Unread" : "Mark as Read",
                "Delete Notification",
                "View Request",
                "Cancel"
        };

        new AlertDialog.Builder(requireContext())
                .setTitle(notif.title != null ? notif.title : "Notification")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            if (notif.isRead) {
                                DatabaseReference notifRef = FirebaseDatabase.getInstance(DATABASE_URL)
                                        .getReference("notifications")
                                        .child(notif.notificationId)
                                        .child("isRead");
                                notifRef.setValue(false);
                            } else {
                                notificationHelper.markAsRead(notif.notificationId, null);
                            }
                            break;

                        case 1:
                            new AlertDialog.Builder(requireContext())
                                    .setTitle("Delete Notification?")
                                    .setMessage("This cannot be undone.")
                                    .setPositiveButton("Delete", (d, w) -> {
                                        notificationHelper.deleteNotification(
                                                notif.notificationId,
                                                new NotificationHelper.SimpleCallback() {
                                                    @Override
                                                    public void onSuccess() {
                                                        if (getActivity() != null)
                                                            Toast.makeText(getActivity(),
                                                                    "Notification deleted",
                                                                    Toast.LENGTH_SHORT).show();
                                                    }

                                                    @Override
                                                    public void onFailure(String error) {
                                                        if (getActivity() != null)
                                                            Toast.makeText(getActivity(),
                                                                    "Error: " + error,
                                                                    Toast.LENGTH_SHORT).show();
                                                    }
                                                });
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            break;

                        case 2:
                            onNotificationTapped(notif);
                            break;

                        case 3:
                            break;
                    }
                })
                .show();
    }

    // FIX: Use Math.abs to handle future timestamps from devices with wrong clocks
    private String getTimeAgo(long timestamp) {
        long now = System.currentTimeMillis();
        long diff = Math.abs(now - timestamp);

        long seconds = diff / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        long days = hours / 24;
        long weeks = days / 7;

        if (weeks > 0) return weeks + (weeks == 1 ? " week ago" : " weeks ago");
        if (days > 0) return days + (days == 1 ? " day ago" : " days ago");
        if (hours > 0) return hours + (hours == 1 ? " hour ago" : " hours ago");
        if (minutes > 0) return minutes + (minutes == 1 ? " min ago" : " mins ago");
        return "Just now";
    }

    private String formatTimestamp(long timestamp) {
        SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault());
        return sdf.format(new Date(timestamp));
    }

    private class NotificationAdapter
            extends RecyclerView.Adapter<NotificationAdapter.NotifViewHolder> {

        private final List<AppNotification> notifications;

        NotificationAdapter(List<AppNotification> notifications) {
            this.notifications = notifications;
        }

        @NonNull
        @Override
        public NotifViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_notification, parent, false);
            return new NotifViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull NotifViewHolder holder, int position) {
            AppNotification notif = notifications.get(position);

            holder.tvTitle.setText(notif.title != null ? notif.title : "Notification");

            holder.tvMessage.setText(notif.message != null ? notif.message : "");

            holder.tvTimeAgo.setText(getTimeAgo(notif.createdAt));

            holder.tvTimestamp.setText(formatTimestamp(notif.createdAt));

            String urgency = notif.urgencyLevel != null ? notif.urgencyLevel.toLowerCase() : "normal";
            switch (urgency) {
                case "critical":
                    holder.viewUrgencyIndicator.setBackgroundColor(0xFFB22222);
                    holder.tvUrgencyLabel.setText("CRITICAL");
                    holder.tvUrgencyLabel.setTextColor(0xFFB22222);
                    holder.tvUrgencyLabel.setVisibility(View.VISIBLE);
                    break;
                case "urgent":
                    holder.viewUrgencyIndicator.setBackgroundColor(0xFFFF6F00);
                    holder.tvUrgencyLabel.setText("URGENT");
                    holder.tvUrgencyLabel.setTextColor(0xFFFF6F00);
                    holder.tvUrgencyLabel.setVisibility(View.VISIBLE);
                    break;
                default:
                    holder.viewUrgencyIndicator.setBackgroundColor(0xFF2E7D32);
                    holder.tvUrgencyLabel.setText("NORMAL");
                    holder.tvUrgencyLabel.setTextColor(0xFF2E7D32);
                    holder.tvUrgencyLabel.setVisibility(View.VISIBLE);
                    break;
            }

            if (notif.isRead) {
                holder.cardNotification.setCardBackgroundColor(0xFFFFFFFF);
                holder.tvTitle.setAlpha(0.6f);
                holder.tvMessage.setAlpha(0.5f);
                holder.viewUnreadDot.setVisibility(View.GONE);
                holder.cardNotification.setCardElevation(1f);
            } else {
                holder.cardNotification.setCardBackgroundColor(0xFFFFF8F8);
                holder.tvTitle.setAlpha(1.0f);
                holder.tvMessage.setAlpha(0.8f);
                holder.viewUnreadDot.setVisibility(View.VISIBLE);
                holder.cardNotification.setCardElevation(4f);
            }

            if ("blood_request".equals(notif.type)) {
                holder.ivTypeIcon.setImageResource(R.drawable.ic_blood_drop);
            } else {
                holder.ivTypeIcon.setImageResource(R.drawable.ic_blood_drop);
            }

            holder.itemView.setOnClickListener(v -> onNotificationTapped(notif));

            holder.itemView.setOnLongClickListener(v -> {
                onNotificationLongPressed(notif);
                return true;
            });

            holder.btnViewRequest.setOnClickListener(v -> onNotificationTapped(notif));
        }

        @Override
        public int getItemCount() {
            return notifications.size();
        }

        class NotifViewHolder extends RecyclerView.ViewHolder {
            CardView cardNotification;
            View viewUrgencyIndicator, viewUnreadDot;
            ImageView ivTypeIcon;
            TextView tvTitle, tvMessage, tvTimeAgo, tvTimestamp, tvUrgencyLabel;
            Button btnViewRequest;

            NotifViewHolder(@NonNull View itemView) {
                super(itemView);
                cardNotification = itemView.findViewById(R.id.cardNotification);
                viewUrgencyIndicator = itemView.findViewById(R.id.viewUrgencyIndicator);
                viewUnreadDot = itemView.findViewById(R.id.viewUnreadDot);
                ivTypeIcon = itemView.findViewById(R.id.ivTypeIcon);
                tvTitle = itemView.findViewById(R.id.tvNotifTitle);
                tvMessage = itemView.findViewById(R.id.tvNotifMessage);
                tvTimeAgo = itemView.findViewById(R.id.tvNotifTimeAgo);
                tvTimestamp = itemView.findViewById(R.id.tvNotifTimestamp);
                tvUrgencyLabel = itemView.findViewById(R.id.tvUrgencyLabel);
                btnViewRequest = itemView.findViewById(R.id.btnViewRequest);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (realtimeQuery != null && realtimeListener != null) {
            realtimeQuery.removeEventListener(realtimeListener);
            realtimeQuery = null;
            realtimeListener = null;
        }
    }
}