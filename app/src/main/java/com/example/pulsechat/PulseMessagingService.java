package com.example.pulsechat;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class PulseMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID = "pulse_chat_messages";

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String title = "Pulse Chat";
        String body = "New message";
        String chatId = message.getData().get("chatId");
        String chatTitle = message.getData().get("chatTitle");
        String chatType = message.getData().get("chatType");
        String chatAvatar = message.getData().get("chatAvatar");

        if (message.getNotification() != null) {
            if (message.getNotification().getTitle() != null) {
                title = message.getNotification().getTitle();
            }
            if (message.getNotification().getBody() != null) {
                body = message.getNotification().getBody();
            }
        }

        if (message.getData().containsKey("title")) {
            title = message.getData().get("title");
        }
        if (message.getData().containsKey("body")) {
            body = message.getData().get("body");
        }

        showNotification(title, body, chatId, chatTitle, chatType, chatAvatar);
    }

    @Override
    public void onNewToken(String token) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            return;
        }

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        String email = FirebaseAuth.getInstance().getCurrentUser().getEmail() == null
                ? ""
                : FirebaseAuth.getInstance().getCurrentUser().getEmail().toLowerCase(Locale.ROOT);
        Map<String, Object> update = new HashMap<>();
        update.put("uid", uid);
        update.put("email", email);
        update.put("emailSearch", email);
        update.put("fcmToken", token);
        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .set(update, SetOptions.merge());
    }

    private void showNotification(String title, String body, String chatId, String chatTitle, String chatType, String chatAvatar) {
        if (!canPostNotifications()) {
            return;
        }

        createNotificationChannel();

        Intent intent = chatId == null || chatId.isEmpty()
                ? new Intent(this, MainActivity.class)
                : new Intent(this, ChatActivity.class);
        if (chatId != null && !chatId.isEmpty()) {
            intent.putExtra(ChatActivity.EXTRA_CHAT_ID, chatId);
            intent.putExtra(ChatActivity.EXTRA_CHAT_TITLE, chatTitle == null ? title : chatTitle);
            intent.putExtra(ChatActivity.EXTRA_CHAT_TYPE, chatType == null ? "direct" : chatType);
            intent.putExtra(ChatActivity.EXTRA_CHAT_STATUS, "online");
            intent.putExtra(ChatActivity.EXTRA_CHAT_AVATAR,
                    chatAvatar == null || chatAvatar.isEmpty() ? title.substring(0, 1).toUpperCase(Locale.ROOT) : chatAvatar);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                91,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL);

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify((int) System.currentTimeMillis(), builder.build());
        }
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
}
