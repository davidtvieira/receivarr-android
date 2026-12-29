<p align="center"><img src="docs/logo.svg" alt="Receivarr logo" width="120"></p>

<h1 align="center">Receivarr for Android</h1>

<h3 align="center">IPTV player, done right</h3>

A very opinionated IPTV player for your TV, phone and browser. It puts programmes first: you tune in for the match, and the channel is just where it happens to be.

**This repository:** the [Android TV app](tv/README.md) and the [phone and tablet app](mobile/README.md).

> **Beta.** Expect bugs and changes. You bring your own channels: Receivarr provides none.

**Receivarr:** [Overview](https://github.com/davidtvieira/project-receivarr) · **Android** · [Web](https://github.com/davidtvieira/receivarr-web) · [Companion](https://github.com/davidtvieira/receivarr-companion)

[Screenshots](#screenshots) · [Features](#features) · [Tailscale built in](#tailscale-built-in) · [What you get](#what-you-get) · [Requirements](#requirements) · [Install](#install) · [Settings](#settings) · [Recommended setup](#recommended-setup) · [How it works](#how-it-works) · [Development](#development)

## Screenshots

### TV

| Home | Explore | Guide |
|---|---|---|
| ![TV home](docs/screens/television-home.png) | ![TV Explore](docs/screens/television-explore.png) | ![TV guide](docs/screens/television-guide.png) |

### Mobile

| Home | Explore | Guide |
|---|---|---|
| ![Mobile home](docs/screens/phone-home.png) | ![Mobile Explore](docs/screens/phone-explore.png) | ![Mobile guide](docs/screens/phone-guide.png) |

> **Demo screenshots.** Receivarr provides no channels. The channel names, logos and programmes are shown only as examples and belong to their owners.

## Features

- **Programmes first.** Home shows what's on now and next, with your favourites at the top
- **Live preview on the TV.** The selected channel plays silently on Home before you open it
- **Multiview.** Several channels at once, within your connection limit: side by side, stacked, in a grid or picture-in-picture
- **[Tailscale built in](#tailscale-built-in).** Watch your own server away from home, with no open ports and no extra app
- **Rewind live TV,** even on channels without catch-up. Turn it on in Settings
- Explore, TV guide and search
- Favourite channels and favourite categories
- Catch-up and rewind, from the start or from a chosen time
- Recordings, now or scheduled, with clash warnings and storage in use
- Audio, subtitles, picture size, stream details and picture-in-picture
- Parental PIN and locked channels
- Crash reports with logins and addresses blanked
- Dark and light themes, accent colours, English and Portuguese

**Only on the TV:** automatic frame rate and [remote shortcuts](tv/README.md#remote).

**Only on phones and tablets:** [gestures](mobile/README.md#gestures), and sound that keeps playing with the screen locked.

## Tailscale built in

Watch your own server from anywhere, **without opening a port and without installing the Tailscale app**. The TV and mobile apps have [Tailscale](https://tailscale.com) inside:

- **Simple to set up.** Turn it on during setup and sign in to your Tailscale account. On the TV, scan the code with your phone.
- **Private.** The connection to your server is encrypted from end to end.
- **Only for Receivarr.** The rest of the device keeps its normal connection.
- **Optional.** At home you can leave it off.

Your server has to be on the same Tailscale network.

## What you get

Start with a plain list, add your own [Dispatcharr](https://github.com/Dispatcharr/Dispatcharr) server, and the optional [companion](https://github.com/davidtvieira/receivarr-companion) if you use more than one device or share with others.

| | Simple | With Dispatcharr | And the companion |
|---|---|---|---|
| Sources | One Xtream login or M3U link | All your providers in one channel list | Same |
| Sign in with | The provider's login or link | Each person's own login and permissions | Same |
| Catch-up | Xtream only | Where the provider keeps an archive | Same |
| Account page | No | Yes | Yes |
| Recordings | No | One shared list | Each person's own |
| Favourites, history and look | On each device | On each device | The same on every device |
| Programme pictures | From the guide's site | Channel logos instead | Kept for every app |
| The app connects to | Your provider | Your own server | Your own server |

## Requirements

- Android 8.0 or newer
- **Dispatcharr 0.35.x** and a user with an XC password, or an **Xtream Codes** login or **M3U link**

**Which password?** Sign in with the user's **XC password**. Recordings, account details and Dispatcharr's IP also need the user's **normal password to be the same**; the app warns you when it isn't.

## Install

Download the TV or the mobile APK from the [latest release](https://github.com/davidtvieira/receivarr-android/releases/latest) and open it on the device. The app tells you when there is a new version.

`receivarr-tv` and `receivarr-mobile` work on any TV or phone. The files with a processor in the name are smaller and only for that one: `arm64-v8a` (newer devices), `armeabi-v7a` (older ones and many TVs) and `x86_64` (emulators). Updates pick the right one by themselves.

### Build it yourself

You need JDK 21, the Android SDK and NDK, and Go 1.27.4 or newer for the built-in Tailscale:

```sh
sh tailscale/go/build.sh    # once, and after changes in tailscale/go
./gradlew :tv:assembleDebug :mobile:assembleDebug
adb install -r tv/build/outputs/apk/debug/tv-debug.apk             # on the TV
adb install -r mobile/build/outputs/apk/debug/mobile-debug.apk     # on the phone
```

## Settings

On first start, choose how to connect:

| Mode | What you enter |
|---|---|
| **Dispatcharr** | Server address, username and password, and the companion's address if you have one |
| **Simple** | An Xtream Codes login or an M3U link |

**With the companion**, your favourites, history, recent searches, theme, accent colour, language, rewind step and stretched pictures follow you to every app. The rest stays on each device.

**The guide** is fetched from Dispatcharr every 2 hours, or at once with **Refresh now**. How often Dispatcharr updates it is set there, in **M3U & EPG Manager**. In Simple mode, choose how often in Settings.

**If a provider refuses the app,** Settings can make it say it is VLC, Firefox or a name of your own (**User agent**).

**Away from home**, use the [built-in Tailscale](#tailscale-built-in), another VPN, or a reverse proxy with HTTPS. Never expose Dispatcharr on an open port.

## Recommended setup

Home and Explore are built from your guide, so tidy channels give better suggestions.

1. **One channel, several streams.** In Dispatcharr, put every source and quality of a channel together. No duplicates, and a spare if one fails.
2. **The right guide on each channel.** Pick one with categories and pictures where you can.
3. **Favourite categories.** Choose and order them in Explore. Home shows those first.
4. **The companion next to Dispatcharr.** If you use it, run it on the same server, in [Dispatcharr's compose file](https://github.com/davidtvieira/receivarr-companion#docker). They start together, and it can share Dispatcharr's VPN.

## How it works

```mermaid
flowchart LR
    apps[TV and mobile apps] --> dispatcharr[Your Dispatcharr] --> provider([Your IPTV provider])
    apps -. extras .-> companion[Companion<br/>optional] --> dispatcharr
    apps -- simple mode --> provider
```

The apps talk to your server directly. Logins are kept encrypted on the device.

## Development

Kotlin, Jetpack Compose and Media3.

| Folder | What is in it |
|---|---|
| `core` | Everything behind the screens, shared by both apps |
| `tv`, `mobile` | Each app's screens |
| `tailscale` | The built-in Tailscale, in Go |
| `core/src/testSupport` | The fake server and test helpers |

```sh
./gradlew testDebugUnitTest    # tests, no device needed
./gradlew lintDebug            # Android lint
./gradlew assembleRelease      # optimised builds
```

Without the `RECEIVARR_KEYSTORE`, `RECEIVARR_KEYSTORE_PASSWORD`, `RECEIVARR_KEY_ALIAS` and `RECEIVARR_KEY_PASSWORD` variables, a release build is **Receivarr Local**, which installs beside the published app.

Found a bug? Open an issue with the build shown in **About**, your device and your Dispatcharr version.

## Disclaimer

Receivarr provides no channels, streams or content, and does not support piracy. Use it only with sources you have the right to watch. It is an independent project, not affiliated with Dispatcharr, and comes with no warranty.

## License

[MIT](LICENSE)
