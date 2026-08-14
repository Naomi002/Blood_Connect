package com.gp3.bloodconnect;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.ConnectivityHelper;
import com.gp3.bloodconnect.utils.LocationHelper;
import com.gp3.bloodconnect.utils.NotificationHelper;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 1002;

    private BottomNavigationView bottomNav;
    private MaterialToolbar topAppBar;
    private FirebaseAuth mAuth;
    private LocationHelper locationHelper;
    private String userRole = "Donor";

    private ConnectivityHelper connectivityHelper;
    private NotificationHelper notificationHelper;
    private TextView tvOfflineBanner;

    private boolean isShowingNotifications = false;
    private int currentUnreadCount = 0;

    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Enable offline mode
        ConnectivityHelper.enableFirebaseOfflineMode();
        ConnectivityHelper.keepSynced();

        mAuth = FirebaseAuth.getInstance();
        locationHelper = new LocationHelper(this);

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);

        topAppBar = findViewById(R.id.topAppBar);
        bottomNav = findViewById(R.id.bottomNavigation);
        tvOfflineBanner = findViewById(R.id.tvOfflineBanner);

        // Request notification permission for Android 13+ (API 33+)
        // Without this, local notifications will NOT appear on Android 13+ devices
        // because POST_NOTIFICATIONS is a runtime permission starting from API 33
        requestNotificationPermission();

        if (!locationHelper.hasLocationPermission()) {
            locationHelper.requestLocationPermission(this);
        } else {
            updateLocationOnStart();
        }

        loadUserRole();

        // Connectivity monitoring
        connectivityHelper = new ConnectivityHelper(this);
        connectivityHelper.startMonitoring(tvOfflineBanner,
                new ConnectivityHelper.ConnectivityListener() {
                    @Override
                    public void onConnectionChanged(boolean isConnected,
                                                    ConnectivityHelper.ConnectionType type) {
                        Log.d(TAG, "Connection: " + isConnected + " (" + type + ")");
                    }

                    @Override
                    public void onConnectionRestored() {
                        Log.d(TAG, "Connection restored — Firebase syncing...");
                    }
                });

        // Notification listener with badge update
        notificationHelper = new NotificationHelper(this);
        notificationHelper.startListeningForNotifications(
                new NotificationHelper.CountCallback() {
                    @Override
                    public void onCount(int count) {
                        currentUnreadCount = count;
                        runOnUiThread(() -> updateNotificationBadge(count));
                    }

                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "Notification listener error: " + error);
                    }
                });

        // Toolbar menu — bell icon opens NotificationFragment
        if (topAppBar != null) {
            topAppBar.setSubtitle(null);
            topAppBar.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == R.id.notifications) {
                    if (isShowingNotifications) {
                        if (bottomNav != null) {
                            bottomNav.setSelectedItemId(R.id.nav_dash);
                        }
                        isShowingNotifications = false;
                    } else {
                        showNotificationFragment();
                    }
                    return true;
                }
                return false;
            });
        }

        // Bottom Navigation
        if (bottomNav != null) {
            bottomNav.setOnItemSelectedListener(item -> {
                isShowingNotifications = false;
                Fragment selectedFragment = null;
                String title = "BloodConnect";
                int id = item.getItemId();

                if (id == R.id.nav_dash) {
                    selectedFragment = new MainFragment();
                    title = "BloodConnect";
                } else if (id == R.id.nav_request) {
                    selectedFragment = new RequestFragment();
                    title = "Requests";
                } else if (id == R.id.nav_history) {
                    selectedFragment = new HistoryFragment();
                    title = "History";
                } else if (id == R.id.nav_map) {
                    selectedFragment = new MapFragment();
                    title = "Nearby";
                } else if (id == R.id.nav_profile) {
                    selectedFragment = new ProfileFragment();
                    title = "Profile";
                }

                if (selectedFragment != null) {
                    replaceFragmentWithAnimation(selectedFragment, title);
                }
                return true;
            });
        }

        if (savedInstanceState == null && bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_dash);
        }
    }

    // ─────────────────────────────────────────────────
    // NOTIFICATION PERMISSION (Android 13+)
    // ─────────────────────────────────────────────────

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {

                Log.d(TAG, "Requesting POST_NOTIFICATIONS permission for Android 13+");

                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_PERMISSION_REQUEST_CODE);
            } else {
                Log.d(TAG, "POST_NOTIFICATIONS permission already granted");
            }
        } else {
            Log.d(TAG, "Android version < 13 — no POST_NOTIFICATIONS permission needed");
        }
    }

    // ─────────────────────────────────────────────────
    // Show Notification Fragment
    // ─────────────────────────────────────────────────

    private void showNotificationFragment() {
        isShowingNotifications = true;
        replaceFragmentWithAnimation(new NotificationFragment(), "Notifications");
    }

    // ─────────────────────────────────────────────────
    // Notification Badge
    // ─────────────────────────────────────────────────

    private void updateNotificationBadge(int count) {
        if (topAppBar != null && topAppBar.getMenu() != null) {
            try {
                if (count > 0) {
                    topAppBar.setSubtitle(count + " new notification" + (count > 1 ? "s" : ""));
                } else {
                    topAppBar.setSubtitle(null);
                }
            } catch (Exception e) {
                Log.e(TAG, "Badge update error: " + e.getMessage());
            }
        }

        if (bottomNav != null) {
            BadgeDrawable badge = bottomNav.getOrCreateBadge(R.id.nav_dash);
            if (count > 0) {
                badge.setVisible(true);
                badge.setNumber(count);
            } else {
                badge.setVisible(false);
                badge.clearNumber();
            }
        }
    }

    // ─────────────────────────────────────────────────
    // EXISTING METHODS
    // ─────────────────────────────────────────────────

    private void loadUserRole() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        DatabaseReference userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users").child(user.getUid());

        userRef.child("role").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String role = snapshot.getValue(String.class);
                if (role != null) {
                    userRole = role;
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) { }
        });
    }

    private void updateLocationOnStart() {
        locationHelper.getLastKnownLocation(new LocationHelper.LocationResultListener() {
            @Override
            public void onLocationReceived(double latitude, double longitude) {
                FirebaseUser user = mAuth.getCurrentUser();
                if (user != null) {
                    DatabaseReference userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                            .getReference("users").child(user.getUid());
                    userRef.child("latitude").setValue(latitude);
                    userRef.child("longitude").setValue(longitude);
                }
            }

            @Override
            public void onLocationError(String error) { }
        });
    }

    private void replaceFragmentWithAnimation(Fragment fragment, String title) {
        if (topAppBar != null) {
            topAppBar.setTitle(title);
            if (!isShowingNotifications && currentUnreadCount == 0) {
                topAppBar.setSubtitle(null);
            }
        }

        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction transaction = fragmentManager.beginTransaction();

        transaction.setCustomAnimations(
                R.anim.slide_in_up,
                R.anim.fade_out,
                R.anim.fade_in,
                R.anim.slide_out_down
        );

        transaction.replace(R.id.fragment_container, fragment);
        transaction.commit();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LocationHelper.LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Location enabled!", Toast.LENGTH_SHORT).show();
                updateLocationOnStart();
            } else {
                Toast.makeText(this,
                        "Location permission denied. Some features may not work properly.",
                        Toast.LENGTH_LONG).show();
            }
        }

        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "POST_NOTIFICATIONS permission GRANTED by user");
                Toast.makeText(this, "Notifications enabled!", Toast.LENGTH_SHORT).show();
            } else {
                Log.w(TAG, "POST_NOTIFICATIONS permission DENIED by user");
                Toast.makeText(this,
                        "Notification permission denied. You won't receive blood request alerts.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    public String getUserRole() {
        return userRole;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (connectivityHelper != null) {
            connectivityHelper.stopMonitoring();
        }
        if (notificationHelper != null) {
            notificationHelper.stopListening();
        }
    }
}