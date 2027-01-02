# core: everything behind the screens

Read [`../AGENTS.md`](../AGENTS.md) first. This file covers the modules that both apps share: `core`, `companion` (the client for the companion server) and `tailscale` (Tailscale in Go).

**Any change here updates this file**, plus the READMEs, the texts in both languages and the tests it affects. The full list is in [the root file](../AGENTS.md#every-change-updates-its-documentation). A change in `core` reaches **both** apps: check both.

Paths below are inside `core/src/main/java/tv/receivarr/app/core/` unless they start with a module name.

## What belongs here

If the TV and the phone must agree on it, it goes here: data, network, rules, playback, view models, and the few drawn pieces that must be identical (buttons, spinner, logo, save bar). Screens, navigation, focus and gestures stay in the apps.

`core` must not import anything from `tv`, `mobile` or `companion`.

## Map

| Package | What it is for | Start with |
|---|---|---|
| (root) | Creates and connects everything | `CoreContainer.kt`, `Images.kt` |
| `model` | Plain data: channel, programme, credentials, session | `Models.kt` |
| `data` | Sign-in, settings, guide, recordings, parental lock, updates | `SessionManager.kt`, `DeviceSettings.kt`, `TvRepository.kt` |
| `net` | HTTP, Dispatcharr, Xtream, M3U, XMLTV | `Http.kt`, `ChannelSource.kt` |
| `player` | Playback, rewind, Multiview | `PlaybackManager.kt`, `Multiview.kt` |
| `screen` | View models used by both apps | `HomeViewModel.kt`, `SettingsDraft.kt` |
| `companion` | Interfaces only. The implementation is the `companion` module | `CompanionProvider.kt` |
| `tailnet` | The app's side of the built-in Tailscale | `Tailnet.kt`, `Route.kt` |
| `thumbnail` | Where programme pictures come from and how they fit | `KeptPictures.kt`, `Thumbnails.kt` |
| `ui` | Drawn pieces that both apps use | `Buttons.kt`, `Motion.kt`, `Palette.kt` |
| `util` | Time, accent-free matching | `Time.kt`, `Search.kt` |

## CoreContainer

There is one container per process. It builds each object once, in order, and holds the app's coroutine scope. The phone uses it directly. The TV extends it as `AppContainer`, to add the Animations setting.

What an app passes in says how it differs:

- `apkName`: the file to look for in a release (`receivarr-tv` or `receivarr-mobile`)
- `companion`: `CompanionServer` from the `companion` module, or `null`
- `splitAccessUnits`: on for TV, where channels that don't mark their pictures are read another way (`WholePictures.kt`); off on the phone, where hardware decoders fail with split fields

To add a service, create it in `CoreContainer` and pass it what it needs through its constructor. Don't add global objects.

## Starting up and signing in

`data/SessionManager.kt` owns the app's stage. The top of each app draws one screen per stage.

```mermaid
stateDiagram-v2
    [*] --> Starting
    Starting --> Setup: no server saved
    Starting --> SignIn: server, but no login
    Starting --> Ready: both saved
    Setup --> Ready: login accepted
    SignIn --> Ready: login accepted
    Ready --> SignIn: signed out, or login refused
    Ready --> Setup: connection removed
```

Simple mode has no sign-in of its own. Signing out there removes the list and returns to Setup.

**Opening is fast on purpose.** If there is a saved copy with channels and a guide that has not run out, the app opens on it immediately and asks the servers behind it. The viewer's own data is opened from the device first too (`UserRepository.openSaved`), or Home would show itself as if there were no favourites. Only a first start shows progress. A slow or missing server must never keep someone from a working app.

**Only a real refusal signs out.** "Wrong login" ends the session. A timeout, a 500 or a missing network does not.

After opening, small jobs keep things true: refreshing channels and guide, saving pictures, renewing the companion's session, and reading account details.

### The two passwords

A Dispatcharr user has an XC password (for players) and a normal password (for the website and API). They can differ.

- **The XC password signs the viewer in.** Nothing else does.
- Recordings, account details and Dispatcharr's IP use the normal API, so they need the normal password to be **the same**.
- If they differ, the viewer still gets in. A dialog says so once, a note stays on the account page, and **Try again** asks once more (`passwordsDiffer`, `refreshEverything`).
- **A refused password is never tried again automatically.** Dispatcharr allows 3 logins a minute per address. Automatic retries would lock out everyone behind that address, and could look like an attack.

### Setup

`screen/SetupViewModel.kt` has two steps: **away** (Tailscale, optional) and **server** (address and login together). It tries `http` and `https` and the usual ports, so a bare address works. A plain `http` address outside the home network needs a second press, because the password would be readable on the way (`net/LocalHost.kt`). Nothing is saved until the login is accepted.

In Simple mode the viewer enters an Xtream login or an M3U link. A `get.php` link carries an Xtream login, so it is treated as one and gets catch-up.

## Where data comes from

### Channels and the guide

`net/ChannelSource.kt` is the interface, with two implementations:

| Class | Used for |
|---|---|
| `DispatcharrApi` | Dispatcharr, and any provider with an Xtream login: both speak the same protocol |
| `M3uSource` | A plain playlist. The viewer has no account, so there is no catch-up |

`data/TvRepository.kt` holds the result, and keeps a copy on disk per user.

- Fetched **every 2 hours** in Dispatcharr mode, or as chosen in Settings in Simple mode, and on **Refresh now**. Only while the app is visible.
- A new guide is laid **over** the old one (`data/GuideMerge.kt`), so earlier programmes stay available for catch-up.
- An empty answer never replaces a guide.
- `net/XmltvParser.kt` reads the guide as a stream. It can be tens of megabytes, and TV boxes have little memory. Don't load it into a string.

### HTTP

`net/Http.kt` has the only OkHttp client. API calls, pictures and video all go through it, so there is one place that decides the route (see [Tailscale](#tailscale)). Don't create another client: its traffic would skip Tailscale. It also writes the `User-Agent` the viewer chose (`net/Agent.kt`) on every request.

A failed answer is an `HttpException` with a `code`. `data/ErrorText.kt` turns errors into words, with the same texts as the web app.

### Dispatcharr's own API

`net/DispatcharrSession.kt` signs in with the viewer's login and renews its token. `DispatcharrAccountApi` reads the account page's details. `DispatcharrRecordingsApi` does recordings when there is no companion.

### The companion

`companion/CompanionProvider.kt` declares what the app may ask for. `CompanionApi.kt` and `CompanionRecordingsApi.kt` in the `companion` module do it:

| Route | For |
|---|---|
| `/about.json`, `/config.json` | Is it there, and what does it allow |
| `/session` | Hands over the login, gets a token for the recordings routes |
| `/profile` | Reads and changes synced settings |
| `/refresh`, `/thumbnail` | Programme pictures |
| `/rec/…` | Recordings per person |

If the companion doesn't answer, the app carries on without its extras and tries again later. Channels and video always come straight from Dispatcharr.

## Settings

### On the device

`data/DeviceSettings.kt` is a DataStore file. Each setting is a `Flow` and a `save…` function.

| Setting | Default | Choices |
|---|---|---|
| Theme | The device's | Device, dark, light |
| Accent | Mono | Green, blue, purple, orange, mono |
| Language | The device's | Automatic, English, Portuguese |
| Rewind step | 5 s | 5, 10, 30 s, 1, 5 min |
| Local rewind | Off | Off, 1, 2, 5 min |
| Buffer | Automatic | Automatic, small, medium, large, huge |
| Video decoder | Hardware | Hardware, software |
| Automatic frame rate (TV) | Off | |
| Live preview (TV) | On | |
| Animations (TV) | On | |
| Stretch programme pictures | On | |
| Picture-in-picture | On | |
| Sleep timer | Off | Off to 4 hours |
| Refresh (Simple mode) | Server's default | Hours |

The password is sealed by `data/SecretBox.kt` with a key that never leaves the Android Keystore. If the Keystore doesn't work, the password is **not kept**, rather than kept in the clear.

`screen/SettingsDraft.kt` holds what was picked in Settings until the viewer presses **Save**. Leaving with unsaved changes loses them. Every settings page works this way, on every platform.

### Synced by the companion

These follow the viewer: **favourite channels, favourite categories, recently watched, last watched programme, recent searches, theme, accent, language, rewind step, stretched pictures.** Everything else is about the device (its decoder, its network, who can reach it), so it stays there.

`data/SyncedSettings.kt` turns settings into the companion's names, and `data/UserRepository.kt` sends and reads them.

- The app remembers what the server last said (`agreed`). Whatever differs now was changed here, also while offline, so it is sent. For everything else the server's copy wins.
- Histories send only what is new (`add`), so two devices don't erase each other's.
- Changes go out 1 second after the last one. The server's copy is read when the app opens, and at most once a minute when it comes back to the front.

## Playback

`player/PlaybackManager.kt` owns the one main player. Read its rules before you change it: most exist because of a real account or a real TV box.

**Opening a channel** goes through these steps:

1. Ask for the PIN, if the channel is locked.
2. Check for a free stream. The account's limit counts running recordings too.
3. Close the app's own previous stream and wait for it to end. Then leave a short gap, because servers release a slot late.
4. Play.

**When it fails**, the first failure asks the address why (`player/StreamProbe.kt`), so "all streams are in use" is not shown as a network problem. Then it retries 3 times with growing waits. A watchdog restarts a picture that has been frozen for 10 seconds.

**The Home preview** is the same player, muted. Opening that channel keeps the same connection. A preview never replaces something being watched, and a locked channel is never previewed.

### Rewind

There are two ways to go back, and **the viewer must not be able to tell which one is in use**:

| | Catch-up | Local rewind |
|---|---|---|
| From | The provider's archive, as a new stream | Memory: the last minutes of the same stream |
| Works on | Channels with an archive | Any channel |
| Limit | The archive's length | The chosen minutes, and a share of the app's memory |

The bar, buttons and labels are the same. Going forward to the newest point returns to live. Rewinding shows no message.

### Multiview

`player/Multiview.kt` has five layouts: single, picture-in-picture, row, column, grid. The first screen is the main player and the others have players of their own. Only one is heard. The number of screens is the account's stream limit less running recordings, and never more than 4.

### Other files

`PlayerFactory.kt` builds players (buffers, decoder, transport stream options). `WholePictures.kt` looks whether a channel marks where its pictures start, so that TV decoders get whole pictures: never set `FLAG_DETECT_ACCESS_UNITS` for every channel, it cuts marked ones into pieces and the picture freezes in busy scenes. `SmoothVideoRenderer.kt` evens out frame times that some TV decoders bunch together. `FrameRateMeter.kt` measures the real frame rate for automatic frame rate. `LiveSkip.kt` jumps forward inside what is already downloaded.

## Recordings

`data/RecordingsRepository.kt` reads and changes them, through the companion if there is one, else from Dispatcharr. Both are a `RecordingsClient`, so screens don't know which it is.

- Dispatcharr decides what a viewer may do: `none` hides the page, `view` hides the buttons, `manage` shows everything.
- With the companion, each person sees their own, and admins see all. Without it there is one shared list.
- Storage in use is known only through the companion.
- The player opens the file by its address alone. The token goes along as a header (`tokenFor`, through `Http.authorise`), never in the address, which ends up in logs.
- `data/RecordingConflicts.kt` looks from 2 minutes before a recording starts until 3 minutes after. With no free stream it offers to stop watching, check again, cancel the recording, or let it try.

## Programme pictures

`thumbnail/KeptPictures.kt` decides the address, following the rule that **with Dispatcharr the app contacts only the viewer's servers**: a picture kept by Dispatcharr, else one from the companion, else none and the channel logo is shown. Simple mode has no server, so pictures come from the guide's sites.

`Images.kt` saves pictures on disk and removes those that left the guide. It downloads two at a time, and not on a metered network. Some guides send widescreen pictures squeezed into 840×1040; `Thumbnails.kt` stretches them back.

## Tailscale

**Intention:** watching a home server from anywhere, without opening a port and without installing another app or giving up the phone's VPN slot.

- `tailscale/go/tailnet.go` runs Tailscale inside the app's process. It offers an HTTP proxy on `127.0.0.1` that needs a random secret, so other apps can't use it. It only connects through the tailnet, never directly.
- `tailnet/Tailnet.kt` starts, stops and reports its state.
- `tailnet/Route.kt` and `net/Http.kt` decide what goes through it: home and tailnet addresses only. **When the viewer is signed in but not connected, those requests are blocked** rather than sent in the clear.
- Keys are kept only encrypted (`tailnet/EncryptedState.kt`, `tailscale/go/private.go`), and the Go side logs nothing, because its log would include the login link.
- An emulator can run the ARM APK through a translator, but Go can take the app down there. `Tailnet.kt` notices, and the switch is greyed out with "Not available in this version of the app". The `x86_64` APK and debug builds have Tailscale for emulators.
- It is turned on only during setup. Settings just shows the state.

After a change in `tailscale/go`, run `go test ./...` there, then `build.sh`, then the app's tests.

## Shared drawn pieces

| File | Rule |
|---|---|
| `ui/Buttons.kt` | `ActionButton`, `SecondaryButton`, `DangerButton`, `WarningButton`, `CancelButton`, `RoundButton`, `Chip`. Pick by **what the button does**, not by colour. Each app sets the sizes once, through `LocalButtonMetrics`. `loading = true` shows the spinner **inside** the button and keeps the focus |
| `ui/Motion.kt` | One duration (300 ms) and one curve. Use `motion()` |
| `ui/Palette.kt` | Every colour. Never pure white or black |
| `ui/SaveBar.kt` | The one Discard / Save bar |
| `ui/Spinner.kt` | The one loading animation |
| `ui/LoadingText.kt` | What is being loaded, in words, only on the screen the app opens with (`SessionManager.step`). Everywhere else the spinner is alone |
| `ui/RewindTrack.kt` | The rewind bar: watched in the accent, up to live in a softer accent, still to come in grey |
| `data/Toasts.kt` | One message at a time. A warning or error is never replaced by a plain confirmation |

On/off settings are switches, never a pair of buttons.

## Texts

Shared texts are in `core/src/main/res/values/strings.xml` and `values-pt/strings.xml`. Words that only one app needs are in that app. Portuguese is **European Portuguese**. Keep messages short, let each stand alone, and use the same words as the web app.

## How to…

**Add a setting on the device**

1. Add a key, a `Flow` and a `save…` function in `data/DeviceSettings.kt`.
2. Add its texts in both languages.
3. Show it in the TV's `settings/` and in the phone's `SettingsScreen.kt`, in the same group, using `LocalSettingsDraft` so it waits for Save.
4. Add it to the web app, if it makes sense in a browser.
5. Update the table above and the READMEs.

**Make a setting follow the viewer**

1. Add its name to `KEYS` in the companion's `src/features/profile/store.js` and publish the companion **first**. It ignores names it doesn't know.
2. Add it to `SyncedSettings.kt`, and to `synced` and `takeSynced` in `DeviceSettings.kt`.
3. Add it to `src/lib/profile.js` in the web app.
4. Update the lists of synced settings in all READMEs and `AGENTS.md` files.

**Ask Dispatcharr for something new**

1. Add it to the class in `net/` for that API, using `Http`.
2. Answer it in `FakeServer` and write a test.
3. Decide what happens for a user without permission, when the passwords differ, and when nobody answers.

**Support a new Dispatcharr version:** change `SUPPORTED_DISPATCHARR` in `core/build.gradle.kts` once it is tested, together with the web app, the companion and the READMEs. A mismatch only warns; it never blocks.

## Tests

`core/src/test` covers what has no screen: sign-in (`SessionTest`, `SetupTest`), running without the companion (`NoCompanionTest`), playback and rewind (`PlayerTest`, `RewindPlayerTest`, `LocalRewindTest`), recordings, guide merging, routes and secrets (`SecurityTest`, `net/StrictRouteTest`, `tailnet/`), and updates.

```sh
./gradlew :core:testDebugUnitTest
```

## Easy to get wrong

- Opening a second stream "just to check". It can take the viewer's only slot.
- Retrying a login in a loop.
- Treating a network error as a refused login, or an empty answer as "no channels".
- Creating an OkHttp client outside `Http`.
- Logging a stream address. It contains the username and password.
- Using the companion without a path for when it isn't there.
- Reading `MediaCodec`, memory or decoder behaviour from a phone and assuming TV boxes do the same.
