package com.gp3.bloodconnect;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import com.gp3.bloodconnect.utils.BloodRequestHelper;
import com.gp3.bloodconnect.utils.BloodRequestHelper.BloodRequest;
import com.gp3.bloodconnect.utils.GeoUtils;
import com.gp3.bloodconnect.utils.LocationHelper;
import com.gp3.bloodconnect.utils.NotificationHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * RequestFragment - Blood Request Interface
 * Week 2: Placeholder with static sample cards and schema info
 * Week 3 (Nabila): Full CRUD — create request dialog, live Firebase list,
 *                   urgency filtering, search, call/directions, fulfill/cancel
 * Week 4 (Sinan): Added NotificationHelper integration to notify compatible donors
 */
public class RequestFragment extends Fragment {

    private static final String TAG = "RequestFragment";

    // Old views (kept from Week 2)
    private Button btnCreateRequest;
    private TextView tvActiveRequestCount;
    private EditText searchRequests;
    private LinearLayout layoutSampleCards;
    private View cardSchemaInfo;

    // New views (Week 3 — Nabila)
    private Button btnFilterAll, btnFilterCritical, btnFilterUrgent, btnFilterMyRequests;
    private TextView tvSectionTitle, tvRequestCount;
    private RecyclerView rvRequests;
    private LinearLayout layoutEmptyRequests;
    private TextView tvEmptyTitle, tvEmptySubtitle;

    // Data
    private BloodRequestHelper requestHelper;
    private LocationHelper locationHelper;
    private RequestAdapter requestAdapter;
    private List<BloodRequest> allRequests = new ArrayList<>();
    private List<BloodRequest> displayedRequests = new ArrayList<>();
    private double userLat = 0.0, userLon = 0.0;
    private String currentFilter = "All";
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_request_fragment, container, false);

        requestHelper = new BloodRequestHelper();
        locationHelper = new LocationHelper(requireContext());

        initViews(view);
        setupClickListeners();
        setupSearch();
        getUserLocation();
        loadRequests();

        return view;
    }

    // ─────────────────────────────────────────────────
    // VIEW INIT
    // ─────────────────────────────────────────────────

    private void initViews(View view) {
        // Old views (Week 2)
        btnCreateRequest = view.findViewById(R.id.btnCreateRequest);
        tvActiveRequestCount = view.findViewById(R.id.tvActiveRequestCount);
        searchRequests = view.findViewById(R.id.searchRequests);
        layoutSampleCards = view.findViewById(R.id.layoutSampleCards);
        cardSchemaInfo = view.findViewById(R.id.cardSchemaInfo);

        // New views (Week 3)
        btnFilterAll = view.findViewById(R.id.btnFilterAll);
        btnFilterCritical = view.findViewById(R.id.btnFilterCritical);
        btnFilterUrgent = view.findViewById(R.id.btnFilterUrgent);
        btnFilterMyRequests = view.findViewById(R.id.btnFilterMyRequests);
        tvSectionTitle = view.findViewById(R.id.tvSectionTitle);
        tvRequestCount = view.findViewById(R.id.tvRequestCount);
        rvRequests = view.findViewById(R.id.rvRequests);
        layoutEmptyRequests = view.findViewById(R.id.layoutEmptyRequests);
        tvEmptyTitle = view.findViewById(R.id.tvEmptyTitle);
        tvEmptySubtitle = view.findViewById(R.id.tvEmptySubtitle);

        // Setup RecyclerView
        requestAdapter = new RequestAdapter(displayedRequests);
        rvRequests.setLayoutManager(new LinearLayoutManager(getContext()));
        rvRequests.setAdapter(requestAdapter);
        rvRequests.setNestedScrollingEnabled(false);
    }

    private void setupClickListeners() {
        // Week 3: Create request now opens a real form
        btnCreateRequest.setOnClickListener(v -> showCreateRequestDialog());

        // Week 3: Filter tabs
        if (btnFilterAll != null)
            btnFilterAll.setOnClickListener(v -> applyFilter("All"));
        if (btnFilterCritical != null)
            btnFilterCritical.setOnClickListener(v -> applyFilter("Critical"));
        if (btnFilterUrgent != null)
            btnFilterUrgent.setOnClickListener(v -> applyFilter("Urgent"));
        if (btnFilterMyRequests != null)
            btnFilterMyRequests.setOnClickListener(v -> applyFilter("Mine"));
    }

    // Week 3: Search functionality (uses existing search box from Week 2)
    private void setupSearch() {
        if (searchRequests != null) {
            searchRequests.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s.toString().trim().toLowerCase();
                    applyFilter(currentFilter);
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }
    }

    // ─────────────────────────────────────────────────
    // LOCATION
    // ─────────────────────────────────────────────────

    private void getUserLocation() {
        if (!locationHelper.hasLocationPermission()) return;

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
            }
        });
    }

    // ─────────────────────────────────────────────────
    // LOAD REQUESTS FROM FIREBASE
    // ─────────────────────────────────────────────────

    private void loadRequests() {
        requestHelper.getActiveRequests(new BloodRequestHelper.RequestListCallback() {
            @Override
            public void onSuccess(List<BloodRequest> requests) {
                if (!isAdded()) return;

                // Calculate distance for each request
                for (BloodRequest req : requests) {
                    if (req.latitude != 0.0 && req.longitude != 0.0 && userLat != 0.0) {
                        req.distanceKm = GeoUtils.calculateDistanceKm(
                                userLat, userLon, req.latitude, req.longitude);
                    }
                }

                allRequests.clear();
                allRequests.addAll(requests);

                // Update old Week 2 counter
                if (tvActiveRequestCount != null) {
                    tvActiveRequestCount.setText(requests.size() + " active request(s)");
                }

                // Hide sample cards and schema info when we have live data
                if (!requests.isEmpty()) {
                    if (layoutSampleCards != null) layoutSampleCards.setVisibility(View.GONE);
                    if (cardSchemaInfo != null) cardSchemaInfo.setVisibility(View.GONE);
                } else {
                    // Show sample cards as fallback when no live data
                    if (layoutSampleCards != null) layoutSampleCards.setVisibility(View.VISIBLE);
                }

                applyFilter(currentFilter);
            }

            @Override
            public void onFailure(String error) {
                if (!isAdded()) return;
                Log.e(TAG, "Error loading requests: " + error);
                // Keep sample cards visible as fallback
                if (layoutSampleCards != null) layoutSampleCards.setVisibility(View.VISIBLE);
            }
        });
    }

    // ─────────────────────────────────────────────────
    // FILTER & SEARCH
    // ─────────────────────────────────────────────────

    private void applyFilter(String filter) {
        currentFilter = filter;

        // Update button styles
        resetFilterButtons();
        switch (filter) {
            case "All":      setActiveButton(btnFilterAll); break;
            case "Critical": setActiveButton(btnFilterCritical); break;
            case "Urgent":   setActiveButton(btnFilterUrgent); break;
            case "Mine":     setActiveButton(btnFilterMyRequests); break;
        }

        String currentUserId = FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

        displayedRequests.clear();

        for (BloodRequest req : allRequests) {
            // Apply urgency/ownership filter
            boolean passesFilter = false;
            switch (filter) {
                case "All":
                    passesFilter = true;
                    break;
                case "Critical":
                    passesFilter = "Critical".equalsIgnoreCase(req.urgencyLevel);
                    break;
                case "Urgent":
                    passesFilter = "Urgent".equalsIgnoreCase(req.urgencyLevel);
                    break;
                case "Mine":
                    passesFilter = currentUserId.equals(req.seekerId);
                    break;
            }

            if (!passesFilter) continue;

            // Apply search query
            if (!searchQuery.isEmpty()) {
                boolean matchesSearch = false;
                if (req.hospitalName != null && req.hospitalName.toLowerCase().contains(searchQuery))
                    matchesSearch = true;
                if (req.bloodGroupNeeded != null && req.bloodGroupNeeded.toLowerCase().contains(searchQuery))
                    matchesSearch = true;
                if (req.hospitalAddress != null && req.hospitalAddress.toLowerCase().contains(searchQuery))
                    matchesSearch = true;
                if (req.seekerName != null && req.seekerName.toLowerCase().contains(searchQuery))
                    matchesSearch = true;

                if (!matchesSearch) continue;
            }

            displayedRequests.add(req);
        }

        requestAdapter.notifyDataSetChanged();

        // Update section title and count
        if (tvSectionTitle != null) {
            tvSectionTitle.setText(filter.equals("All") ? "Urgent Requests Nearby" :
                    filter.equals("Mine") ? "My Requests" : filter + " Requests");
        }
        if (tvRequestCount != null) {
            tvRequestCount.setText(displayedRequests.size() + " found");
        }

        // Show/hide empty state
        if (displayedRequests.isEmpty() && !allRequests.isEmpty()) {
            if (layoutEmptyRequests != null) layoutEmptyRequests.setVisibility(View.VISIBLE);
            if (rvRequests != null) rvRequests.setVisibility(View.GONE);

            if (filter.equals("Mine")) {
                if (tvEmptyTitle != null) tvEmptyTitle.setText("You haven't made any requests");
                if (tvEmptySubtitle != null) tvEmptySubtitle.setText("Tap '+ Create Blood Request' above\nto request blood");
            } else if (!searchQuery.isEmpty()) {
                if (tvEmptyTitle != null) tvEmptyTitle.setText("No results for \"" + searchQuery + "\"");
                if (tvEmptySubtitle != null) tvEmptySubtitle.setText("Try a different search term");
            } else {
                if (tvEmptyTitle != null) tvEmptyTitle.setText("No " + filter.toLowerCase() + " requests");
                if (tvEmptySubtitle != null) tvEmptySubtitle.setText("No requests match this filter");
            }
        } else if (!displayedRequests.isEmpty()) {
            if (layoutEmptyRequests != null) layoutEmptyRequests.setVisibility(View.GONE);
            if (rvRequests != null) rvRequests.setVisibility(View.VISIBLE);
            // Hide sample cards when showing live data
            if (layoutSampleCards != null) layoutSampleCards.setVisibility(View.GONE);
        } else {
            // No data at all — sample cards stay visible (handled in loadRequests)
            if (layoutEmptyRequests != null) layoutEmptyRequests.setVisibility(View.GONE);
            if (rvRequests != null) rvRequests.setVisibility(View.GONE);
        }
    }

    private void resetFilterButtons() {
        Button[] buttons = {btnFilterAll, btnFilterCritical, btnFilterUrgent, btnFilterMyRequests};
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

    // ─────────────────────────────────────────────────
    // CREATE REQUEST DIALOG
    // ─────────────────────────────────────────────────

    private void showCreateRequestDialog() {
        View dialogView = LayoutInflater.from(getContext())
                .inflate(R.layout.dialog_create_request, null);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .setCancelable(true)
                .create();

        // Setup blood group spinner
        Spinner spinnerBlood = dialogView.findViewById(R.id.spinnerRequestBloodGroup);
        String[] bloodGroups = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, bloodGroups);
        spinnerBlood.setAdapter(adapter);

        // Get form views
        EditText etHospital = dialogView.findViewById(R.id.etHospitalName);
        EditText etAddress = dialogView.findViewById(R.id.etHospitalAddress);
        EditText etBags = dialogView.findViewById(R.id.etBagsNeeded);
        RadioGroup rgUrgency = dialogView.findViewById(R.id.rgUrgency);
        EditText etContact = dialogView.findViewById(R.id.etContactNumber);
        EditText etNotes = dialogView.findViewById(R.id.etNotes);
        Button btnSubmit = dialogView.findViewById(R.id.btnSubmitRequest);
        TextView tvLocation = dialogView.findViewById(R.id.tvLocationStatus);

        // Location status
        if (tvLocation != null) {
            if (userLat != 0.0 && userLon != 0.0) {
                tvLocation.setText("📍 Location attached (" +
                        String.format("%.4f, %.4f", userLat, userLon) + ")");
            } else {
                tvLocation.setText("⚠️ Location not available — enable GPS");
            }
        }

        // Submit handler
        btnSubmit.setOnClickListener(v -> {
            String bloodGroup = spinnerBlood.getSelectedItem().toString();
            String hospital = etHospital.getText().toString().trim();
            String address = etAddress.getText().toString().trim();
            String bagsStr = etBags.getText().toString().trim();
            String contact = etContact.getText().toString().trim();
            String notes = etNotes.getText().toString().trim();

            // Get urgency
            String urgency = "Critical";
            int checkedId = rgUrgency.getCheckedRadioButtonId();
            if (checkedId == R.id.rbUrgent) urgency = "Urgent";
            else if (checkedId == R.id.rbNormal) urgency = "Normal";

            // Validate required fields
            if (TextUtils.isEmpty(hospital)) {
                etHospital.setError("Hospital name is required");
                etHospital.requestFocus();
                return;
            }
            if (TextUtils.isEmpty(bagsStr)) {
                etBags.setError("Number of bags is required");
                etBags.requestFocus();
                return;
            }
            if (TextUtils.isEmpty(contact)) {
                etContact.setError("Contact number is required");
                etContact.requestFocus();
                return;
            }

            int bags;
            try {
                bags = Integer.parseInt(bagsStr);
                if (bags < 1 || bags > 20) {
                    etBags.setError("Enter between 1-20");
                    return;
                }
            } catch (NumberFormatException e) {
                etBags.setError("Invalid number");
                return;
            }

            // Disable button to prevent double submit
            btnSubmit.setEnabled(false);
            btnSubmit.setText("Submitting...");

            // Store final values for callback
            final String finalBloodGroup = bloodGroup;
            final String finalHospital = hospital;
            final String finalUrgency = urgency;

            // Create request via helper
            requestHelper.createRequest(
                    bloodGroup, hospital, address, bags,
                    urgency, userLat, userLon,
                    contact, notes,
                    new BloodRequestHelper.CreateCallback() {
                        @Override
                        public void onSuccess(String requestId) {
                            if (!isAdded()) return;
                            dialog.dismiss();
                            Toast.makeText(getActivity(),
                                    "✓ Blood request created successfully!",
                                    Toast.LENGTH_SHORT).show();

                            // ══════════════════════════════════════════════════
                            // Week 4 (Sinan): Notify compatible donors
                            // ══════════════════════════════════════════════════
                            NotificationHelper notifHelper = new NotificationHelper(requireContext());
                            notifHelper.notifyCompatibleDonors(
                                    finalBloodGroup,
                                    finalHospital,
                                    finalUrgency,
                                    requestId,
                                    userLat,
                                    userLon,
                                    50.0  // 50km radius
                            );
                            // ══════════════════════════════════════════════════

                            loadRequests(); // Refresh the list
                        }

                        @Override
                        public void onFailure(String error) {
                            if (!isAdded()) return;
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Submit Request");
                            Toast.makeText(getActivity(),
                                    "Failed to create request: " + error,
                                    Toast.LENGTH_LONG).show();
                        }
                    }
            );
        });

        // Rounded dialog background
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_rounded_bg);
        }

        dialog.show();
    }

    // ─────────────────────────────────────────────────
    // REQUEST OPTIONS (for own requests)
    // ─────────────────────────────────────────────────

    private void showRequestOptions(BloodRequest request) {
        if (getContext() == null) return;

        String[] options = {"Mark as Fulfilled", "Cancel Request", "Delete Request", "Dismiss"};

        new AlertDialog.Builder(requireContext())
                .setTitle("Manage Request")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: // Fulfilled
                            requestHelper.fulfillRequest(request.requestId, "",
                                    new BloodRequestHelper.SimpleCallback() {
                                        @Override
                                        public void onSuccess(String message) {
                                            if (getActivity() != null)
                                                Toast.makeText(getActivity(), "✓ Marked as fulfilled!", Toast.LENGTH_SHORT).show();
                                            loadRequests();
                                        }

                                        @Override
                                        public void onFailure(String error) {
                                            if (getActivity() != null)
                                                Toast.makeText(getActivity(), "Error: " + error, Toast.LENGTH_SHORT).show();
                                        }
                                    });
                            break;

                        case 1: // Cancel
                            requestHelper.cancelRequest(request.requestId,
                                    new BloodRequestHelper.SimpleCallback() {
                                        @Override
                                        public void onSuccess(String message) {
                                            if (getActivity() != null)
                                                Toast.makeText(getActivity(), "Request cancelled", Toast.LENGTH_SHORT).show();
                                            loadRequests();
                                        }

                                        @Override
                                        public void onFailure(String error) {
                                            if (getActivity() != null)
                                                Toast.makeText(getActivity(), "Error: " + error, Toast.LENGTH_SHORT).show();
                                        }
                                    });
                            break;

                        case 2: // Delete
                            new AlertDialog.Builder(requireContext())
                                    .setTitle("Delete Request?")
                                    .setMessage("This cannot be undone.")
                                    .setPositiveButton("Delete", (d, w) -> {
                                        requestHelper.deleteRequest(request.requestId,
                                                new BloodRequestHelper.SimpleCallback() {
                                                    @Override
                                                    public void onSuccess(String message) {
                                                        if (getActivity() != null)
                                                            Toast.makeText(getActivity(), "Deleted", Toast.LENGTH_SHORT).show();
                                                        loadRequests();
                                                    }

                                                    @Override
                                                    public void onFailure(String error) {
                                                        if (getActivity() != null)
                                                            Toast.makeText(getActivity(), "Error: " + error, Toast.LENGTH_SHORT).show();
                                                    }
                                                });
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            break;

                        case 3: // Dismiss
                            break;
                    }
                })
                .show();
    }

    // ─────────────────────────────────────────────────
    // RECYCLERVIEW ADAPTER
    // ─────────────────────────────────────────────────

    private class RequestAdapter extends RecyclerView.Adapter<RequestAdapter.RequestViewHolder> {

        private final List<BloodRequest> requests;

        RequestAdapter(List<BloodRequest> requests) {
            this.requests = requests;
        }

        @NonNull
        @Override
        public RequestViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_blood_request, parent, false);
            return new RequestViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RequestViewHolder holder, int position) {
            BloodRequest request = requests.get(position);

            // Blood group
            holder.tvBloodGroup.setText(request.bloodGroupNeeded != null ?
                    request.bloodGroupNeeded : "?");

            // Hospital name
            holder.tvHospitalName.setText(request.hospitalName != null ?
                    request.hospitalName : "Unknown Hospital");

            // Bags needed
            holder.tvBagsNeeded.setText("  " + request.bagsNeeded +
                    (request.bagsNeeded == 1 ? " Bag Needed" : " Bags Needed"));

            // Urgency badge styling
            String urgency = request.urgencyLevel != null ? request.urgencyLevel : "Normal";
            holder.tvUrgencyBadge.setText(urgency.toUpperCase());

            switch (urgency.toLowerCase()) {
                case "critical":
                    holder.tvUrgencyBadge.setBackgroundResource(R.drawable.badge_urgent);
                    holder.tvBagsNeeded.setTextColor(0xFFB22222);
                    break;
                case "urgent":
                    holder.tvUrgencyBadge.setBackgroundResource(R.drawable.badge_orange);
                    holder.tvBagsNeeded.setTextColor(0xFFFF6F00);
                    break;
                default:
                    holder.tvUrgencyBadge.setBackgroundResource(R.drawable.badge_green);
                    holder.tvBagsNeeded.setTextColor(0xFF2E7D32);
                    break;
            }

            // Meta: distance + time ago
            StringBuilder meta = new StringBuilder();
            if (request.distanceKm > 0) {
                meta.append("📍 ").append(GeoUtils.formatDistance(request.distanceKm));
                meta.append("  •  ");
            }
            meta.append("🕐 ").append(request.getTimeAgo());
            holder.tvRequestMeta.setText(meta.toString());

            // Notes
            if (request.notes != null && !request.notes.isEmpty()) {
                holder.tvNotes.setVisibility(View.VISIBLE);
                holder.tvNotes.setText("📝 " + request.notes);
            } else {
                holder.tvNotes.setVisibility(View.GONE);
            }

            // Seeker name
            holder.tvSeekerName.setText("By: " +
                    (request.seekerName != null ? request.seekerName : "Unknown"));

            // Call button
            holder.btnCall.setOnClickListener(v -> {
                if (request.contactNumber != null && !request.contactNumber.isEmpty()) {
                    Intent intent = new Intent(Intent.ACTION_DIAL);
                    intent.setData(Uri.parse("tel:" + request.contactNumber));
                    startActivity(intent);
                } else {
                    Toast.makeText(getActivity(), "No contact number available", Toast.LENGTH_SHORT).show();
                }
            });

            // Directions button
            holder.btnDirections.setOnClickListener(v -> {
                if (request.latitude != 0.0 && request.longitude != 0.0) {
                    String uri = "google.navigation:q=" + request.latitude + "," + request.longitude;
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
                    intent.setPackage("com.google.android.apps.maps");
                    if (intent.resolveActivity(requireActivity().getPackageManager()) != null) {
                        startActivity(intent);
                    } else {
                        String webUri = "https://www.google.com/maps/dir/?api=1&destination="
                                + request.latitude + "," + request.longitude;
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUri)));
                    }
                } else {
                    Toast.makeText(getActivity(), "Location not available", Toast.LENGTH_SHORT).show();
                }
            });

            // Show action menu only for own requests
            String currentUserId = FirebaseAuth.getInstance().getCurrentUser() != null ?
                    FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

            if (currentUserId.equals(request.seekerId)) {
                holder.btnAction.setVisibility(View.VISIBLE);
                holder.btnAction.setOnClickListener(v -> showRequestOptions(request));
            } else {
                holder.btnAction.setVisibility(View.GONE);
            }
        }

        @Override
        public int getItemCount() {
            return requests.size();
        }

        class RequestViewHolder extends RecyclerView.ViewHolder {
            TextView tvBloodGroup, tvUrgencyBadge, tvBagsNeeded;
            TextView tvHospitalName, tvRequestMeta, tvNotes, tvSeekerName;
            ImageButton btnCall, btnDirections, btnAction;

            RequestViewHolder(@NonNull View itemView) {
                super(itemView);
                tvBloodGroup = itemView.findViewById(R.id.tvRequestBloodGroup);
                tvUrgencyBadge = itemView.findViewById(R.id.tvUrgencyBadge);
                tvBagsNeeded = itemView.findViewById(R.id.tvBagsNeeded);
                tvHospitalName = itemView.findViewById(R.id.tvHospitalName);
                tvRequestMeta = itemView.findViewById(R.id.tvRequestMeta);
                tvNotes = itemView.findViewById(R.id.tvRequestNotes);
                tvSeekerName = itemView.findViewById(R.id.tvSeekerName);
                btnCall = itemView.findViewById(R.id.btnCallSeeker);
                btnDirections = itemView.findViewById(R.id.btnDirections);
                btnAction = itemView.findViewById(R.id.btnRequestAction);
            }
        }
    }
}