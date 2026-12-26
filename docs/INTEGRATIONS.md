# Integrations

Planned. No integration exists or has been tested.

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
| Codi | Language of the shared core |
| UCLI | Tools for the local shell where they run on Android |
| Commander | Reuses the terminal engine |
| Vault and Keyring | Credentials and system keys, once they are ready |
| GoreeCloud Keyboard | Can show the context keys itself. Every other keyboard works too |

## Command line, API and MCP
A terminal inside an AI tool is a remote control for servers. So the interface starts with reading only: the list of computers and the state of sessions, without output. Running something needs approval on the device, and belongs to Commander.

## Third party

| Part | License | Status |
| --- | --- | --- |
| libghostty-vt | MIT | Chosen, not imported |
| OpenSSH portable | BSD-style | Chosen, not imported |
| SQLite | Public domain | Through Codi |

No code from Termux may be used. Its app is GPL-3.0-only.

Android and Linux only need standard OpenSSH servers. Nothing has to be installed on a server. tmux and shell marks add features where they exist.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T09:26:58+00:00 |
