package com.gp3.bloodconnect.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gp3.bloodconnect.R;

/**
 * ConnectionStatusView — Week 4 (Shafa)
 *
 * A reusable custom view that shows real-time connection status.
 * Features:
 *   1. Connection type indicator (WiFi / Mobile / Offline)
 *   2. Signal strength estimation
 *   3. GPS accuracy indicator
 *   4. Auto-refresh every 5 seconds
 *   5. Compact or expanded mode
 *   6. Color-coded status (green/yellow/red)
 *
 * Usage in XML:
 *   <com.gp3.bloodconnect.utils.ConnectionStatusView
 *       android:id="@+id/connectionStatus"
 *       android:layout_width="match_parent"
 *       android:layout_height="wrap_content" />
 *
 * Usage in Java:
 *   connectionStatusView.startMonitoring();
 *   connectionStatusView.stopMonitoring();
 *   connectionStatusView.setGpsAccuracy(5.0f);
 */
public class ConnectionStatusView extends LinearLayout {

    private static final String TAG = "ConnectionStatusView";
    private static final long REFRESH_INTERVAL_MS = 5000; // 5 seconds

    // Views
    private ImageView ivConnectionIcon;
    private TextView tvConnectionType;
    private TextView tvConnectionQuality;
    private ImageView ivGpsIcon;
    private TextView tvGpsAccuracy;
    private View viewStatusDot;
    private LinearLayout layoutExpanded;

    // State
    private boolean isMonitoring = false;
    private boolean isExpanded = true;
    private float currentGpsAccuracy = -1f;
    private Handler refreshHandler;
    private Runnable refreshRunnable;

    // Connection quality thresholds
    private static final int QUALITY_EXCELLENT = 4;
    private static final int QUALITY_GOOD = 3;
    private static final int QUALITY_FAIR = 2;
    private static final int QUALITY_POOR = 1;
    private static final int QUALITY_NONE = 0;

    public ConnectionStatusView(Context context) {
        super(context);
        init(context);
    }

    public ConnectionStatusView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public ConnectionStatusView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        LayoutInflater.from(context).inflate(R.layout.view_connection_status, this, true);
        setOrientation(VERTICAL);

        // Find views
        ivConnectionIcon = findViewById(R.id.ivConnectionIcon);
        tvConnectionType = findViewById(R.id.tvConnectionType);
        tvConnectionQuality = findViewById(R.id.tvConnectionQuality);
        ivGpsIcon = findViewById(R.id.ivGpsIcon);
        tvGpsAccuracy = findViewById(R.id.tvGpsAccuracy);
        viewStatusDot = findViewById(R.id.viewStatusDot);
        layoutExpanded = findViewById(R.id.layoutExpanded);

        // Setup handler for periodic refresh
        refreshHandler = new Handler(Looper.getMainLooper());
        refreshRunnable = new Runnable() {
            @Override
            public void run() {
                if (isMonitoring) {
                    updateConnectionStatus();
                    refreshHandler.postDelayed(this, REFRESH_INTERVAL_MS);
                }
            }
        };

        // Click to toggle expanded/collapsed
        setOnClickListener(v -> toggleExpanded());

        // Initial update
        updateConnectionStatus();
    }

    // ═══════════════════════════════════════════════════════
    // PUBLIC METHODS
    // ═══════════════════════════════════════════════════════

    /**
     * Start automatic monitoring of connection status
     */
    public void startMonitoring() {
        if (!isMonitoring) {
            isMonitoring = true;
            refreshHandler.post(refreshRunnable);
            Log.d(TAG, "Connection monitoring started");
        }
    }

    /**
     * Stop automatic monitoring
     */
    public void stopMonitoring() {
        isMonitoring = false;
        refreshHandler.removeCallbacks(refreshRunnable);
        Log.d(TAG, "Connection monitoring stopped");
    }

    /**
     * Update GPS accuracy (call from location callback)
     */
    public void setGpsAccuracy(float accuracyMeters) {
        currentGpsAccuracy = accuracyMeters;
        updateGpsStatus();
    }

    /**
     * Set expanded or collapsed mode
     */
    public void setExpanded(boolean expanded) {
        isExpanded = expanded;
        if (layoutExpanded != null) {
            layoutExpanded.setVisibility(expanded ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * Toggle expanded/collapsed
     */
    public void toggleExpanded() {
        setExpanded(!isExpanded);
    }

    /**
     * Force refresh connection status
     */
    public void refresh() {
        updateConnectionStatus();
    }

    // ═══════════════════════════════════════════════════════
    // CONNECTION STATUS LOGIC
    // ═══════════════════════════════════════════════════════

    private void updateConnectionStatus() {
        Context context = getContext();
        if (context == null) return;

        ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);

        if (cm == null) {
            setOfflineState();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network activeNetwork = cm.getActiveNetwork();
            if (activeNetwork == null) {
                setOfflineState();
                return;
            }

            NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
            if (caps == null) {
                setOfflineState();
                return;
            }

            // Determine connection type
            boolean hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            boolean isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);

            if (!hasInternet || !isValidated) {
                setOfflineState();
                return;
            }

            // Get connection type and quality
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                int quality = estimateWifiQuality(caps);
                setWifiState(quality);
            } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                int quality = estimateCellularQuality(caps);
                setMobileState(quality);
            } else {
                setOnlineState(QUALITY_GOOD, "Connected");
            }
        } else {
            // Legacy check
            android.net.NetworkInfo activeInfo = cm.getActiveNetworkInfo();
            if (activeInfo != null && activeInfo.isConnected()) {
                if (activeInfo.getType() == ConnectivityManager.TYPE_WIFI) {
                    setWifiState(QUALITY_GOOD);
                } else {
                    setMobileState(QUALITY_GOOD);
                }
            } else {
                setOfflineState();
            }
        }

        updateGpsStatus();
    }

    private int estimateWifiQuality(NetworkCapabilities caps) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            int signalStrength = caps.getSignalStrength();
            // Signal strength is typically -100 to -30 dBm
            // -50 or better = Excellent
            // -60 = Good
            // -70 = Fair
            // -80 or worse = Poor
            if (signalStrength >= -50) return QUALITY_EXCELLENT;
            if (signalStrength >= -60) return QUALITY_GOOD;
            if (signalStrength >= -70) return QUALITY_FAIR;
            return QUALITY_POOR;
        }

        // Estimate based on bandwidth
        int downBandwidth = caps.getLinkDownstreamBandwidthKbps();
        if (downBandwidth >= 50000) return QUALITY_EXCELLENT;  // 50 Mbps+
        if (downBandwidth >= 20000) return QUALITY_GOOD;       // 20 Mbps+
        if (downBandwidth >= 5000) return QUALITY_FAIR;        // 5 Mbps+
        return QUALITY_POOR;
    }

    private int estimateCellularQuality(NetworkCapabilities caps) {
        int downBandwidth = caps.getLinkDownstreamBandwidthKbps();
        // Cellular: LTE typically 10-50 Mbps, 3G 1-10 Mbps, 2G <1 Mbps
        if (downBandwidth >= 20000) return QUALITY_EXCELLENT;  // LTE+
        if (downBandwidth >= 10000) return QUALITY_GOOD;       // LTE
        if (downBandwidth >= 2000) return QUALITY_FAIR;        // 3G+
        return QUALITY_POOR;                                    // 2G/EDGE
    }

    // ═══════════════════════════════════════════════════════
    // UI STATE SETTERS
    // ═══════════════════════════════════════════════════════

    private void setOfflineState() {
        if (ivConnectionIcon != null) {
            ivConnectionIcon.setImageResource(R.drawable.ic_wifi_off);
            ivConnectionIcon.setColorFilter(0xFFE53935); // Red
        }
        if (tvConnectionType != null) {
            tvConnectionType.setText("Offline");
            tvConnectionType.setTextColor(0xFFE53935);
        }
        if (tvConnectionQuality != null) {
            tvConnectionQuality.setText("No internet connection");
            tvConnectionQuality.setTextColor(0xFF9E9E9E);
        }
        if (viewStatusDot != null) {
            viewStatusDot.setBackgroundResource(R.drawable.dot_pulse_red);
        }
    }

    private void setWifiState(int quality) {
        if (ivConnectionIcon != null) {
            ivConnectionIcon.setImageResource(R.drawable.ic_wifi);
        }

        if (tvConnectionType != null) {
            tvConnectionType.setText("Wi-Fi");
        }

        setQualityUI(quality);
    }

    private void setMobileState(int quality) {
        if (ivConnectionIcon != null) {
            ivConnectionIcon.setImageResource(R.drawable.ic_wifi);
        }

        if (tvConnectionType != null) {
            tvConnectionType.setText("Mobile Data");
        }

        setQualityUI(quality);
    }

    private void setOnlineState(int quality, String type) {
        if (tvConnectionType != null) {
            tvConnectionType.setText(type);
        }
        setQualityUI(quality);
    }

    private void setQualityUI(int quality) {
        int color;
        String qualityText;
        int dotResource;

        switch (quality) {
            case QUALITY_EXCELLENT:
                color = 0xFF2E7D32; // Green
                qualityText = "Excellent • All features available";
                dotResource = R.drawable.dot_pulse_green;
                break;
            case QUALITY_GOOD:
                color = 0xFF43A047; // Light green
                qualityText = "Good • Maps may load slowly";
                dotResource = R.drawable.dot_pulse_green;
                break;
            case QUALITY_FAIR:
                color = 0xFFFF9800; // Orange
                qualityText = "Fair • Using cached data when possible";
                dotResource = R.drawable.dot_pulse_orange;
                break;
            case QUALITY_POOR:
                color = 0xFFE53935; // Red
                qualityText = "Poor • Limited functionality";
                dotResource = R.drawable.dot_pulse_red;
                break;
            default:
                color = 0xFF9E9E9E;
                qualityText = "Unknown";
                dotResource = R.drawable.dot_pulse_red;
        }

        if (ivConnectionIcon != null) {
            ivConnectionIcon.setColorFilter(color);
        }
        if (tvConnectionType != null) {
            tvConnectionType.setTextColor(color);
        }
        if (tvConnectionQuality != null) {
            tvConnectionQuality.setText(qualityText);
        }
        if (viewStatusDot != null) {
            viewStatusDot.setBackgroundResource(dotResource);
        }
    }

    private void updateGpsStatus() {
        if (currentGpsAccuracy < 0) {
            // GPS not available or not yet updated
            if (ivGpsIcon != null) {
                ivGpsIcon.setColorFilter(0xFF9E9E9E);
            }
            if (tvGpsAccuracy != null) {
                tvGpsAccuracy.setText("GPS: Waiting...");
                tvGpsAccuracy.setTextColor(0xFF9E9E9E);
            }
        } else if (currentGpsAccuracy <= 10) {
            // Excellent GPS (within 10 meters)
            if (ivGpsIcon != null) {
                ivGpsIcon.setColorFilter(0xFF2E7D32);
            }
            if (tvGpsAccuracy != null) {
                tvGpsAccuracy.setText("GPS: ±" + (int) currentGpsAccuracy + "m (Excellent)");
                tvGpsAccuracy.setTextColor(0xFF2E7D32);
            }
        } else if (currentGpsAccuracy <= 30) {
            // Good GPS
            if (ivGpsIcon != null) {
                ivGpsIcon.setColorFilter(0xFF43A047);
            }
            if (tvGpsAccuracy != null) {
                tvGpsAccuracy.setText("GPS: ±" + (int) currentGpsAccuracy + "m (Good)");
                tvGpsAccuracy.setTextColor(0xFF43A047);
            }
        } else if (currentGpsAccuracy <= 100) {
            // Fair GPS
            if (ivGpsIcon != null) {
                ivGpsIcon.setColorFilter(0xFFFF9800);
            }
            if (tvGpsAccuracy != null) {
                tvGpsAccuracy.setText("GPS: ±" + (int) currentGpsAccuracy + "m (Fair)");
                tvGpsAccuracy.setTextColor(0xFFFF9800);
            }
        } else {
            // Poor GPS
            if (ivGpsIcon != null) {
                ivGpsIcon.setColorFilter(0xFFE53935);
            }
            if (tvGpsAccuracy != null) {
                tvGpsAccuracy.setText("GPS: ±" + (int) currentGpsAccuracy + "m (Poor)");
                tvGpsAccuracy.setTextColor(0xFFE53935);
            }
        }
    }

    // ═══════════════════════════════════════════════════════
    // GET CURRENT STATE (for other components)
    // ═══════════════════════════════════════════════════════

    /**
     * Check if currently online
     */
    public boolean isOnline() {
        Context context = getContext();
        if (context == null) return false;

        ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);

        if (cm == null) return false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network activeNetwork = cm.getActiveNetwork();
            if (activeNetwork == null) return false;

            NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
            return caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } else {
            android.net.NetworkInfo activeInfo = cm.getActiveNetworkInfo();
            return activeInfo != null && activeInfo.isConnected();
        }
    }

    /**
     * Get current connection quality (0-4)
     */
    public int getConnectionQuality() {
        // Simplified — returns based on current state
        if (!isOnline()) return QUALITY_NONE;
        return QUALITY_GOOD; // Could be enhanced to return actual quality
    }
}