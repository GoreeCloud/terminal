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
| Zig | 0.17.1 | Builds libghostty-vt. Not in the app | MIT | Required by libghostty-vt |

## How the source was checked

Checked on December 26, 2026, and OpenSSH 10.7p2 on January 1, 2027.

- **libghostty-vt:** minisign signature is good, with the key that Ghostty publishes.
- **OpenSSH:** GPG signature is good, key `7168 B983 815A 5EEF 59A4 ADFD 2A3F 414E 7360 60BA`. Its checksum is also the one in the release notes. The same release is published as 10.7p1, but it calls itself 10.7p2.
- **OpenSSL:** GPG signature is good, key `B146 647E 45A7 B339 47AB 226B 2A2C 87D1 6169 2D40`.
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

## Known security problems

Checked on January 1, 2027.

- **OpenSSH 10.7p2:** no open problem found. It repairs many faults of 10.6p2. The gravest one in the client needs a shared connection in "proxy" mode. The app never shares connections (`ControlMaster no`), so 10.6p2 was not open to it here.
- **OpenSSL 3.5.10:** three problems of low severity were published on December 22, 2026, and no newer release was found. CVE-2026-95690 is in DTLS and CVE-2026-120664 is in RFC 3779. Neither is used by OpenSSH. CVE-2026-121481 needs a very large text for `EVP_EncodeBlock`. CVE-2026-72896 followed on December 29: AES-CCM can use a number twice. OpenSSH has no cipher with CCM. Update when 3.5.11 appears.
- **libghostty-vt 1.1.0:** contains the repairs for the four problems in the library that Ghostty published on October 27, 2026. OSV still names two old ones for it, CVE-2024-56803 and CVE-2026-26982. They were in the Ghostty app, and were repaired in its versions 1.0.1 and 1.3.0.
- **ZXing core 3.5.4 and CameraX 1.7.0:** none in the OSV database. The words of a code are checked before anything is done with them.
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
| Internal document revision | rev.4 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T20:40:00+00:00 |
