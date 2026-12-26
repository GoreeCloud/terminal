# Implemented features

There is no app to install yet, and no release. The engine proof shows that the parts below work together. It has no launcher entry.

## What works

Tested on December 26, 2026 on a OnePlus N200 with Android 17, and on an emulator with Android 16 and memory pages of 16 KB. 22 of 22 tests pass on both.

- **Terminal:** libghostty-vt reads the output of a program, and the app draws it with color, bold text, wide letters and letters with accents.
- **Typing:** the soft keyboard, a real keyboard, the key row with esc, ctrl, tab and arrows, and a new size after turning the phone. Only the shell part is tested automatically. The keyboards themselves are not tested yet.
- **SSH:** the OpenSSH client inside the app opens a shell or runs one command on a server.
- **Keys:** Android makes the key and signs the login. On the OnePlus the key lies in the protected part of the processor, not in a chip of its own. On the emulator it lies in software only.
- **Commands as blocks:** each command gets its result and time, and a failed one gets a red ground. The server's shell has to send marks (OSC 133). The app does not set them up yet.
- **Paste guard rules:** in the core, with 122 checks. No screen uses them yet.

## Measured on the OnePlus

| What | Target | Result |
| --- | --- | --- |
| A typed letter appears, while a log is printed at 26 MB a second | 95 of 100 within 50 ms | 30 ms, worst 35 ms |
| A typed letter appears, when it is quiet | 95 of 100 within 50 ms | 46 ms, worst 56 ms |
| Memory while more than 100 MB are printed | Within a fixed limit of 150 MB | Grew by 55 MB |
| One session for 60 minutes, with the screen off and Android's deep idle on | It survives | It survived. The server sent a line every 5 seconds, and the longest gap was 6 seconds |
| The engine alone, without a screen | None | 59 to 65 MB a second |

These are times of a test build, with 100 keys each. The time from the finger to the touch signal, and from the finished picture to the light of the screen, is not in them. An emulator only checks that it works, so its times do not count.

## Known limits
- In the test of 60 minutes, the USB cable kept the processor awake and carried the connection. Real sleep, Wi-Fi, a mobile network and the use of the battery are not tested yet.
- Block marks can move to a wrong line after very long output, once the oldest lines are dropped.
- Pictures in the terminal are turned off.
- Nothing is saved, and nothing can be opened by a person yet.

## Approved designs

The icon in four versions and the drawings of five screens were approved on December 26, 2026.

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T22:58:00+00:00 |
