<p align="center"><img src="../docs/logo.svg" alt="Receivarr logo" width="120"></p>

<h1 align="center">Receivarr for TV</h1>

<h3 align="center">IPTV player, done right</h3>

The Android TV and Google TV app, made for the remote. See the [Android README](../README.md) for what it offers and how it connects.

> **Beta.** Expect bugs and changes. You bring your own channels: Receivarr provides none.

**Receivarr:** [Overview](https://github.com/davidtvieira/project-receivarr) · [Android](../README.md) · [Web](https://github.com/davidtvieira/receivarr-web) · [Companion](https://github.com/davidtvieira/receivarr-companion)

[Screenshots](#screenshots) · [Features](#features) · [Remote](#remote) · [Install](#install) · [Development](#development)

## Screenshots

| Home | Explore | Guide |
|---|---|---|
| ![TV home](../docs/screens/television-home.png) | ![TV Explore](../docs/screens/television-explore.png) | ![TV guide](../docs/screens/television-guide.png) |

> **Demo screenshots.** Receivarr provides no channels. The channel names, logos and programmes are shown only as examples and belong to their owners.

## Features

Everything in [both apps](../README.md#features), plus:

- A live preview on Home
- Automatic frame rate, to match the screen to the stream
- The channel list and programme details over the picture
- An Animations switch for slower boxes

## Remote

While watching:

| Button | What it does |
|---|---|
| **OK** | Shows what's on; again for the controls |
| **Up / Down**, **CH+ / CH−** | Next or previous channel |
| **Left** | Channel list |
| **Right** | Programme details |
| **Numbers** | Go to a channel |
| **Back** | One step out |

In Multiview, Left and Right pick the screen you hear.

## Install

Needs Android 8.0 or newer. Download the `receivarr-tv` APK from the [latest release](https://github.com/davidtvieira/receivarr-android/releases/latest) and open it on the device.

To build it instead, from the root of the repository with the [build tools](../README.md#build-it-yourself):

```sh
sh tailscale/go/build.sh
./gradlew :tv:assembleDebug
adb install -r tv/build/outputs/apk/debug/tv-debug.apk
```

## Development

The screens are in `tv/src/main`; everything behind them is in [`core`](../core).

```sh
./gradlew :tv:testDebugUnitTest
```

## Disclaimer

Receivarr provides no channels, streams or content, and does not support piracy. Use it only with sources you have the right to watch. It is an independent project, not affiliated with Dispatcharr, and comes with no warranty.

## License

[MIT](../LICENSE)
