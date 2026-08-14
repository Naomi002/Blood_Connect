package com.gp3.bloodconnect;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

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

import com.gp3.bloodconnect.utils.BloodRequestHelper;
import com.gp3.bloodconnect.utils.BloodRequestHelper.BloodRequest;
import com.gp3.bloodconnect.utils.GeoUtils;
import com.gp3.bloodconnect.utils.LocationHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * MapActivity - Standalone mapping interface for BloodConnect
 * Week 2 (Shafa): Shows donors and blood banks on map
 * Week 3 (Shafa): Added "requests" mode to show active blood requests
 *                  with urgency-based coloring
 */
public class MapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String TAG = "MapActivity";
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";
    private static final double SEARCH_RADIUS_KM = 20.0;

    private GoogleMap mMap;
    private LocationHelper locationHelper;
    private BloodRequestHelper requestHelper;
    private double userLat = 0.0, userLon = 0.0;
    private String mapMode = "donors"; // "donors", "camps", or "requests"

    private TextView tvMapTitle, tvMapStatus;
    private ImageButton btnBack, btnMyLocation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);

        // Get mode from intent
        mapMode = getIntent().getStringExtra("mode");
        if (mapMode == null) mapMode = "donors";

        // Initialize helpers
        locationHelper = new LocationHelper(this);
        requestHelper = new BloodRequestHelper();

        // Initialize views
        tvMapTitle = findViewById(R.id.tvMapTitle);
        tvMapStatus = findViewById(R.id.tvMapStatus);
        btnBack = findViewById(R.id.btnBack);
        btnMyLocation = findViewById(R.id.btnMyLocation);

        // Set title based on mode
        switch (mapMode) {
            case "donors":
                tvMapTitle.setText("Nearby Donors");
                break;
            case "camps":
                tvMapTitle.setText("Nearby Blood Banks");
                break;
            case "requests":
                tvMapTitle.setText("Blood Requests");
                break;
        }

        tvMapStatus.setText("Loading map...");

        btnBack.setOnClickListener(v -> finish());

        btnMyLocation.setOnClickListener(v -> {
            if (userLat != 0.0 && userLon != 0.0) {
                mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        new LatLng(userLat, userLon), 14f));
            } else {
                Toast.makeText(this, "Getting your location...", Toast.LENGTH_SHORT).show();
                fetchUserLocation();
            }
        });

        // Check permissions and initialize map
        if (locationHelper.hasLocationPermission()) {
            initializeMap();
        } else {
            locationHelper.requestLocationPermission(this);
        }
    }

    private void initializeMap() {
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.mapFragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        mMap = googleMap;
        Log.d(TAG, "Map is ready!");

        mMap.getUiSettings().setZoomControlsEnabled(true);
        mMap.getUiSettings().setCompassEnabled(true);
        mMap.getUiSettings().setMapToolbarEnabled(true);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            mMap.setMyLocationEnabled(true);
            mMap.getUiSettings().setMyLocationButtonEnabled(false);
        }

        mMap.setOnMarkerClickListener(marker -> {
            marker.showInfoWindow();
            return true;
        });

        fetchUserLocation();
    }

    private void fetchUserLocation() {
        tvMapStatus.setText("Getting your location...");
        tvMapStatus.setVisibility(View.VISIBLE);

        locationHelper.getLastKnownLocation(new LocationHelper.LocationResultListener() {
            @Override
            public void onLocationReceived(double latitude, double longitude) {
                userLat = latitude;
                userLon = longitude;
                Log.d(TAG, "User location: " + latitude + ", " + longitude);

                saveUserLocationToFirebase(latitude, longitude);

                LatLng userLatLng = new LatLng(latitude, longitude);
                mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(userLatLng, 13f));

                // Load data based on mode
                loadDataForMode();
            }

            @Override
            public void onLocationError(String error) {
                Log.e(TAG, "Location error: " + error);
                tvMapStatus.setText("Could not get location. Showing default area.");

                userLat = 23.8103;
                userLon = 90.4125;
                LatLng defaultLocation = new LatLng(userLat, userLon);
                mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 12f));

                loadDataForMode();
            }
        });
    }

    private void loadDataForMode() {
        switch (mapMode) {
            case "donors":
                loadNearbyDonors();
                break;
            case "camps":
                loadNearbyBloodBanks();
                break;
            case "requests":
                loadBloodRequests();
                break;
        }
    }

    private void saveUserLocationToFirebase(double lat, double lon) {
        String uid = FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getUid() : null;

        if (uid != null) {
            DatabaseReference userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                    .getReference("users").child(uid);
            userRef.child("latitude").setValue(lat);
            userRef.child("longitude").setValue(lon);
        }
    }

    // ─────────────────────────────────────────────────
    // LOAD DONORS
    // ─────────────────────────────────────────────────

    private void loadNearbyDonors() {
        tvMapStatus.setText("Searching for nearby donors...");

        String currentUserId = FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

        DatabaseReference usersRef = FirebaseDatabase.getInstance(DATABASE_URL).getReference("users");

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<GeoUtils.NearbyDonor> allDonors = new ArrayList<>();

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String odId = userSnap.getKey();
                    if (odId != null && odId.equals(currentUserId)) continue;

                    Boolean isAvailable = userSnap.child("isAvailable").getValue(Boolean.class);
                    if (isAvailable == null || !isAvailable) continue;

                    Double lat = userSnap.child("latitude").getValue(Double.class);
                    Double lon = userSnap.child("longitude").getValue(Double.class);
                    if (lat == null || lon == null || (lat == 0.0 && lon == 0.0)) continue;

                    GeoUtils.NearbyDonor donor = new GeoUtils.NearbyDonor();
                    donor.userId = odId;
                    donor.fullName = userSnap.child("fullName").getValue(String.class);
                    donor.bloodGroup = userSnap.child("bloodGroup").getValue(String.class);
                    donor.contactNumber = userSnap.child("contactNumber").getValue(String.class);
                    donor.latitude = lat;
                    donor.longitude = lon;
                    donor.isAvailable = true;

                    allDonors.add(donor);
                }

                List<GeoUtils.NearbyDonor> nearbyDonors =
                        GeoUtils.filterDonorsWithinRadius(allDonors, userLat, userLon, SEARCH_RADIUS_KM);

                plotDonorsOnMap(nearbyDonors);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                tvMapStatus.setText("Error loading donors");
            }
        });
    }

    private void plotDonorsOnMap(List<GeoUtils.NearbyDonor> donors) {
        if (mMap == null) return;
        mMap.clear();

        if (donors.isEmpty()) {
            tvMapStatus.setText("No donors found within " + (int) SEARCH_RADIUS_KM + " km");
            return;
        }

        tvMapStatus.setText(donors.size() + " donor(s) found nearby");

        LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
        boundsBuilder.include(new LatLng(userLat, userLon));

        for (GeoUtils.NearbyDonor donor : donors) {
            LatLng donorLocation = new LatLng(donor.latitude, donor.longitude);

            String name = donor.fullName != null ? donor.fullName : "Anonymous Donor";
            String blood = donor.bloodGroup != null ? donor.bloodGroup : "?";
            String distStr = GeoUtils.formatDistance(donor.distanceKm);

            MarkerOptions markerOptions = new MarkerOptions()
                    .position(donorLocation)
                    .title(blood + " — " + name)
                    .snippet(distStr + " • Tap for contact")
                    .icon(createBloodGroupMarker(blood));

            mMap.addMarker(markerOptions);
            boundsBuilder.include(donorLocation);
        }

        try {
            LatLngBounds bounds = boundsBuilder.build();
            mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));
        } catch (Exception e) {
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(userLat, userLon), 13f));
        }
    }

    // ─────────────────────────────────────────────────
    // LOAD BLOOD BANKS
    // ─────────────────────────────────────────────────

    private void loadNearbyBloodBanks() {
        tvMapStatus.setText("Searching for nearby blood banks...");

        DatabaseReference banksRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("bloodBanks");

        banksRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<GeoUtils.NearbyBloodBank> allBanks = new ArrayList<>();

                for (DataSnapshot bankSnap : snapshot.getChildren()) {
                    Double lat = bankSnap.child("latitude").getValue(Double.class);
                    Double lon = bankSnap.child("longitude").getValue(Double.class);

                    if (lat == null || lon == null || (lat == 0.0 && lon == 0.0)) continue;

                    GeoUtils.NearbyBloodBank bank = new GeoUtils.NearbyBloodBank();
                    bank.bankId = bankSnap.getKey();
                    bank.name = bankSnap.child("name").getValue(String.class);
                    bank.address = bankSnap.child("address").getValue(String.class);
                    bank.phone = bankSnap.child("phone").getValue(String.class);
                    bank.latitude = lat;
                    bank.longitude = lon;
                    bank.operatingHours = bankSnap.child("operatingHours").getValue(String.class);
                    bank.distanceKm = GeoUtils.calculateDistanceKm(userLat, userLon, lat, lon);

                    if (bank.distanceKm <= SEARCH_RADIUS_KM) {
                        allBanks.add(bank);
                    }
                }

                GeoUtils.sortBloodBanksByDistance(allBanks);
                plotBloodBanksOnMap(allBanks);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                tvMapStatus.setText("Error loading blood banks");
            }
        });
    }

    private void plotBloodBanksOnMap(List<GeoUtils.NearbyBloodBank> banks) {
        if (mMap == null) return;
        mMap.clear();

        if (banks.isEmpty()) {
            tvMapStatus.setText("No blood banks found within " + (int) SEARCH_RADIUS_KM + " km");
            return;
        }

        tvMapStatus.setText(banks.size() + " blood bank(s) found nearby");

        LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
        boundsBuilder.include(new LatLng(userLat, userLon));

        for (GeoUtils.NearbyBloodBank bank : banks) {
            LatLng bankLocation = new LatLng(bank.latitude, bank.longitude);

            String name = bank.name != null ? bank.name : "Blood Bank";
            String distStr = GeoUtils.formatDistance(bank.distanceKm);
            String hours = bank.operatingHours != null ? bank.operatingHours : "Hours N/A";

            MarkerOptions markerOptions = new MarkerOptions()
                    .position(bankLocation)
                    .title(name)
                    .snippet(distStr + " • " + hours)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE));

            mMap.addMarker(markerOptions);
            boundsBuilder.include(bankLocation);
        }

        try {
            LatLngBounds bounds = boundsBuilder.build();
            mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));
        } catch (Exception e) {
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(userLat, userLon), 13f));
        }
    }

    // ─────────────────────────────────────────────────
    // WEEK 3 (Shafa): LOAD BLOOD REQUESTS
    // ─────────────────────────────────────────────────

    private void loadBloodRequests() {
        tvMapStatus.setText("Loading blood requests...");

        requestHelper.getActiveRequestsNearby(userLat, userLon, SEARCH_RADIUS_KM,
                new BloodRequestHelper.RequestListCallback() {
                    @Override
                    public void onSuccess(List<BloodRequest> requests) {
                        plotRequestsOnMap(requests);
                    }

                    @Override
                    public void onFailure(String error) {
                        tvMapStatus.setText("Error loading requests");
                        Log.e(TAG, "Error: " + error);
                    }
                });
    }

    private void plotRequestsOnMap(List<BloodRequest> requests) {
        if (mMap == null) return;
        mMap.clear();

        if (requests.isEmpty()) {
            tvMapStatus.setText("No active blood requests within " + (int) SEARCH_RADIUS_KM + " km");
            return;
        }

        tvMapStatus.setText(requests.size() + " blood request(s) nearby");

        LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();
        boundsBuilder.include(new LatLng(userLat, userLon));

        for (BloodRequest request : requests) {
            if (request.latitude == 0.0 && request.longitude == 0.0) continue;

            LatLng requestLocation = new LatLng(request.latitude, request.longitude);

            String distStr = GeoUtils.formatDistance(request.distanceKm);
            String title = request.bloodGroupNeeded + " — " + request.hospitalName;
            String snippet = request.bagsNeeded + " bag(s) | " + request.urgencyLevel
                    + " | " + distStr + " | " + request.getTimeAgo();

            // Week 3: Urgency-based marker color
            float hue;
            switch (request.urgencyLevel != null ? request.urgencyLevel.toLowerCase() : "normal") {
                case "critical":
                    hue = BitmapDescriptorFactory.HUE_RED;
                    break;
                case "urgent":
                    hue = BitmapDescriptorFactory.HUE_ORANGE;
                    break;
                default:
                    hue = BitmapDescriptorFactory.HUE_GREEN;
                    break;
            }

            MarkerOptions markerOptions = new MarkerOptions()
                    .position(requestLocation)
                    .title(title)
                    .snippet(snippet)
                    .icon(BitmapDescriptorFactory.defaultMarker(hue));

            mMap.addMarker(markerOptions);
            boundsBuilder.include(requestLocation);
        }

        try {
            LatLngBounds bounds = boundsBuilder.build();
            mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));
        } catch (Exception e) {
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(userLat, userLon), 13f));
        }
    }

    // ─────────────────────────────────────────────────
    // MARKER HELPER
    // ─────────────────────────────────────────────────

    private BitmapDescriptor createBloodGroupMarker(String bloodGroup) {
        int width = 100;
        int height = 100;

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint circlePaint = new Paint();
        circlePaint.setColor(Color.parseColor("#B22222"));
        circlePaint.setAntiAlias(true);
        canvas.drawCircle(width / 2f, height / 2f, width / 2f, circlePaint);

        Paint borderPaint = new Paint();
        borderPaint.setColor(Color.WHITE);
        borderPaint.setAntiAlias(true);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(4f);
        canvas.drawCircle(width / 2f, height / 2f, (width / 2f) - 2, borderPaint);

        Paint textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setAntiAlias(true);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(28f);
        textPaint.setFakeBoldText(true);

        float textY = (height / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f);
        canvas.drawText(bloodGroup, width / 2f, textY, textPaint);

        return BitmapDescriptorFactory.fromBitmap(bitmap);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LocationHelper.LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                initializeMap();
            } else {
                Toast.makeText(this, "Location permission is needed to show nearby donors",
                        Toast.LENGTH_LONG).show();
                initializeMap();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (locationHelper != null) {
            locationHelper.stopLocationUpdates();
        }
    }
}