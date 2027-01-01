<p align="center"><img src="../docs/logo.svg" alt="Receivarr logo" width="120"></p>

<h1 align="center">Receivarr for Mobile</h1>

<h3 align="center">IPTV player, done right</h3>

The Android phone and tablet app, made for touch. See the [Android README](../README.md) for what it offers and how it connects.

> **Beta.** Expect bugs and changes. You bring your own channels: Receivarr provides none.

**Receivarr:** [Overview](https://github.com/davidtvieira/project-receivarr) · [Android](../README.md) · [Web](https://github.com/davidtvieira/receivarr-web) · [Companion](https://github.com/davidtvieira/receivarr-companion)

[Screenshots](#screenshots) · [Features](#features) · [Gestures](#gestures) · [Install](#install) · [Development](#development)

## Screenshots

| Home | Explore | Guide |
|---|---|---|
| ![Mobile home](../docs/screens/phone-home.png) | ![Mobile Explore](../docs/screens/phone-explore.png) | ![Mobile guide](../docs/screens/phone-guide.png) |

> **Demo screenshots.** Receivarr provides no channels. The channel names, logos and programmes are shown only as examples and belong to their owners.

## Features

Everything in [both apps](../README.md#features), plus:

- Swipe between pages
- Mute the player alone, to listen to something else
- Keeps playing with the screen locked

## Gestures

In the player:

| Gesture | What it does |
|---|---|
| **Tap** | Shows or hides the controls |
| **Double tap a side** | Rewind on the left, forward on the right |
| **Hold the left side and drag** | Brightness; all the way down is automatic |
| **Hold the right side and drag** | Volume |
| **Pinch** | Fill or fit the screen; the picture follows your fingers |

## Install

Needs Android 8.0 or newer. Download the `receivarr-mobile` APK from the [latest release](https://github.com/davidtvieira/receivarr-android/releases/latest) and open it on the device.

To build it instead, from the root of the repository with the [build tools](../README.md#build-it-yourself):

```sh
sh tailscale/go/build.sh
./gradlew :mobile:assembleDebug
adb install -r mobile/build/outputs/apk/debug/mobile-debug.apk
```

## Development

The screens are in `mobile/src/main`; everything behind them is in [`core`](../core).

```sh
./gradlew :mobile:testDebugUnitTest
```

## Disclaimer

Receivarr provides no channels, streams or content, and does not support piracy. Use it only with sources you have the right to watch. It is an independent project, not affiliated with Dispatcharr, and comes with no warranty.

## License

[MIT](../LICENSE)
