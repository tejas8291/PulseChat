package com.example.pulsechat;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class LoginActivity extends Activity {
    static final String PREFS = "pulse_profile";
    static final String KEY_NAME = "name";
    static final String KEY_CONTACT = "contact";

    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private Button loginButton;
    private Button createAccountButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        if (auth.getCurrentUser() != null) {
            openMain();
            return;
        }

        setContentView(R.layout.activity_login);
        UiInsets.apply(this);
        EditText nameInput = findViewById(R.id.nameInput);
        EditText emailInput = findViewById(R.id.emailInput);
        EditText passwordInput = findViewById(R.id.passwordInput);
        loginButton = findViewById(R.id.startButton);
        createAccountButton = findViewById(R.id.createAccountButton);

        loginButton.setOnClickListener(view -> {
            String name = nameInput.getText().toString().trim();
            String email = emailInput.getText().toString().trim().toLowerCase(Locale.ROOT);
            String password = passwordInput.getText().toString().trim();

            if (email.isEmpty() || password.length() < 6) {
                Toast.makeText(this, "Enter email and 6+ character password", Toast.LENGTH_SHORT).show();
                return;
            }

            setAuthButtonsEnabled(false);
            login(name, email, password);
        });

        createAccountButton.setOnClickListener(view -> {
            String name = nameInput.getText().toString().trim();
            String email = emailInput.getText().toString().trim().toLowerCase(Locale.ROOT);
            String password = passwordInput.getText().toString().trim();

            if (name.isEmpty() || email.isEmpty() || password.length() < 6) {
                Toast.makeText(this, "Enter name, email, and 6+ character password", Toast.LENGTH_SHORT).show();
                return;
            }

            setAuthButtonsEnabled(false);
            createAccount(name, email, password);
        });
    }

    private void login(String name, String email, String password) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    saveUserProfile(displayName(name, email), email);
                    openMain();
                })
                .addOnFailureListener(error -> showLoginError(
                        "Login failed. Check email and password. If this is a new account, tap Create account."));
    }

    private void createAccount(String name, String email, String password) {
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    saveUserProfile(displayName(name, email), email);
                    openMain();
                })
                .addOnFailureListener(error -> showLoginError(createAccountMessage(error.getMessage())));
    }

    private void saveUserProfile(String name, String email) {
        if (auth.getCurrentUser() == null) {
            return;
        }

        String uid = auth.getCurrentUser().getUid();
        String safeName = displayName(name, email);
        String avatar = safeName.substring(0, 1).toUpperCase(Locale.ROOT);
        Map<String, Object> user = new HashMap<>();
        user.put("uid", uid);
        user.put("name", safeName);
        user.put("email", email);
        user.put("emailSearch", email);
        user.put("avatar", avatar);
        user.put("status", "online");

        firestore.collection("users").document(uid).set(user, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    saveMessagingToken(uid);
                })
                .addOnFailureListener(error -> {
                    Toast.makeText(this, "Profile sync failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void saveMessagingToken(String uid) {
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> {
                    Map<String, Object> update = new HashMap<>();
                    if (auth.getCurrentUser() != null) {
                        String email = auth.getCurrentUser().getEmail() == null ? "" : auth.getCurrentUser().getEmail().toLowerCase(Locale.ROOT);
                        update.put("uid", uid);
                        update.put("email", email);
                        update.put("emailSearch", email);
                    }
                    update.put("fcmToken", token);
                    firestore.collection("users").document(uid).set(update, SetOptions.merge());
                });
    }

    private void showLoginError(String message) {
        setAuthButtonsEnabled(true);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void setAuthButtonsEnabled(boolean enabled) {
        if (loginButton != null) {
            loginButton.setEnabled(enabled);
        }
        if (createAccountButton != null) {
            createAccountButton.setEnabled(enabled);
        }
    }

    private String createAccountMessage(String firebaseMessage) {
        String message = firebaseMessage == null ? "" : firebaseMessage.toLowerCase(Locale.ROOT);
        if (message.contains("already") || message.contains("collision")) {
            return "This email is already registered. Tap Log in and use the correct password.";
        }
        return firebaseMessage == null || firebaseMessage.isEmpty()
                ? "Could not create account. Please try again."
                : firebaseMessage;
    }

    private String displayName(String name, String email) {
        if (name != null && !name.trim().isEmpty()) {
            return name.trim();
        }
        if (email != null && email.contains("@")) {
            return email.substring(0, email.indexOf("@"));
        }
        return "User";
    }

    private void openMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
