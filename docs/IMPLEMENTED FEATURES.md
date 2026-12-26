# Implemented features

There is no app to install yet, and no release. The engine proof and the part of step 2 that lies below the screens work. There is no launcher entry.

## What works

Tested on December 26, 2026 on a OnePlus N200 with Android 17, and on an emulator with Android 16 and memory pages of 16 KB. 22 of 22 tests pass on both.

- **Terminal:** libghostty-vt reads the output of a program, and the app draws it with color, bold text, wide letters and letters with accents.
- **Typing:** the soft keyboard, a real keyboard, the key row with esc, ctrl, tab and arrows, and a new size after turning the phone. Only the shell part is tested automatically. The keyboards themselves are not tested yet.
- **SSH:** the OpenSSH client inside the app opens a shell or runs one command on a server.
- **Keys:** Android makes the key and signs the login. On the OnePlus the key lies in the protected part of the processor, not in a chip of its own. On the emulator it lies in software only.
- **Commands as blocks:** each command gets its result and time, and a failed one gets a red ground. The server's shell has to send marks (OSC 133). The app does not set them up yet.
- **Paste guard rules:** in the core. No screen uses them yet.

## Below the screens, for daily use

No screen shows these yet. The drawings of some are still waiting for approval.

- **Saved computers:** a list on the device, in no backup. No password and no key is in it.
- **Telling computers apart:** before anything is signed, the app asks a computer for its key and compares it. The result is known, new, changed or not reachable, with the reason. A new one gets the same code and picture that `ssh-keygen -lv` draws.
- **Reading addresses:** a pasted line such as `ssh -p 2222 sam@home.example`, and a whole settings file of OpenSSH. Options that the app does not use yet are named, not dropped in silence.
- **Files:** lists folders, and opens, makes and saves text files up to 2 MB over SFTP. The file itself stays, with its rights, owner, links, line ends and byte order mark.
- **Safe saving:** a whole copy is written beside the file first. If someone else has changed the file, nothing is written, and both changes are joined if they are in different places. After saving, the file is read back and compared.
- **Checking:** YAML and JSON. A mistake comes with its line. For a wrong indent, a tab or a missing space after a colon, a mended text is offered, but only if it can be read afterwards.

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
- Saving a file needs the right to change it. Files that only an administrator may change open for reading.
- A folder with more than 20,000 things is cut off, and names that are not UTF-8 are left out.
- In YAML files over 200 KB, a mistake is found but no mended text is offered.
- Whether a setting makes sense to the program that reads it is not checked.
- In the test of 60 minutes, the USB cable kept the processor awake and carried the connection. Real sleep, Wi-Fi, a mobile network and the use of the battery are not tested yet.
- Block marks can move to a wrong line after very long output, once the oldest lines are dropped.
- Pictures in the terminal are turned off.
- Nothing is saved, and nothing can be opened by a person yet.

## Approved designs

The icon in four versions and the drawings of five screens were approved on December 26, 2026.

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.4 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T23:45:00+00:00 |
