# Implemented features

There are two separate apps, each with a first preview for my own phone. There is no release.

## GoreeCloud Terminal

The command line on the phone itself. 28 tests pass on an emulator with Android 16 and on a OnePlus N200 with Android 17. They add real packages from Debian, log in to a throwaway server with `ssh`, and use the whole app like a person. I wrote and ran them myself.

- **A real Debian 13** that the first start unpacks from the app, without the internet. Git, Python, SSH, nano, tmux, jq and more are there from the start.
- **Root inside:** `su` and `sudo` ask in the app and show the command. Root has its own tab with a red ring. The phone is not rooted.
- **Tabs** that go on while another app is used. The header shows the folder, or the server that `ssh` has reached.
- **Tools:** twelve that are often needed, and a search in all of Debian. A bar shows how far it is, also for `apt` in a tab.
- **A copy to go back to:** everything but the home folder is kept and brought back with a tap.
- **Copying, picking and finding**, as in Terminal Remote.
- The result of each command stands beside it.

### Not there yet
- Files of the phone, such as Downloads, can't be reached. Backup, settings, tips and widgets are missing, and so are the editor and the Docker view.
- Android ends background programs when an app has more than about 32. That is not handled yet.
- Programs that want to read how busy the phone is, such as `top`, see little, because Android hides it.
- Files that root gives to another user inside keep that only for the programs, and not for good.
- Updates of Debian are up to the person: `sudo apt update`, then `sudo apt upgrade`.

## Terminal Remote

The app for other computers. It covers most of step 2 of the [roadmap](ROADMAP.md).

The tests pass on an emulator with Android 16 and on a OnePlus N200 with Android 17, against a throwaway server. I wrote and ran them myself. One of them uses the whole app like a person: from the first start to a mended file on the server.

- **One tap to log in:** a list of saved computers, and the same computers on the app's icon when it is held.
- **Adding a computer:** with its address and a user name, by pasting an `ssh` line, from an OpenSSH settings file, or by scanning a code.
- **Letting the phone in:** with the password once, through a server that knows both, or with `gc-terminal add` on the server. After the first login, other computers that the server knows are offered.
- **Servers at home:** Android 17 keeps apps out of the network around the phone. The app asks for it when such a server is opened, not before.
- **First connection and changed computer:** a picture and a code to compare. A computer that has changed is stopped before anything is signed.
- **A key that asks:** Android wants the fingerprint or the screen lock for each login. The protected part of the phone enforces it. Without a screen lock, the key does not ask, and the app says so.
- **Coming back:** a lost signal is noticed, and the app reconnects by itself. With tmux on the server, the work goes on meanwhile. A key that asks can only be used while the app is on the screen, so then it waits for that.
- **Open sessions go on** while another app is used or the screen is off. A notification says how many are open, not where.
- **Copying:** all text that a session still has, what is on the screen, the last command with its answer, or text picked by hand. Lines that the screen broke come out whole. More than 256 KB goes into a file, or only its end is copied. Nothing is copied without a tap, and a server can't read or change the clipboard.
- **Finding:** words in everything that a session still has. Small and large letters from a to z are the same.
- **Files:** folders of a computer, a search in the folder, new files, and a session that starts in a folder.
- **Editor:** line numbers, colors, undo, indent keys, search, marks at changed lines, and a check of YAML and JSON while writing. A mistake is explained and often mended. A change by someone else is never overwritten without asking.

### Not there yet
- Logging in with a password each time, keys from elsewhere, jump hosts, port forwarding, settings, setup, tips and widgets.
- The result beside a command does not appear in a session that tmux keeps, because tmux does not pass the marks on.
- In a session that tmux keeps, only what is on the screen can be copied and found. tmux keeps the older lines on the server, and the app does not ask for them yet. The last command is not offered there either.
- The setting "This is production" is saved, but nothing asks yet.
- Wi-Fi, a mobile network, long use and the battery are not tested. The fingerprint question is not tested automatically.

## What the engine proof showed

Tested on December 26, 2026 on a OnePlus N200 with Android 17, and on an emulator with Android 16 and memory pages of 16 KB. 22 of 22 tests pass on both.

- **Terminal:** libghostty-vt reads the output of a program, and the app draws it with color, bold text, wide letters and letters with accents.
- **Typing:** the soft keyboard, a real keyboard, the key row with esc, ctrl, tab and arrows, and a new size after turning the phone. Only the shell part is tested automatically. The keyboards themselves are not tested yet.
- **SSH:** the OpenSSH client inside the app opens a shell or runs one command on a server.
- **Keys:** Android makes the key and signs the login. On the OnePlus the key lies in the protected part of the processor, not in a chip of its own. On the emulator it lies in software only.
- **Commands as blocks:** each command gets its result and time, and a failed one gets a red ground. The server's shell has to send marks (OSC 133). The app does not set them up yet.
- **Paste guard rules:** in the core. No screen uses them yet.

## Below the screens, for daily use

No screen shows these yet. The drawings of some are still waiting for approval.

- **Saved computers:** a list on the device, in no backup. No password and no key is in it.
- **Telling computers apart:** before anything is signed, the app asks a computer for its key and compares it. The result is known, new, changed or not reachable, with the reason. A new one gets the same code and picture that `ssh-keygen -lv` draws.
- **Reading addresses:** a pasted line such as `ssh -p 2222 sam@home.example`, and a whole settings file of OpenSSH. Options that the app does not use yet are named, not dropped in silence.
- **Files:** lists folders, and opens, makes and saves text files up to 2 MB over SFTP. The file itself stays, with its rights, owner, links, line ends and byte order mark.
- **Safe saving:** a whole copy is written beside the file first. If someone else has changed the file, nothing is written, and both changes are joined if they are in different places. After saving, the file is read back and compared.
- **Checking:** YAML and JSON. A mistake comes with its line. For a wrong indent, a tab or a missing space after a colon, a mended text is offered, but only if it can be read afterwards.

## Measured on the OnePlus

| What | Target | Result |
| --- | --- | --- |
| A typed letter appears, while a log is printed at 26 MB a second | 95 of 100 within 50 ms | 30 ms, worst 35 ms |
| A typed letter appears, when it is quiet | 95 of 100 within 50 ms | 46 ms, worst 56 ms |
| Memory while more than 100 MB are printed | Within a fixed limit of 150 MB | Grew by 55 MB |
| One session for 60 minutes, with the screen off and Android's deep idle on | It survives | It survived. The server sent a line every 5 seconds, and the longest gap was 6 seconds |
| The engine alone, without a screen | None | 59 to 65 MB a second |

These are times of a test build, with 100 keys each. The time from the finger to the touch signal, and from the finished picture to the light of the screen, is not in them. An emulator only checks that it works, so its times do not count.

## Known limits
- Saving a file needs the right to change it. Files that only an administrator may change open for reading.
- A folder with more than 20,000 things is cut off, and names that are not UTF-8 are left out.
- In YAML files over 200 KB, a mistake is found but no mended text is offered.
- Whether a setting makes sense to the program that reads it is not checked.
- In the test of 60 minutes, the USB cable kept the processor awake and carried the connection. Real sleep, Wi-Fi, a mobile network and the use of the battery are not tested yet.
- Block marks can move to a wrong line after very long output, once the oldest lines are dropped.
- Pictures in the terminal are turned off.
- Nothing is saved, and nothing can be opened by a person yet.

## Approved designs

The icon in four versions and ten drawings were approved on December 26, 2026, and eight more on December 27, 2026. They are in [design](design).

| Document control | Value |
| --- | --- |
| Status | First preview |
| Internal document revision | rev.10 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T08:20:00+00:00 |
