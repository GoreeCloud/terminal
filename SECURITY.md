# Security and privacy

> The app is not finished. The rules marked in [what is tested](#what-is-tested) hold in the engine proof. The rest is planned.

## Rules
1. An unknown host fingerprint asks, unless a code from the server itself, or a server that already let this phone in, has told it. A changed one stops the connection, and a code does not change that.
2. Private keys are made in protected storage and are never exported. An imported key is kept encrypted, and the app says that it is weaker.
3. Forwarding the key agent is off, and is allowed for one computer at a time.
4. Text from a server is untrusted. It cannot read the clipboard, open a link, start a download or send input without permission.
5. Pasted text is shown before it runs when it has more than one line, hidden characters or a risky command.
6. Passwords, tokens and keys never appear in logs, notifications, exports, sync, backups or bug reports.
7. The app switcher shows no output. Screenshots follow the person's own setting.
8. Every program in the package of Terminal Remote is built from pinned source. Nothing is downloaded and run. Terminal brings a Debian along that Debian has signed, and gets packages from there when the person asks for them.
9. AI is off, sees only text that the person chose and checked, and can never run a command.
10. Cryptography comes from OpenSSH and Android. This project never writes its own.
11. A password for a server is used once, to put the key of the phone there. Terminal wipes it and saves it nowhere, and only types it after the server was recognized. The app stays out of the service of Android that fills in forms, so no password manager is offered what is typed here.
12. A code from `gc-terminal add` holds a key that works once, for five minutes, and only to hand over a key. The server asks a person before it lets the phone in.

## GoreeCloud Terminal
1. Debian and everything in it lie in the app's own folder, and run as the app. Root inside is not root of the phone.
2. Nothing becomes root in silence. `su` and `sudo` open a question in the app that shows the command, and root gets a tab of its own.
3. A server can't ask for root or for anything else. The notes between Debian and the app are files, and not signs in the output.
4. Packages need a good signature from Debian. Terminal adds no other source.
5. Any program that runs inside can read the home folder and the keys in it. That is as on every computer. So only run what you trust.
6. Another app can open Terminal, but can't give it a command.

## Permissions
Network, notifications, servers in the network around the phone (from Android 17 on, asked for when such a server is opened), the fingerprint question, and a service that keeps open sessions alive. The camera, only while a code is scanned. Pictures are looked at in memory and never kept. Files on the phone are reached only through Android's own file picker. No root and no access to all files.

## What must be refused
Tests cover a changed host key, a removed key, hostile escape sequences, hidden characters in pasted text, very long lines, a locked phone, a full disk, and a link that hides its real address.

## What is tested
In GoreeCloud Terminal:
- An archive that wants to write outside its folder, also through a link, is refused. So is a damaged one.
- Root inside can't see other apps or shared files, and can't change the phone.
- A package source without a good signature is refused.
- `sudo` opens nothing by itself.

In Terminal Remote:

In the engine proof, on an emulator and on a real phone:
- An unknown or changed host key ends the connection before anything is signed.
- A key that the server does not know, and a person who says no, are refused.
- The agent answers only two requests: name the key, and sign. Everything else is refused.
- Host and user names that look like options or contain spaces or line breaks are refused.
- Output that asks for the clipboard, sets it, asks for the title or sends a picture does nothing. Random bytes and a line of 3 million letters do not end the app.
- A program that is started sees no open files and no settings of the app.
- Looking at a computer signs nothing and does not accept it. Accepting one leaves the others as they are.
- A file is not saved over a change that the app has not seen. A copy beside it can be read only by its owner, and is gone afterwards.
- A shortcut on the app's icon only works with a random word that this app put there. Another app can open Terminal, but it can't choose a computer.
- The path of a folder reaches the server as numbers, so a name can't be read as a command.
- Files that are not text, are too large, or are not files at all are refused. A YAML file with 100,000 levels does not end the app.

## Privacy
- Analytics are off until someone agrees, and cover only this app.
- History can be turned off, has a time limit and can be erased.
- There are no ads, trackers or paid features.

## Limits
- The secret shield and the paste guard lower risk. They cannot catch everything.
- A key in protected storage cannot be copied, but someone with an unlocked phone and the right finger can use it.

## Report a problem
Tell [GoreeCloud Support](https://github.com/GoreeCloud/support/security/advisories/new) in private. It takes security problems for everything that GoreeCloud makes. You need a GitHub account for the form. Please name Terminal and its version, and do not open a public issue.

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.8 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T08:20:00+00:00 |
