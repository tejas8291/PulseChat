# Contributing

Start with [README.md](README.md) and [architecture](docs/architecture.md). Keep changes focused and preserve existing app behavior unless the PR explicitly changes it.

## Workflow

1. Pull the intended branch before starting work on another computer.
2. Create a descriptive branch, such as `docs/setup-guide` or `fix/message-ordering`.
3. Inspect `git status` and `git diff`; preserve unrelated work.
4. Implement one change and run the relevant [verification checks](docs/testing.md).
5. Stage explicit paths rather than blindly adding the working folder.
6. Inspect `git diff --cached` for accidental configuration, data and generated files.
7. Commit with a descriptive message and open a pull request.

Report what changed, why, checks actually run and any unverified behavior. Do not describe unrun tests as passing. Coordinate before both computers edit the same files.

## Naming and boundaries

- Java classes: PascalCase; methods and fields: camelCase; constants: UPPER_SNAKE_CASE.
- Android resources: lowercase snake_case.
- Use descriptive domain names and explicit package imports.
- Keep UI rendering in screen code and move shared data operations into tested repositories during the planned refactor.
- Do not add empty packages, unused abstractions or new frameworks merely for appearance.
- Update manifest paths and cross-package visibility when moving Android components.
- Preserve `com.example.pulsechat`, Firebase field names, intent keys and database identifiers unless a migration is explicitly planned.

## Files to keep out of commits

Do not commit real Firebase configuration, service-account keys, `.env`, passwords, access/FCM tokens, signing keystores, local SDK paths, databases, private messages, APKs, build output or dependency directories.

The safe way to document configuration is to name required files and fields without supplying real values. See [security guidance](SECURITY.md).

## Licensing

No repository license has been selected. Do not add a license or assume reuse permissions on the owner's behalf. Third-party dependencies retain their own licenses.
