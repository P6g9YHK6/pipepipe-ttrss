<p align="center"><img src="assets/logo.svg" width="128" alt="pipepipe-ttrss logo: a pixel television with the feed symbol on its screen"></p>

# pipepipe-ttrss

[![ci](https://github.com/P6g9YHK6/pipepipe-ttrss/actions/workflows/ci.yml/badge.svg)](https://github.com/P6g9YHK6/pipepipe-ttrss/actions/workflows/ci.yml)
[![PipePipe 5.7+](https://img.shields.io/badge/PipePipe-5.7%2B-c62828)](https://github.com/InfinityLoop1308/PipePipe)
[![Tiny Tiny RSS](https://img.shields.io/badge/Tiny%20Tiny%20RSS-API%20level%2025-e07000)](https://tt-rss.org)
[![Release](https://img.shields.io/github/v/release/P6g9YHK6/pipepipe-ttrss)](https://github.com/P6g9YHK6/pipepipe-ttrss/releases)
[![License](https://img.shields.io/github/license/P6g9YHK6/pipepipe-ttrss)](LICENSE)

*Tiny Tiny RSS, big big screen.*

PipePipe plugin that shows the unread YouTube videos of Tiny Tiny RSS as subscriptions.

> [!NOTE]
> In development: 0.1.x are test versions. It changes subscriptions and channel groups in PipePipe and feeds in Tiny Tiny RSS, so read [Good to know](#good-to-know) and make a backup of both first. Everything planned for the first release works in the tests; see [To do](#to-do).

**[Try the demo](https://p6g9yhk6.github.io/pipepipe-ttrss/)**: tap through its real screens in the browser.

<p align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/screens/subscriptions-dark.webp"><img src="docs/screens/subscriptions-light.webp" width="250" alt="PipePipe's subscriptions panel with the channel groups Films, Science and Space, and channels with their picture and subscriber count"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/screens/feed-dark.webp"><img src="docs/screens/feed-light.webp" width="250" alt="What's New in PipePipe with the unread videos of Tiny Tiny RSS"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/screens/test-dark.webp"><img src="docs/screens/test-light.webp" width="250" alt="The result of the connection test, a tick on every line from the settings to the sync"></picture>
</p>

## Quick start

1. In Tiny Tiny RSS, turn on **Enable API** in the preferences and make an app password
2. In PipePipe, open **Settings > Plugins**, add the repository `https://raw.githubusercontent.com/P6g9YHK6/pipepipe-ttrss/main/packages/index.json`, install **Tiny Tiny RSS**, restart, then fill in its settings
3. Every YouTube channel appears in the subscriptions panel by itself within seconds; open **All** and refresh

## Features

- **One subscription per channel**: every YouTube feed in Tiny Tiny RSS (channel, playlist or user).
- **Categories are channel groups**: channels added, renamed, moved or removed in Tiny Tiny RSS change the same way in PipePipe.
- **Subscriptions go both ways**: subscribe to a YouTube channel in PipePipe and it moves to Tiny Tiny RSS with its past videos marked as read; unsubscribe and its feed is deleted there.
- **Unread videos only**: What's New shows what is unread in Tiny Tiny RSS; a video read elsewhere disappears at the next refresh. PipePipe refreshes a channel every 5 minutes at most, see "Feed update threshold" in its settings.
- **Channel pages show everything**: unread videos first, then read ones, then older ones from YouTube while scrolling. Channel pictures and subscriber counts come from YouTube too, ten channels at a time after the first sync, and are renewed every week.
- **Watched means read**: at 80% of a video (adjustable), or with PipePipe's "Mark as watched", its article is marked as read. What is watched without a connection is sent later.
- **Played by PipePipe's own YouTube service**: quality, SponsorBlock, resume and downloads work as usual.
- **All unread videos on one page**: pick Tiny Tiny RSS in PipePipe's menu.

## Configuration

| Setting | What to enter |
| --- | --- |
| Test and sync now | Tap to check every step from the address to PipePipe's database and sync; the result says which one fails |
| Tiny Tiny RSS address | For example `https://rss.example.org` |
| User | The Tiny Tiny RSS user |
| App password | Preferences, Personal data, App passwords |
| Proxy user and password | Only when a proxy in front of Tiny Tiny RSS asks for basic auth |
| Mark as read after | How much of a video has to be watched, 80% at first |
| Category for new channels | Tap to pick one of the categories in Tiny Tiny RSS for channels subscribed to in PipePipe |

## Good to know

- The address must be https with a certificate Android trusts: PipePipe blocks plain http.
- A sign-in page in front of Tiny Tiny RSS (SSO) can't work, basic auth can.
- Tiny Tiny RSS decides the channel groups: **groups made in PipePipe are removed**, the ones holding SoundCloud or other channels too. Those subscriptions stay.
- **The first sync moves every YouTube subscription of PipePipe to Tiny Tiny RSS**, without its channel group. Channels under an `@name` address stay as they are, and so do channels Tiny Tiny RSS refuses.
- Unsubscribing deletes the feed with its articles in Tiny Tiny RSS; starred ones are kept there.
- When more than 3 channels disappear from PipePipe at once, or all of them, nothing is deleted in Tiny Tiny RSS and they come back. Unsubscribe from many in Tiny Tiny RSS.
- After subscribing on a YouTube page, that page offers **Subscribe** again: the subscription is now the one of this plugin.
- Before anything is removed, subscriptions and groups are saved to `Android/data/InfinityLoop1309.NewPipeEnhanced/files/ttrss-backups`. PipePipe can read the subscriptions back with **Import from > Previous export**.
- Subscriptions and groups are written to PipePipe's database, which is no official plugin interface. When a new PipePipe changes that database, syncing stops with a message until the plugin is updated; listing and reading go on.
- Changes in Tiny Tiny RSS arrive when PipePipe starts, and every 5 to 30 minutes while it is used.
- PipePipe stores plugin settings as plain text and includes them in its backups. Use an app password, not the main one.
- Marking as read needs the watch history and playback positions of PipePipe to be on. The furthest saved position counts, so skipping ahead does too. On the first refresh, videos watched before are marked as read.
- An article set back to unread stays unread until its video is started again.
- Live videos have no length: they stay unread until marked as watched by hand.
- What's New leaves out videos older than 13 weeks and shows 500 at most. They stay unread in Tiny Tiny RSS.
- Tiny Tiny RSS gives the date a video was last edited, which can be later than when it came out. Lengths are not known until a video is opened.
- A server that can't be reached leaves the list as it was.

## Build

Needs the Android platform 36 (`ANDROID_HOME`, or `ANDROID_JAR` pointing at its `android.jar`). Gradle downloads the rest, Java 25 included.

```bash
./gradlew test             # unit tests
./gradlew pluginPackage    # build/plugin/pipepipe-ttrss-<versionCode>.ppp, unsigned
```

CI runs both. It also runs the client against a real Tiny Tiny RSS, and the plugin in PipePipe on Android 9 and 14 emulators; every week again with the newest PipePipe and Tiny Tiny RSS.

The pictures are taken by `scripts/media/capture.sh` on an emulator, and the demo is in `site/`:

```bash
npm ci
python3 site/build.py _site && node scripts/site-test.mjs _site
```

## To do

- A first release

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request, and [SECURITY.md](SECURITY.md) to report a vulnerability privately. [ACCESSIBILITY.md](ACCESSIBILITY.md) says what works with a screen reader or keyboard and what does not. There is also a [code of conduct](CODE_OF_CONDUCT.md).

## License

[MPL-2.0](LICENSE)

<p align="center"><em>Tiny Tiny list, big big screen, nothing left unseen.</em></p>
