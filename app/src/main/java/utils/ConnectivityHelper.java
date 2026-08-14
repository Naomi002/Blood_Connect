package com.gp3.bloodconnect.utils;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.firebase.database.FirebaseDatabase;

/**
 * ConnectivityHelper — Week 4 (Sinan)
 *
 * Monitors network connectivity and provides offline support.
 *   1. Real-time network state monitoring
 *   2. Enable Firebase offline persistence
 *   3. Show/hide offline banner in UI
 *   4. Detect connection type (Wi-Fi / Mobile / None)
 */
public class ConnectivityHelper {

    private static final String TAG = "ConnectivityHelper";

    private final Context context;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private BroadcastReceiver legacyReceiver;
    private boolean isMonitoring = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private boolean wasOffline = false;
    private static boolean offlinePersistenceEnabled = false;

    private TextView offlineBanner;
    private ConnectivityListener listener;

    public enum ConnectionType {
        WIFI, MOBILE, NONE
    }

    public interface ConnectivityListener {
        void onConnectionChanged(boolean isConnected, ConnectionType type);
        void onConnectionRestored();
    }

    public ConnectivityHelper(Context context) {
        this.context = context.getApplicationContext();
        this.connectivityManager = (ConnectivityManager)
                this.context.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    // ═══════════════════════════════════════════════════════
    // 1. FIREBASE OFFLINE PERSISTENCE
    // ═══════════════════════════════════════════════════════

    public static void enableFirebaseOfflineMode() {
        if (!offlinePersistenceEnabled) {
            try {
                FirebaseDatabase.getInstance(
                        "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/"
                ).setPersistenceEnabled(true);
                offlinePersistenceEnabled = true;
                Log.d(TAG, "Firebase offline persistence ENABLED");
            } catch (Exception e) {
                Log.w(TAG, "Firebase persistence already set: " + e.getMessage());
                offlinePersistenceEnabled = true;
            }
        }
    }

    public static void keepSynced() {
        try {
            String dbUrl = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";
            FirebaseDatabase db = FirebaseDatabase.getInstance(dbUrl);
            db.getReference("users").keepSynced(true);
            db.getReference("bloodBanks").keepSynced(true);
            db.getReference("bloodRequests").keepSynced(true);
            Log.d(TAG, "Firebase paths marked for offline sync");
        } catch (Exception e) {
            Log.w(TAG, "Error setting up sync: " + e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════
    // 2. CONNECTIVITY CHECK
    // ═══════════════════════════════════════════════════════

    public boolean isConnected() {
        if (connectivityManager == null) return false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network activeNetwork = connectivityManager.getActiveNetwork();
            if (activeNetwork == null) return false;
            NetworkCapabilities capabilities =
                    connectivityManager.getNetworkCapabilities(activeNetwork);
            if (capabilities == null) return false;
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } else {
            NetworkInfo activeInfo = connectivityManager.getActiveNetworkInfo();
            return activeInfo != null && activeInfo.isConnected();
        }
    }

    public ConnectionType getConnectionType() {
        if (connectivityManager == null) return ConnectionType.NONE;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network activeNetwork = connectivityManager.getActiveNetwork();
            if (activeNetwork == null) return ConnectionType.NONE;
            NetworkCapabilities capabilities =
                    connectivityManager.getNetworkCapabilities(activeNetwork);
            if (capabilities == null) return ConnectionType.NONE;
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return ConnectionType.WIFI;
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return ConnectionType.MOBILE;
            }
        } else {
            NetworkInfo activeInfo = connectivityManager.getActiveNetworkInfo();
            if (activeInfo != null && activeInfo.isConnected()) {
                if (activeInfo.getType() == ConnectivityManager.TYPE_WIFI) {
                    return ConnectionType.WIFI;
                } else if (activeInfo.getType() == ConnectivityManager.TYPE_MOBILE) {
                    return ConnectionType.MOBILE;
                }
            }
        }
        return ConnectionType.NONE;
    }

    // ═══════════════════════════════════════════════════════
    // 3. REAL-TIME MONITORING
    // ═══════════════════════════════════════════════════════

    public void startMonitoring(TextView banner, ConnectivityListener listener) {
        this.offlineBanner = banner;
        this.listener = listener;

        if (isMonitoring) return;

        boolean connected = isConnected();
        wasOffline = !connected;
        updateBanner(!connected);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            startModernMonitoring();
        } else {
            startLegacyMonitoring();
        }

        isMonitoring = true;
        Log.d(TAG, "Network monitoring started. Currently: "
                + (connected ? "ONLINE" : "OFFLINE"));
    }

    private void startModernMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    mainHandler.post(() -> handleConnectionChange(true));
                }

                @Override
                public void onLost(@NonNull Network network) {
                    mainHandler.post(() -> handleConnectionChange(false));
                }

                @Override
                public void onCapabilitiesChanged(@NonNull Network network,
                                                  @NonNull NetworkCapabilities caps) {
                    boolean hasInternet =
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                    mainHandler.post(() -> handleConnectionChange(hasInternet));
                }
            };

            try {
                connectivityManager.registerDefaultNetworkCallback(networkCallback);
            } catch (Exception e) {
                Log.e(TAG, "Error registering network callback: " + e.getMessage());
                startLegacyMonitoring();
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void startLegacyMonitoring() {
        legacyReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                mainHandler.post(() -> handleConnectionChange(isConnected()));
            }
        };
        IntentFilter filter = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
        context.registerReceiver(legacyReceiver, filter);
    }

    private void handleConnectionChange(boolean isConnected) {
        ConnectionType type = getConnectionType();
        Log.d(TAG, "Connection changed: " + (isConnected ? "ONLINE" : "OFFLINE")
                + " (" + type + ")");

        updateBanner(!isConnected);

        if (listener != null) {
            listener.onConnectionChanged(isConnected, type);
        }

        if (wasOffline && isConnected) {
            Log.d(TAG, "Connection RESTORED — Firebase will auto-sync queued writes");
            if (listener != null) {
                listener.onConnectionRestored();
            }
        }

        wasOffline = !isConnected;
    }

    private void updateBanner(boolean showOffline) {
        if (offlineBanner != null) {
            mainHandler.post(() -> {
                if (showOffline) {
                    offlineBanner.setText("📡 No internet — showing cached data");
                    offlineBanner.setVisibility(View.VISIBLE);
                    offlineBanner.setAlpha(0f);
                    offlineBanner.animate().alpha(1f).setDuration(300).start();
                } else {
                    if (wasOffline) {
                        offlineBanner.setText("✅ Back online — syncing...");
                        offlineBanner.setVisibility(View.VISIBLE);
                        mainHandler.postDelayed(() -> {
                            offlineBanner.animate()
                                    .alpha(0f)
                                    .setDuration(500)
                                    .withEndAction(() ->
                                            offlineBanner.setVisibility(View.GONE))
                                    .start();
                        }, 2000);
                    } else {
                        offlineBanner.setVisibility(View.GONE);
                    }
                }
            });
        }
    }

    public void stopMonitoring() {
        if (!isMonitoring) return;
        try {
            if (networkCallback != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager.unregisterNetworkCallback(networkCallback);
                networkCallback = null;
            }
            if (legacyReceiver != null) {
                context.unregisterReceiver(legacyReceiver);
                legacyReceiver = null;
            }
        } catch (Exception e) {
            Log.w(TAG, "Error stopping monitor: " + e.getMessage());
        }
        isMonitoring = false;
        Log.d(TAG, "Network monitoring stopped");
    }

    public String getConnectionStatusText() {
        ConnectionType type = getConnectionType();
        switch (type) {
            case WIFI: return "Connected (Wi-Fi)";
            case MOBILE: return "Connected (Mobile Data)";
            default: return "Offline";
        }
    }
}