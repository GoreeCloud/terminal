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
- `main` is protected. Every change needs a pull request with its checks passing.
- Change an engine only in `engines/versions.txt`, after checking the signature of its maker. Then update `docs/ENGINES.md`.
- `engine.c` stays a thin layer without decisions. Those belong into the core in Codi.
- On a real phone, install for the main user only, and never clear or change what is not yours. `ci/proof.sh` does it that way.

Verify: `python3 scripts/check_docs.py`, `core/test.sh codi` and `ci/proof.sh app.apk test.apk`

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T18:35:00+00:00 |
