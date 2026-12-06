package com.example.pulsechat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class UsersActivity extends Activity {
    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private ListenerRegistration usersRegistration;
    private final List<com.google.firebase.firestore.DocumentSnapshot> loadedUsers = new ArrayList<>();
    private LinearLayout usersList;
    private String currentUid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_users);
        UiInsets.apply(this);

        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        if (auth.getCurrentUser() == null) {
            finish();
            return;
        }

        currentUid = auth.getCurrentUser().getUid();
        usersList = findViewById(R.id.usersList);
        findViewById(R.id.addUserButton).setOnClickListener(view -> showFindUserDialog());
        findViewById(R.id.createGroupButton).setOnClickListener(view -> createGroup());
        listenForUsers();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ensureOwnUserDocument();
    }

    private void listenForUsers() {
        if (usersRegistration != null) {
            usersRegistration.remove();
        }

        usersList.removeAllViews();
        addUserRow("", "P", "Loading users...", "", "Please wait", false);
        usersRegistration = firestore.collection("users")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        usersList.removeAllViews();
                        addUserRow("", "!", "Could not load users", error.getMessage(), "Check Firestore rules/internet", false);
                        Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    }

                    usersList.removeAllViews();
                    loadedUsers.clear();
                    int visibleUsers = 0;
                    if (snapshot != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                            loadedUsers.add(doc);
                            String uid = doc.getId();
                            if (uid.equals(currentUid)) {
                                continue;
                            }

                            String name = value(doc, "name", value(doc, "displayName", "User"));
                            String email = searchableEmail(doc);
                            String displayEmail = email.isEmpty() ? "Profile missing email - open latest APK on that phone" : email;
                            String avatar = value(doc, "avatar", name.substring(0, 1).toUpperCase(Locale.ROOT));
                            String status = value(doc, "status", "online");
                            addUserRow(uid, avatar, name, displayEmail, status, true);
                            visibleUsers++;
                        }
                    }

                    if (visibleUsers == 0) {
                        addUserRow("", "P", "No other users yet", "Install/login on another phone first", "Waiting", false);
                    }
                });
    }

    private void ensureOwnUserDocument() {
        if (auth.getCurrentUser() == null) {
            return;
        }

        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(doc -> {
                    String email = auth.getCurrentUser().getEmail() == null ? "" : auth.getCurrentUser().getEmail();
                    email = email.toLowerCase(Locale.ROOT);
                    String fallbackName = email.isEmpty() ? "User" : email.split("@")[0];
                    String name = value(doc, "name", fallbackName);
                    Map<String, Object> user = new HashMap<>();
                    user.put("uid", currentUid);
                    user.put("name", name);
                    user.put("email", email);
                    user.put("emailSearch", normalize(email));
                    user.put("avatar", value(doc, "avatar", firstLetter(name)));
                    user.put("status", value(doc, "status", "online"));
                    firestore.collection("users").document(currentUid).set(user, SetOptions.merge());
                });
    }

    private void showFindUserDialog() {
        EditText input = new EditText(this);
        input.setHint("Enter user email");
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("Find User")
                .setView(input)
                .setPositiveButton("Find", (dialog, which) -> findUserByEmail(input.getText().toString().trim().toLowerCase(Locale.ROOT)))
                .setNegativeButton("Cancel", null)
                .show();
    }   

    private void findUserByEmail(String email) {
        final String normalizedEmail = normalize(email);
        if (normalizedEmail.isEmpty()) {
            Toast.makeText(this, "Enter email", Toast.LENGTH_SHORT).show();
            return;
        }

        com.google.firebase.firestore.DocumentSnapshot loadedUser = findLoadedUser(normalizedEmail);
        if (loadedUser != null) {
            openFoundUser(loadedUser, normalizedEmail);
            return;
        }

        firestore.collection("users")
                .get()
                .addOnSuccessListener(snapshot -> {
                    com.google.firebase.firestore.DocumentSnapshot foundUser = findMatchingUser(snapshot.getDocuments(), normalizedEmail);
                    if (foundUser != null) {
                        openFoundUser(foundUser, normalizedEmail);
                        return;
                    }

                    Toast.makeText(this, "No matching email in Firestore users. Checked " + snapshot.size() + " user documents.", Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private com.google.firebase.firestore.DocumentSnapshot findLoadedUser(String email) {
        return findMatchingUser(loadedUsers, email);
    }

    private com.google.firebase.firestore.DocumentSnapshot findMatchingUser(
            List<com.google.firebase.firestore.DocumentSnapshot> users,
            String email) {
        String normalizedEmail = normalize(email);
        for (com.google.firebase.firestore.DocumentSnapshot user : users) {
            if (user.getId().equals(currentUid)) {
                continue;
            }

            if (normalizedEmail.equals(normalize(user.getId()))
                    || normalizedEmail.equals(normalize(value(user, "email", "")))
                    || normalizedEmail.equals(normalize(value(user, "emailSearch", "")))
                    || normalizedEmail.equals(normalize(value(user, "contact", "")))
                    || normalizedEmail.equals(normalize(value(user, "Email", "")))
                    || normalizedEmail.equals(normalize(value(user, "userEmail", "")))
                    || normalizedEmail.equals(normalize(value(user, "emailAddress", "")))
                    || normalizedEmail.equals(normalize(value(user, "mail", "")))) {
                return user;
            }
        }
        return null;
    }

    private void openFoundUser(com.google.firebase.firestore.DocumentSnapshot user, String fallbackName) {
        if (user.getId().equals(currentUid)) {
            Toast.makeText(this, "This is your own account", Toast.LENGTH_SHORT).show();
            return;
        }
        openDirectChat(user.getId(), value(user, "name", fallbackName));
    }

    private void addUserRow(String uid, String avatar, String name, String email, String status, boolean clickable) {
        TextView row = new TextView(this);
        row.setText(avatar + "   " + name + "\n" + status + " - " + email);
        row.setTextColor(Color.rgb(23, 32, 38));
        row.setTextSize(16);
        row.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(roundRect(Color.WHITE, dp(8)));
        if (clickable) {
            row.setOnClickListener(view -> openDirectChat(uid, name));
        }

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(10));
        usersList.addView(row, params);
    }

    private void openDirectChat(String otherUid, String otherName) {
        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(currentUser -> {
                    String currentName = value(currentUser, "name", "User");
                    String chatId = directChatId(currentUid, otherUid);
                    List<String> memberIds = new ArrayList<>();
                    memberIds.add(currentUid);
                    memberIds.add(otherUid);

                    Map<String, Object> titleByUid = new HashMap<>();
                    titleByUid.put(currentUid, otherName);
                    titleByUid.put(otherUid, currentName);

                    Map<String, Object> chat = new HashMap<>();
                    chat.put("type", "direct");
                    chat.put("title", otherName);
                    chat.put("titleByUid", titleByUid);
                    chat.put("memberIds", memberIds);
                    chat.put("updatedAt", FieldValue.serverTimestamp());

                    firestore.collection("chats").document(chatId).set(chat, SetOptions.merge())
                            .addOnSuccessListener(unused -> {
                                startActivity(new Intent(this, MainActivity.class));
                                finish();
                            })
                            .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void createGroup() {
        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(doc -> {
                    String name = value(doc, "name", "User");
                    List<String> memberIds = new ArrayList<>();
                    memberIds.add(currentUid);

                    Map<String, Object> chat = new HashMap<>();
                    chat.put("type", "group");
                    chat.put("title", name + "'s Group");
                    chat.put("memberIds", memberIds);
                    chat.put("lastMessage", "Group created");
                    chat.put("updatedAt", FieldValue.serverTimestamp());

                    firestore.collection("chats").add(chat)
                            .addOnSuccessListener(ref -> {
                                Intent intent = new Intent(this, GroupMembersActivity.class);
                                intent.putExtra(GroupMembersActivity.EXTRA_CONVERSATION_ID, ref.getId());
                                intent.putExtra(GroupMembersActivity.EXTRA_GROUP_NAME, name + "'s Group");
                                startActivity(intent);
                                finish();
                            })
                            .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    static String directChatId(String one, String two) {
        return one.compareTo(two) < 0 ? one + "_" + two : two + "_" + one;
    }

    private static String value(com.google.firebase.firestore.DocumentSnapshot doc, String key, String fallback) {
        String value = doc.getString(key);
        return value == null || value.isEmpty() ? fallback : value;
    }

    private static String searchableEmail(com.google.firebase.firestore.DocumentSnapshot doc) {
        String email = value(doc, "email", "");
        if (!email.isEmpty()) {
            return email;
        }
        email = value(doc, "Email", "");
        if (!email.isEmpty()) {
            return email;
        }
        email = value(doc, "userEmail", "");
        if (!email.isEmpty()) {
            return email;
        }
        email = value(doc, "emailAddress", "");
        if (!email.isEmpty()) {
            return email;
        }
        email = value(doc, "contact", "");
        return email;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String firstLetter(String value) {
        return value == null || value.isEmpty() ? "U" : value.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        if (usersRegistration != null) {
            usersRegistration.remove();
        }
        super.onDestroy();
    }
}
