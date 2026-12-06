package com.example.pulsechat;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;

public class GroupMembersActivity extends Activity {
    static final String EXTRA_CONVERSATION_ID = "conversation_id";
    static final String EXTRA_GROUP_NAME = "group_name";

    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private LinearLayout membersList;
    private TextView groupSummary;
    private Button addMemberButton;
    private Button leaveGroupButton;
    private String conversationId;
    private final List<DocumentSnapshot> selectedUsers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group_members);
        UiInsets.apply(this);

        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        conversationId = getIntent().getStringExtra(EXTRA_CONVERSATION_ID);
        String groupName = getIntent().getStringExtra(EXTRA_GROUP_NAME);

        TextView groupTitle = findViewById(R.id.groupTitle);
        groupTitle.setText(groupName == null ? "Group Members" : groupName);
        groupSummary = findViewById(R.id.groupSummary);
        addMemberButton = findViewById(R.id.addMemberButton);
        leaveGroupButton = findViewById(R.id.leaveGroupButton);
        membersList = findViewById(R.id.membersList);
        addMemberButton.setOnClickListener(view -> addSelectedMembers());
        leaveGroupButton.setOnClickListener(view -> confirmLeaveGroup());
        updateAddButton();
        renderMembers();
    }

    private void renderMembers() {
        membersList.removeAllViews();
        selectedUsers.clear();
        updateAddButton();
        if (conversationId == null) {
            return;
        }

        firestore.collection("chats").document(conversationId).get()
                .addOnSuccessListener(chat -> {
                    List<String> storedMemberIds = (List<String>) chat.get("memberIds");
                    List<String> memberIds = storedMemberIds == null ? new ArrayList<>() : storedMemberIds;

                    firestore.collection("users").get()
                            .addOnSuccessListener(snapshot -> renderUserSections(snapshot.getDocuments(), memberIds))
                            .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void renderUserSections(List<DocumentSnapshot> allUsers, List<String> memberIds) {
        List<DocumentSnapshot> members = new ArrayList<>();
        List<DocumentSnapshot> available = new ArrayList<>();
        for (DocumentSnapshot user : allUsers) {
            String uid = userUid(user);
            if (uid.isEmpty()) {
                continue;
            }
            if (memberIds.contains(uid)) {
                members.add(user);
            } else {
                available.add(user);
            }
        }

        groupSummary.setText(members.size() + " members - " + available.size() + " available");
        addSection("Current members", "People who can chat in this group");
        if (members.isEmpty()) {
            addInfoRow("No members yet", "Select users below and tap Add selected members");
        }
        for (DocumentSnapshot member : members) {
            addMemberDetailRow(member);
        }

        addSection("Available users", "Select one or more users, then add them together");
        if (available.isEmpty()) {
            addInfoRow("No more users", "Every visible user is already in this group");
        }
        for (DocumentSnapshot user : available) {
            addSelectableUserRow(user);
        }
    }

    private void addSelectedMembers() {
        if (selectedUsers.isEmpty()) {
            Toast.makeText(this, "Select at least one user", Toast.LENGTH_SHORT).show();
            return;
        }

        List<Object> selectedUids = new ArrayList<>();
        List<String> selectedNames = new ArrayList<>();
        for (DocumentSnapshot user : selectedUsers) {
            String uid = userUid(user);
            if (!uid.isEmpty()) {
                selectedUids.add(uid);
                selectedNames.add(value(user, "name", "User"));
            }
        }

        if (selectedUids.isEmpty()) {
            Toast.makeText(this, "Selected users are missing Auth UID", Toast.LENGTH_LONG).show();
            return;
        }

        String lastMessage = selectedNames.size() == 1
                ? selectedNames.get(0) + " added to group"
                : selectedNames.size() + " members added to group";
        firestore.collection("chats").document(conversationId)
                .update(
                        "memberIds", FieldValue.arrayUnion(selectedUids.toArray()),
                        "lastMessage", lastMessage,
                        "updatedAt", FieldValue.serverTimestamp())
                .addOnSuccessListener(unused -> {
                    membersList.removeAllViews();
                    renderMembers();
                    Toast.makeText(this, "Members added", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void confirmLeaveGroup() {
        new AlertDialog.Builder(this)
                .setTitle("Leave group?")
                .setMessage("You will stop receiving messages from this group.")
                .setPositiveButton("Leave", (dialog, which) -> leaveGroup())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void leaveGroup() {
        if (auth.getCurrentUser() == null || conversationId == null) {
            finish();
            return;
        }

        String uid = auth.getCurrentUser().getUid();
        firestore.collection("chats").document(conversationId)
                .update(
                        "memberIds", FieldValue.arrayRemove(uid),
                        "lastMessage", "A member left the group",
                        "lastSenderId", uid,
                        "updatedAt", FieldValue.serverTimestamp())
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "You left the group", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(error -> Toast.makeText(this, "Leave failed: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void addSection(String title, String subtitle) {
        TextView row = new TextView(this);
        row.setText(title + "\n" + subtitle);
        row.setTextColor(Color.rgb(105, 116, 125));
        row.setTextSize(13);
        row.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(8));
        membersList.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void addInfoRow(String title, String subtitle) {
        TextView row = new TextView(this);
        row.setText(title + "\n" + subtitle);
        row.setTextColor(Color.rgb(23, 32, 38));
        row.setTextSize(15);
        row.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(roundRect(Color.WHITE, dp(8)));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(10));
        membersList.addView(row, params);
    }

    private void addMemberDetailRow(DocumentSnapshot user) {
        String name = value(user, "name", "User");
        if (auth.getCurrentUser() != null && userUid(user).equals(auth.getCurrentUser().getUid())) {
            name += " (You)";
        }
        addInfoRow(
                value(user, "avatar", "U") + "   " + name,
                value(user, "email", "") + "\n" + value(user, "status", "online") + " - UID " + shortUid(userUid(user)));
    }

    private void addSelectableUserRow(DocumentSnapshot user) {
        CheckBox row = new CheckBox(this);
        row.setText(value(user, "avatar", "U") + "   " + value(user, "name", "User")
                + "\n" + value(user, "email", "")
                + "\n" + value(user, "status", "online") + " - tap to select");
        row.setTextColor(Color.rgb(23, 32, 38));
        row.setTextSize(15);
        row.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(14), dp(10));
        row.setBackground(roundRect(Color.WHITE, dp(8)));
        row.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(15, 139, 141)));
        row.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                selectedUsers.add(user);
            } else {
                selectedUsers.remove(user);
            }
            updateAddButton();
        });

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(10));
        membersList.addView(row, params);
    }

    private void updateAddButton() {
        if (addMemberButton == null) {
            return;
        }
        int count = selectedUsers.size();
        addMemberButton.setText(count == 0 ? "Add selected members" : "Add selected (" + count + ")");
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

    private static String shortUid(String uid) {
        if (uid == null || uid.length() <= 6) {
            return uid == null ? "" : uid;
        }
        return uid.substring(0, 6);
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
}
