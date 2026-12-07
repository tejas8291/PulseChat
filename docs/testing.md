# Verification guide

## Status of this documentation update

Source review identified the feature paths and setup requirements. No Android source, resources, application ID, Firebase rules or Cloud Function behavior was changed.

A fresh Android build, live Firebase authentication, two-device chat flow and notification delivery have **not** been verified by this GitHub-only update. There are no committed automated Android tests yet. A checklist is not a passing test report.

## Build checks

Configure your own Firebase project as described in [Firebase setup](../FIREBASE_SETUP.md), then run:

```powershell
# Windows, from the repository root
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

On macOS/Linux use `bash gradlew` in place of `.\gradlew.bat`. Use JDK 17 and SDK 35.

Check the notification source without executing it:

```sh
node --check functions/index.js
node --check app.js
```

These syntax checks do not connect to Firebase, validate deployed rules or prove notification delivery.

## Manual two-account test

Use disposable accounts on separate devices/emulators.

- Create an account; sign out and sign in; check invalid credentials show an error.
- Discover the second user and open the same direct chat from both accounts.
- Send messages in both directions; verify ordering, content and reconnect behavior.
- Upload an image and verify the recipient can load it.
- Test search, copy, edit and deletion actions; confirm the intended visibility on each device.
- Create a named group, add the second account and test sending, membership display and leaving.
- Check typing, presence and read/delivery labels during foreground/background transitions.
- Update profile name/status and check displayed values.
- Allow and deny notification permission separately.
- Test notifications in foreground, background and after a token refresh; inspect function logs.
- Rotate the screen, reopen the app and test with temporarily interrupted connectivity.

## Authorization checks before public use

Verify an unauthenticated client cannot access chat data. Verify an unrelated authenticated account cannot read a private chat or its messages. Test unauthorized member-list changes, sender-ID spoofing, editing another user's message and changes to other users' deletion state.

Review profile/token visibility and Storage image access separately. Do not treat a successful login as proof of isolation.

## Refactor regression checks

Before implementing the proposed package changes, add tests for symmetric direct-chat IDs, Firestore mapping of absent fields, stable intent extras, Activity/service manifest paths and listener cleanup. Test existing SQLite upgrades against a copy of real schema data before changing migration logic.

Record the device/API level, commit, Firebase test environment, checks run and failures in each PR. Do not paste credentials, personal messages or FCM tokens into test reports.
