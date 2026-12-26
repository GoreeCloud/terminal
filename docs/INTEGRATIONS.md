# Integrations

The app uses Codi and the engines below. The other integrations are planned.

| Platform system | Use |
| --- | --- |
| GoreeCloud UI | Theme, floating controls, frosted sidebar and window buttons |
| GoreeCloud Mesh | Session handoff, and a small approved interface for commands |
| GoreeCloud Identity | Only for sync and handoff. The app works without signing in |
| Open Sync | Optional sync of computers, runbooks and appearance. Never keys, passwords, history or output |
| Wardveil | Rules for the paste guard, alerts for changed host keys, and security review |
| GoreeShield | Secret shield, consent and time limits for history |

| Other product | Use |
| --- | --- |
| GoreeCloud AI | Optional. The person enters an own server or an OpenRouter key. Where text goes and what it can cost is shown first |
| Codi | Language of the shared core. Works through its Kotlin interface |
| UCLI | Tools for the local shell where they run on Android |
| Commander | Reuses the terminal engine |
| Vault and Keyring | Credentials and system keys, once they are ready |
| GoreeCloud Keyboard | Can show the context keys itself. Every other keyboard works too |

## Command line, API and MCP
A terminal inside an AI tool is a remote control for servers. So the interface starts with reading only: the list of computers and the state of sessions, without output. Running something needs approval on the device, and belongs to Commander.

## Third party

| Part | License | Status |
| --- | --- | --- |
| libghostty-vt 1.1.0 | MIT | Built from source, works on a phone |
| OpenSSH portable 10.6p2 | BSD-style | Built from source, works on a phone |
| OpenSSL 3.5.10, only libcrypto | Apache-2.0 | Built from source, for OpenSSH |
| JetBrains Mono 2.304 | OFL-1.1 | In the app |
| SnakeYAML Engine 3.2 | Apache-2.0 | Checks YAML files |
| Jetpack Compose | Apache-2.0 | In the app |
| SQLite | Public domain | Through Codi |

[Engines](ENGINES.md) has the checks, notices and known problems. No code from Termux may be used. Its app is GPL-3.0-only.

Android and Linux only need standard OpenSSH servers. Nothing has to be installed on a server. tmux and shell marks add features where they exist.

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T23:45:00+00:00 |
