# PulseChat

**A Java Android messaging app built with Firebase.**

PulseChat brings account sign-in, direct conversations, group chats and image sharing into a native Android interface. This repository also includes a browser UI prototype and a Firebase Cloud Function for push notifications.

> **Project status:** development prototype. Features below are implemented in source; a fresh build and two-device Firebase test are still required before calling a release verified. The web prototype uses sample data and is not a connected web client.

## What the app does

- Email/password account creation and sign-in with Firebase Authentication.
- User discovery, direct conversations and named group chats.
- Real-time text messages and image uploads through Firestore and Firebase Storage.
- Message search, copying, editing and deletion actions in the conversation screen.
- Typing indicators, presence and read/delivery display.
- Profile name/status editing and notification-permission handling.
- FCM token registration and a Cloud Function that sends notifications for new messages.

These are application features, not claims of production readiness, end-to-end encryption or guaranteed delivery. See [current limitations](#current-limitations).

## Stack

| Area | Used here |
| --- | --- |
| Android app | Java, Android Activities, XML layouts |
| Android SDK | compile/target 35; minimum 23 (Android 6.0) |
| Build | Gradle wrapper 8.14, Android Gradle Plugin 8.13.1 |
| Accounts | Firebase Authentication, email/password |
| Chat data | Cloud Firestore |
| Images | Firebase Storage |
| Notifications | Firebase Cloud Messaging; Node.js Cloud Functions |
| Legacy local code | SQLiteOpenHelper |
| Browser prototype | HTML, CSS and JavaScript with sample conversations |

Versions are taken from the committed build files, not inferred from a successful fresh installation.

## Start here

1. Clone the repository:
   ```sh
   git clone https://github.com/tejas8291/PulseChat.git
   cd PulseChat
   ```
2. Open this root folder in Android Studio.
3. Select **JDK 17** for Gradle and install Android SDK Platform 35.
4. Follow [Firebase setup](FIREBASE_SETUP.md). Register the Android application as `com.example.pulsechat`, enable email/password authentication, and place your own configuration at `app/google-services.json`.
5. Sync Gradle, select an emulator/device running Android 6.0 or later, and run the `app` configuration.

The package/application ID stays `com.example.pulsechat`. Changing it also requires updating Firebase registration; renaming the repository does not change it.

### Build commands

From the repository root, after Firebase configuration:

**Windows PowerShell**
```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

**macOS / Linux**
```sh
bash gradlew :app:assembleDebug
bash gradlew :app:lintDebug
```

Use the Gradle wrapper rather than a separately installed Gradle version. Keep machine-specific SDK paths in an ignored `local.properties`, or configure `ANDROID_HOME`.

### Browser prototype

Open [index.html](index.html) directly in a browser. Keep `app.js` and `styles.css` beside it. This is a standalone UI demonstration with sample users; it does not authenticate with Firebase or exchange messages with the Android app. Buttons in a prototype may be visual placeholders.

### Notification backend

The implementation is in [functions/index.js](functions/index.js), with a declared Node.js 20 runtime. Setup and deployment prerequisites are described in [Firebase setup](FIREBASE_SETUP.md#notification-function). Never put service-account credentials into source code. No Firebase deployment is performed by cloning this repository.

## Repository map

```text
PulseChat/
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/pulsechat/  Android activities, helpers and FCM service
│       └── res/                       Layouts, strings, styles and drawables
├── functions/                         Notification Cloud Function
├── gradle/wrapper/                     Reproducible Gradle launcher
├── docs/
│   ├── architecture.md                Current responsibilities and proposed structure
│   └── testing.md                     Build and manual verification checklist
├── FIREBASE_SETUP.md
├── FIRESTORE_RULES.txt                 Existing Firestore rule template
├── STORAGE_RULES.txt                   Existing Storage rule template
├── index.html                         Standalone browser prototype
├── app.js
└── styles.css
```

The Java package is currently flat. The [architecture guide](docs/architecture.md) explains its responsibilities and a proposed incremental separation into `ui`, `model`, `data`, `notifications` and `util`. That reorganization is **not implemented by this documentation update**.

## Current limitations

- Firebase configuration is intentionally absent; a clone cannot connect until you supply your own project configuration.
- There are no committed Android automated tests or CI build results yet. Use the [testing checklist](docs/testing.md).
- Large activities currently combine view rendering, Firebase operations and document mapping.
- The legacy SQLite helper references Activity-owned models and drops/recreates tables during upgrades. It is not a verified offline synchronization layer.
- Firestore and Storage rule files are development templates, not a security audit. Field permissions, group membership changes, profile/token visibility and image access need review before public use.
- Notifications depend on permissions, FCM tokens, backend setup and device state.
- This app does not implement end-to-end encryption.

## Contributing and security

Read [CONTRIBUTING.md](CONTRIBUTING.md) before making changes and [SECURITY.md](SECURITY.md) before sharing configuration or reporting a vulnerability. Work on a named branch and open a pull request with the behavior changed and checks actually performed.

There is no license file in this repository. Do not assume permission to redistribute or reuse the code; ask the owner. Third-party dependencies retain their own licenses.
