# Firebase setup

The Android source already uses Firebase Authentication, Firestore, Storage and Messaging. The Gradle plugins and dependencies are already declared; do not add duplicate entries from older setup instructions.

## Android configuration

1. Create or choose your own Firebase project in the Firebase Console.
2. Register an Android application with package name `com.example.pulsechat`.
3. Download its Android configuration and save it as `app/google-services.json`.
4. Enable **Email/Password** under Authentication → Sign-in method.
5. Create a Firestore database and a Storage bucket for your test project.
6. Review [FIRESTORE_RULES.txt](FIRESTORE_RULES.txt) and [STORAGE_RULES.txt](STORAGE_RULES.txt) before applying rules.
7. Sync Android Studio using JDK 17 and Android SDK 35, then build/run the app.

Use a test project and test accounts first. Do not open the database or bucket to unauthenticated public access to bypass a setup error.

`google-services.json` is client configuration, not a server service-account key. It is deliberately excluded from this repository so each developer supplies the correct project. Never commit service-account JSON, private keys, passwords or tokens.

The current dependency versions are in [app/build.gradle](app/build.gradle) and [build.gradle](build.gradle). This guide does not override them.

## Data layout

```text
users/{uid}
  uid, name, email, emailSearch, avatar, status
  presence, lastActiveAt, fcmToken

chats/{chatId}
  type, title, titleByUid, memberIds
  lastMessage, lastSenderId, updatedAt
  hiddenBy, unreadByUid, lastSeenByUid, typing

chats/{chatId}/messages/{messageId}
  senderId, text, type, imageUrl, time, createdAt
  status, edited, deletedFor
```

Fields are populated by different operations and may be absent in older documents. Check the implementation before changing schema. Existing compatibility readers also recognize older profile email field names.

## Security rules

The committed rule files reflect the current development implementation. They require review before real public usage:

- Signed-in users can currently read user documents, including fields that may contain email addresses and FCM tokens.
- Existing chat members have broad update permissions on chat documents.
- Message edit/delete and per-user deletion permissions need adversarial tests.
- Storage reads currently permit any signed-in user rather than checking chat membership.

Do not describe these rules as production hardened. Keep Firebase Authentication, Firestore rules and Storage rules in sync, and test denied access as well as successful access. This update does not deploy or change the rules.

## Notification function

[functions/index.js](functions/index.js) exports `sendChatNotification`. It listens for message creation, excludes the sender, looks up recipient profile tokens and sends FCM notifications. The runtime declared in [functions/package.json](functions/package.json) is Node.js 20.

To prepare the function on your own machine:

```sh
cd functions
npm install
node --check index.js
```

The repository does not include Firebase CLI project binding (`.firebaserc`) or deployment configuration (`firebase.json`). Authenticate with the Firebase CLI using your own account and configure the functions directory for the intended project before deploying. Keep the exported function name and existing Firestore path stable.

Deployment and runtime availability depend on the Firebase project's enabled services and plan. Verify those in your own Firebase Console; a local JavaScript syntax check does not test a live trigger or deliver a notification.

Never embed admin credentials in `index.js`. Use the execution environment's managed identity for deployed functions.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Missing `google-services.json` | Put your own Android configuration in `app/` |
| No matching client for package | Firebase registration must match `com.example.pulsechat` |
| Login fails | Email/password provider, account credentials and network |
| Permission denied | Signed-in UID, document membership and deployed rules |
| Images fail | Storage bucket, configured rules and network |
| Notifications fail | Permission, saved FCM token, function deployment/logs and device state |
| Gradle fails with a class-file version error | Select JDK 17; do not assume the newest bundled runtime matches this wrapper |
