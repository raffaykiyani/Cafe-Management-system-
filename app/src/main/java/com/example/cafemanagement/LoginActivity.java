package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.firebase.auth.FirebaseAuth;

import org.json.JSONObject;

public class LoginActivity extends AppCompatActivity {

    private static final String DEMO_EMAIL = "staff@cafehouse.local";
    private static final String DEMO_PASSWORD = "Cafe@1234";

    private TextView tabSignIn;
    private TextView tabSignUp;
    private TextView txtAuthHeading;
    private TextView txtAuthSubheading;

    private LinearLayout layoutAuthError;
    private TextView txtAuthError;
    private LinearLayout layoutRegisterFields;

    private EditText edtAuthName;
    private Spinner spinnerAuthRole;
    private EditText edtAuthEmail;
    private EditText edtAuthPassword;
    private ImageView btnTogglePassword;
    private CheckBox chkRememberMe;

    private Button btnAuthSubmit;
    private ProgressBar progressAuth;
    private TextView btnFillDemo;

    private boolean isSignUpMode = false;
    private boolean isPasswordVisible = false;
    private boolean isLoading = false;

    private SessionManager sessionManager;

    private final String[] staffRoles = {
            "Café Staff",
            "Administrator"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ApiClient.init(this);
        sessionManager = SessionManager.getInstance(this);

        boolean fromSplashContinue = getIntent().getBooleanExtra(
                SplashActivity.EXTRA_FROM_SPLASH_CONTINUE, false);

        boolean shouldVerifyExisting = !fromSplashContinue
                && sessionManager.hasSession()
                && !sessionManager.isAccessTokenExpired();

        if (!shouldVerifyExisting && !fromSplashContinue && FirebaseAuth.getInstance().getCurrentUser() != null) {
            FirebaseAuth.getInstance().signOut();
            sessionManager.clearSession();
        }

        setContentView(R.layout.activity_login);

        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));
        getWindow().getDecorView().setSystemUiVisibility(0);

        initializeViews();
        com.example.cafemanagement.motion.LottieHookHelper.bindOptionalAsset(
                findViewById(R.id.lottieLoginEspresso),
                findViewById(R.id.imgLoginEspressoFallback),
                "login_espresso.json",
                R.drawable.ic_coffee_cup
        );
        setupRoleSpinner();
        setupListeners();

        // Verify active Firebase session against Firestore (checks role, active, approved, deleted)
        if (shouldVerifyExisting) {
            verifyAndEnterDashboard();
        }
    }

    private void initializeViews() {
        tabSignIn = findViewById(R.id.tabSignIn);
        tabSignUp = findViewById(R.id.tabSignUp);
        txtAuthHeading = findViewById(R.id.txtAuthHeading);
        txtAuthSubheading = findViewById(R.id.txtAuthSubheading);

        layoutAuthError = findViewById(R.id.layoutAuthError);
        txtAuthError = findViewById(R.id.txtAuthError);
        layoutRegisterFields = findViewById(R.id.layoutRegisterFields);

        edtAuthName = findViewById(R.id.edtAuthName);
        spinnerAuthRole = findViewById(R.id.spinnerAuthRole);
        edtAuthEmail = findViewById(R.id.edtAuthEmail);
        edtAuthPassword = findViewById(R.id.edtAuthPassword);
        btnTogglePassword = findViewById(R.id.btnTogglePassword);
        chkRememberMe = findViewById(R.id.chkRememberMe);

        btnAuthSubmit = findViewById(R.id.btnAuthSubmit);
        progressAuth = findViewById(R.id.progressAuth);
        btnFillDemo = findViewById(R.id.btnFillDemo);
    }

    private void setupRoleSpinner() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                staffRoles
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerAuthRole.setAdapter(adapter);
    }

    private void setupListeners() {
        tabSignIn.setOnClickListener(v -> switchMode(false));
        tabSignUp.setOnClickListener(v -> switchMode(true));

        btnTogglePassword.setOnClickListener(v -> togglePasswordVisibility());

        btnFillDemo.setOnClickListener(v -> {
            switchMode(false);
            hideError();
            edtAuthEmail.setText(DEMO_EMAIL);
            edtAuthPassword.setText(DEMO_PASSWORD);
            edtAuthPassword.setSelection(DEMO_PASSWORD.length());
        });

        View btnForgot = findViewById(R.id.btnForgotPassword);
        if (btnForgot != null) {
            btnForgot.setOnClickListener(v -> sendPasswordReset());
        }

        btnAuthSubmit.setOnClickListener(v -> submitAuth());
    }

    private void sendPasswordReset() {
        hideError();
        String email = edtAuthEmail.getText().toString().trim();
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showError("Enter your account email above to receive a password reset link.");
            edtAuthEmail.requestFocus();
            return;
        }
        setLoading(true);
        FirebaseAuth.getInstance().sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    Toast.makeText(this, "Password reset email sent to " + email, Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    showError(e.getMessage() != null ? e.getMessage() : "Unable to send password reset email.");
                });
    }

    private void switchMode(boolean signUp) {
        if (isLoading) return;
        isSignUpMode = signUp;
        hideError();

        if (isSignUpMode) {
            tabSignUp.setBackgroundResource(R.drawable.bg_order_dark_button);
            tabSignUp.setTextColor(Color.parseColor("#0D0A09"));
            tabSignIn.setBackground(null);
            tabSignIn.setTextColor(Color.parseColor("#C8B9AC"));

            layoutRegisterFields.setVisibility(View.VISIBLE);
            txtAuthHeading.setText("Create Staff Account");
            txtAuthSubheading.setText("Register your café staff profile with Firebase Authentication.");
            btnAuthSubmit.setText("Create Account");
        } else {
            tabSignIn.setBackgroundResource(R.drawable.bg_order_dark_button);
            tabSignIn.setTextColor(Color.parseColor("#0D0A09"));
            tabSignUp.setBackground(null);
            tabSignUp.setTextColor(Color.parseColor("#C8B9AC"));

            layoutRegisterFields.setVisibility(View.GONE);
            txtAuthHeading.setText("Welcome Back");
            txtAuthSubheading.setText("Sign in to manage orders, tables, menu & live AI vision.");
            btnAuthSubmit.setText("Sign In");
        }
    }

    private void togglePasswordVisibility() {
        int cursor = edtAuthPassword.getSelectionEnd();
        isPasswordVisible = !isPasswordVisible;

        if (isPasswordVisible) {
            edtAuthPassword.setTransformationMethod(
                    HideReturnsTransformationMethod.getInstance()
            );
            btnTogglePassword.setImageResource(R.drawable.ic_eye_open);
        } else {
            edtAuthPassword.setTransformationMethod(
                    PasswordTransformationMethod.getInstance()
            );
            btnTogglePassword.setImageResource(R.drawable.ic_eye_off);
        }

        if (cursor >= 0 && cursor <= edtAuthPassword.getText().length()) {
            edtAuthPassword.setSelection(cursor);
        }
    }

    private void verifyAndEnterDashboard() {
        setLoading(true);
        ApiClient.verifySession(new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                if (isFinishing() || isDestroyed()) return;
                sessionManager.saveSessionFromResponse(result, sessionManager.isRememberMe());
                setLoading(false);
                navigateToDashboard();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);
                sessionManager.clearSession();
                FirebaseAuth.getInstance().signOut();
                if (message != null && !message.trim().isEmpty()) {
                    showError(message);
                }
            }
        });
    }

    private void submitAuth() {
        if (isLoading) return;
        hideError();

        String email = edtAuthEmail.getText().toString().trim();
        String password = edtAuthPassword.getText().toString();
        boolean remember = chkRememberMe.isChecked();

        if (isSignUpMode) {
            String name = edtAuthName.getText().toString().trim();
            if (name.length() < 2) {
                showError("Please enter your full name (at least 2 characters).");
                edtAuthName.requestFocus();
                return;
            }
        }

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showError("Please enter a valid email address.");
            edtAuthEmail.requestFocus();
            return;
        }

        if (password.isEmpty()) {
            showError("Please enter your password.");
            edtAuthPassword.requestFocus();
            return;
        }

        if (isSignUpMode && password.length() < 6) {
            showError("Password must be at least 6 characters long.");
            edtAuthPassword.requestFocus();
            return;
        }

        setLoading(true);

        ApiClient.Callback<JSONObject> authCallback = new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                if (isFinishing() || isDestroyed()) return;
                sessionManager.saveSessionFromResponse(result, remember);
                setLoading(false);

                String displayName = sessionManager.getName().isEmpty()
                        ? "Staff Member" : sessionManager.getName();
                Toast.makeText(
                        LoginActivity.this,
                        "Welcome, " + displayName + "!",
                        Toast.LENGTH_SHORT
                ).show();
                navigateToDashboard();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);
                showError(message != null && !message.isEmpty()
                        ? message
                        : "Authentication failed. Please check your credentials and internet connection.");
            }
        };

        if (isSignUpMode) {
            String name = edtAuthName.getText().toString().trim();
            String role = spinnerAuthRole.getSelectedItem().toString();
            ApiClient.register(name, email, password, role, authCallback);
        } else {
            ApiClient.login(email, password, authCallback);
        }
    }

    private void setLoading(boolean loading) {
        isLoading = loading;
        btnAuthSubmit.setEnabled(!loading);
        btnAuthSubmit.setText(loading
                ? ""
                : (isSignUpMode ? "Create Account" : "Sign In"));
        progressAuth.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void showError(String message) {
        txtAuthError.setText(message);
        layoutAuthError.setVisibility(View.VISIBLE);
    }

    private void hideError() {
        layoutAuthError.setVisibility(View.GONE);
    }

    private void navigateToDashboard() {
        Class<?> target = sessionManager.isAdmin()
                ? com.example.cafemanagement.admin.AdminDashboardActivity.class
                : MainActivity.class;
        Intent intent = new Intent(LoginActivity.this, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
