# Firebase Setup For Pulse Chat

Use this when you are ready to connect the app to real multiple-user chat.

## 1. Create Firebase Project

1. Open Firebase Console.
2. Create a project.
3. Add an Android app with package name:

```text
com.example.pulsechat
```

4. Download `google-services.json`.
5. Put it here:

```text
app/google-services.json
```

## 2. Add Gradle Plugin

In root `build.gradle`, add:

```gradle
buildscript {
    dependencies {
        classpath "com.google.gms:google-services:4.4.4"
    }
}
```

In `app/build.gradle`, add at the bottom:

```gradle
apply plugin: "com.google.gms.google-services"
```

## 3. Add Firebase Libraries

In `app/build.gradle`, add:

```gradle
dependencies {
    implementation platform("com.google.firebase:firebase-bom:34.6.0")
    implementation "com.google.firebase:firebase-auth"
    implementation "com.google.firebase:firebase-firestore"
    implementation "com.google.firebase:firebase-storage"
    implementation "com.google.firebase:firebase-messaging"
}
```

## 4. Suggested Firestore Structure

```text
users/{userId}
  name
  contact
  avatar
  status
  fcmToken

chats/{chatId}
  type: "direct" | "group"
  title
  memberIds
  lastMessage
  updatedAt

chats/{chatId}/messages/{messageId}
  senderId
  text
  imageUrl
  type: "text" | "image"
  status
  createdAt
```

## 5. What To Replace In Code

- `LoginActivity`: replace local `SharedPreferences` login with Firebase Authentication.
- `ChatDatabase`: replace local SQLite reads/writes with Firestore reads/writes.
- Image sharing in `MainActivity`: upload selected image URI to Firebase Storage, then save the download URL in Firestore.
- Notifications: save each user's FCM token in `users/{userId}` and send notifications from a trusted backend or Cloud Functions.

Keep the local SQLite code as offline cache later if you want.
