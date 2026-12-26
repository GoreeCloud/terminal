# Competitive objectives

These are goals. Nothing is proven, and Terminal is not better than any of these today.

| Product | What people dislike | What Terminal must do |
| --- | --- | --- |
| Termux | [Sessions die when Android stops the app](https://termai.sh/blog/termux-alternatives), and there is no list of computers | Survive an hour with the screen off, attach again by itself, and offer saved computers with one tap |
| Termux on Google Play | A separate version whose [packages had to be patched](https://github.com/termux-play-store) to run on newer Android | Target the current Android version from the first build |
| ConnectBot | [Keyboard faults](https://termai.sh/blog/connectbot-alternatives), such as Shift and 8 being swallowed | A recorded test for every printable key, Ctrl, Alt and arrow combination, on touch and hardware keyboards |
| Termius | [Price, and sessions that end in the background](https://justuseapp.com/en/app/549039908/termius-terminal-ssh-client/reviews) | Everything is free. Sync is optional and self-hosted, and no account is needed |
| JuiceSSH | [Removed from Google Play in December 2025](https://botmonster.com/coding/android-ssh-client-termius-compared/) after years without an update | Open source, dated releases, and data that can be exported |
| Android's Linux terminal | A virtual machine that [many phones cannot run](https://www.androidauthority.com/galaxy-z-flip-7-linux-terminal-3578675) | Work on every supported phone without a virtual machine |

The complaints come from search results, reviews and competitors' own pages on December 26, 2026. Some of those pages sell a rival app. They are leads, not measurements.

## How it is measured
- The targets in the [roadmap](ROADMAP.md)
- Share of dropped connections that come back without a tap
- Faults found by the keyboard test, on every release

On Linux, the ones to learn from are Ghostty, kitty and WezTerm.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T09:26:58+00:00 |
