package com.example.pulsechat;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

class ChatDatabase extends SQLiteOpenHelper {
    private static final String DB_NAME = "pulse_chat.db";
    private static final int DB_VERSION = 2;

    ChatDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE conversations (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "status TEXT NOT NULL," +
                "avatar TEXT NOT NULL," +
                "unread INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "conversation_id INTEGER NOT NULL," +
                "text TEXT NOT NULL," +
                "time TEXT NOT NULL," +
                "mine INTEGER NOT NULL," +
                "status TEXT NOT NULL)");
        db.execSQL("CREATE TABLE users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "contact TEXT NOT NULL," +
                "avatar TEXT NOT NULL," +
                "status TEXT NOT NULL)");
        db.execSQL("CREATE TABLE group_members (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "conversation_id INTEGER NOT NULL," +
                "user_id INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS messages");
        db.execSQL("DROP TABLE IF EXISTS conversations");
        db.execSQL("DROP TABLE IF EXISTS users");
        db.execSQL("DROP TABLE IF EXISTS group_members");
        onCreate(db);
    }

    long addConversation(String name, String status, String avatar, int unread) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("status", status);
        values.put("avatar", avatar);
        values.put("unread", unread);
        return getWritableDatabase().insert("conversations", null, values);
    }

    long findOrCreateConversation(String name, String status, String avatar) {
        try (Cursor cursor = getReadableDatabase().query(
                "conversations",
                new String[]{"id"},
                "name=?",
                new String[]{name},
                null,
                null,
                null)) {
            if (cursor.moveToFirst()) {
                return cursor.getLong(cursor.getColumnIndexOrThrow("id"));
            }
        }

        return addConversation(name, status, avatar, 0);
    }

    void addMessage(long conversationId, String text, String time, boolean mine, String status) {
        ContentValues values = new ContentValues();
        values.put("conversation_id", conversationId);
        values.put("text", text);
        values.put("time", time);
        values.put("mine", mine ? 1 : 0);
        values.put("status", status);
        getWritableDatabase().insert("messages", null, values);
    }

    void updateConversation(long id, String status, int unread) {
        ContentValues values = new ContentValues();
        values.put("status", status);
        values.put("unread", unread);
        getWritableDatabase().update("conversations", values, "id=?", new String[]{String.valueOf(id)});
    }

    List<MainActivity.Conversation> loadConversations() {
        List<MainActivity.Conversation> conversations = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query("conversations", null, null, null, null, null, "id ASC")) {
            while (cursor.moveToNext()) {
                MainActivity.Conversation conversation = new MainActivity.Conversation(
                        cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        cursor.getString(cursor.getColumnIndexOrThrow("status")),
                        cursor.getString(cursor.getColumnIndexOrThrow("avatar")),
                        cursor.getInt(cursor.getColumnIndexOrThrow("unread")));
                conversation.messages.addAll(loadMessages(cursor.getLong(cursor.getColumnIndexOrThrow("id"))));
                conversations.add(conversation);
            }
        }

        return conversations;
    }

    long addUser(String name, String contact, String avatar, String status) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("contact", contact);
        values.put("avatar", avatar);
        values.put("status", status);
        return getWritableDatabase().insert("users", null, values);
    }

    List<UserContact> loadUsers() {
        seedUsersIfNeeded();
        List<UserContact> users = new ArrayList<>();

        try (Cursor cursor = getReadableDatabase().query("users", null, null, null, null, null, "name ASC")) {
            while (cursor.moveToNext()) {
                users.add(new UserContact(
                        cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        cursor.getString(cursor.getColumnIndexOrThrow("contact")),
                        cursor.getString(cursor.getColumnIndexOrThrow("avatar")),
                        cursor.getString(cursor.getColumnIndexOrThrow("status"))));
            }
        }

        return users;
    }

    void addGroupMember(long conversationId, long userId) {
        try (Cursor cursor = getReadableDatabase().query(
                "group_members",
                new String[]{"id"},
                "conversation_id=? AND user_id=?",
                new String[]{String.valueOf(conversationId), String.valueOf(userId)},
                null,
                null,
                null)) {
            if (cursor.moveToFirst()) {
                return;
            }
        }

        ContentValues values = new ContentValues();
        values.put("conversation_id", conversationId);
        values.put("user_id", userId);
        getWritableDatabase().insert("group_members", null, values);
    }

    List<UserContact> loadGroupMembers(long conversationId) {
        List<UserContact> members = new ArrayList<>();
        String sql = "SELECT users.* FROM users INNER JOIN group_members " +
                "ON users.id = group_members.user_id WHERE group_members.conversation_id=? ORDER BY users.name ASC";

        try (Cursor cursor = getReadableDatabase().rawQuery(sql, new String[]{String.valueOf(conversationId)})) {
            while (cursor.moveToNext()) {
                members.add(new UserContact(
                        cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        cursor.getString(cursor.getColumnIndexOrThrow("contact")),
                        cursor.getString(cursor.getColumnIndexOrThrow("avatar")),
                        cursor.getString(cursor.getColumnIndexOrThrow("status"))));
            }
        }

        return members;
    }

    private void seedUsersIfNeeded() {
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM users", null)) {
            if (cursor.moveToFirst() && cursor.getInt(0) > 0) {
                return;
            }
        }

        addUser("Aarav Mehta", "aarav@example.com", "A", "online");
        addUser("Maya Sharma", "maya@example.com", "M", "last seen 5 min ago");
        addUser("Zara Khan", "zara@example.com", "Z", "offline");
        addUser("Rohan Patel", "rohan@example.com", "R", "online");
    }

    private List<MainActivity.Message> loadMessages(long conversationId) {
        List<MainActivity.Message> messages = new ArrayList<>();
        String[] args = {String.valueOf(conversationId)};

        try (Cursor cursor = getReadableDatabase().query(
                "messages",
                null,
                "conversation_id=?",
                args,
                null,
                null,
                "id ASC")) {
            while (cursor.moveToNext()) {
                messages.add(new MainActivity.Message(
                        cursor.getString(cursor.getColumnIndexOrThrow("text")),
                        cursor.getString(cursor.getColumnIndexOrThrow("time")),
                        cursor.getInt(cursor.getColumnIndexOrThrow("mine")) == 1,
                        cursor.getString(cursor.getColumnIndexOrThrow("status"))));
            }
        }

        return messages;
    }
}
