package com.gp3.bloodconnect;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.BloodCompatibility;
import com.gp3.bloodconnect.utils.BloodRequestHelper;
import com.gp3.bloodconnect.utils.BloodRequestHelper.BloodRequest;
import com.gp3.bloodconnect.utils.ConnectionStatusView;
import com.gp3.bloodconnect.utils.ConnectivityHelper;
import com.gp3.bloodconnect.utils.GeoUtils;
import com.gp3.bloodconnect.utils.LocationHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * MapFragment - Embedded map in bottom navigation
 * Week 2 (Shafa): Basic map with donor markers and blood group legend
 * Week 3 (Shafa): Added blood request markers with urgency colors
 * Week 4 (Shafa): Added ConnectionStatusView, GPS accuracy tracking,
 *                  offline mode indicator, improved UX for low connectivity
 */
public class MapFragment extends Fragment implements OnMapReadyCallback {

    private static final String TAG = "MapFragment";
    private static final String DATABASE_URL =
            "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";
    private static final double SEARCH_RADIUS_KM = 50.0;

    private GoogleMap mMap;
    private LocationHelper locationHelper;
    private BloodRequestHelper requestHelper;
    private TextView tvMapStatus;

    // Week 4 (Shafa): New views
    private ConnectionStatusView connectionStatusView;
    private LinearLayout layoutOfflineMode;
    private TextView tvOfflineMessage;

    // Week 4 (Shafa): Location tracking with accuracy
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private boolean isTrackingLocation = false;

    private double currentLat = 0.0;
    private double currentLng = 0.0;
    private float currentAccuracy = -1f;

    private String currentMode = "donors";
    private ConnectivityHelper connectivityHelper;
    private boolean isOffline = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_map, container, false);

        tvMapStatus = view.findViewById(R.id.tvMapStatus);
        connectionStatusView = view.findViewById(R.id.connectionStatusView);
        layoutOfflineMode = view.findViewById(R.id.layoutOfflineMode);
        tvOfflineMessage = view.findViewById(R.id.tvOfflineMessage);

        locationHelper = new LocationHelper(requireContext());
        requestHelper = new BloodRequestHelper();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext());

        // Week 4 (Shafa): Initialize connectivity helper
        connectivityHelper = new ConnectivityHelper(requireContext());

        SupportMapFragment mapFragment = (SupportMapFragment)
                getChildFragmentManager().findFragmentById(R.id.map);

        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        // Setup legend click listeners
        setupClickableLegend(view);

        return view;
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        mMap = googleMap;
        Log.d(TAG, "Map is ready!");

        mMap.getUiSettings().setZoomControlsEnabled(true);
        mMap.getUiSettings().setMyLocationButtonEnabled(true);
        mMap.getUiSettings().setCompassEnabled(true);
        mMap.getUiSettings().setMapToolbarEnabled(true);

        mMap.setOnInfoWindowClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag != null) {
                LatLng position = marker.getPosition();
                openDirections(position.latitude, position.longitude);
            }
        });

        if (locationHelper.hasLocationPermission()) {
            enableMyLocation();
            startLocationTracking();
        } else {
            requestPermissions(
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LocationHelper.LOCATION_PERMISSION_REQUEST_CODE
            );
        }

        // Week 4 (Shafa): Start connection monitoring
        if (connectionStatusView != null) {
            connectionStatusView.startMonitoring();
        }

        // Check connectivity and show appropriate UI
        checkConnectivityAndLoad();
    }

    // ─────────────────────────────────────────────────
    // Week 4 (Shafa): CONNECTIVITY CHECK
    // ─────────────────────────────────────────────────

    private void checkConnectivityAndLoad() {
        isOffline = !connectivityHelper.isConnected();

        if (isOffline) {
            showOfflineMode();
        } else {
            hideOfflineMode();
            loadNearbyDonors(currentLat, currentLng);
        }
    }

    private void showOfflineMode() {
        if (layoutOfflineMode != null) {
            layoutOfflineMode.setVisibility(View.VISIBLE);
        }
        if (tvMapStatus != null) {
            tvMapStatus.setText("Offline mode — showing cached data");
        }

        // Try to load from cached Firebase data
        loadNearbyDonors(currentLat, currentLng);
    }

    private void hideOfflineMode() {
        if (layoutOfflineMode != null) {
            layoutOfflineMode.setVisibility(View.GONE);
        }
    }

    // ─────────────────────────────────────────────────
    // Week 4 (Shafa): LOCATION TRACKING WITH ACCURACY
    // ─────────────────────────────────────────────────

    private void startLocationTracking() {
        if (!locationHelper.hasLocationPermission()) return;

        LocationRequest locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 10000)
                .setMinUpdateIntervalMillis(5000)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location location = locationResult.getLastLocation();
                if (location != null) {
                    currentLat = location.getLatitude();
                    currentLng = location.getLongitude();
                    currentAccuracy = location.getAccuracy();

                    // Week 4 (Shafa): Update GPS accuracy in connection status view
                    if (connectionStatusView != null) {
                        connectionStatusView.setGpsAccuracy(currentAccuracy);
                    }

                    // Update Firebase
                    updateUserLocationInFirebase(currentLat, currentLng);

                    // If first location, center map and load data
                    if (!isTrackingLocation) {
                        isTrackingLocation = true;
                        if (mMap != null) {
                            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                                    new LatLng(currentLat, currentLng), 14f));
                        }
                        loadNearbyDonors(currentLat, currentLng);
                    }

                    Log.d(TAG, "Location update: " + currentLat + ", " + currentLng
                            + " (accuracy: ±" + currentAccuracy + "m)");
                }
            }
        };

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest,
                    locationCallback, requireActivity().getMainLooper());
        } catch (SecurityException e) {
            Log.e(TAG, "Location permission error: " + e.getMessage());
        }
    }

    private void stopLocationTracking() {
        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
            locationCallback = null;
        }
    }

    private void enableMyLocation() {
        if (ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            mMap.setMyLocationEnabled(true);
        }
    }

    private void updateUserLocationInFirebase(double latitude, double longitude) {
        com.google.firebase.auth.FirebaseUser currentUser =
                FirebaseAuth.getInstance().getCurrentUser();

        if (currentUser == null) return;

        String odId = currentUser.getUid();
        DatabaseReference userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users").child(odId);

        userRef.child("latitude").setValue(latitude);
        userRef.child("longitude").setValue(longitude);
    }

    // ─────────────────────────────────────────────────
    // LOAD NEARBY DONORS
    // ─────────────────────────────────────────────────

    private void loadNearbyDonors(double myLat, double myLng) {
        currentMode = "donors";

        if (tvMapStatus != null) {
            tvMapStatus.setText(isOffline ? "Loading cached donors..." : "Loading nearby donors...");
        }

        DatabaseReference usersRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users");

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (mMap == null) return;

                mMap.clear();

                int donorCount = 0;
                List<LatLng> allPoints = new ArrayList<>();
                if (myLat != 0.0) {
                    allPoints.add(new LatLng(myLat, myLng));
                }

                String currentUid = FirebaseAuth.getInstance().getCurrentUser() != null ?
                        FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String odId = userSnap.getKey();
                    if (odId != null && odId.equals(currentUid)) continue;

                    String fullName = userSnap.child("fullName").getValue(String.class);
                    String bloodGroup = userSnap.child("bloodGroup").getValue(String.class);
                    String role = userSnap.child("role").getValue(String.class);
                    Boolean isAvailable = userSnap.child("isAvailable").getValue(Boolean.class);
                    Double lat = userSnap.child("latitude").getValue(Double.class);
                    Double lng = userSnap.child("longitude").getValue(Double.class);

                    if (lat == null || lng == null) continue;
                    if (lat == 0.0 && lng == 0.0) continue;
                    if (isAvailable != null && !isAvailable) continue;
                    if (role != null && !role.equalsIgnoreCase("Donor")) continue;

                    double distKm = 0;
                    if (myLat != 0.0) {
                        distKm = GeoUtils.calculateDistanceKm(myLat, myLng, lat, lng);
                        if (distKm > SEARCH_RADIUS_KM) continue;
                    }

                    String distText = distKm > 0 ? GeoUtils.formatDistance(distKm) : "";
                    String snippet = "Blood: " + (bloodGroup != null ? bloodGroup : "N/A");
                    if (!distText.isEmpty()) {
                        snippet += " | " + distText;
                    }
                    snippet += "\nTap for directions";

                    LatLng donorLocation = new LatLng(lat, lng);
                    BitmapDescriptor icon = createBloodGroupMarker(bloodGroup, false);

                    Marker marker = mMap.addMarker(new MarkerOptions()
                            .position(donorLocation)
                            .title(fullName != null ? fullName : "Donor")
                            .snippet(snippet)
                            .icon(icon));

                    if (marker != null) {
                        marker.setTag("donor_" + odId);
                    }

                    allPoints.add(donorLocation);
                    donorCount++;
                }

                if (tvMapStatus != null) {
                    String statusText = donorCount + " donor(s) nearby";
                    if (isOffline) {
                        statusText += " (cached)";
                    }
                    tvMapStatus.setText(statusText);
                }

                fitBoundsToPoints(allPoints);

                Log.d(TAG, "Total donors plotted: " + donorCount);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Database error: " + error.getMessage());
                if (tvMapStatus != null) {
                    tvMapStatus.setText("Error loading donors");
                }
            }
        });
    }

    // ─────────────────────────────────────────────────
    // LOAD BLOOD REQUESTS
    // ─────────────────────────────────────────────────

    private void loadBloodRequests() {
        currentMode = "requests";

        if (mMap == null) return;
        mMap.clear();

        if (tvMapStatus != null) {
            tvMapStatus.setText("Loading blood requests...");
        }

        requestHelper.getActiveRequestsNearby(currentLat, currentLng, SEARCH_RADIUS_KM,
                new BloodRequestHelper.RequestListCallback() {
                    @Override
                    public void onSuccess(List<BloodRequest> requests) {
                        if (!isAdded() || mMap == null) return;

                        List<LatLng> allPoints = new ArrayList<>();
                        if (currentLat != 0.0) {
                            allPoints.add(new LatLng(currentLat, currentLng));
                        }

                        for (BloodRequest request : requests) {
                            if (request.latitude == 0.0 && request.longitude == 0.0) continue;

                            LatLng requestLocation = new LatLng(request.latitude, request.longitude);

                            BitmapDescriptor icon = createRequestMarker(
                                    request.bloodGroupNeeded,
                                    request.urgencyLevel);

                            String distText = GeoUtils.formatDistance(request.distanceKm);
                            String snippet = request.bagsNeeded + " bag(s) needed | " + distText
                                    + "\n" + request.urgencyLevel + " | " + request.getTimeAgo()
                                    + "\nTap for directions";

                            Marker marker = mMap.addMarker(new MarkerOptions()
                                    .position(requestLocation)
                                    .title(request.hospitalName != null ? request.hospitalName : "Blood Request")
                                    .snippet(snippet)
                                    .icon(icon));

                            if (marker != null) {
                                marker.setTag("request_" + request.requestId);
                            }

                            allPoints.add(requestLocation);
                        }

                        if (tvMapStatus != null) {
                            tvMapStatus.setText(requests.size() + " blood request(s) nearby");
                        }

                        fitBoundsToPoints(allPoints);

                        Log.d(TAG, "Blood requests plotted: " + requests.size());
                    }

                    @Override
                    public void onFailure(String error) {
                        Log.e(TAG, "Error loading requests: " + error);
                        if (tvMapStatus != null) {
                            tvMapStatus.setText("Error loading requests");
                        }
                    }
                });
    }

    // ─────────────────────────────────────────────────
    // FILTER BY BLOOD GROUP
    // ─────────────────────────────────────────────────

    private void filterMapByBloodGroup(String groupPrefix) {
        currentMode = groupPrefix;

        if (mMap == null) return;
        mMap.clear();

        if (tvMapStatus != null) {
            tvMapStatus.setText("Filtering " + groupPrefix + " donors...");
        }

        List<String> compatibleGroups = new ArrayList<>();
        compatibleGroups.add(groupPrefix + "+");
        compatibleGroups.add(groupPrefix + "-");

        if (!groupPrefix.equals("O")) {
            compatibleGroups.add("O+");
            compatibleGroups.add("O-");
        }

        DatabaseReference usersRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users");

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (mMap == null) return;

                int count = 0;
                String currentUid = FirebaseAuth.getInstance().getCurrentUser() != null ?
                        FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

                LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
                if (currentLat != 0) {
                    boundsBuilder.include(new LatLng(currentLat, currentLng));
                }

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String odId = userSnap.getKey();
                    if (odId != null && odId.equals(currentUid)) continue;

                    String bloodGroup = userSnap.child("bloodGroup").getValue(String.class);
                    Boolean isAvailable = userSnap.child("isAvailable").getValue(Boolean.class);
                    String role = userSnap.child("role").getValue(String.class);
                    Double lat = userSnap.child("latitude").getValue(Double.class);
                    Double lng = userSnap.child("longitude").getValue(Double.class);

                    if (lat == null || lng == null || (lat == 0.0 && lng == 0.0)) continue;
                    if (isAvailable == null || !isAvailable) continue;
                    if (role != null && !role.equalsIgnoreCase("Donor")) continue;
                    if (bloodGroup == null) continue;

                    boolean matches = bloodGroup.toUpperCase().startsWith(groupPrefix.toUpperCase());
                    if (!matches && !groupPrefix.equals("O")) {
                        matches = bloodGroup.toUpperCase().startsWith("O");
                    }
                    if (!matches) continue;

                    double distKm = 0;
                    if (currentLat != 0.0) {
                        distKm = GeoUtils.calculateDistanceKm(currentLat, currentLng, lat, lng);
                        if (distKm > SEARCH_RADIUS_KM) continue;
                    }

                    String fullName = userSnap.child("fullName").getValue(String.class);
                    String distText = distKm > 0 ? GeoUtils.formatDistance(distKm) : "";

                    String compatInfo = bloodGroup.toUpperCase().startsWith(groupPrefix.toUpperCase())
                            ? "Exact match" : "Compatible (Universal)";
                    String snippet = "Blood: " + bloodGroup;
                    if (!distText.isEmpty()) {
                        snippet += " | " + distText;
                    }
                    snippet += "\n" + compatInfo + "\nTap for directions";

                    LatLng donorLocation = new LatLng(lat, lng);
                    BitmapDescriptor icon = createBloodGroupMarker(bloodGroup, false);

                    Marker marker = mMap.addMarker(new MarkerOptions()
                            .position(donorLocation)
                            .title(fullName != null ? fullName : "Donor")
                            .snippet(snippet)
                            .icon(icon));

                    if (marker != null) {
                        marker.setTag("donor_" + odId);
                    }

                    boundsBuilder.include(donorLocation);
                    count++;
                }

                if (tvMapStatus != null) {
                    tvMapStatus.setText(count + " " + groupPrefix + " compatible donor(s)");
                }

                if (count > 0) {
                    try {
                        LatLngBounds bounds = boundsBuilder.build();
                        mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));
                    } catch (Exception e) {
                        Log.e(TAG, "Bounds error: " + e.getMessage());
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (tvMapStatus != null) {
                    tvMapStatus.setText("Error filtering donors");
                }
            }
        });
    }

    // ─────────────────────────────────────────────────
    // LOAD BLOOD BANKS
    // ─────────────────────────────────────────────────

    private void loadNearbyBloodBanks() {
        currentMode = "banks";

        if (mMap == null) return;
        mMap.clear();

        if (tvMapStatus != null) {
            tvMapStatus.setText("Loading blood banks...");
        }

        DatabaseReference banksRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("bloodBanks");

        banksRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int bankCount = 0;
                List<LatLng> allPoints = new ArrayList<>();
                if (currentLat != 0.0) {
                    allPoints.add(new LatLng(currentLat, currentLng));
                }

                for (DataSnapshot bankSnap : snapshot.getChildren()) {
                    String name = bankSnap.child("name").getValue(String.class);
                    String address = bankSnap.child("address").getValue(String.class);
                    String contact = bankSnap.child("contactNumber").getValue(String.class);
                    Double lat = bankSnap.child("latitude").getValue(Double.class);
                    Double lng = bankSnap.child("longitude").getValue(Double.class);

                    if (lat == null || lng == null) continue;
                    if (lat == 0.0 && lng == 0.0) continue;

                    double distKm = 0;
                    if (currentLat != 0.0) {
                        distKm = GeoUtils.calculateDistanceKm(currentLat, currentLng, lat, lng);
                        if (distKm > SEARCH_RADIUS_KM) continue;
                    }

                    String distText = distKm > 0 ? GeoUtils.formatDistance(distKm) : "";
                    String snippet = (address != null ? address : "");
                    if (!distText.isEmpty()) {
                        snippet += " | " + distText;
                    }
                    if (contact != null) {
                        snippet += "\n📞 " + contact;
                    }
                    snippet += "\nTap for directions";

                    LatLng bankLocation = new LatLng(lat, lng);

                    Marker marker = mMap.addMarker(new MarkerOptions()
                            .position(bankLocation)
                            .title(name != null ? name : "Blood Bank")
                            .snippet(snippet)
                            .icon(BitmapDescriptorFactory.defaultMarker(
                                    BitmapDescriptorFactory.HUE_BLUE)));

                    if (marker != null) {
                        marker.setTag("bank_" + bankSnap.getKey());
                    }

                    allPoints.add(bankLocation);
                    bankCount++;
                }

                if (tvMapStatus != null) {
                    tvMapStatus.setText(bankCount + " blood bank(s) found");
                }

                fitBoundsToPoints(allPoints);

                Log.d(TAG, "Blood banks plotted: " + bankCount);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Error loading blood banks: " + error.getMessage());
            }
        });
    }

    // ─────────────────────────────────────────────────
    // LEGEND CLICK HANDLERS
    // ─────────────────────────────────────────────────

    private void setupClickableLegend(View view) {
        View legendO = view.findViewById(R.id.legendO);
        View legendA = view.findViewById(R.id.legendA);
        View legendB = view.findViewById(R.id.legendB);
        View legendAB = view.findViewById(R.id.legendAB);
        View legendBanks = view.findViewById(R.id.legendBanks);
        View legendRequests = view.findViewById(R.id.legendRequests);

        if (legendO != null) {
            legendO.setOnClickListener(v -> filterMapByBloodGroup("O"));
        }
        if (legendA != null) {
            legendA.setOnClickListener(v -> filterMapByBloodGroup("A"));
        }
        if (legendB != null) {
            legendB.setOnClickListener(v -> filterMapByBloodGroup("B"));
        }
        if (legendAB != null) {
            legendAB.setOnClickListener(v -> filterMapByBloodGroup("AB"));
        }
        if (legendBanks != null) {
            legendBanks.setOnClickListener(v -> loadNearbyBloodBanks());
        }
        if (legendRequests != null) {
            legendRequests.setOnClickListener(v -> loadBloodRequests());
        }
    }

    // ─────────────────────────────────────────────────
    // MARKER CREATION
    // ─────────────────────────────────────────────────

    private BitmapDescriptor createBloodGroupMarker(String bloodGroup, boolean isRequest) {
        int width = 90;
        int height = 90;

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint circlePaint = new Paint();
        circlePaint.setAntiAlias(true);
        circlePaint.setColor(getMarkerColorInt(bloodGroup));
        canvas.drawCircle(width / 2f, height / 2f, width / 2f - 2, circlePaint);

        Paint borderPaint = new Paint();
        borderPaint.setColor(Color.WHITE);
        borderPaint.setAntiAlias(true);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(4f);
        canvas.drawCircle(width / 2f, height / 2f, width / 2f - 4, borderPaint);

        Paint textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setAntiAlias(true);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(bloodGroup != null && bloodGroup.length() > 2 ? 22f : 26f);
        textPaint.setFakeBoldText(true);

        String text = bloodGroup != null ? bloodGroup : "?";
        float textY = (height / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f);
        canvas.drawText(text, width / 2f, textY, textPaint);

        return BitmapDescriptorFactory.fromBitmap(bitmap);
    }

    private BitmapDescriptor createRequestMarker(String bloodGroup, String urgencyLevel) {
        int width = 100;
        int height = 100;

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint circlePaint = new Paint();
        circlePaint.setAntiAlias(true);

        int bgColor;
        switch (urgencyLevel != null ? urgencyLevel.toLowerCase() : "normal") {
            case "critical":
                bgColor = Color.parseColor("#B22222");
                break;
            case "urgent":
                bgColor = Color.parseColor("#FF6F00");
                break;
            default:
                bgColor = Color.parseColor("#2E7D32");
                break;
        }
        circlePaint.setColor(bgColor);
        canvas.drawCircle(width / 2f, height / 2f, width / 2f - 2, circlePaint);

        Paint glowPaint = new Paint();
        glowPaint.setColor(bgColor);
        glowPaint.setAlpha(80);
        glowPaint.setAntiAlias(true);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(6f);
        canvas.drawCircle(width / 2f, height / 2f, width / 2f - 2, glowPaint);

        Paint borderPaint = new Paint();
        borderPaint.setColor(Color.WHITE);
        borderPaint.setAntiAlias(true);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(4f);
        canvas.drawCircle(width / 2f, height / 2f, width / 2f - 6, borderPaint);

        Paint textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setAntiAlias(true);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(bloodGroup != null && bloodGroup.length() > 2 ? 20f : 24f);
        textPaint.setFakeBoldText(true);

        String text = bloodGroup != null ? bloodGroup : "?";
        float textY = (height / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f);
        canvas.drawText(text, width / 2f, textY, textPaint);

        if ("critical".equalsIgnoreCase(urgencyLevel)) {
            Paint alertPaint = new Paint();
            alertPaint.setColor(Color.WHITE);
            alertPaint.setAntiAlias(true);
            alertPaint.setTextAlign(Paint.Align.CENTER);
            alertPaint.setTextSize(16f);
            alertPaint.setFakeBoldText(true);
            canvas.drawText("!", width - 15, 20, alertPaint);
        }

        return BitmapDescriptorFactory.fromBitmap(bitmap);
    }

    private int getMarkerColorInt(String bloodGroup) {
        if (bloodGroup == null) return Color.parseColor("#B22222");

        switch (bloodGroup.toUpperCase().trim()) {
            case "A+":
            case "A-":
                return Color.parseColor("#FF6F00");
            case "B+":
            case "B-":
                return Color.parseColor("#E91E63");
            case "AB+":
            case "AB-":
                return Color.parseColor("#7B1FA2");
            case "O+":
            case "O-":
                return Color.parseColor("#2E7D32");
            default:
                return Color.parseColor("#B22222");
        }
    }

    // ─────────────────────────────────────────────────
    // HELPER METHODS
    // ─────────────────────────────────────────────────

    private void fitBoundsToPoints(List<LatLng> points) {
        if (points.size() <= 1 || mMap == null) return;

        try {
            LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
            for (LatLng point : points) {
                boundsBuilder.include(point);
            }
            LatLngBounds bounds = boundsBuilder.build();
            mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));
        } catch (Exception e) {
            Log.e(TAG, "Error fitting bounds: " + e.getMessage());
        }
    }

    private void openDirections(double lat, double lng) {
        String uri = "google.navigation:q=" + lat + "," + lng;
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        intent.setPackage("com.google.android.apps.maps");
        if (intent.resolveActivity(requireActivity().getPackageManager()) != null) {
            startActivity(intent);
        } else {
            String webUri = "https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng;
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUri)));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LocationHelper.LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                enableMyLocation();
                startLocationTracking();
            } else {
                Toast.makeText(requireContext(),
                        "Location permission denied. Map features limited.",
                        Toast.LENGTH_LONG).show();
                if (tvMapStatus != null) {
                    tvMapStatus.setText("Permission denied. Showing default location.");
                }
                LatLng dhaka = new LatLng(23.8103, 90.4125);
                currentLat = 23.8103;
                currentLng = 90.4125;
                if (mMap != null) {
                    mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(dhaka, 12f));
                }
                loadNearbyDonors(23.8103, 90.4125);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Week 4 (Shafa): Stop all listeners
        stopLocationTracking();
        if (connectionStatusView != null) {
            connectionStatusView.stopMonitoring();
        }
        if (locationHelper != null) {
            locationHelper.stopLocationUpdates();
        }
    }
}