# Engines

These parts by others do the work that GoreeCloud should not invent itself. The engines in C and Zig are built here from their original source. SnakeYAML Engine comes as a finished library from Maven Central, as is usual for Android. `engines/versions.txt` holds the exact versions and checksums, and `engines/build.sh` stops if a download differs.

| Part | Version | Does | License | Why this version |
| --- | --- | --- | --- | --- |
| libghostty-vt | 1.1.0 | Reads what a server sends and keeps the state of the screen | MIT | Newest release found |
| OpenSSH portable | 10.7p2, December 28, 2026 | The connection | BSD-style | Newest release |
| OpenSSL, only libcrypto | 3.5.10 LTS, December 1, 2026 | Ciphers for OpenSSH | Apache-2.0 | Newest release of the line with long support |
| JetBrains Mono | 2.304 | Font of the terminal | OFL-1.1 | Newest release |
| SnakeYAML Engine | 3.2, October 3, 2026 | Reads YAML files to find mistakes. It never makes objects from them | Apache-2.0 | Newest release |
| ZXing core | 3.5.4 | Finds the words in a code that the camera sees | Apache-2.0 | One release behind. 3.6.0 came out on December 19, 2026 and waits until it has proven itself |
| CameraX | 1.7.0 | Shows the camera while a code is scanned | Apache-2.0 | Newest release |
| PRoot, only in Terminal | commit `38186ea7`, December 30, 2026, from the branch that Termux keeps | Shows the programs of Debian a root and a folder tree of their own | GPL-2.0-or-later | Newest commit. This branch has no releases |
| talloc, only in Terminal | 2.6.0 | Memory for PRoot | LGPL-3.0-or-later | Newest release |
| Debian, only in Terminal | 13 (trixie) as of January 1, 2027 | The system inside the app. It gets its updates from Debian | Each package has its own. Every license is in `/usr/share/doc` inside | The stable release |
| XZ for Java, only in Terminal | 1.10 | Unpacks Debian | 0BSD | Stable release |
| Zig | 0.17.1 | Builds libghostty-vt. Not in the app | MIT | Required by libghostty-vt |

## How the source was checked

Checked on December 26, 2026, and OpenSSH 10.7p2 on January 1, 2027.

- **libghostty-vt:** minisign signature is good, with the key that Ghostty publishes.
- **OpenSSH:** GPG signature is good, key `7168 B983 815A 5EEF 59A4 ADFD 2A3F 414E 7360 60BA`. Its checksum is also the one in the release notes. The same release is published as 10.7p1, but it calls itself 10.7p2.
- **OpenSSL:** GPG signature is good, key `B146 647E 45A7 B339 47AB 226B 2A2C 87D1 6169 2D40`.
- **talloc:** GPG signature is good, key `9147 A339 7195 18EE 9011 BCB5 4793 9161 1308 4025` of Samba. The key itself has expired.
- **PRoot:** there are no signed releases. The commit is pinned by its checksum.
- **Debian:** `mmdebstrap` checks every list and package against the keys of Debian. The day is pinned, so the same build gives the same packages.
- **Zig:** checksum matches the index on ziglang.org.
- **JetBrains Mono:** checksum recorded from the project's own release. No signature was checked.

A good signature shows who made a file. It does not show that the file has no mistakes.

## What is inside libghostty-vt

The library contains highway (Apache-2.0 or BSD-3-Clause), simdutf (Apache-2.0 or MIT), uucode (MIT, with Unicode data), and wuffs (Apache-2.0 or MIT). The build script copies the license of each main part to `engines/out/<processor>/licenses`. A page with every notice is needed before the first release.

## How they are built

- For Android 10 and newer, on `arm64-v8a` for phones and `x86_64` for emulators, with NDK 28.2.
- libghostty-vt keeps its checks for overflows and bad positions, because its text comes from other computers.
- OpenSSH and libcrypto use stack protection, checked functions, zeroed variables and read-only relocation. They fit memory pages of 16 KB.
- libcrypto has no TLS, plug-ins or engines. OpenSSH does its own protocol.
- OpenSSH is built without zlib, PAM and security keys. Only its client `ssh` is in the app.
- Android refuses to run a downloaded program. So `ssh` is in the package as `libssh_client.so`, and never changes after installation.

## PRoot and Debian in Terminal

- Android runs no program that an app has written itself. PRoot and its loader are in the package like `ssh` is in the other app. The loader then loads the programs of Debian. The founder allowed this for Terminal on January 2, 2027, and for no other app. Android allows it today, and may close it one day.
- PRoot is no wall. What keeps Debian inside is Android's own fence around each app. PRoot only changes what the programs see.
- PRoot runs beside the app as a program of its own. Its source is named above, and `engines/local.sh` shows how it is built.

## Known security problems

Checked on January 1, 2027.

- **OpenSSH 10.7p2:** no open problem found. It repairs many faults of 10.6p2. The gravest one in the client needs a shared connection in "proxy" mode. The app never shares connections (`ControlMaster no`), so 10.6p2 was not open to it here.
- **OpenSSL 3.5.10:** three problems of low severity were published on December 22, 2026, and no newer release was found. CVE-2026-95690 is in DTLS and CVE-2026-120664 is in RFC 3779. Neither is used by OpenSSH. CVE-2026-121481 needs a very large text for `EVP_EncodeBlock`. CVE-2026-72896 followed on December 29: AES-CCM can use a number twice. OpenSSH has no cipher with CCM. Update when 3.5.11 appears.
- **libghostty-vt 1.1.0:** contains the repairs for the four problems in the library that Ghostty published on October 27, 2026. OSV still names two old ones for it, CVE-2024-56803 and CVE-2026-26982. They were in the Ghostty app, and were repaired in its versions 1.0.1 and 1.3.0.
- **PRoot, talloc and XZ for Java:** checked on January 2, 2027. OSV names no problem for them. It knows PRoot and talloc only as packages of Debian, so their own pages are looked at by hand once a month.
- **Debian:** the packages inside get their repairs from Debian, with `sudo apt update` and `sudo apt upgrade`. An update of the app does not replace a Debian that is already unpacked.
- **ZXing core 3.5.4 and CameraX 1.7.0:** none in the OSV database. The words of a code are checked before anything is done with them.
- **Debian:** the packages are as old as the day above until the person runs `apt upgrade`. The app does not do that by itself yet.
- **PRoot, talloc 2.6.0 and XZ for Java 1.10:** not checked against the OSV database yet.
- **SnakeYAML Engine 3.2:** none in the OSV database. The app limits the size, the number of levels and the repeats of a file before reading it.

## Updating

1. Check the makers' news before each release of the app, and at least once a month.
2. Change the version and checksum in `engines/versions.txt` only after checking the signature.
3. Build both processors, and run the core test and the device proof.
4. Update this page and the changelog in the same pull request.

The Wardveil security watch of GoreeCloud compares `engines/versions.txt` twice a day with the OSV database, once its check for parts of apps is installed. It finds published holes, not new versions without one.

## Can Codi replace them?

| Part | Answer |
| --- | --- |
| libghostty-vt | Possible later. Codi would need a full terminal state that passes the same tests. There is no reason to hurry |
| OpenSSH and libcrypto | No. Cryptography is never invented here |
| Zig | Goes away together with libghostty-vt |

Codi cannot call C yet. So a thin layer in C connects the engine, Codi and Android.

| Document control | Value |
| --- | --- |
| Status | Engine proof in progress |
| Internal document revision | rev.5 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T08:20:00+00:00 |
