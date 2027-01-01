# Architecture

The layers for Android work together in step 1 of the [roadmap](ROADMAP.md). Everything for Linux is planned.

| Layer | Android | Linux |
| --- | --- | --- |
| Interface | Kotlin and Jetpack Compose with GoreeCloud UI | Qt Quick 6.12.0 with GoreeCloud UI |
| Shared core | Sessions, computers, blocks, guard rules and runbooks, in Codi | The same code |
| Terminal state | libghostty-vt | The same library |
| Connection | OpenSSH client inside the app package | The OpenSSH client of the system |
| Keys | An SSH agent that asks Android Keystore to sign | The agent of the system, later Keyring |
| Local shell | Android's own shell, and tools inside the app package | The person's own shell |
| Storage | SQLite with a versioned schema | The same schema |

## Why it is built this way
- **Two native interfaces.** Typing feel is the whole product. Compose is my default for Android, and my framework rules do not allow it on Linux. Flutter is allowed on both and would save work, but gives less control over the keyboard.
- **Programs stay inside the package.** Android does not let an app that targets Android 10 or later run programs from its own writable folder, and says to [run only code that is embedded in the APK](https://developer.android.com/about/versions/10/behavior-changes-10). So OpenSSH and the tools ship inside it.
- **OpenSSH instead of a library.** It reads existing settings, supports jump hosts and certificates, and is reviewed by many people. I write no cryptography.
- **libghostty-vt.** Its version 1.0 of November 6, 2026 promises a [stable C interface](https://runtimewire.com/article/libghostty-1-0-mitchell-hashimoto-stable-c-abi) and lists Android. It keeps the terminal state. Drawing, input and the connection to a program are mine.
- **No virtual machine.** Android's own Linux terminal needs hardware support that many phones lack.

## Parts of the code

| Folder | What it does |
| --- | --- |
| `core` | In Codi, with a test in C: blocks, paste guard rules, reading addresses and OpenSSH settings, the picture of a server's key, and joining two changes of a file |
| `engines` | Versions, checksums and the build of libghostty-vt, libcrypto and OpenSSH |
| `app/src/main/cpp/engine.c` | A thin layer in C. Codi cannot call C yet, and this goes away when it can |
| `app/.../engine` | A program, its terminal, and a copy of the screen for drawing |
| `app/.../ssh` | The key in Android Keystore, the agent, the start of OpenSSH, and the known computers |
| `app/.../data` | The list of computers, in Android's own SQLite until the core can keep it |
| `app/.../files` | SFTP, editing a text file, and checking YAML and JSON |
| `app/.../ui` | Drawing, typing and touch |
| `app/.../Desk.kt`, `Pages.kt` | What is open and saved, and which screen shows it |
| `app/.../Keep.kt`, `Approve.kt` | The service for open sessions, and the question for the fingerprint |
| `app/.../Setup.kt`, `ssh/Order.kt` | Letting a phone in: with a password once, through another server, or with a code |
| `server/gc-terminal` | Shows a code on a server and lets one phone in. One file of Python without other parts |
| `ci/proof.sh` | Runs everything on a device against a throwaway server |

## How bytes travel
1. A program or server writes bytes.
2. They go straight to libghostty-vt, with a fixed limit on memory.
3. The screen reads only the lines that changed and draws them once for each frame.
4. Marks from the shell (OSC 133) tell the core where a command starts and ends. The core keeps blocks as ranges of lines, not as copies.

## Codi and other languages
The core is written in Codi, with its Kotlin and C bindings. If Codi lacks something, it is built into Codi. Kotlin may cover a gap only until then.

| Imported engine | Can Codi replace it? |
| --- | --- |
| libghostty-vt | Probably, later. Its job is large, and a replacement has to pass the same tests. Checked again before Stable |
| OpenSSH | No. It is proven security software |
| SQLite | Used through Codi. Codi's own record decides |

## Data
- Saved: computers, groups, key references, known host fingerprints, runbooks and appearance.
- Command history stays on the device, can be turned off for each computer, and has a time limit.
- Output is kept only while a session is open, unless it is saved on purpose.
- Private keys, passwords and tokens never enter the database, sync, logs, exports or backups.

## Boundaries with other products

| Product | Boundary |
| --- | --- |
| Commander | Manages enrolled devices and gives AI helpers approved access. Terminal is where a person types. Its terminal tab reuses this engine |
| UCLI | Provides commands. Terminal runs and shows them |
| Vault and Keyring | Own credentials and system keys. Terminal is not a password store |
| Android Access | Owns access with extra rights on Android. Terminal does not ask for root |

## Identifiers
Application ID `com.goreecloud.terminal`, planned and not registered. Previews are called `com.goreecloud.terminal.preview` and live beside it. The lowest Android version is Android 10. The engines are built for it, but only Android 16 and 17 have been tested.

| Document control | Value |
| --- | --- |
| Status | First preview |
| Internal document revision | rev.5 |
| External document version | 1.0.0 |
| Last edited | 2026-12-28T02:14:35+00:00 |
