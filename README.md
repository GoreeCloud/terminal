<img src="docs/design/icon.svg" width="96" alt="GoreeCloud Terminal icon: a prompt and its cursor"> <img src="docs/design/icon-remote.svg" width="96" alt="GoreeCloud Terminal Remote icon: a prompt whose cursor sends a signal">

# GoreeCloud Terminal

Two separate, native apps for Android live here. Each works without the other, and a native Linux app follows.

| App | What it is | State |
| --- | --- | --- |
| **GoreeCloud Terminal**<br>Your device. Your command line. | A command line on the phone itself: a real Debian with a root of its own, packages, scripts and SSH. An alternative to Termux | First preview |
| **GoreeCloud Terminal Remote**<br>Every machine, one prompt away. | Saved computers, one tap to log in, and a session that keeps its place when the signal drops. An alternative to Termius | First preview |

It is free and open source. There are no ads, trackers, accounts or paid features, and AI is optional and off.

> **First previews.** Terminal runs a Debian on the phone. Terminal Remote connects to servers, keeps their work alive and edits files. Both are for my own testing: there is no release and no download. See [what works](docs/IMPLEMENTED%20FEATURES.md) and what does not yet.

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

## A computer inside the phone

GoreeCloud Terminal brings a Debian along, with Git, Python, SSH and more.

- **Nothing to set up.** The first start unpacks it, without the internet.
- **You are root in there.** `su` and `sudo` ask in the app first. The phone is not rooted, and Android and other apps stay out of reach.
- **Everything that Debian has.** Add a tool with a tap or with `apt`. Debian checks the signature of each package.
- **Your servers, as always.** `ssh home` works as on every computer, and the app shows where your commands go.
- **Go back.** Keep a copy before you try something, and return to it with a tap.

## Let your phone in

This part is about Terminal Remote.


You need nothing but Terminal Remote on the phone. It gets into a server in one of three ways, and only once. After that, one tap and your fingerprint are enough.

- **Your password.** Type the address, your user name and the password. Terminal Remote puts the phone's key on the server and forgets the password.
- **A server that knows both.** After the first login, Terminal Remote offers the other computers that this server has in its SSH settings.
- **A code.** Put [gc-terminal](server/gc-terminal) on the server, run `gc-terminal add`, and scan what it shows. It needs Python 3.8 and no administrator rights, and it opens no port.

## What both apps will share

Terminal Remote has no local shell, package manager or privilege bridge, and its build stops if it ever contains one. Both apps will have editing of YAML and ENV files, Docker and Compose, Copy All Text, and signs for the state of things. They share the terminal engine and the core, but not their data. See [planned features](docs/PLANNED%20FEATURES.md).

## How it will be built

| Part | Technology |
| --- | --- |
| Android app | Kotlin and Jetpack Compose |
| Linux app | Qt Quick |
| Shared core | [Codi](https://github.com/GoreeCloud/codi) |
| Terminal state | [libghostty-vt](https://github.com/ghostty-org/ghostty) |
| Connection | [OpenSSH](https://www.openssh.com/) |
| The system inside Terminal | [Debian](https://www.debian.org/) with [PRoot](https://github.com/termux/proot) |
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
3. `gradle :app:assembleRemoteDebug :app:assembleRemoteDebugAndroidTest`
4. `ci/proof.sh app.apk test.apk` with an emulator, or with `--phone` for a phone on USB

For GoreeCloud Terminal, see its own [workflow](.github/workflows/local.yml). It also needs `engines/local.sh` for Debian and PRoot, and `ci/local.sh` runs its tests.

## Running your own

Neither app will need a GoreeCloud server or account. No address, account or key is a default, and it sends nothing to GoreeCloud.

## License

[Apache-2.0](LICENSE) for source and documents. The icon, the drawings and the GoreeCloud names are not covered by it. The parts by others keep their own licenses, listed in [engines](docs/ENGINES.md).

Debian, Termux, Termius, ConnectBot, JuiceSSH, Ghostty and OpenSSH belong to their makers. The GoreeCloud apps are not connected with or approved by them.

| Document control | Value |
| --- | --- |
| Status | First previews |
| Internal document revision | rev.9 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T08:20:00+00:00 |
