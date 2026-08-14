package com.gp3.bloodconnect;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import com.gp3.bloodconnect.utils.LocationHelper;

import java.util.HashMap;
import java.util.Map;

public class SignUpActivity extends AppCompatActivity {

    private EditText etFullName, etBloodGroup, etPhone, etEmail, etPassword;
    private RadioGroup rgRole;
    private RadioButton rbDonor, rbSeeker;
    private Button btnRegister;
    private TextView tvLoginLink;
    private FirebaseAuth mAuth;
    private DatabaseReference usersRef;
    private LocationHelper locationHelper;

    private double registrationLat = 0.0;
    private double registrationLng = 0.0;

    private static final String DATABASE_URL = "https://blood-connect-cse299-default-rtdb.asia-southeast1.firebasedatabase.app/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sign_up);

        mAuth = FirebaseAuth.getInstance();
        usersRef = FirebaseDatabase.getInstance(DATABASE_URL).getReference("users");
        locationHelper = new LocationHelper(this);

        // Initialize views
        etFullName = findViewById(R.id.etFullName);
        etBloodGroup = findViewById(R.id.etBloodGroup);
        etPhone = findViewById(R.id.etPhone);
        etEmail = findViewById(R.id.etEmailSignUp);
        etPassword = findViewById(R.id.etPasswordSignUp);
        rgRole = findViewById(R.id.rgRole);
        rbDonor = findViewById(R.id.rbDonor);
        rbSeeker = findViewById(R.id.rbSeeker);
        btnRegister = findViewById(R.id.btnRegister);
        tvLoginLink = findViewById(R.id.tvLoginLink);

        btnRegister.setOnClickListener(v -> doRegister());
        tvLoginLink.setOnClickListener(v -> finish());

        // Try to get location during registration
        if (locationHelper.hasLocationPermission()) {
            fetchLocationForRegistration();
        } else {
            locationHelper.requestLocationPermission(this);
        }
    }

    private void fetchLocationForRegistration() {
        locationHelper.getLastKnownLocation(new LocationHelper.LocationResultListener() {
            @Override
            public void onLocationReceived(double latitude, double longitude) {
                registrationLat = latitude;
                registrationLng = longitude;
                Log.d("SIGNUP", "Location captured: " + latitude + ", " + longitude);
            }

            @Override
            public void onLocationError(String error) {
                Log.w("SIGNUP", "Could not get location during registration: " + error);
            }
        });
    }

    private void doRegister() {
        String fullName = etFullName.getText().toString().trim();
        String bloodGroup = etBloodGroup.getText().toString().trim().toUpperCase();
        String phone = etPhone.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        // Get selected role
        String role = rbDonor.isChecked() ? "Donor" : "Seeker";

        // Validation
        if (TextUtils.isEmpty(fullName)) {
            etFullName.setError("Required");
            return;
        }
        if (TextUtils.isEmpty(bloodGroup)) {
            etBloodGroup.setError("Required");
            return;
        }
        if (TextUtils.isEmpty(phone)) {
            etPhone.setError("Required");
            return;
        }
        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Required");
            return;
        }
        if (TextUtils.isEmpty(password) || password.length() < 6) {
            etPassword.setError("Min 6 characters");
            return;
        }

        btnRegister.setEnabled(false);
        btnRegister.setText("Please wait...");

        Log.d("SIGNUP", "Creating account for: " + email + " as " + role);

        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, authTask -> {

                    if (authTask.isSuccessful()) {
                        FirebaseUser firebaseUser = mAuth.getCurrentUser();

                        if (firebaseUser != null) {
                            String odId = firebaseUser.getUid();
                            Log.d("SIGNUP", "Auth success! UID: " + odId);

                            Map<String, Object> userMap = new HashMap<>();
                            userMap.put("userId", odId);
                            userMap.put("fullName", fullName);
                            userMap.put("email", email);
                            userMap.put("contactNumber", phone);
                            userMap.put("role", role);  // "Donor" or "Seeker"
                            userMap.put("bloodGroup", bloodGroup);
                            userMap.put("latitude", registrationLat);
                            userMap.put("longitude", registrationLng);
                            userMap.put("isAvailable", role.equals("Donor")); // Only donors can be available
                            userMap.put("lastDonationDate", "");

                            Log.d("SIGNUP", "Saving to database with role: " + role);

                            usersRef.child(odId).setValue(userMap)
                                    .addOnSuccessListener(unused -> {
                                        Log.d("SIGNUP", "Database save SUCCESS!");
                                        Toast.makeText(this, "Registration successful!",
                                                Toast.LENGTH_SHORT).show();
                                        goToDashboard();
                                    })
                                    .addOnFailureListener(e -> {
                                        Log.e("SIGNUP", "Database save FAILED: " + e.getMessage());
                                        Toast.makeText(this,
                                                "Account created! (DB sync later)",
                                                Toast.LENGTH_SHORT).show();
                                        goToDashboard();
                                    });
                        }
                    } else {
                        resetButton();
                        String error = authTask.getException() != null ?
                                authTask.getException().getMessage() : "Registration failed";
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void goToDashboard() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void resetButton() {
        btnRegister.setEnabled(true);
        btnRegister.setText("Register");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LocationHelper.LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                fetchLocationForRegistration();
            }
        }
    }
}