# Security and privacy

> Planned. Nothing here is implemented or tested yet.

## Rules
1. An unknown host fingerprint always asks. A changed one stops the connection.
2. Private keys are made in protected storage and are never exported. An imported key is kept encrypted, and the app says that it is weaker.
3. Forwarding the key agent is off, and is allowed for one computer at a time.
4. Text from a server is untrusted. It cannot read the clipboard, open a link, start a download or send input without permission.
5. Pasted text is shown before it runs when it has more than one line, hidden characters or a risky command.
6. Passwords, tokens and keys never appear in logs, notifications, exports, sync, backups or bug reports.
7. The app switcher shows no output. Screenshots follow the person's own setting.
8. Every program in the package is built from pinned source. Nothing is downloaded and run.
9. AI is off, sees only text that the person chose and checked, and can never run a command.
10. Cryptography comes from OpenSSH and Android. This project never writes its own.

## Permissions
Network and notifications. Files are reached only through Android's own file picker. No root and no access to all files.

## What must be refused
Tests cover a changed host key, a removed key, hostile escape sequences, hidden characters in pasted text, very long lines, a locked phone, a full disk, and a link that hides its real address.

## Privacy
- Analytics are off until someone agrees, and cover only this app.
- History can be turned off, has a time limit and can be erased.
- There are no ads, trackers or paid features.

## Limits
- The secret shield and the paste guard lower risk. They cannot catch everything.
- A key in protected storage cannot be copied, but someone with an unlocked phone and the right finger can use it.

## Report a problem
Use [private vulnerability reporting](https://github.com/GoreeCloud/terminal/security/advisories/new). Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T09:26:58+00:00 |
