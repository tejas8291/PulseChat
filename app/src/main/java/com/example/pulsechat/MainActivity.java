package com.example.pulsechat;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.FirebaseApp;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String CHANNEL_ID = "pulse_chat_messages";
    private static final int NOTIFICATION_PERMISSION_CODE = 24;
    private static final int IMAGE_PICK_CODE = 38;

    private final List<Conversation> conversations = new ArrayList<>();
    private final List<DocumentSnapshot> loadedUsers = new ArrayList<>();
    private final Map<String, String> chatNotificationSignals = new HashMap<>();
    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private FirebaseStorage storage;
    private ListenerRegistration chatsRegistration;
    private ListenerRegistration messagesRegistration;
    private ListenerRegistration usersRegistration;
    private View chatsTab;
    private View usersTab;
    private View profileTab;
    private View activeChatHeader;
    private TextView screenTitle;
    private Button topActionButton;
    private View navChatsItem;
    private View navUsersItem;
    private View navProfileItem;
    private ImageView navChatsIcon;
    private ImageView navUsersIcon;
    private ImageView navProfileIcon;
    private TextView navChatsLabel;
    private TextView navUsersLabel;
    private TextView navProfileLabel;
    private LinearLayout chatList;
    private LinearLayout usersList;
    private LinearLayout messagesList;
    private TextView activeName;
    private TextView activeStatus;
    private TextView activeAvatar;
    private TextView usersSummary;
    private TextView profileAvatar;
    private TextView profileName;
    private TextView profileEmail;
    private TextView profileNotificationStatus;
    private EditText searchInput;
    private EditText usersSearchInput;
    private EditText messageInput;
    private ScrollView messageScroll;
    private String currentUid;
    private String pendingChatId;
    private int activeIndex = 0;
    private int previousMessageCount = 0;
    private int currentTab = 0;

    private final int ink = Color.rgb(23, 32, 38);
    private final int accent = Color.rgb(15, 139, 141);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        String storageBucket = getString(R.string.google_storage_bucket);
        storage = storageBucket.isEmpty()
                ? FirebaseStorage.getInstance()
                : FirebaseStorage.getInstance("gs://" + storageBucket);

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        currentUid = user.getUid();

        setContentView(R.layout.activity_main);
        UiInsets.apply(this);
        bindViews();
        createNotificationChannel();
        requestNotificationPermission();
        ensureCurrentUserDocument();
        saveMessagingToken();
        setupActions();
        listenForChats();
    }

    private void bindViews() {
        chatsTab = findViewById(R.id.chatsTab);
        usersTab = findViewById(R.id.usersTab);
        profileTab = findViewById(R.id.profileTab);
        activeChatHeader = findViewById(R.id.activeChatHeader);
        screenTitle = findViewById(R.id.screenTitle);
        topActionButton = findViewById(R.id.topActionButton);
        navChatsItem = findViewById(R.id.navChatsItem);
        navUsersItem = findViewById(R.id.navUsersItem);
        navProfileItem = findViewById(R.id.navProfileItem);
        navChatsIcon = findViewById(R.id.navChatsIcon);
        navUsersIcon = findViewById(R.id.navUsersIcon);
        navProfileIcon = findViewById(R.id.navProfileIcon);
        navChatsLabel = findViewById(R.id.navChatsLabel);
        navUsersLabel = findViewById(R.id.navUsersLabel);
        navProfileLabel = findViewById(R.id.navProfileLabel);
        chatList = findViewById(R.id.chatList);
        usersList = findViewById(R.id.usersList);
        messagesList = findViewById(R.id.messagesList);
        activeName = findViewById(R.id.activeName);
        activeStatus = findViewById(R.id.activeStatus);
        activeAvatar = findViewById(R.id.activeAvatar);
        usersSummary = findViewById(R.id.usersSummary);
        profileAvatar = findViewById(R.id.profileAvatar);
        profileName = findViewById(R.id.profileName);
        profileEmail = findViewById(R.id.profileEmail);
        profileNotificationStatus = findViewById(R.id.profileNotificationStatus);
        searchInput = findViewById(R.id.searchInput);
        usersSearchInput = findViewById(R.id.usersSearchInput);
        messageInput = findViewById(R.id.messageInput);
        messageScroll = findViewById(R.id.messageScroll);
    }

    private void setupActions() {
        topActionButton.setOnClickListener(view -> handleTopAction());
        navChatsItem.setOnClickListener(view -> showTab(0));
        navUsersItem.setOnClickListener(view -> showTab(1));
        navProfileItem.setOnClickListener(view -> showTab(2));
        findViewById(R.id.createGroupButton).setOnClickListener(view -> createGroup());
        findViewById(R.id.editProfileButton).setOnClickListener(view -> showEditProfileDialog());
        findViewById(R.id.profileLogoutButton).setOnClickListener(view -> logout());
        findViewById(R.id.attachButton).setOnClickListener(view -> openImagePicker());
        findViewById(R.id.sendButton).setOnClickListener(view -> sendTextMessage());
        messageInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTextMessage();
                return true;
            }
            return false;
        });
        searchInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                renderChatList();
            }
        });
        usersSearchInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                renderUsers();
            }
        });
        showTab(0);
    }

    private void handleTopAction() {
        if (currentTab == 0) {
            if (!conversations.isEmpty()
                    && activeIndex < conversations.size()
                    && conversations.get(activeIndex).type.equals("group")) {
                openGroupMembers(conversations.get(activeIndex));
                return;
            }
            showTab(1);
            return;
        }
        if (currentTab == 1) {
            showFindUserDialog();
            return;
        }
        logout();
    }

    private void showTab(int tab) {
        currentTab = tab;
        chatsTab.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        usersTab.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        profileTab.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);

        styleNavItem(navChatsItem, navChatsIcon, navChatsLabel, tab == 0);
        styleNavItem(navUsersItem, navUsersIcon, navUsersLabel, tab == 1);
        styleNavItem(navProfileItem, navProfileIcon, navProfileLabel, tab == 2);

        if (tab == 0) {
            screenTitle.setText("Chats");
            updateChatTopAction();
        } else if (tab == 1) {
            screenTitle.setText("Users");
            topActionButton.setVisibility(View.GONE);
            listenForUsers();
        } else {
            screenTitle.setText("Profile");
            topActionButton.setVisibility(View.GONE);
            renderProfile();
        }
    }

    private void styleNavItem(View item, ImageView icon, TextView label, boolean selected) {
        int color = selected ? Color.WHITE : ink;
        item.setBackground(roundRect(selected ? accent : Color.WHITE, dp(8)));
        icon.setColorFilter(color);
        label.setTextColor(color);
    }

    private void updateChatTopAction() {
        if (currentTab != 0) {
            return;
        }
        boolean groupSelected = !conversations.isEmpty()
                && activeIndex < conversations.size()
                && conversations.get(activeIndex).type.equals("group");
        topActionButton.setVisibility(groupSelected ? View.VISIBLE : View.GONE);
        topActionButton.setText("Members");
    }

    private void listenForChats() {
        if (chatsRegistration != null) {
            chatsRegistration.remove();
        }

        chatsRegistration = firestore.collection("chats")
                .whereArrayContains("memberIds", currentUid)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    }

                    conversations.clear();
                    if (snapshots != null) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            handleIncomingChatNotification(doc);
                            Conversation conversation = Conversation.fromDocument(doc, currentUid);
                            if (!conversation.hiddenForMe) {
                                conversations.add(conversation);
                            }
                        }
                    }

                    if (conversations.isEmpty()) {
                        if (messagesRegistration != null) {
                            messagesRegistration.remove();
                            messagesRegistration = null;
                        }
                        activeIndex = 0;
                        previousMessageCount = 0;
                        clearMessages();
                        renderChatList();
                        return;
                    }

                    if (pendingChatId != null) {
                        for (int i = 0; i < conversations.size(); i++) {
                            if (conversations.get(i).id.equals(pendingChatId)) {
                                activeIndex = i;
                                pendingChatId = null;
                                break;
                            }
                        }
                    }
                    if (activeIndex >= conversations.size()) {
                        activeIndex = 0;
                    }
                    renderChatList();
                });
    }

    private void handleIncomingChatNotification(DocumentSnapshot doc) {
        String lastSenderId = value(doc, "lastSenderId", "");
        String lastMessage = value(doc, "lastMessage", "");
        if (lastSenderId.isEmpty() || lastMessage.isEmpty()) {
            chatNotificationSignals.put(doc.getId(), "");
            return;
        }

        Object updatedAt = doc.get("updatedAt");
        String signal = lastSenderId + "|" + lastMessage + "|" + String.valueOf(updatedAt);
        String previousSignal = chatNotificationSignals.get(doc.getId());
        chatNotificationSignals.put(doc.getId(), signal);
        if (previousSignal == null || previousSignal.equals(signal) || lastSenderId.equals(currentUid)) {
            return;
        }

        Conversation conversation = Conversation.fromDocument(doc, currentUid);
        showMessageNotification(conversation.name, lastMessage, Math.abs(doc.getId().hashCode()));
    }

    private void listenForMessages(String chatId) {
        if (messagesRegistration != null) {
            messagesRegistration.remove();
        }
        previousMessageCount = 0;

        messagesRegistration = firestore.collection("chats")
                .document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    }

                    if (conversations.isEmpty()
                            || activeIndex >= conversations.size()
                            || !conversations.get(activeIndex).id.equals(chatId)) {
                        return;
                    }

                    Conversation conversation = conversations.get(activeIndex);
                    conversation.messages.clear();
                    if (snapshots != null) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            conversation.messages.add(Message.fromDocument(doc, currentUid));
                        }
                    }

                    if (conversation.messages.size() > previousMessageCount && previousMessageCount > 0) {
                        Message newest = conversation.messages.get(conversation.messages.size() - 1);
                        if (!newest.mine) {
                            showMessageNotification(conversation.name, newest.previewText(), activeIndex);
                        }
                    }
                    previousMessageCount = conversation.messages.size();
                    renderMessages();
                });
    }

    private void clearMessages() {
        activeName.setText("No chats yet");
        activeStatus.setText("Open Users to start a real Firebase chat");
        activeAvatar.setText("P");
        activeChatHeader.setVisibility(View.GONE);
        updateChatTopAction();
        messagesList.removeAllViews();
    }

    private void renderChatList() {
        chatList.removeAllViews();
        String query = normalize(searchInput.getText().toString());
        int shown = 0;

        for (int i = 0; i < conversations.size(); i++) {
            Conversation conversation = conversations.get(i);
            if (!conversation.matches(query)) {
                continue;
            }

            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            row.setBackground(roundRect(i == activeIndex ? accent : Color.WHITE, dp(8)));

            TextView avatar = new TextView(this);
            avatar.setText(conversation.avatar);
            avatar.setTextSize(15);
            avatar.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            avatar.setTextColor(i == activeIndex ? accent : Color.WHITE);
            avatar.setGravity(Gravity.CENTER);
            avatar.setBackground(roundRect(i == activeIndex ? Color.WHITE : accent, dp(20)));
            row.addView(avatar, new LinearLayout.LayoutParams(dp(38), dp(38)));

            TextView title = new TextView(this);
            title.setText(conversation.listText());
            title.setTextSize(14);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(i == activeIndex ? Color.WHITE : ink);
            title.setGravity(Gravity.CENTER_VERTICAL);
            title.setPadding(dp(12), 0, 0, 0);
            title.setSingleLine(false);
            row.addView(title, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView delete = new TextView(this);
            delete.setText("Delete");
            delete.setTextSize(12);
            delete.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            delete.setTextColor(i == activeIndex ? Color.WHITE : Color.rgb(188, 64, 64));
            delete.setGravity(Gravity.CENTER);
            delete.setPadding(dp(10), 0, dp(10), 0);
            if (conversation.unread > 0) {
                TextView badge = new TextView(this);
                badge.setText(conversation.unread > 99 ? "99+" : String.valueOf(conversation.unread));
                badge.setTextSize(11);
                badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                badge.setTextColor(i == activeIndex ? accent : Color.WHITE);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(roundRect(i == activeIndex ? Color.WHITE : accent, dp(14)));
                LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(30), dp(26));
                badgeParams.setMargins(dp(6), 0, dp(4), 0);
                row.addView(badge, badgeParams);
            }
            row.addView(delete, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)));

            final int index = i;
            row.setOnClickListener(view -> {
                activeIndex = index;
                renderChatList();
                openChatScreen(conversations.get(activeIndex));
            });
            delete.setOnClickListener(view -> confirmDeleteChat(conversations.get(index)));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, 0, dp(8));
            chatList.addView(row, params);
            shown++;
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText(conversations.isEmpty() ? "No chats yet. Open Users to start." : "No matching chats");
            empty.setTextColor(ink);
            empty.setTextSize(14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(20), dp(12), dp(20));
            empty.setBackground(roundRect(Color.WHITE, dp(8)));
            chatList.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private void listenForUsers() {
        if (usersRegistration != null) {
            return;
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

                    loadedUsers.clear();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            loadedUsers.add(doc);
                        }
                    }

                    renderUsers();
                });
    }

    private void renderUsers() {
        usersList.removeAllViews();
        String query = normalize(usersSearchInput.getText().toString());
        int visibleUsers = 0;

        for (DocumentSnapshot doc : loadedUsers) {
            String userUid = userUid(doc);
            if (userUid.equals(currentUid)) {
                continue;
            }

            String name = value(doc, "name", value(doc, "displayName", "User"));
            String email = searchableEmail(doc);
            String status = presenceText(doc);
            String searchable = normalize(name + " " + email + " " + status);
            if (!query.isEmpty() && !searchable.contains(query)) {
                continue;
            }

            String displayEmail = email.isEmpty() ? "Profile missing email - open latest APK on that phone" : email;
            String avatar = value(doc, "avatar", firstLetter(name));
            addUserRow(userUid, avatar, name, displayEmail, status, !userUid.isEmpty());
            visibleUsers++;
        }

        if (visibleUsers == 0) {
            String projectId = FirebaseApp.getInstance().getOptions().getProjectId();
            String message = loadedUsers.isEmpty()
                    ? "Project: " + projectId
                    : "Try another name or email";
            usersSummary.setText(query.isEmpty() ? "No contacts available" : "No contacts match your search");
            addUserRow("", "P", query.isEmpty() ? "No other users visible" : "No matching users",
                    message, "Firestore users docs: " + loadedUsers.size(), false);
        } else {
            usersSummary.setText(query.isEmpty()
                    ? visibleUsers + " contacts available"
                    : visibleUsers + " matching contacts");
        }
    }

    private void addUserRow(String uid, String avatar, String name, String email, String status, boolean clickable) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(roundRect(Color.WHITE, dp(8)));

        TextView avatarView = new TextView(this);
        avatarView.setText(firstLetter(avatar));
        avatarView.setTextColor(Color.WHITE);
        avatarView.setTextSize(16);
        avatarView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        avatarView.setGravity(Gravity.CENTER);
        avatarView.setBackground(roundRect(accent, dp(20)));
        row.addView(avatarView, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, dp(8), 0);

        TextView nameView = new TextView(this);
        nameView.setText(name);
        nameView.setTextColor(ink);
        nameView.setTextSize(16);
        nameView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nameView.setSingleLine(true);
        info.addView(nameView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView emailView = new TextView(this);
        emailView.setText(email);
        emailView.setTextColor(Color.rgb(105, 116, 125));
        emailView.setTextSize(13);
        emailView.setSingleLine(true);
        info.addView(emailView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView statusView = new TextView(this);
        statusView.setText(status);
        statusView.setTextColor(accent);
        statusView.setTextSize(12);
        statusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        statusView.setSingleLine(true);
        info.addView(statusView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        row.addView(info, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        if (clickable) {
            row.setOnClickListener(view -> openDirectChat(uid, name));

            TextView chat = new TextView(this);
            chat.setText("Chat");
            chat.setTextSize(12);
            chat.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            chat.setTextColor(Color.WHITE);
            chat.setGravity(Gravity.CENTER);
            chat.setBackground(roundRect(accent, dp(8)));
            chat.setOnClickListener(view -> openDirectChat(uid, name));
            row.addView(chat, new LinearLayout.LayoutParams(dp(54), dp(34)));

        }

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(10));
        usersList.addView(row, params);
    }

    private void confirmDeleteDirectUser(String otherUid, String name) {
        new AlertDialog.Builder(this)
                .setTitle("Delete chat?")
                .setMessage("This removes your direct chat with " + name + " from the Chats list. The user profile stays in Users.")
                .setPositiveButton("Delete", (dialog, which) -> deleteDirectChatForMe(otherUid, name))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteDirectChatForMe(String otherUid, String name) {
        String chatId = directChatId(currentUid, otherUid);
        firestore.collection("chats").document(chatId).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        Toast.makeText(this, "No chat with " + name + " yet", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    firestore.collection("chats").document(chatId)
                            .update("hiddenBy", FieldValue.arrayUnion(currentUid))
                            .addOnSuccessListener(unused -> Toast.makeText(this, "Chat deleted from your list", Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(error -> Toast.makeText(this, "Delete failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
                })
                .addOnFailureListener(error -> Toast.makeText(this, "Delete failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void showFindUserDialog() {
        EditText input = new EditText(this);
        input.setHint("Enter user email");
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("Find User")
                .setView(input)
                .setPositiveButton("Find", (dialog, which) -> findUserByEmail(input.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void findUserByEmail(String email) {
        final String normalizedEmail = normalize(email);
        if (normalizedEmail.isEmpty()) {
            Toast.makeText(this, "Enter email", Toast.LENGTH_SHORT).show();
            return;
        }

        DocumentSnapshot loadedUser = findMatchingUser(loadedUsers, normalizedEmail);
        if (loadedUser != null) {
            openFoundUser(loadedUser, normalizedEmail);
            return;
        }

        firestore.collection("users")
                .get()
                .addOnSuccessListener(snapshot -> {
                    DocumentSnapshot foundUser = findMatchingUser(snapshot.getDocuments(), normalizedEmail);
                    if (foundUser != null) {
                        openFoundUser(foundUser, normalizedEmail);
                        return;
                    }

                    showNoUserMatchDialog(normalizedEmail, snapshot.getDocuments());
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void showNoUserMatchDialog(String searchedEmail, List<DocumentSnapshot> users) {
        String projectId = FirebaseApp.getInstance().getOptions().getProjectId();
        new AlertDialog.Builder(this)
                .setTitle("User not found")
                .setMessage("Searched: " + searchedEmail
                        + "\nFirebase project: " + projectId
                        + "\nFirestore collection: users"
                        + "\nDocuments checked: " + users.size()
                        + "\n\nVisible users:\n" + describeUsers(users)
                        + "\n\nIf your other emails are not listed here, they are not in this Firebase project's users collection or those accounts have not opened this latest APK once.")
                .setPositiveButton("OK", null)
                .show();
    }

    private String describeUsers(List<DocumentSnapshot> users) {
        if (users.isEmpty()) {
            return "None";
        }

        StringBuilder builder = new StringBuilder();
        int limit = Math.min(users.size(), 8);
        for (int i = 0; i < limit; i++) {
            DocumentSnapshot user = users.get(i);
            String email = searchableEmail(user);
            String uid = userUid(user);
            builder.append("- ")
                    .append(email.isEmpty() ? user.getId() : email)
                    .append(uid.isEmpty() ? " (missing uid)" : "")
                    .append("\n");
        }
        if (users.size() > limit) {
            builder.append("...and ").append(users.size() - limit).append(" more");
        }
        return builder.toString();
    }

    private DocumentSnapshot findMatchingUser(List<DocumentSnapshot> users, String email) {
        String normalizedEmail = normalize(email);
        for (DocumentSnapshot user : users) {
            String userUid = userUid(user);
            if (userUid.equals(currentUid)) {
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

    private void openFoundUser(DocumentSnapshot user, String fallbackName) {
        String uid = userUid(user);
        if (uid.equals(currentUid)) {
            Toast.makeText(this, "This is your own account", Toast.LENGTH_SHORT).show();
            return;
        }
        if (uid.isEmpty()) {
            Toast.makeText(this, "This Firestore user has no Auth UID. Login with that account once using this APK.", Toast.LENGTH_LONG).show();
            return;
        }
        openDirectChat(uid, value(user, "name", fallbackName));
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
                    chat.put("hiddenBy", FieldValue.arrayRemove(currentUid));
                    chat.put("updatedAt", FieldValue.serverTimestamp());

                    firestore.collection("chats").document(chatId).set(chat, SetOptions.merge())
                            .addOnSuccessListener(unused -> {
                                pendingChatId = chatId;
                                openChatScreen(new Conversation(chatId, otherName, "online",
                                        firstLetter(otherName), "direct", "", 0));
                            })
                            .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void createGroup() {
        EditText input = new EditText(this);
        input.setHint("Group name");
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("Create Group")
                .setMessage("Enter a name. Group will be created only after you tap Create.")
                .setView(input)
                .setPositiveButton("Create", (dialog, which) -> {
                    String groupName = input.getText().toString().trim();
                    if (groupName.isEmpty()) {
                        Toast.makeText(this, "Enter group name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    createGroupWithName(groupName);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void createGroupWithName(String groupName) {
        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(doc -> {
                    List<String> memberIds = new ArrayList<>();
                    memberIds.add(currentUid);

                    Map<String, Object> chat = new HashMap<>();
                    chat.put("type", "group");
                    chat.put("title", groupName);
                    chat.put("memberIds", memberIds);
                    chat.put("lastMessage", "Group created");
                    chat.put("updatedAt", FieldValue.serverTimestamp());

                    firestore.collection("chats").add(chat)
                            .addOnSuccessListener(ref -> {
                                pendingChatId = ref.getId();
                                Intent intent = new Intent(this, GroupMembersActivity.class);
                                intent.putExtra(GroupMembersActivity.EXTRA_CONVERSATION_ID, ref.getId());
                                intent.putExtra(GroupMembersActivity.EXTRA_GROUP_NAME, groupName);
                                startActivity(intent);
                            })
                            .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void confirmDeleteChat(Conversation conversation) {
        new AlertDialog.Builder(this)
                .setTitle("Delete chat?")
                .setMessage("This removes " + conversation.name + " from your chat list. You can open it again from Users later.")
                .setPositiveButton("Delete", (dialog, which) -> deleteChatForMe(conversation))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteChatForMe(Conversation conversation) {
        firestore.collection("chats").document(conversation.id)
                .update("hiddenBy", FieldValue.arrayUnion(currentUid))
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Chat deleted from your list", Toast.LENGTH_SHORT).show();
                    if (conversations.remove(conversation)) {
                        activeIndex = Math.max(0, Math.min(activeIndex, conversations.size() - 1));
                        renderChatList();
                    }
                })
                .addOnFailureListener(error -> Toast.makeText(this, "Delete failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void renderMessages() {
        if (conversations.isEmpty()) {
            clearMessages();
            return;
        }

        Conversation conversation = conversations.get(activeIndex);
        activeAvatar.setText(conversation.avatar);
        activeName.setText(conversation.name);
        boolean isGroup = conversation.type.equals("group");
        activeStatus.setText(isGroup ? "group chat" : conversation.status);
        activeChatHeader.setVisibility(View.GONE);
        updateChatTopAction();
        messagesList.removeAllViews();

        for (Message message : conversation.messages) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(message.mine ? Gravity.END : Gravity.START);

            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
            bubble.setBackgroundResource(message.mine ? R.drawable.bg_sent : R.drawable.bg_received);

            if (message.isImage()) {
                if (message.imageUrl.startsWith("content:")) {
                    ImageView image = new ImageView(this);
                    image.setImageURI(Uri.parse(message.imageUrl));
                    image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    bubble.addView(image, new LinearLayout.LayoutParams(dp(210), dp(150)));
                } else {
                    ImageView image = new ImageView(this);
                    image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    bubble.addView(image, new LinearLayout.LayoutParams(dp(210), dp(150)));
                    loadRemoteImage(image, message.imageUrl);
                }
                bubble.addView(messageText(message.displayMeta(), message.mine));
            } else {
                bubble.addView(messageText(message.displayText(), message.mine));
            }

            LinearLayout.LayoutParams bubbleParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bubbleParams.setMargins(0, dp(4), 0, dp(6));
            row.addView(bubble, bubbleParams);
            messagesList.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        messageScroll.post(() -> messageScroll.fullScroll(View.FOCUS_DOWN));
    }

    private TextView messageText(String value, boolean mine) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(15);
        textView.setTextColor(mine ? Color.WHITE : ink);
        textView.setLineSpacing(dp(2), 1f);
        return textView;
    }

    private void loadRemoteImage(ImageView imageView, String url) {
        new Thread(() -> {
            try {
                Bitmap bitmap = BitmapFactory.decodeStream(new URL(url).openStream());
                runOnUiThread(() -> imageView.setImageBitmap(bitmap));
            } catch (Exception ignored) {
                runOnUiThread(() -> imageView.setImageResource(R.drawable.ic_launcher_foreground));
            }
        }).start();
    }

    private void sendTextMessage() {
        String text = messageInput.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        if (conversations.isEmpty()) {
            Toast.makeText(this, "Tap + and select a user before sending", Toast.LENGTH_LONG).show();
            return;
        }

        messageInput.setText("");
        hideKeyboard();
        sendFirebaseMessage("text", text, "");
    }

    private void sendFirebaseMessage(String type, String text, String imageUrl) {
        Conversation conversation = conversations.get(activeIndex);
        Map<String, Object> message = new HashMap<>();
        message.put("senderId", currentUid);
        message.put("text", text);
        message.put("type", type);
        message.put("imageUrl", imageUrl);
        message.put("time", timeNow());
        message.put("createdAt", FieldValue.serverTimestamp());

        firestore.collection("chats").document(conversation.id).collection("messages").add(message)
                .addOnFailureListener(error -> {
                    messageInput.setText(text);
                    Toast.makeText(this, "Message failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
                });

        Map<String, Object> chatUpdate = new HashMap<>();
        chatUpdate.put("lastMessage", type.equals("image") ? "Image" : text);
        chatUpdate.put("lastSenderId", currentUid);
        chatUpdate.put("updatedAt", FieldValue.serverTimestamp());
        firestore.collection("chats").document(conversation.id).update(chatUpdate)
                .addOnFailureListener(error -> Toast.makeText(this, "Chat update failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void openImagePicker() {
        if (conversations.isEmpty()) {
            Toast.makeText(this, "Start a chat first", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, IMAGE_PICK_CODE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMAGE_PICK_CODE || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }

        Uri imageUri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(imageUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }

        String path = "chat_images/" + currentUid + "/" + System.currentTimeMillis()
                + "_" + Math.abs(imageUri.toString().hashCode()) + ".jpg";
        StorageReference imageRef = storage.getReference().child(path);
        Toast.makeText(this, "Uploading image...", Toast.LENGTH_SHORT).show();
        imageRef.putFile(imageUri)
                .addOnSuccessListener(snapshot -> snapshot.getStorage().getDownloadUrl()
                        .addOnSuccessListener(downloadUri -> {
                            sendFirebaseMessage("image", "Image", downloadUri.toString());
                            Toast.makeText(this, "Image sent", Toast.LENGTH_SHORT).show();
                        })
                        .addOnFailureListener(error -> Toast.makeText(this,
                                "Image URL failed. Path: " + path + " Error: " + error.getMessage(),
                                Toast.LENGTH_LONG).show()))
                .addOnFailureListener(error -> Toast.makeText(this,
                        "Image upload failed. Path: " + path + " Error: " + error.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void openGroupMembers(Conversation conversation) {
        Intent intent = new Intent(this, GroupMembersActivity.class);
        intent.putExtra(GroupMembersActivity.EXTRA_CONVERSATION_ID, conversation.id);
        intent.putExtra(GroupMembersActivity.EXTRA_GROUP_NAME, conversation.name);
        startActivity(intent);
    }

    private void openChatScreen(Conversation conversation) {
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_CHAT_ID, conversation.id);
        intent.putExtra(ChatActivity.EXTRA_CHAT_TITLE, conversation.name);
        intent.putExtra(ChatActivity.EXTRA_CHAT_AVATAR, conversation.avatar);
        intent.putExtra(ChatActivity.EXTRA_CHAT_TYPE, conversation.type);
        intent.putExtra(ChatActivity.EXTRA_CHAT_STATUS, conversation.status);
        startActivity(intent);
    }

    private void renderProfile() {
        updateNotificationStatus();
        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(doc -> {
                    String email = value(doc, "email", "");
                    String name = value(doc, "name", email.isEmpty() ? "User" : email.split("@")[0]);
                    profileAvatar.setText(value(doc, "avatar", firstLetter(name)));
                    profileName.setText(name);
                    profileEmail.setText(email);
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void showEditProfileDialog() {
        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(doc -> {
                    String email = value(doc, "email", "");
                    String name = value(doc, "name", email.isEmpty() ? "User" : email.split("@")[0]);
                    String status = value(doc, "status", "online");

                    LinearLayout form = new LinearLayout(this);
                    form.setOrientation(LinearLayout.VERTICAL);
                    form.setPadding(dp(18), dp(8), dp(18), 0);

                    EditText nameInput = new EditText(this);
                    nameInput.setHint("Name");
                    nameInput.setSingleLine(true);
                    nameInput.setText(name);
                    form.addView(nameInput, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT));

                    EditText statusInput = new EditText(this);
                    statusInput.setHint("Status");
                    statusInput.setSingleLine(true);
                    statusInput.setText(status);
                    form.addView(statusInput, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT));

                    new AlertDialog.Builder(this)
                            .setTitle("Edit profile")
                            .setView(form)
                            .setPositiveButton("Save", (dialog, which) -> saveProfile(
                                    nameInput.getText().toString(),
                                    statusInput.getText().toString()))
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void saveProfile(String nameValue, String statusValue) {
        String name = nameValue == null ? "" : nameValue.trim();
        String status = statusValue == null ? "" : statusValue.trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "Name cannot be empty", Toast.LENGTH_SHORT).show();
            return;
        }
        if (status.isEmpty()) {
            status = "online";
        }

        Map<String, Object> update = new HashMap<>();
        update.put("name", name);
        update.put("avatar", firstLetter(name));
        update.put("status", status);
        firestore.collection("users").document(currentUid).set(update, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Profile updated", Toast.LENGTH_SHORT).show();
                    renderProfile();
                })
                .addOnFailureListener(error -> Toast.makeText(this, "Profile update failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void updateNotificationStatus() {
        String status = canPostNotifications()
                ? "Notifications allowed"
                : "Notifications blocked. Enable notification permission in phone settings.";
        profileNotificationStatus.setText(status);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_CODE) {
            updateNotificationStatus();
        }
    }

    private void logout() {
        auth.signOut();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    private void saveMessagingToken() {
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> {
                    Map<String, Object> update = new HashMap<>();
                    FirebaseUser user = auth.getCurrentUser();
                    if (user != null) {
                        String email = user.getEmail() == null ? "" : user.getEmail().toLowerCase(Locale.ROOT);
                        update.put("uid", currentUid);
                        update.put("email", email);
                        update.put("emailSearch", email);
                    }
                    update.put("fcmToken", token);
                    firestore.collection("users").document(currentUid).set(update, SetOptions.merge());
                });
    }

    private void ensureCurrentUserDocument() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            return;
        }

        firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener(doc -> {
                    String email = user.getEmail() == null ? "" : user.getEmail();
                    email = email.toLowerCase(Locale.ROOT);
                    String fallbackName = email.isEmpty() ? "User" : email.split("@")[0];
                    String name = value(doc, "name", fallbackName);

                    Map<String, Object> fallbackUser = new HashMap<>();
                    fallbackUser.put("uid", currentUid);
                    fallbackUser.put("name", name);
                    fallbackUser.put("email", email);
                    fallbackUser.put("emailSearch", email);
                    fallbackUser.put("avatar", value(doc, "avatar", firstLetter(name)));
                    fallbackUser.put("status", value(doc, "status", "online"));
                    firestore.collection("users").document(currentUid).set(fallbackUser, SetOptions.merge());
                });
    }

    static String timeNow() {
        return new SimpleDateFormat("hh:mm a", Locale.US).format(new Date());
    }

    static String displayTime(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "";
        }

        String trimmed = value.trim();
        if (trimmed.toUpperCase(Locale.US).endsWith("AM") || trimmed.toUpperCase(Locale.US).endsWith("PM")) {
            return trimmed.toUpperCase(Locale.US);
        }

        try {
            Date date = new SimpleDateFormat("H:mm", Locale.US).parse(trimmed);
            return new SimpleDateFormat("hh:mm a", Locale.US).format(date);
        } catch (Exception ignored) {
            return trimmed;
        }
    }

    private static String value(DocumentSnapshot doc, String key, String fallback) {
        String value = doc.getString(key);
        return value == null || value.isEmpty() ? fallback : value;
    }

    private static String userUid(DocumentSnapshot doc) {
        String uid = value(doc, "uid", "");
        if (!uid.isEmpty() && !uid.contains("@")) {
            return uid;
        }
        return doc.getId().contains("@") ? "" : doc.getId();
    }

    private static String searchableEmail(DocumentSnapshot doc) {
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
        return value(doc, "contact", "");
    }

    private static String presenceText(DocumentSnapshot doc) {
        if ("online".equals(value(doc, "presence", ""))) {
            return "online";
        }
        Timestamp lastActiveAt = doc.getTimestamp("lastActiveAt");
        if (lastActiveAt != null) {
            return "last seen " + relativeTime(lastActiveAt.toDate());
        }
        return value(doc, "status", "offline");
    }

    private static String relativeTime(Date date) {
        long diff = Math.max(0, System.currentTimeMillis() - date.getTime());
        long minutes = diff / 60000;
        if (minutes < 1) {
            return "just now";
        }
        if (minutes < 60) {
            return minutes + " min ago";
        }
        java.util.Calendar value = java.util.Calendar.getInstance();
        value.setTime(date);
        java.util.Calendar today = java.util.Calendar.getInstance();
        if (value.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR)
                && value.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR)) {
            return displayTime(new SimpleDateFormat("H:mm", Locale.US).format(date));
        }
        return new SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(date);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String firstLetter(String value) {
        return value == null || value.isEmpty() ? "U" : value.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    static String directChatId(String one, String two) {
        return one.compareTo(two) < 0 ? one + "_" + two : two + "_" + one;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Chat messages",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Notifications for received chat messages");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }

        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_CODE);
        }
    }

    private void showMessageNotification(String sender, String message, int notificationId) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || !canPostNotifications()) {
            return;
        }

        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(sender)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL);

        manager.notify(1000 + notificationId, builder.build());
    }

    private boolean canPostNotifications() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePresence(true);
    }

    @Override
    protected void onPause() {
        updatePresence(false);
        super.onPause();
    }

    private void updatePresence(boolean online) {
        if (firestore == null || currentUid == null) {
            return;
        }
        Map<String, Object> update = new HashMap<>();
        update.put("presence", online ? "online" : "offline");
        update.put("lastActiveAt", FieldValue.serverTimestamp());
        firestore.collection("users").document(currentUid).set(update, SetOptions.merge());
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

    private void hideKeyboard() {
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        View view = getCurrentFocus();
        if (manager != null && view != null) {
            manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    @Override
    protected void onDestroy() {
        if (chatsRegistration != null) {
            chatsRegistration.remove();
        }
        if (messagesRegistration != null) {
            messagesRegistration.remove();
        }
        if (usersRegistration != null) {
            usersRegistration.remove();
        }
        super.onDestroy();
    }

    static class Conversation {
        final String id;
        final String name;
        final String avatar;
        final String type;
        final String lastMessage;
        final boolean hiddenForMe;
        final List<Message> messages = new ArrayList<>();
        String status;
        int unread;

        Conversation(String id, String name, String status, String avatar, String type, String lastMessage, int unread) {
            this(id, name, status, avatar, type, lastMessage, false, unread);
        }

        Conversation(String id, String name, String status, String avatar, String type, String lastMessage, boolean hiddenForMe, int unread) {
            this.id = id;
            this.name = name;
            this.status = status;
            this.avatar = avatar;
            this.type = type;
            this.lastMessage = lastMessage == null ? "" : lastMessage;
            this.hiddenForMe = hiddenForMe;
            this.unread = unread;
        }

        Conversation(long id, String name, String status, String avatar, int unread) {
            this(String.valueOf(id), name, status, avatar, "direct", "", unread);
        }

        static Conversation fromDocument(DocumentSnapshot doc, String currentUid) {
            String title = value(doc, "title", "Chat");
            Map<String, Object> titleByUid = (Map<String, Object>) doc.get("titleByUid");
            if (titleByUid != null && titleByUid.get(currentUid) instanceof String) {
                title = (String) titleByUid.get(currentUid);
            }
            String type = value(doc, "type", "direct");
            String avatar = title.substring(0, 1).toUpperCase(Locale.ROOT);
            String status = type.equals("group") ? "group chat" : "online";
            String lastMessage = value(doc, "lastMessage", "");
            List<String> hiddenBy = (List<String>) doc.get("hiddenBy");
            boolean hiddenForMe = hiddenBy != null && hiddenBy.contains(currentUid);
            Map<String, Object> unreadByUid = (Map<String, Object>) doc.get("unreadByUid");
            int unread = 0;
            if (unreadByUid != null && unreadByUid.get(currentUid) instanceof Number) {
                unread = ((Number) unreadByUid.get(currentUid)).intValue();
            }
            return new Conversation(doc.getId(), title, status, avatar, type, lastMessage, hiddenForMe, unread);
        }

        boolean matches(String query) {
            if (query.isEmpty()) {
                return true;
            }
            return normalize(name + " " + status + " " + lastMessage + " " + type).contains(query);
        }

        String listText() {
            String subtitle = lastMessage.isEmpty() ? status : lastMessage;
            return name + "\n" + subtitle;
        }
    }

    static class Message {
        final String text;
        final String time;
        final boolean mine;
        final String type;
        final String imageUrl;
        String status;

        Message(String text, String time, boolean mine, String status) {
            this(text, time, mine, status, "text", "");
        }

        Message(String text, String time, boolean mine, String status, String type, String imageUrl) {
            this.text = text;
            this.time = time;
            this.mine = mine;
            this.status = status == null ? "" : status;
            this.type = type == null ? "text" : type;
            this.imageUrl = imageUrl == null ? "" : imageUrl;
        }

        static Message fromDocument(DocumentSnapshot doc, String currentUid) {
            String senderId = value(doc, "senderId", "");
            return new Message(
                    value(doc, "text", ""),
                    value(doc, "time", ""),
                    senderId.equals(currentUid),
                    value(doc, "status", ""),
                    value(doc, "type", "text"),
                    value(doc, "imageUrl", ""));
        }

        String displayText() {
            String displayTime = displayTime(time);
            return displayTime.isEmpty() ? text : text + "\n" + displayTime;
        }

        String displayMeta() {
            return displayTime(time);
        }

        boolean isImage() {
            return type.equals("image");
        }

        String previewText() {
            return isImage() ? "Image" : text;
        }
    }

    private abstract static class SimpleTextWatcher implements android.text.TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        }

        @Override
        public void afterTextChanged(android.text.Editable editable) {
        }
    }
}
