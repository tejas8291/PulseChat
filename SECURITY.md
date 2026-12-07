# Security

PulseChat is under development. Its rule templates and client-side checks have not been certified for production use.

## Reporting

Do not post a real credential, token, personal message, private database or exploitable payload containing user data in a public issue. If GitHub private vulnerability reporting is enabled, use the repository's Security tab. Otherwise arrange a private reporting channel with the owner before sharing sensitive details; no dedicated security mailbox is currently published here.

A useful report identifies the affected commit, component, preconditions, impact and a minimal reproduction using test accounts.

## Configuration and credentials

Keep these out of Git:

- `.env` and local configuration containing credentials.
- Firebase service-account JSON and private keys.
- Real `google-services.json` and `GoogleService-Info.plist` for this project's developer workflow.
- Signing keystores and signing passwords.
- FCM/access/refresh tokens, session data and user databases.
- Local SDK paths, build output and dependency directories.

Firebase Android configuration is client configuration; hiding it does not replace Authentication or security rules. The server service-account key is a secret and must never be shipped in an Android or browser client.

Ignore rules do not remove a file already committed. If a real secret was exposed, revoke/rotate it, assess access and then arrange any history cleanup with the owner. Do not force-push history as routine cleanup.

## Review findings

A source/filename pattern scan of the initial tracked tree found no private-key, service-account, Google API key, GitHub token or AWS access-key patterns. The initial history had one commit. No `.env`, Firebase Android configuration or signing keystore was present in that checked source.

This is a limited pattern scan, not a guarantee that every possible credential is absent. Review new diffs before pushing.

The existing Firestore/Storage rules need review for profile/token visibility, chat membership changes, message field permissions and image access. No rule changes or deployments are included in this documentation update. The application does not implement end-to-end encryption.
