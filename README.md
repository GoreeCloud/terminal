<img src="docs/design/icon.svg" width="96" alt="GoreeCloud Terminal icon: a prompt and its cursor">

# GoreeCloud Terminal

**Every machine, one prompt away.**

A native terminal for Android that connects to your servers over SSH and keeps your place when the signal drops. A native Linux app follows.

It is free and open source. There are no ads, trackers, accounts or paid features, and AI is optional and off.

> **First preview.** The app connects to servers, keeps their work alive and edits files. It is for my own testing: there is no release and no download. See [what works](docs/IMPLEMENTED%20FEATURES.md) and what does not yet.

| Session | Sidebar | Files | A mistake in YAML |
| --- | --- | --- | --- |
| <img src="docs/design/session.png" width="190" alt="A session where each command has its own output, time and result"> | <img src="docs/design/sidebar.png" width="190" alt="A sidebar with open sessions and saved computers"> | <img src="docs/design/files.png" width="190" alt="A folder on a server with settings, a script and a file that may hold passwords"> | <img src="docs/design/mistake.png" width="190" alt="A YAML file with a line that is one space too far in, and an offer to fix it"> |

These are drawings, not screenshots. Names in them are examples. A [drawing of the Linux window](docs/design/linux.png) shows a session picked up from the phone.

## What will set it apart

| | |
| --- | --- |
| **Pick up where you left off** | Work goes on when the phone sleeps, and later moves between phone and computer |
| **Commands as blocks** | Each command keeps its own output, time and result |
| **Paste guard** | Says what a pasted command would do before it runs |
| **Keys that never leave the phone** | Made in protected storage, unlocked with a fingerprint |
| **Keys that fit the program** | The key row changes for vim, tmux, htop and less |
| **Secret shield** | Masks tokens in the app switcher, notifications and copies |
| **Edit files** | YAML, JSON and other text files on a server, checked before they are saved |
| **Runbooks** | Saved steps with checks and a readable record |

## Let your phone in

You need nothing but Terminal on the phone. It gets into a server in one of three ways, and only once. After that, one tap and your fingerprint are enough.

- **Your password.** Type the address, your user name and the password. Terminal puts the phone's key on the server and forgets the password.
- **A server that knows both.** After the first login, Terminal offers the other computers that this server has in its SSH settings.
- **A code.** Put [gc-terminal](server/gc-terminal) on the server, run `gc-terminal add`, and scan what it shows. It needs Python 3.8 and no administrator rights, and it opens no port.

## Planned Android application split

Terminal will provide a local, rootless command-line environment and a full SSH client. Terminal Remote will provide remembered server profiles and one-tap SSH access after setup, without a local shell, package manager or privilege bridge. Both will include native YAML/ENV editing, Docker/Compose client management, Copy All Text and semantic status indicators. The existing preview is the SSH foundation; neither independent app target is yet qualified. See [planned features](docs/PLANNED%20FEATURES.md).

## How it will be built

| Part | Technology |
| --- | --- |
| Android app | Kotlin and Jetpack Compose |
| Linux app | Qt Quick |
| Shared core | [Codi](https://github.com/GoreeCloud/codi) |
| Terminal state | [libghostty-vt](https://github.com/ghostty-org/ghostty) |
| Connection | [OpenSSH](https://www.openssh.com/) |
| Design | [GoreeCloud UI](https://github.com/GoreeCloud/gc-ui) |

## Find your way around

- [Roadmap](docs/ROADMAP.md)
- [Planned features](docs/PLANNED%20FEATURES.md) and [implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md) and [engines](docs/ENGINES.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

## Build it

You need Linux, a JDK 21, Gradle 9.5, the Android SDK with NDK 28.2 and [Codi](https://github.com/GoreeCloud/codi). The [workflow](.github/workflows/android.yml) shows every step.

1. `engines/build.sh fetch`, then `engines/build.sh build arm64-v8a` and the same for `x86_64`
2. `core/test.sh codi`, then the `codi build` line of the workflow
3. `gradle :app:assembleDebug :app:assembleDebugAndroidTest`
4. `ci/proof.sh app.apk test.apk` with an emulator, or with `--phone` for a phone on USB

## Running your own

Terminal will need no GoreeCloud server or account. No address, account or key is a default, and it sends nothing to GoreeCloud.

## License

[Apache-2.0](LICENSE) for source and documents. The icon, the drawings and the GoreeCloud names are not covered by it. The parts by others keep their own licenses, listed in [engines](docs/ENGINES.md).

Termux, Termius, ConnectBot, JuiceSSH, Ghostty and OpenSSH belong to their makers. GoreeCloud Terminal is not connected with or approved by them.

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.6 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T20:55:00+00:00 |
