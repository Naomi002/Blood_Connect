package com.gp3.bloodconnect;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.gp3.bloodconnect.utils.BloodCompatibility;
import com.gp3.bloodconnect.utils.GeoUtils;
import com.gp3.bloodconnect.utils.LocationHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * FindDonorActivity - Search for compatible donors nearby
 * Week 2: Basic search by exact blood group
 * Week 3 (Fatin): Integrated BloodCompatibility algorithm for smart matching
 */
public class FindDonorActivity extends AppCompatActivity {

    private static final String TAG = "FindDonorActivity";
    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";
    private static final double SEARCH_RADIUS_KM = 20.0;

    private Spinner spinnerBloodGroup;
    private Button btnSearch, btnShowOnMap;
    private RecyclerView rvDonors;
    private TextView tvResultCount, tvNoResults;
    private ImageButton btnBack;

    private LocationHelper locationHelper;
    private double userLat = 0.0, userLon = 0.0;
    private List<GeoUtils.NearbyDonor> donorList = new ArrayList<>();
    private DonorAdapter donorAdapter;

    // Week 3: Store selected blood group for compatibility display
    private String currentSearchBloodGroup = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_find_donor);

        // Initialize views
        spinnerBloodGroup = findViewById(R.id.spinnerBloodGroup);
        btnSearch = findViewById(R.id.btnSearchDonors);
        btnShowOnMap = findViewById(R.id.btnShowOnMap);
        rvDonors = findViewById(R.id.rvDonors);
        tvResultCount = findViewById(R.id.tvResultCount);
        tvNoResults = findViewById(R.id.tvNoResults);
        btnBack = findViewById(R.id.btnBack);

        btnBack.setOnClickListener(v -> finish());

        // Setup blood group spinner
        String[] bloodGroups = {"Any Blood Group", "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, bloodGroups);
        spinnerBloodGroup.setAdapter(adapter);

        // Setup RecyclerView
        donorAdapter = new DonorAdapter(donorList);
        rvDonors.setLayoutManager(new LinearLayoutManager(this));
        rvDonors.setAdapter(donorAdapter);

        // Search button
        btnSearch.setOnClickListener(v -> searchDonors());

        // Show on map button
        btnShowOnMap.setOnClickListener(v -> {
            Intent intent = new Intent(this, MapActivity.class);
            intent.putExtra("mode", "donors");
            startActivity(intent);
        });

        // Initialize location
        locationHelper = new LocationHelper(this);
        if (locationHelper.hasLocationPermission()) {
            getLocation();
        } else {
            locationHelper.requestLocationPermission(this);
        }
    }

    private void getLocation() {
        locationHelper.getLastKnownLocation(new LocationHelper.LocationResultListener() {
            @Override
            public void onLocationReceived(double latitude, double longitude) {
                userLat = latitude;
                userLon = longitude;
            }

            @Override
            public void onLocationError(String error) {
                userLat = 23.8103;
                userLon = 90.4125;
                Toast.makeText(FindDonorActivity.this,
                        "Using default location. Enable GPS for accurate results.",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * Week 3 (Fatin): Updated search to use BloodCompatibility algorithm
     * Instead of exact match, now finds all COMPATIBLE donors
     * e.g., searching for "B+" will show B+, B-, O+, O- donors
     */
    private void searchDonors() {
        btnSearch.setEnabled(false);
        btnSearch.setText("Searching...");
        tvNoResults.setVisibility(View.GONE);

        String selectedBlood = spinnerBloodGroup.getSelectedItem().toString();
        currentSearchBloodGroup = selectedBlood;

        String currentUserId = FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

        // Week 3: Get compatible blood groups using the algorithm
        List<String> compatibleGroups = new ArrayList<>();
        if (!selectedBlood.equals("Any Blood Group")) {
            compatibleGroups = BloodCompatibility.getCompatibleDonorGroups(selectedBlood);
            Log.d(TAG, "Searching for " + selectedBlood + " — Compatible donors: " + compatibleGroups);
        }

        final List<String> finalCompatibleGroups = compatibleGroups;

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

                    String bloodGroup = userSnap.child("bloodGroup").getValue(String.class);

                    // Week 3 (Fatin): Use compatibility matching instead of exact match
                    if (!selectedBlood.equals("Any Blood Group")) {
                        if (bloodGroup == null) continue;
                        if (!finalCompatibleGroups.contains(bloodGroup.toUpperCase())) continue;
                    }

                    Double lat = userSnap.child("latitude").getValue(Double.class);
                    Double lon = userSnap.child("longitude").getValue(Double.class);
                    if (lat == null || lon == null || (lat == 0.0 && lon == 0.0)) continue;

                    GeoUtils.NearbyDonor donor = new GeoUtils.NearbyDonor();
                    donor.userId = odId;
                    donor.fullName = userSnap.child("fullName").getValue(String.class);
                    donor.bloodGroup = bloodGroup;
                    donor.contactNumber = userSnap.child("contactNumber").getValue(String.class);
                    donor.latitude = lat;
                    donor.longitude = lon;
                    donor.isAvailable = true;

                    allDonors.add(donor);
                }

                // Filter by distance and sort
                List<GeoUtils.NearbyDonor> nearbyDonors =
                        GeoUtils.filterDonorsWithinRadius(allDonors, userLat, userLon, SEARCH_RADIUS_KM);

                donorList.clear();
                donorList.addAll(nearbyDonors);
                donorAdapter.notifyDataSetChanged();

                // Week 3: Updated result text to show compatibility info
                if (!selectedBlood.equals("Any Blood Group")) {
                    tvResultCount.setText(nearbyDonors.size() + " compatible donor(s) for " + selectedBlood);
                } else {
                    tvResultCount.setText(nearbyDonors.size() + " donor(s) found");
                }

                if (nearbyDonors.isEmpty()) {
                    tvNoResults.setVisibility(View.VISIBLE);
                    if (!selectedBlood.equals("Any Blood Group")) {
                        tvNoResults.setText("No compatible donors found within " + (int) SEARCH_RADIUS_KM
                                + " km.\nCompatible groups: " + finalCompatibleGroups
                                + "\nTry increasing search radius.");
                    } else {
                        tvNoResults.setText("No donors found within " + (int) SEARCH_RADIUS_KM
                                + " km.\nTry a different blood group.");
                    }
                }

                btnSearch.setEnabled(true);
                btnSearch.setText("Search");
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                btnSearch.setEnabled(true);
                btnSearch.setText("Search");
                Toast.makeText(FindDonorActivity.this, "Error: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LocationHelper.LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                getLocation();
            }
        }
    }

    /**
     * RecyclerView Adapter for displaying donor list
     * Week 3 (Fatin): Shows compatibility badge when searching by specific blood group
     */
    private class DonorAdapter extends RecyclerView.Adapter<DonorAdapter.DonorViewHolder> {

        private final List<GeoUtils.NearbyDonor> donors;

        DonorAdapter(List<GeoUtils.NearbyDonor> donors) {
            this.donors = donors;
        }

        @NonNull
        @Override
        public DonorViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_donor, parent, false);
            return new DonorViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull DonorViewHolder holder, int position) {
            GeoUtils.NearbyDonor donor = donors.get(position);

            holder.tvBloodGroup.setText(donor.bloodGroup != null ? donor.bloodGroup : "?");
            holder.tvDonorName.setText(donor.fullName != null ? donor.fullName : "Anonymous");

            // Week 3 (Fatin): Show distance + compatibility info
            String distanceText = GeoUtils.formatDistance(donor.distanceKm);
            if (!currentSearchBloodGroup.equals("Any Blood Group")
                    && !currentSearchBloodGroup.isEmpty()
                    && donor.bloodGroup != null
                    && !donor.bloodGroup.equalsIgnoreCase(currentSearchBloodGroup)) {
                // This donor is a compatible match (not exact match)
                distanceText += " • Compatible with " + currentSearchBloodGroup;
            }
            holder.tvDistance.setText(distanceText);

            // Call button
            holder.btnCall.setOnClickListener(v -> {
                if (donor.contactNumber != null && !donor.contactNumber.isEmpty()) {
                    Intent intent = new Intent(Intent.ACTION_DIAL);
                    intent.setData(Uri.parse("tel:" + donor.contactNumber));
                    startActivity(intent);
                } else {
                    Toast.makeText(FindDonorActivity.this, "No contact number available", Toast.LENGTH_SHORT).show();
                }
            });

            // Show on map button
            holder.btnShowLocation.setOnClickListener(v -> {
                String uri = "google.navigation:q=" + donor.latitude + "," + donor.longitude;
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
                intent.setPackage("com.google.android.apps.maps");
                if (intent.resolveActivity(getPackageManager()) != null) {
                    startActivity(intent);
                } else {
                    String webUri = "https://www.google.com/maps/dir/?api=1&destination=" + donor.latitude + "," + donor.longitude;
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUri)));
                }
            });
        }

        @Override
        public int getItemCount() {
            return donors.size();
        }

        class DonorViewHolder extends RecyclerView.ViewHolder {
            TextView tvBloodGroup, tvDonorName, tvDistance;
            ImageButton btnCall, btnShowLocation;

            DonorViewHolder(@NonNull View itemView) {
                super(itemView);
                tvBloodGroup = itemView.findViewById(R.id.tvDonorBloodGroup);
                tvDonorName = itemView.findViewById(R.id.tvDonorName);
                tvDistance = itemView.findViewById(R.id.tvDonorDistance);
                btnCall = itemView.findViewById(R.id.btnCallDonor);
                btnShowLocation = itemView.findViewById(R.id.btnShowDonorLocation);
            }
        }
    }
}