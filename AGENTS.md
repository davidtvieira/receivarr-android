# Receivarr for Android: guide for contributors and coding agents

This file explains how this repository is built, why it is built that way, and how to change it. It is written for language models and for people who are new to the code. Read this one first, then the file of the part you are changing:

| You are changing | Also read |
|---|---|
| Data, sign-in, playback, sync, recordings logic, shared buttons, Tailscale, the companion client | [`core/AGENTS.md`](core/AGENTS.md) |
| Anything drawn on the TV, or the remote | [`tv/AGENTS.md`](tv/AGENTS.md) |
| Anything drawn on phones and tablets, gestures, background sound | [`mobile/AGENTS.md`](mobile/AGENTS.md) |

`README.md`, `tv/README.md` and `mobile/README.md` are for the people who use the apps. These `AGENTS.md` files are for whoever changes them.

## Every change updates its documentation

**A change is not finished until everything that describes it is true again.** In the same change, update:

- [ ] The `AGENTS.md` of each part you touched: architecture, features, defaults, file names, commands
- [ ] `README.md`, and `tv/README.md` or `mobile/README.md`, when a user would notice the change
- [ ] Texts in **English and Portuguese** (`values/strings.xml` and `values-pt/strings.xml`)
- [ ] Tests: a new one for new behaviour, a corrected one for changed behaviour
- [ ] The **other app**: TV and phone have the same features (see [One product, three apps](#one-product-three-apps))
- [ ] The web app and the companion, when the change touches something they share (see [The other repositories](#the-other-repositories))

If this file and the code disagree, the code is right: fix the file. Don't describe plans here, only what exists.

## What Receivarr is

Receivarr is an IPTV **player**. It provides no channels. The viewer connects it to a source they already have, and the app shows what is on, plays it, goes back in time and records.

It can be used in three ways, and almost every feature depends on which one is active:

| Mode | Source | What it adds |
|---|---|---|
| **Simple** | One Xtream Codes login or M3U link, straight from a provider | Nothing else is needed. No accounts and no recordings |
| **Dispatcharr** | The viewer's own [Dispatcharr](https://github.com/Dispatcharr/Dispatcharr) server | Per-person logins and permissions, account page, recordings |
| **Dispatcharr + companion** | The same, plus the optional [companion](https://github.com/davidtvieira/receivarr-companion) | Settings that follow the viewer, recordings per person, programme pictures |

**The app must work fully without the companion.** It only ever adds extras.

### Words used in the code

| Word | Meaning |
|---|---|
| **Channel** | A live TV channel from the source |
| **Programme** | One entry in the guide: title, start, end, categories, picture |
| **Airing** | A programme together with its channel |
| **Guide / EPG / XMLTV** | The schedule. XMLTV is its file format |
| **Xtream Codes (XC)** | The provider protocol: `player_api.php`, `xmltv.php`, `/live/…`, `/timeshift/…`. Dispatcharr speaks it too |
| **XC password** | The password for that protocol. The only one that signs a viewer in |
| **Normal password** | The same user's password for Dispatcharr's own website and API |
| **Catch-up / timeshift / replay** | Watching something already broadcast, from the provider's archive |
| **Local rewind** | Going back in live TV from what the device kept in memory |
| **Stream / slot / connection** | One open connection to the source. Accounts have a maximum |
| **DVR access** | What Dispatcharr lets a user do with recordings: `none`, `view` or `manage` |
| **Hero** | The large card at the top of Home |

## Architecture

```mermaid
flowchart TB
    tv["tv<br/>TV screens, remote"] --> core
    mobile["mobile<br/>phone and tablet screens, gestures"] --> core
    tv --> companion["companion<br/>client for the companion server"]
    mobile --> companion
    companion --> core["core<br/>everything behind the screens"]
    core --> tailnet[":tailscale:tailnet<br/>Go library: Tailscale inside the app"]
```

| Folder | Module | What is in it |
|---|---|---|
| `core` | `:core` | Data, network, sign-in, playback, view models, shared buttons and motion |
| `companion` | `:companion` | The only code that knows the companion server's API. Core sees it through interfaces |
| `tv` | `:tv` | The TV app. Compose, driven by a remote |
| `mobile` | `:mobile` | The phone and tablet app. Compose with Material 3, driven by touch |
| `tailscale/go`, `tailscale/tailnet` | `:tailscale:tailnet` | Tailscale in Go, built with gomobile into a library core links to |
| `core/src/testSupport` | | The fake server and test helpers, compiled into every module's tests |
| `design`, `docs` | | Logo sources and README pictures |

### Why it is split this way

- **One brain, two faces.** Rules such as "how many streams may be open" or "what happens when a password is refused" are written once, in `core`. The two apps only draw and take input. If you are about to write the same rule in `tv` and `mobile`, it belongs in `core`.
- **Two apps instead of one adaptive app.** A remote and a finger need different screens, focus rules and sizes. Sharing the logic and not the layout keeps both simple.
- **The companion client is its own module** so that nothing in `core` can come to depend on it. `NoCompanionTest` builds the app without it.
- **No dependency injection library.** `CoreContainer` creates each object once, in plain sight. It is easy to read, fast to start and easy to replace in tests.

### How a screen gets its data

```mermaid
flowchart LR
    screen[Screen in tv or mobile] -->|collects a StateFlow| vm[ViewModel in core/screen]
    vm --> repo[Repository or manager in core]
    repo --> net[core/net] --> server[(Dispatcharr, provider or companion)]
    screen -->|calls a function| vm
```

State goes down as `StateFlow`, actions go up as function calls. A screen holds no business rules.

## Principles

These decide most design questions. Keep to them, and ask before going against one.

1. **Programmes first.** Home and Explore show *what is on*, not a list of channel numbers.
2. **Streams are scarce.** An account may allow a single one. Check for a free slot before opening a stream, count running recordings, keep one connection where one is enough, and close it as soon as it isn't needed.
3. **Never surprise the viewer's account.** Dispatcharr allows 3 logins a minute per address, and a refused password must not be tried again automatically.
4. **With Dispatcharr, contact only the viewer's own servers.** The app doesn't ask providers, guide sites or picture sites for anything. In Simple mode there is no server to ask, so the provider and the guide's sites are used.
5. **Open knowing the viewer.** Who they are and what they may do is asked before the app shows, for at most 10 seconds, so nothing turns up afterwards. Channels and the guide open from the saved copy and refresh behind it. An empty or failed answer never replaces good data.
6. **Private by default.** Passwords and Tailscale keys are sealed with the Android Keystore. Logins and addresses are never logged and are blanked in crash reports.
7. **Say what happened, briefly.** Messages are short, make sense alone and don't mention earlier tries.
8. **Look the same everywhere.** One button family, one motion curve, one palette. Never pure white or pure black. Nothing is drawn behind or around a channel logo.

## One product, three apps

The TV app, the phone app and the [web app](https://github.com/davidtvieira/receivarr-web) are the same product. They have the same pages, the same settings in the same groups, and the same words. A difference is right only when the device calls for it:

| Only on | Why |
|---|---|
| TV: live preview on Home, automatic frame rate, Animations switch | A big screen, a real display mode to match, slow boxes |
| TV and phone: Tailscale built in, updates inside the app | A browser can't do either |
| Phone: gestures, sound with the screen locked, muting only the app | Touch, and a device used for other things |
| Web: deinterlacing, casting, keyboard shortcuts, up to 9 Multiview screens | Browser and server abilities |

When you add a feature to one, add it to the others or say in the pull request why not.

## Features

What the apps do today, and where to find it. Screens are in `tv` and `mobile`, the rules in `core`.

| Feature | What it does | Where the rules are, in `core/src/main/java/tv/receivarr/app/core/` |
|---|---|---|
| **Setup** | Optional Tailscale, then server and login on one form. Nothing is saved until the login is accepted | `screen/SetupViewModel.kt` |
| **Home** | Hero, On now, Coming up, ranked by favourites | `screen/HomeViewModel.kt` |
| **Live preview** (TV) | The focused programme plays silently in the hero | `player/PlaybackManager.kt` (`preview`) |
| **Explore** | A row for each guide category, for the next 3 hours | `screen/ExploreViewModel.kt` |
| **TV guide** | A timeline from 12 h back to 24 h ahead | `screen/GuideViewModel.kt` |
| **Search** | Channels, on now, coming up and earlier. Accents are ignored | `screen/SearchViewModel.kt`, `util/Search.kt` |
| **Favourites** | Channels, and categories in order of preference. A category the guide no longer has turns grey; Settings clears those when the viewer asks | `data/UserRepository.kt`, `data/Categories.kt` |
| **Player** | LIVE is said only at the top; the button back to it shows at the bottom only when behind. Retries, audio and subtitles, picture size, stream details | `player/PlaybackManager.kt` |
| **Rewind** | Catch-up where there is an archive, local rewind elsewhere, shown the same way | `player/LocalRewind.kt`, `player/PlaybackManager.kt` |
| **Watch channel** | On a programme that is not live: opens its channel, unless it is already on | `player/OnScreen.kt` (`isOnLive`) |
| **Watch from the start, or from a time** | Replays a past or current programme | `player/PlaybackManager.kt` (`replay`) |
| **Multiview** | Picture-in-picture, side by side, stacked, grid | `player/Multiview.kt` |
| **Recordings** | Now, scheduled, from a time, every episode, with storage in use | `data/RecordingsRepository.kt` |
| **Clash warnings** | Before a recording starts with no free stream | `data/RecordingConflicts.kt` |
| **Parental lock** | A PIN, and channels that need it. After 5 wrong PINs each try waits longer | `data/Parental.kt` |
| **Account** | Name, role, subscriptions, streams, access, Dispatcharr's IP | `net/DispatcharrAccountApi.kt`, `data/SessionManager.kt` |
| **Synced settings** | With the companion only | `data/SyncedSettings.kt`, `data/UserRepository.kt` |
| **Programme pictures** | From the companion or Dispatcharr, else the channel logo | `thumbnail/KeptPictures.kt` |
| **Tailscale built in** | Reach a home server from anywhere | `tailnet/Tailnet.kt`, `tailscale/go` |
| **Updates** | Tells the viewer about a new release (Receivarr Dev: about a new dev build), downloads the APK for the device's processor, opens the installer | `data/Updates.kt` |
| **What's new** | Once after an update, and from Settings. Write its lines and `VERSION` again for each release | `data/WhatsNew.kt`, `whats_new_…` in `strings.xml` |
| **User agent** | Who the app says it is to servers: itself, VLC, Firefox or one's own text. On this device only | `net/Agent.kt` |
| **Crash report** | Kept on the device, copied by the viewer if they want | `data/CrashReports.kt` |
| **Look** | Dark, light or the device's theme, five accents, English and Portuguese | `ui/Palette.kt`, `data/DeviceSettings.kt` |

## Building

You need **JDK 21**, the **Android SDK and NDK**, and **Go 1.27.4 or newer**.

```sh
sh tailscale/go/build.sh                             # first, and after changes in tailscale/go
./gradlew :tv:assembleDebug :mobile:assembleDebug
./gradlew testDebugUnitTest                          # all tests, on the JVM, no device
./gradlew lintDebug
./gradlew assembleRelease                            # shrunk by R8, for ARM (64 and 32 bits)
./gradlew assembleRelease -Preceivarr.abi=x86_64     # for one processor only
```

- `tailscale/go/build.sh` writes `tailscale/tailnet/tailnet.aar`, which is not in git. **Without it nothing compiles.** Set `TAILNET_ABIS=android/arm64` to build faster for one device.
- Versions of libraries are in `gradle/libs.versions.toml`. What both apps share (SDK levels, signing, build types, version numbers) is in the root `build.gradle.kts`.
- The version code is 2100 plus the number of commits. The version name comes from `RECEIVARR_VERSION`.

### An APK for each processor

`.github/build-apks.sh` makes the files of a release and of Receivarr Dev, four for each app:

| File | For |
|---|---|
| `receivarr-tv-<version>.apk` | The normal one: any TV (`arm64-v8a` and `armeabi-v7a`) |
| `receivarr-arm64-v8a-tv-<version>.apk` | Newer devices |
| `receivarr-armeabi-v7a-tv-<version>.apk` | Older devices and many TVs |
| `receivarr-x86_64-tv-<version>.apk` | Emulators |

The phone's say `mobile` instead of `tv`. `data/Updates.kt` takes the one for the device's own processor, else the normal one. **Don't rename them, and never start another file with `receivarr-tv` or `receivarr-mobile`**: 0.1.0-beta takes the first file that starts like that.

### Four builds that install side by side

| Build | Made by | Package ends in | Logo |
|---|---|---|---|
| **Release** | A build with the release key | nothing: `com.receivarr.tv`, `com.receivarr.app` | Normal |
| **Receivarr Dev** | `dev.yml`: the release key and `RECEIVARR_DEV=true` | `.dev` | Normal |
| **Receivarr Local** | A release build without the key | `.local` | Blue |
| **Debug** | `assembleDebug` | `.debug` | Blue with a bug |

The key is read from `RECEIVARR_KEYSTORE`, `RECEIVARR_KEYSTORE_PASSWORD`, `RECEIVARR_KEY_ALIAS` and `RECEIVARR_KEY_PASSWORD`. Never put a key or password in the repository.

### Checks that stop the build

They run before every build, and they exist to keep the apps looking like one product. Fix the code, not the check.

| Check | App | Rule |
|---|---|---|
| `checkButtons` | Both | Buttons and chips come from `core/.../ui/Buttons.kt`, never from Material |
| `checkTypeScale` | TV | Text sizes come from `Theme.type`, never `fontSize` or `.sp` |
| `checkMotion` | TV | Animations use `motion()` from `core/.../ui/Motion.kt` |

## Tests

Tests run the **real app** on the JVM with Robolectric, against a fake server. There are few mocks: a test signs in, presses keys or taps, and looks at the result.

- `core/src/testSupport/java/tv/receivarr/app/support/` has `AppTest` (starts and stops the app, `signIn()`, `waitFor {}`, `await {}`), `FakeServer` (Dispatcharr **and** the companion in one, with fields to change its answers and a list of the requests it got) and `Samples`.
- Each test class gets a JVM of its own (`forkEvery = 1`), because the settings store allows one instance per process.
- Write a test for each fixed bug. Prefer checking what the viewer sees, or which requests were made.
- On a busy machine a test can time out. Run it alone before you conclude that it is broken.
- While you work, run only the tests of what you changed. See [which tests run where](#which-tests-run-where).

```sh
./gradlew :core:testDebugUnitTest --tests '*SessionTest*'    # one class
```

## Branches and releases

`dev` collects finished work. `main` is what people have installed.

1. Start a branch from `dev`: `git switch -c short-name origin/dev`.
2. Make the change with its tests, texts and documentation.
3. Push the branch and open a pull request against **`dev`**.
4. A pull request from `dev` to `main` makes a release.

**Never commit, merge or push to `dev` or `main` yourself, also not on your own machine.** Your local `dev` is only a copy of GitHub's: update it with `git pull` and leave it alone. Every change, however small, goes in through a pull request.

| Workflow | When | What it does |
|---|---|---|
| `.github/workflows/ci.yml` | Pull requests | To `dev`: the tests and lint. To `main`: a release build too |
| `.github/workflows/dev.yml` | Code pushed to `dev` | Replaces the **Receivarr Dev** pre-release, numbered by commits: `0.1.1-dev.4` is the fourth commit, on the way to 0.1.1. The files have the number too: `receivarr-tv-0.1.1-dev.4.apk`. **Every Receivarr Dev offers it to its user**, and reads the version from the release's title |
| `.github/workflows/release.yml` | Code pushed to `main` | Publishes the next version. It was tested in the pull request. **Every installed app offers it to its viewer** |

Changes to only `.md` files or `docs/` publish nothing.

> The Dev pre-release has a git **tag** called `dev`, the same name as the branch. Write `origin/dev` to start a branch, and `git push origin refs/heads/dev` to push, or Git may take the tag.

### Which tests run where

| Where | What runs |
|---|---|
| Your own branch, on your machine | Only the tests of what you changed: `./gradlew :core:testDebugUnitTest --tests '*SessionTest*'` |
| The pull request to `dev` | All unit tests and lint |
| After the merge to `dev` | The Dev build, without tests |
| The pull request to `main` | All unit tests, lint and a release build |
| After the merge to `main` | The release, without tests |

### Commit messages

Every commit, merges too, is written as `type: short description of what is done there`.

| Type | For |
|---|---|
| `feat` | Something new for the viewer |
| `fix` | A bug or a security problem |
| `refactor` | The same behaviour, better code |
| `perf` | The same behaviour, faster |
| `docs` | Only documentation |
| `test` | Only tests |
| `ci` | Workflows and publishing |
| `chore` | Anything else: dependencies, merges |

```
feat: add support for other processors
fix: bug on opening webpage on firefox
refactor: tailscale module
```

Lowercase, short and plain. One kind of change per commit. Pull request titles are written the same way: GitHub uses the title as the message of the merge.

## The other repositories

| Repository | What it is | What must stay the same |
|---|---|---|
| [receivarr-web](https://github.com/davidtvieira/receivarr-web) | The browser app and its server | Features, words, settings, error messages |
| [receivarr-companion](https://github.com/davidtvieira/receivarr-companion) | The optional server | Its routes (`companion/`), and the names of the synced settings (`SyncedSettings.kt`) |
| [project-receivarr](https://github.com/davidtvieira/project-receivarr) | The overview page | Its feature list |

The supported Dispatcharr series (`0.35.x`) is written in `core/build.gradle.kts` here, in `package.json` in the other two, and in every README. Change them together.

## Before you open a pull request

- [ ] It works on **both** apps, or the pull request says why it is only on one
- [ ] It works in Simple mode, with Dispatcharr, and with the companion switched off
- [ ] English and Portuguese texts are there
- [ ] No login, address or key is logged, saved in the clear or committed
- [ ] The tests of what you changed pass. GitHub runs the rest
- [ ] The `AGENTS.md` and `README.md` files are up to date
