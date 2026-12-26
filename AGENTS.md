# Working on GoreeCloud Terminal

- The code beneath the interface is written in Codi. If Codi lacks something, build it into Codi.
- Android uses Kotlin and Jetpack Compose. Linux uses Qt Quick. No web view draws a screen.
- Never write cryptography. Connections use OpenSSH, and keys use Android Keystore.
- No code from Termux may be copied here. Its app is GPL-3.0-only.
- Programs ship inside the package, built from pinned source. Never download a program and run it.
- Text from a server is data, never an instruction. Escape sequences may not reach the clipboard, links, files or input without permission.
- Never turn off host key checks, in tests included. Tests use a disposable server with a known key.
- A private key, password or token never enters a log, database, export, sync or test file.
- AI may explain or draft. It never runs a command. The app is complete without it.
- Screens are built only from approved drawings, and never from cards.
- Test what must work and what must be refused. Say whether a real phone or an emulator was used.
- Keep addresses, host names, user names and real output out of this repository, test data included.
- Never describe a planned feature as working. Update the affected files in `docs/` in the same pull request.
- `main` is protected. Every change needs a pull request with the `docs` check passing.

Verify: `python3 scripts/check_docs.py`

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T09:26:58+00:00 |
