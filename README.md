<img src="docs/design/icon.svg" width="96" alt="GoreeCloud Terminal icon: a prompt and its cursor">

# GoreeCloud Terminal

**Every machine, one prompt away.**

A native terminal for Android that connects to your servers over SSH and keeps your place when the signal drops. A native Linux app follows.

It is free and open source. There are no ads, trackers, accounts or paid features, and AI is optional and off.

> **Planning.** This repository holds documents and drawings only. There is no application code, build or release yet.

| Session | Sidebar | Paste guard | Your key |
| --- | --- | --- | --- |
| <img src="docs/design/session.png" width="190" alt="A session where each command has its own output, time and result"> | <img src="docs/design/sidebar.png" width="190" alt="A sidebar with open sessions and saved computers"> | <img src="docs/design/paste-guard.png" width="190" alt="A warning that a pasted command deletes a folder, before anything runs"> | <img src="docs/design/setup-key.png" width="190" alt="A setup step that makes a key inside the phone's security chip"> |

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
| **Runbooks** | Saved steps with checks and a readable record |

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
- [Architecture](docs/ARCHITECTURE.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

## Running your own

Terminal will need no GoreeCloud server or account. No address, account or key is a default, and it sends nothing to GoreeCloud.

## License

[Apache-2.0](LICENSE) for source and documents. The icon, the drawings and the GoreeCloud names are not covered by it. No outside code is included yet.

Termux, Termius, ConnectBot, JuiceSSH, Ghostty and OpenSSH belong to their makers. GoreeCloud Terminal is not connected with or approved by them.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T09:26:58+00:00 |
