# Architecture

## Current implementation

PulseChat is a single Android application module, plus an independent notification function and a static browser prototype. It is not currently a fully separated MVVM or clean-architecture application.

| Source | Responsibility today |
| --- | --- |
| `app/src/main/java/com/example/pulsechat/LoginActivity.java` | Email/password sign-in, account creation and profile/token registration |
| `MainActivity.java` in the same package | Chat/user/profile tabs, conversation discovery, group creation, Firebase listeners, rendering, notifications and nested models |
| `ChatActivity.java` | Full conversation screen, text/images, typing/read state and message actions |
| `UsersActivity.java` | User discovery and direct/group chat entry |
| `GroupMembersActivity.java` | Membership display, adding users and leaving groups |
| `PulseMessagingService.java` | FCM token updates and notification routing |
| `UiInsets.java` | Window inset adjustment |
| `ChatDatabase.java` and `UserContact.java` | Legacy local SQLite access and contact representation |
| `functions/index.js` | New-message Firestore trigger; sends FCM notifications |
| Root `index.html`, `app.js`, `styles.css` | Separate, sample-data browser prototype |

## Data flow

1. Firebase Authentication provides the signed-in UID.
2. Activities read/write profile documents under `users/{uid}`.
3. Conversation records live under `chats/{chatId}`; messages under `chats/{chatId}/messages/{messageId}`.
4. Firestore snapshot listeners update visible conversation/message state.
5. Image selection uploads content to Firebase Storage and stores an image URL in a message.
6. The optional Cloud Function observes new messages, looks up recipient tokens and submits FCM notifications.

Firebase Authentication establishes identity. Firestore/Storage rules must establish authorization; client-side checks alone are insufficient.

Direct chat IDs use lexicographically ordered UIDs joined by an underscore. Preserve this convention when extracting code, or existing direct chats may no longer be found.

## Proposed structure — future refactor

```text
com.example.pulsechat/
  ui/
    auth/          LoginActivity
    chats/         MainActivity, ChatActivity and later screen controllers
    users/         UsersActivity
    groups/        GroupMembersActivity
  model/           Conversation, message and user models
  data/
    local/         SQLite/cache helpers
    remote/        Firestore document mapping
    repository/    Account, user and chat operations
  notifications/   FCM service and notification helpers
  util/            Display formatting, identifiers and window insets
```

This is a proposal, not the current source tree. Do not create empty layers or rename files merely to resemble a pattern.

Recommended sequence:

1. Add behavior tests around direct-chat IDs, message mapping, intent extras and document fields.
2. Extract Activity-owned models and shared formatting helpers.
3. Move packages with explicit imports and update every manifest component path.
4. Extract shared chat/account operations into repositories while preserving listener cleanup and failure handling.
5. Split remaining large controllers only when a specific responsibility and its tests can move together.

Keep `applicationId` and namespace `com.example.pulsechat`, Firebase collection/field names, intent-extra strings, preferences and local database identifiers stable. Package moves must not become an accidental data migration.

## Existing risks to resolve separately

- SQLite upgrades currently drop tables; define a tested, non-destructive migration before relying on local persistence.
- The SQLite helper depends on nested models in `MainActivity`.
- UI and remote data responsibilities are still mixed.
- Multiple screens duplicate chat creation, presence, formatting and notification code.
- Firestore/Storage rules need authorization tests; reorganizing folders does not make them secure.
- Message and chat-summary updates are not universally coordinated as one atomic operation.

No schema migration, Firebase rule change, application refactor or deployment accompanies this documentation pass.
