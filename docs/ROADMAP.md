# Roadmap

Each step ends when its gate passes, not on a date. Order of platforms: Android first, then Linux. Windows and macOS are looked at only after Linux is stable.

| Step | What gets built | Gate | Status |
| --- | --- | --- | --- |
| 0. Identity | Icon, first drawings, project records, repository with documents only | I approve the icon and the drawings | Passed December 26, 2026 |
| 1. Engine proof | libghostty-vt, the OpenSSH client, signing in Android Keystore and the Codi core in one small Android build | All four work on my Android 17 phone. Typing stays smooth during heavy output. If Codi or Keystore falls short, the reason and the replacement are written down | Passed December 26, 2026 |
| 2. Daily SSH | Saved computers, import of OpenSSH settings, keys, reconnect, key row, copy and search | I use it instead of Termux for my own servers for two weeks without going back | In work. First preview December 27, 2026 |
| 3. Signature | Command blocks, paste guard, context keys, secret shield, runbooks, SFTP, port forwarding, widgets, setup and tips | Refusal tests pass. Every screen matches its approved drawing | Planned |
| 4. On the phone | A local shell with bundled tools | Works offline on Android 17 while the app targets the current Android version | Planned |
| 5. Android Stable | Support center, accessibility, security review, updates and recovery | Every release rule passes, including the four icon versions, the widgets, the wizard and tips, and the Codi rule if it applies by then | Planned |
| 6. Linux | Qt Quick app with tabs, splits and the same core | The same core tests pass. It installs, updates and removes cleanly on Zorin OS | Planned |
| 7. Handoff and AI | Phone to computer and back, AI help, Mesh interface | A session moves both ways without losing output, and everything works with AI off | Planned |

## Measured targets
[Implemented features](IMPLEMENTED%20FEATURES.md) has the results so far.

| What | Target |
| --- | --- |
| A typed character appears, 95th percentile | Under 50 ms on my Android 17 phone |
| Cold start to a usable prompt | Under 1.5 seconds |
| A 100 MB log is printed | No freeze, and memory stays within a fixed limit |
| Attached again after the network returns | Within 5 seconds |
| vttest screens | Pass, with every exception listed |

## Risks

| Risk | Response |
| --- | --- |
| Android stops work in the background | A foreground service with a visible notification, and work kept alive on the server with tmux where it is installed. A service of the type `specialUse` kept a session for one hour in step 1. Step 2 tests it on Wi-Fi and a mobile network, without a cable |
| Key hardware differs between phones | Check what the phone supports, say plainly what is used, and offer a key with a passphrase |
| Codi is too slow for heavy output | Output goes straight to libghostty-vt. Codi handles sessions and rules, not every byte |
| libghostty-vt changes | Pin an exact version and build it from source |
| Android developer verification reaches every app in 2027 | Decide on registration before other people depend on the app |
| Too much at once | Local and Remote work can progress independently once the boundary contract is established |

## Android split clarification

The independent local-plus-SSH and remembered remote-only targets can progress independently after their shared boundary is established. Remote may reuse the existing preview application ID only after verifying signer and migration. Both require YAML/ENV and Docker/Compose management, Copy All Text and semantic indicators. Advance copy snapshot engine before approved UI, then clipboard/export, retained-history accounting, and exact-device acceptance. Candidate is evidence-based and independent of the other target; the daily-use trial remains validation evidence, not a fixed Candidate waiting period.

| Document control | Value |
| --- | --- |
| Status | First preview |
| Internal document revision | rev.6 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T20:55:00+00:00 |
