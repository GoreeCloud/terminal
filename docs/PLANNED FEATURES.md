# Planned features

Everything here is planned unless the implementation evidence says otherwise.

## Signature features

| Feature | What it does | Accepted when |
| --- | --- | --- |
| Pick up where you left off | Remote work goes on when the phone sleeps or loses signal. Later, a session moves between phone and computer | A session survives one hour with the screen off, and attaches again by itself after a lost network |
| Commands as blocks | Each command keeps its own output, time and result. Long output folds, one tap copies one output, and a notification comes when a long command ends | Works in bash, zsh and fish. A shell without support still works as a plain terminal |
| Paste guard | Shows pasted text before it runs, names what deletes or overwrites, and asks first on computers marked as production | Hidden characters, line breaks and look-alike commands are caught by tests. It never runs anything by itself |
| Keys that never leave the phone | Made and kept in Android's protected key storage, unlocked with a fingerprint, and used for one computer at a time | The private key cannot be exported. The app says whether the phone's hardware or software protects it |
| Keys that fit the program | The row above the keyboard changes for vim, tmux, htop and less, and offers the next word of a command | Every row works with touch, and nothing is lost with a hardware keyboard |
| Secret shield | Masks tokens and passwords in the app switcher, notifications, copies and shared output | Known formats are caught by tests. The app says that it cannot catch everything |
| Runbooks | Saved commands with blanks to fill in, a check before each step and a readable record at the end | A step that fails stops the rest |

## The four required classes

| Class | Features |
| --- | --- |
| Signature | Session handoff, command blocks, paste guard |
| Advanced | Jump hosts, port forwarding, SFTP, split view, SSH certificates, approval for each use of a key |
| Intelligent | Context keys, suggestions and risk checks, on the device and without AI |
| AI | Explains an error or drafts a command from words. Off by default. The text is shown and cleaned before it is sent. AI never presses Enter |

## The terminal
- True color, wide characters, emoji, ligatures as an option, and images through the Kitty graphics protocol
- Search in the output, selection by word, line and block, and links that open only after a tap
- Themes for light and dark, text size by pinching, and a choice of fonts
- Input methods for other languages, hardware keyboards, mouse and stylus

## Computers and sessions
- Import and export of OpenSSH `config` and `known_hosts`
- Groups, colors, a production mark, and wake over the local network
- Several sessions at once, with a notification that lists them and can close them

## Widgets on Android
1. Running sessions with their state
2. One saved command with its last result

Names stay hidden until I allow them. The most an app may offer is five.

## Every app includes
Grouped and searchable settings, AI, privacy, support center, bug report, feature request, feedback, changelog, known issues, updates, version with build, channel, date and revision, About with licenses, and official links. Profile appears only when someone is signed in.

## Left out
- No telnet. It sends passwords unprotected.
- No account, subscription, ads or trackers.
- No downloadable package system before step 4 has shown what is needed.

## Independent Android targets and shared capabilities

Terminal: local shell, bundled qualified tools and ordinary SSH commands/aliases to other servers. Terminal Remote: remembered profiles and quick access after setup; no local root, shell, packages, arbitrary process execution or local fallback. Both: native YAML/YML, ENV and Compose configuration editing; native Docker/Compose client views and typed host operations over authorized SSH contexts. No Android Docker daemon is required. Secure file conflicts and secrets; no public unauthenticated Docker socket or implied production authority.

Copy All Text: copy retained primary-screen scrollback and active screen without manual selection; preserve logical lines and Unicode, omit control sequences, report limits explicitly. Visible/selected text, last-command copy where known, sensitive clipboard controls and user-selected large-output export are separate actions. Current development introduces an internal bounded snapshot adapter only; no clipboard or UI action is claimed. Alternate screen is refused by this initial adapter. Retention accounting, streaming export, clipboard UI and device qualification remain open.

Semantic colors, alerts, badges and indicators: preserve ANSI, use qualified design tokens and trusted typed state, label unknowns, include text/icon equivalents, accessible light/dark and reduced motion. Updated drawings require approval. No new artwork is approved by this plan.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T20:55:00+00:00 |
