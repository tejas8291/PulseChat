package com.example.pulsechat;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.Timestamp;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ChatActivity extends Activity {
    static final String EXTRA_CHAT_ID = "chat_id";
    static final String EXTRA_CHAT_TITLE = "chat_title";
    static final String EXTRA_CHAT_AVATAR = "chat_avatar";
    static final String EXTRA_CHAT_TYPE = "chat_type";
    static final String EXTRA_CHAT_STATUS = "chat_status";

    private static final int IMAGE_PICK_CODE = 48;
    private static final String LOCAL_DELETED_MESSAGES = "pulse_deleted_messages";
    private static final String CHANNEL_ID = "pulse_chat_messages";

    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private FirebaseStorage storage;
    private ListenerRegistration chatRegistration;
    private ListenerRegistration messagesRegistration;
    private LinearLayout messagesList;
    private ScrollView chatScroll;
    private EditText messageInput;
    private EditText chatSearchInput;
    private Button sendButton;
    private TextView chatStatusView;
    private String chatId;
    private String chatTitle;
    private String chatAvatar;
    private String chatType;
    private String chatStatus;
    private String currentUid;
    private String lastDateLabel = "";
    private boolean initialMessagesLoaded = false;
    private final Set<String> seenMessageIds = new HashSet<>();
    private final List<String> currentMemberIds = new ArrayList<>();
    private Map<String, Object> currentLastSeenByUid = new HashMap<>();
    private final Handler typingHandler = new Handler(Looper.getMainLooper());
    private final Runnable stopTypingRunnable = () -> updateTyping(false);

    private final int ink = Color.rgb(23, 32, 38);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        UiInsets.apply(this);

        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        String storageBucket = getString(R.string.google_storage_bucket);
        storage = storageBucket.isEmpty()
                ? FirebaseStorage.getInstance()
                : FirebaseStorage.getInstance("gs://" + storageBucket);

        if (auth.getCurrentUser() == null) {
            finish();
            return;
        }
        currentUid = auth.getCurrentUser().getUid();

        chatId = getIntent().getStringExtra(EXTRA_CHAT_ID);
        chatTitle = fallback(getIntent().getStringExtra(EXTRA_CHAT_TITLE), "Chat");
        chatAvatar = fallback(getIntent().getStringExtra(EXTRA_CHAT_AVATAR), firstLetter(chatTitle));
        chatType = fallback(getIntent().getStringExtra(EXTRA_CHAT_TYPE), "direct");
        chatStatus = fallback(getIntent().getStringExtra(EXTRA_CHAT_STATUS), chatType.equals("group") ? "group chat" : "online");

        bindViews();
        createNotificationChannel();
        loadGroupDetails();
        listenForChatState();
        listenForMessages();
    }

    private void bindViews() {
        messagesList = findViewById(R.id.chatMessagesList);
        chatScroll = findViewById(R.id.chatScroll);
        messageInput = findViewById(R.id.chatMessageInput);
        chatSearchInput = findViewById(R.id.chatSearchInput);
        sendButton = findViewById(R.id.chatSendButton);

        TextView title = findViewById(R.id.chatTitle);
        chatStatusView = findViewById(R.id.chatStatus);
        TextView avatar = findViewById(R.id.chatAvatar);
        View membersButton = findViewById(R.id.membersButton);

        title.setText(chatTitle);
        chatStatusView.setText(chatStatus);
        avatar.setText(chatAvatar);
        membersButton.setVisibility(chatType.equals("group") ? View.VISIBLE : View.GONE);

        findViewById(R.id.backButton).setOnClickListener(view -> finish());
        sendButton.setOnClickListener(view -> sendTextMessage());
        findViewById(R.id.chatAttachButton).setOnClickListener(view ->
                Toast.makeText(this, "Image sharing is disabled until storage is set up", Toast.LENGTH_LONG).show());
        updateSendButton(false);
        membersButton.setOnClickListener(view -> openGroupMembers());
        messageInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTextMessage();
                return true;
            }
            return false;
        });
        messageInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                boolean hasText = text.toString().trim().length() > 0;
                updateSendButton(hasText);
                updateTyping(hasText);
                typingHandler.removeCallbacks(stopTypingRunnable);
                typingHandler.postDelayed(stopTypingRunnable, 1500);
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
        chatSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                listenForMessages();
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
    }

    private void listenForChatState() {
        if (chatId == null) {
            return;
        }

        chatRegistration = firestore.collection("chats").document(chatId)
                .addSnapshotListener((snapshot, error) -> {
                    if (snapshot == null || error != null) {
                        return;
                    }

                    List<String> memberIds = (List<String>) snapshot.get("memberIds");
                    currentMemberIds.clear();
                    if (memberIds != null) {
                        currentMemberIds.addAll(memberIds);
                    }
                    Map<String, Object> lastSeenByUid = (Map<String, Object>) snapshot.get("lastSeenByUid");
                    currentLastSeenByUid = lastSeenByUid == null ? new HashMap<>() : lastSeenByUid;

                    Map<String, Object> typing = (Map<String, Object>) snapshot.get("typing");
                    if (isOtherUserTyping(typing)) {
                        chatStatusView.setText(chatType.equals("group") ? "Someone is typing..." : "typing...");
                    } else if (!chatType.equals("group")) {
                        loadDirectPresence();
                    } else {
                        loadGroupDetails();
                    }
                });
    }

    private boolean isOtherUserTyping(Map<String, Object> typing) {
        if (typing == null) {
            return false;
        }
        for (Map.Entry<String, Object> entry : typing.entrySet()) {
            if (!entry.getKey().equals(currentUid) && Boolean.TRUE.equals(entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    private void updateTyping(boolean typing) {
        if (chatId == null || currentUid == null) {
            return;
        }
        Map<String, Object> update = new HashMap<>();
        update.put("typing." + currentUid, typing);
        firestore.collection("chats").document(chatId).update(update);
    }

    private void loadGroupDetails() {
        if (!chatType.equals("group") || chatId == null) {
            return;
        }

        firestore.collection("chats").document(chatId).get()
                .addOnSuccessListener(chat -> {
                    List<String> memberIds = (List<String>) chat.get("memberIds");
                    if (memberIds == null || memberIds.isEmpty()) {
                        chatStatusView.setText("No members yet");
                        return;
                    }

                    firestore.collection("users").get()
                            .addOnSuccessListener(snapshot -> {
                                List<String> names = new ArrayList<>();
                                for (DocumentSnapshot user : snapshot.getDocuments()) {
                                    String uid = userUid(user);
                                    if (memberIds.contains(uid)) {
                                        names.add(value(user, "name", "User"));
                                    }
                                }

                                String detail = memberIds.size() + " members";
                                if (!names.isEmpty()) {
                                    int limit = Math.min(names.size(), 3);
                                    detail += ": " + joinNames(names, limit);
                                    if (names.size() > limit) {
                                        detail += " +" + (names.size() - limit);
                                    }
                                }
                                chatStatusView.setText(detail);
                            });
                });
    }

    private void loadDirectPresence() {
        String otherUid = otherMemberUid();
        if (otherUid.isEmpty()) {
            chatStatusView.setText(chatStatus);
            return;
        }

        firestore.collection("users").document(otherUid).get()
                .addOnSuccessListener(user -> chatStatusView.setText(presenceText(user)))
                .addOnFailureListener(error -> chatStatusView.setText(chatStatus));
    }

    private void listenForMessages() {
        if (chatId == null || chatId.isEmpty()) {
            Toast.makeText(this, "Chat not found", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (messagesRegistration != null) {
            messagesRegistration.remove();
        }

        messagesRegistration = firestore.collection("chats")
                .document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    }

                    messagesList.removeAllViews();
                    lastDateLabel = "";
                    int visibleCount = 0;
                    String query = normalize(chatSearchInput.getText().toString());
                    if (snapshots != null) {
                        for (DocumentSnapshot doc : snapshots.getDocuments()) {
                            Message message = Message.fromDocument(doc, currentUid);
                            if (initialMessagesLoaded
                                    && !message.mine
                                    && !seenMessageIds.contains(message.id)) {
                                showMessageNotification(message.previewText());
                            }
                            seenMessageIds.add(message.id);
                            if (!message.deletedForMe && !isLocallyDeleted(message.id) && message.matches(query)) {
                                message.delivery = deliveryLabel(message);
                                renderDateSeparator(message);
                                renderMessage(message);
                                visibleCount++;
                            }
                        }
                    }
                    if (visibleCount == 0) {
                        renderEmptyChat(query.isEmpty() ? "No messages yet\nSend the first message" : "No matching messages");
                    }
                    initialMessagesLoaded = true;
                    markChatRead();
                    chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
                });
    }

    private void updateSendButton(boolean enabled) {
        if (sendButton == null) {
            return;
        }
        sendButton.setEnabled(enabled);
        sendButton.setAlpha(enabled ? 1f : 0.55f);
    }

    private void renderEmptyChat(String text) {
        TextView empty = new TextView(this);
        empty.setText(text);
        empty.setTextColor(Color.rgb(105, 116, 125));
        empty.setTextSize(15);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(18), dp(40), dp(18), dp(40));
        messagesList.addView(empty, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void renderDateSeparator(Message message) {
        String label = dateLabel(message.createdAt);
        if (label.isEmpty() || label.equals(lastDateLabel)) {
            return;
        }
        lastDateLabel = label;

        TextView separator = new TextView(this);
        separator.setText(label);
        separator.setTextColor(Color.rgb(105, 116, 125));
        separator.setTextSize(12);
        separator.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        separator.setGravity(Gravity.CENTER);
        separator.setPadding(dp(10), dp(6), dp(10), dp(6));
        separator.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(8), 0, dp(6));
        messagesList.addView(separator, params);
    }

    private void renderMessage(Message message) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(message.mine ? Gravity.END : Gravity.START);

        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        bubble.setBackgroundResource(message.mine ? R.drawable.bg_sent : R.drawable.bg_received);

        if (message.isImage()) {
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            bubble.addView(image, new LinearLayout.LayoutParams(dp(210), dp(150)));
            loadRemoteImage(image, message.imageUrl);
            bubble.addView(messageText(message.metaText(), message.mine));
        } else {
            bubble.addView(messageText(message.displayText(), message.mine));
        }

        bubble.setOnLongClickListener(view -> {
            showMessageActions(message);
            return true;
        });

        LinearLayout.LayoutParams bubbleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bubbleParams.setMargins(0, dp(4), 0, dp(6));
        row.addView(bubble, bubbleParams);
        messagesList.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private TextView messageText(String value, boolean mine) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(15);
        textView.setTextColor(mine ? Color.WHITE : ink);
        textView.setLineSpacing(dp(2), 1f);
        return textView;
    }

    private void showMessageActions(Message message) {
        String[] actions;
        if (message.mine && !message.isImage()) {
            actions = new String[]{"Copy text", "Edit message", "Delete for everyone", "Delete for me"};
        } else if (message.mine) {
            actions = new String[]{"Delete for everyone", "Delete for me"};
        } else if (!message.isImage()) {
            actions = new String[]{"Copy text", "Delete for me"};
        } else {
            actions = new String[]{"Delete for me"};
        }

        new AlertDialog.Builder(this)
                .setTitle("Message options")
                .setItems(actions, (dialog, which) -> {
                    String action = actions[which];
                    if (action.equals("Copy text")) {
                        copyMessageText(message);
                    } else if (action.equals("Edit message")) {
                        showEditMessageDialog(message);
                    } else if (action.equals("Delete for me")) {
                        confirmDeleteForMe(message);
                    } else {
                        confirmDeleteForEveryone(message);
                    }
                })
                .show();
    }

    private void copyMessageText(Message message) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("Pulse message", message.text));
        Toast.makeText(this, "Message copied", Toast.LENGTH_SHORT).show();
    }

    private void showEditMessageDialog(Message message) {
        EditText input = new EditText(this);
        input.setSingleLine(false);
        input.setMinLines(2);
        input.setText(message.text);
        input.setSelection(input.getText().length());

        new AlertDialog.Builder(this)
                .setTitle("Edit message")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    String updatedText = input.getText().toString().trim();
                    if (updatedText.isEmpty()) {
                        Toast.makeText(this, "Message cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    editMessage(message, updatedText);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editMessage(Message message, String updatedText) {
        Map<String, Object> update = new HashMap<>();
        update.put("text", updatedText);
        update.put("edited", true);
        update.put("editedAt", FieldValue.serverTimestamp());
        firestore.collection("chats").document(chatId)
                .collection("messages").document(message.id)
                .update(update)
                .addOnSuccessListener(unused -> updateLastMessageAfterEdit(message, updatedText))
                .addOnFailureListener(error -> Toast.makeText(this, messageWriteError("Edit", error.getMessage()), Toast.LENGTH_LONG).show());
    }

    private void updateLastMessageAfterEdit(Message message, String updatedText) {
        firestore.collection("chats").document(chatId).get()
                .addOnSuccessListener(chat -> {
                    String lastMessage = value(chat, "lastMessage", "");
                    if (lastMessage.equals(message.text)) {
                        Map<String, Object> chatUpdate = new HashMap<>();
                        chatUpdate.put("lastMessage", updatedText);
                        chatUpdate.put("updatedAt", FieldValue.serverTimestamp());
                        firestore.collection("chats").document(chatId).update(chatUpdate);
                    }
                });
    }

    private void confirmDeleteForEveryone(Message message) {
        new AlertDialog.Builder(this)
                .setTitle("Delete for everyone?")
                .setMessage("This will remove your message from this chat for all members.")
                .setPositiveButton("Delete", (dialog, which) -> deleteMessageForEveryone(message))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteMessageForEveryone(Message message) {
        firestore.collection("chats").document(chatId)
                .collection("messages").document(message.id)
                .delete()
                .addOnSuccessListener(unused -> Toast.makeText(this, "Message deleted", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(error -> Toast.makeText(this, messageWriteError("Delete", error.getMessage()), Toast.LENGTH_LONG).show());
    }

    private void confirmDeleteForMe(Message message) {
        new AlertDialog.Builder(this)
                .setTitle("Delete for me?")
                .setMessage("This will remove the message only from your phone.")
                .setPositiveButton("Delete", (dialog, which) -> deleteMessageForMe(message))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteMessageForMe(Message message) {
        firestore.collection("chats").document(chatId)
                .collection("messages").document(message.id)
                .update("deletedFor", FieldValue.arrayUnion(currentUid))
                .addOnSuccessListener(unused -> Toast.makeText(this, "Message deleted for you", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(error -> deleteMessageForMeLocally(message));
    }

    private void deleteMessageForMeLocally(Message message) {
        getDeletedPrefs()
                .edit()
                .putBoolean(localDeleteKey(message.id), true)
                .apply();
        Toast.makeText(this, "Message deleted for you", Toast.LENGTH_SHORT).show();
        listenForMessages();
    }

    private boolean isLocallyDeleted(String messageId) {
        return getDeletedPrefs().getBoolean(localDeleteKey(messageId), false);
    }

    private String localDeleteKey(String messageId) {
        return chatId + "_" + currentUid + "_" + messageId;
    }

    private SharedPreferences getDeletedPrefs() {
        return getSharedPreferences(LOCAL_DELETED_MESSAGES, MODE_PRIVATE);
    }

    private String messageWriteError(String action, String firebaseMessage) {
        String message = firebaseMessage == null ? "" : firebaseMessage.toLowerCase(Locale.ROOT);
        if (message.contains("permission")) {
            return action + " blocked by Firestore rules. Publish the updated FIRESTORE_RULES.txt in Firebase Console.";
        }
        return action + " failed: " + firebaseMessage;
    }

    private void sendTextMessage() {
        String text = messageInput.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }

        messageInput.setText("");
        updateSendButton(false);
        hideKeyboard();
        updateTyping(false);
        sendFirebaseMessage("text", text, "");
    }

    private void sendFirebaseMessage(String type, String text, String imageUrl) {
        Map<String, Object> message = new HashMap<>();
        message.put("senderId", currentUid);
        message.put("text", text);
        message.put("type", type);
        message.put("imageUrl", imageUrl);
        message.put("time", timeNow());
        message.put("createdAt", FieldValue.serverTimestamp());

        firestore.collection("chats").document(chatId).collection("messages").add(message)
                .addOnFailureListener(error -> {
                    messageInput.setText(type.equals("text") ? text : "");
                    Toast.makeText(this, "Message failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
                });

        updateChatAfterSend(type.equals("image") ? "Image" : text);
    }

    private void updateChatAfterSend(String previewText) {
        if (currentMemberIds.isEmpty()) {
            firestore.collection("chats").document(chatId).get()
                    .addOnSuccessListener(chat -> {
                        List<String> memberIds = (List<String>) chat.get("memberIds");
                        if (memberIds != null && !memberIds.isEmpty()) {
                            currentMemberIds.clear();
                            currentMemberIds.addAll(memberIds);
                            updateChatAfterSend(previewText);
                        } else {
                            updateChatSummaryOnly(previewText);
                        }
                    })
                    .addOnFailureListener(error -> updateChatSummaryOnly(previewText));
            return;
        }

        Map<String, Object> chatUpdate = new HashMap<>();
        chatUpdate.put("lastMessage", previewText);
        chatUpdate.put("lastSenderId", currentUid);
        chatUpdate.put("updatedAt", FieldValue.serverTimestamp());
        chatUpdate.put("lastSeenByUid." + currentUid, FieldValue.serverTimestamp());
        chatUpdate.put("unreadByUid." + currentUid, 0);
        for (String uid : currentMemberIds) {
            if (!uid.equals(currentUid)) {
                chatUpdate.put("unreadByUid." + uid, FieldValue.increment(1));
            }
        }
        firestore.collection("chats").document(chatId).update(chatUpdate)
                .addOnFailureListener(error -> Toast.makeText(this, "Chat update failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void updateChatSummaryOnly(String previewText) {
        Map<String, Object> chatUpdate = new HashMap<>();
        chatUpdate.put("lastMessage", previewText);
        chatUpdate.put("lastSenderId", currentUid);
        chatUpdate.put("updatedAt", FieldValue.serverTimestamp());
        firestore.collection("chats").document(chatId).update(chatUpdate);
    }

    private void openImagePicker() {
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
                                "Image URL failed. Storage may need Blaze plan. " + error.getMessage(),
                                Toast.LENGTH_LONG).show()))
                .addOnFailureListener(error -> Toast.makeText(this,
                        "Image upload failed. Storage may need Blaze plan. " + error.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void openGroupMembers() {
        Intent intent = new Intent(this, GroupMembersActivity.class);
        intent.putExtra(GroupMembersActivity.EXTRA_CONVERSATION_ID, chatId);
        intent.putExtra(GroupMembersActivity.EXTRA_GROUP_NAME, chatTitle);
        startActivity(intent);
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

    private void hideKeyboard() {
        InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        View view = getCurrentFocus();
        if (manager != null && view != null) {
            manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    private void markChatRead() {
        if (chatId == null || currentUid == null) {
            return;
        }
        Map<String, Object> update = new HashMap<>();
        update.put("unreadByUid." + currentUid, 0);
        update.put("lastSeenByUid." + currentUid, FieldValue.serverTimestamp());
        firestore.collection("chats").document(chatId).update(update);
    }

    private String deliveryLabel(Message message) {
        if (!message.mine) {
            return "";
        }
        if (message.createdAt == null || currentMemberIds.isEmpty()) {
            return "sent";
        }
        for (String uid : currentMemberIds) {
            if (uid.equals(currentUid)) {
                continue;
            }
            Object value = currentLastSeenByUid.get(uid);
            if (value instanceof Timestamp
                    && !((Timestamp) value).toDate().before(message.createdAt)) {
                return "seen";
            }
        }
        return "sent";
    }

    private String otherMemberUid() {
        for (String uid : currentMemberIds) {
            if (!uid.equals(currentUid)) {
                return uid;
            }
        }
        return "";
    }

    private void showMessageNotification(String message) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || !canPostNotifications()) {
            return;
        }

        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(EXTRA_CHAT_ID, chatId);
        intent.putExtra(EXTRA_CHAT_TITLE, chatTitle);
        intent.putExtra(EXTRA_CHAT_AVATAR, chatAvatar);
        intent.putExtra(EXTRA_CHAT_TYPE, chatType);
        intent.putExtra(EXTRA_CHAT_STATUS, chatStatus);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                Math.abs(chatId.hashCode()),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(chatTitle)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL);

        manager.notify(2000 + Math.abs(chatId.hashCode()), builder.build());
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

    private boolean canPostNotifications() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePresence(true);
        markChatRead();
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
        firestore.collection("users").document(currentUid).set(update, com.google.firebase.firestore.SetOptions.merge());
    }

    @Override
    protected void onDestroy() {
        updateTyping(false);
        typingHandler.removeCallbacks(stopTypingRunnable);
        if (chatRegistration != null) {
            chatRegistration.remove();
        }
        if (messagesRegistration != null) {
            messagesRegistration.remove();
        }
        super.onDestroy();
    }

    private static String timeNow() {
        return new SimpleDateFormat("hh:mm a", Locale.US).format(new Date());
    }

    private static String displayTime(String value) {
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

    private static String dateLabel(Date date) {
        if (date == null) {
            return "";
        }

        java.util.Calendar messageDay = java.util.Calendar.getInstance();
        messageDay.setTime(date);
        java.util.Calendar today = java.util.Calendar.getInstance();
        if (sameDay(messageDay, today)) {
            return "Today";
        }

        java.util.Calendar yesterday = java.util.Calendar.getInstance();
        yesterday.add(java.util.Calendar.DAY_OF_YEAR, -1);
        if (sameDay(messageDay, yesterday)) {
            return "Yesterday";
        }

        return new SimpleDateFormat("dd MMM yyyy", Locale.US).format(date);
    }

    private static boolean sameDay(java.util.Calendar first, java.util.Calendar second) {
        return first.get(java.util.Calendar.YEAR) == second.get(java.util.Calendar.YEAR)
                && first.get(java.util.Calendar.DAY_OF_YEAR) == second.get(java.util.Calendar.DAY_OF_YEAR);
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

    private static String firstLetter(String value) {
        return value == null || value.isEmpty() ? "U" : value.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private static String joinNames(List<String> names, int limit) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(names.get(i));
        }
        return builder.toString();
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
        if (sameDay(value, today)) {
            return displayTime(new SimpleDateFormat("H:mm", Locale.US).format(date));
        }
        return new SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(date);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String fallback(String value, String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static class Message {
        final String id;
        final String text;
        final String time;
        final boolean mine;
        final String type;
        final String imageUrl;
        final boolean edited;
        final boolean deletedForMe;
        final Date createdAt;
        String delivery = "";

        Message(String id, String text, String time, boolean mine, String type, String imageUrl, boolean edited, boolean deletedForMe, Date createdAt) {
            this.id = id;
            this.text = text;
            this.time = time;
            this.mine = mine;
            this.type = type == null ? "text" : type;
            this.imageUrl = imageUrl == null ? "" : imageUrl;
            this.edited = edited;
            this.deletedForMe = deletedForMe;
            this.createdAt = createdAt;
        }

        static Message fromDocument(DocumentSnapshot doc, String currentUid) {
            String senderId = value(doc, "senderId", "");
            List<String> deletedFor = (List<String>) doc.get("deletedFor");
            Timestamp createdAt = doc.getTimestamp("createdAt");
            return new Message(
                    doc.getId(),
                    value(doc, "text", ""),
                    value(doc, "time", ""),
                    senderId.equals(currentUid),
                    value(doc, "type", "text"),
                    value(doc, "imageUrl", ""),
                    Boolean.TRUE.equals(doc.getBoolean("edited")),
                    deletedFor != null && deletedFor.contains(currentUid),
                    createdAt == null ? null : createdAt.toDate());
        }

        boolean isImage() {
            return type.equals("image");
        }

        String displayText() {
            String meta = metaText();
            return meta.isEmpty() ? text : text + "\n" + meta;
        }

        String metaText() {
            String timeText = displayTime(time);
            String suffix = delivery == null || delivery.isEmpty() ? "" : delivery;
            if (edited) {
                suffix = suffix.isEmpty() ? "edited" : suffix + " - edited";
            }
            if (timeText.isEmpty()) {
                return suffix;
            }
            return suffix.isEmpty() ? timeText : timeText + " - " + suffix;
        }

        String previewText() {
            return isImage() ? "Image" : text;
        }

        boolean matches(String query) {
            return query.isEmpty() || normalize(text + " " + time).contains(query);
        }
    }
}
