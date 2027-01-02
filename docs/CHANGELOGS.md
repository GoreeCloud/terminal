# Changelogs

No version is released. Previews for my own phone start with 0.1.0-dev.1.

## January 1, 2027
- 0.1.0-dev.3: a code no longer takes the place of a key that the phone already knows for a computer. A changed computer stops there too, and a person compares it on its own screen.
- 0.1.0-dev.3: two computers can be added at the same time. They go one after the other, and each question waits for its own answer. Before, the second question took the place of the first, which then hung for three minutes.
- `gc-terminal add` always counts its 5 minutes in the time zone of the computer, like the SSH server does.
- 0.1.0-dev.3: OpenSSH 10.7p2 takes the place of 10.6p2. It repairs many faults. The gravest one in the client could not be reached in this app.
- The engine can give the whole text of a session at once, up to 256 KB, without changing the view or the clipboard.
- 0.1.0-dev.4: the menu of a session. It copies all text, what is on the screen, or the last command. Text can also be picked by hand, after holding a word or from the menu. What is copied is plain text and marked as private, so Android hides its preview.
- 0.1.0-dev.4: more than 256 KB is not copied in silence. The app says how much it is, and offers to save all of it as a file, or to copy the end.
- 0.1.0-dev.4: words can be found in everything that a session still has, from the newest place on.
- 0.1.0-dev.4: with a real keyboard, Ctrl+Shift+C copies and Ctrl+Shift+F finds.
- **GoreeCloud Terminal 0.1.0-dev.1:** the first version of the app for the phone itself, with a Debian, a root of its own inside the app, tabs, tools from Debian, `ssh`, and a copy to go back to.
- Terminal Remote 0.1.0-dev.7: nothing new to see. It now shares its terminal with the other app, and its build checks that it has nothing that runs commands on the phone.
- 0.1.0-dev.6: Terminal Remote has an icon of its own, a prompt whose cursor sends a signal, on amber. Terminal keeps the graphite one.
- 0.1.0-dev.5: the app now has its right name, Terminal Remote. There will be two separate apps. Saved computers and the key stay, because Android still knows it by the same name. GoreeCloud Terminal, the command line on the phone itself, is another app and not begun.
- Test only: the setup test waits for the button "Open" before it taps. On a slow emulator it tapped "Open Home Server" instead, and then waited for the wrong computer.
- 0.1.0-dev.3: on a small screen with the keyboard open, the picture on the password screen makes room, so that both buttons can be seen.
- 0.1.0-dev.3: nothing that is typed in the app is offered to the password manager of the phone. Before, Bitwarden asked whether it may keep a password that Terminal promises to forget. Found on a real phone, because an emulator has no password manager.

## December 29, 2026
- Android test follow-up: the first-start emulator test left the address-derived name in the expanded form. The test now brings the name field into view and requires the exact edited value before connecting, including a separate screen callback check. Host key and authentication checks are unchanged. Hosted verification confirmed the name changed, but the failure screenshot showed that the server already knew the phone. The password and trusted-server setup test had run before the first-start test and vouched for the same disposable SSH endpoint. Run the first-start test first, assert both starts are untrusted, and wait for its saved host to be forgotten before the setup test. The exact host-key comparison remains required. All tests passed on GitHub afterwards.

## December 27, 2026
- Linked all approved screens into one app, 0.1.0-dev.1: first start, adding and importing computers, sessions, files and the editor.
- One tap on a computer logs in, from the list and from the app's icon.
- Added a key that asks for the fingerprint or the screen lock each time, and a service that keeps open sessions alive.
- Added both approved animations: connecting, and the signal that is lost and comes back.
- Security problems now go to GoreeCloud Support.
- 0.1.0-dev.2: the colors of a new computer stay in one row on a narrow phone.
- 0.1.0-dev.2: a new file can only be made once its folder is there. Before, a tap that came too early lost what was typed.
- 0.1.0-dev.3: a phone gets into a server without another terminal app: with the password once, through a server that knows both, or with a code. Adding a computer only needs its address and a user name.
- 0.1.0-dev.3: a key is no longer lost when the last line of `authorized_keys` has no end.
- 0.1.0-dev.3: servers in the home network can be reached on Android 17. Android asks once, and the app says it plainly if the answer was no. Before, such a server only seemed to be silent. The tests had used a server on the USB cable, which Android does not block.

## December 26, 2026
- Started the project with its plan, its approved icon and five approved drawings.
- Added the engine proof: libghostty-vt 1.1.0, OpenSSH 10.6p2 and libcrypto 3.5.10 built from checked source, a core in Codi, and a session screen in Compose.
- Added a key in Android Keystore with an SSH agent that can only name it and sign with it.
- Added tests for a phone or an emulator against a throwaway server, and the record of the [engines](ENGINES.md).
- Added saved computers, telling servers apart, reading addresses and OpenSSH settings, and opening, checking and saving YAML and other text files. No screens yet.
- Added the approved drawings of five more screens.
- Held one session for an hour on a phone with its screen off.
- Built the approved screens: computer, keys, first connection, changed computer, lost connection, sidebar and the full session header. They are not connected to each other yet, and there is still no app to install.
- Added the line to a computer: it asks before it trusts, notices a lost signal, tries again by itself and says why a connection did not work. With tmux on the server, the work goes on meanwhile.
- Fixed: checking a large YAML file took so much memory that Android ended the app. It now reads piece by piece: 4 MB instead of hundreds, and five times as fast.
- Fixed before it was used: after a new connection, text was written over the old text, and a view that showed another session before kept some of its lines.
- Fixed before the first merge: the terminal painted over the bar above it, and the clock was dark on a dark ground.

| Document control | Value |
| --- | --- |
| Status | First preview |
| Internal document revision | rev.17 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T08:20:00+00:00 |
