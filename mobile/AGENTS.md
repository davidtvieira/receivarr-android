# mobile: the phone and tablet app

Read [`../AGENTS.md`](../AGENTS.md) first, for the project, its principles and how to build. The rules behind these screens are in [`../core/AGENTS.md`](../core/AGENTS.md).

**Any change here updates this file**, plus [`README.md`](README.md) (features, gestures), the texts in both languages and the tests it affects. The full list is in [the root file](../AGENTS.md#every-change-updates-its-documentation). If the TV has the same feature, change it there too.

Paths below are inside `mobile/src/main/java/tv/receivarr/mobile/`.

## What this module is

The phone app has **the TV's pages and features, made for touch**. It uses Compose with Material 3, and the same view models, playback and texts as the TV. It draws, listens for touches and handles what is special about a phone: gestures, the notification, the background and rotation.

When something works differently from the TV, there must be a reason that comes from the device.

## Map

| File | What is in it |
|---|---|
| `MobileApp.kt` | Process start. Creates `CoreContainer` with the phone's options |
| `MainActivity.kt` | Lifecycle, language, picture-in-picture, what happens in the background |
| `PlaybackService.kt`, `CardPlayer.kt`, `CardArt.kt` | The notification and lock screen card |
| `Pip.kt` | The small window's two buttons |
| `ui/MobileRoot.kt` | One screen per stage, opening a player, messages |
| `ui/MainScreen.kt` | Bottom menu, swiping between pages, the More sheet |
| `ui/HomeScreen.kt`, `ExploreScreen.kt`, `SearchScreen.kt`, `GuideScreen.kt` | The four main pages |
| `ui/RecordingsScreen.kt`, `AccountScreen.kt`, `SettingsScreen.kt` | The pages under More |
| `ui/PlayerScreen.kt` | The player. With `PlayerControls.kt`, `PlayerGestures.kt`, `PictureZoom.kt`, `PlayerPanels.kt`, `ChannelPanel.kt` |
| `ui/RecordingPlayer.kt` | Plays finished recordings |
| `ui/ProgrammeSheet.kt` | A programme's details, and recording it |
| `ui/Prompts.kt` | PIN, recording clash, password note, update |
| `ui/StartScreens.kt`, `ui/TailscaleRows.kt` | Setup, sign-in, Tailscale |
| `ui/Components.kt`, `Widgets.kt`, `AiringCards.kt`, `Screens.kt` | Shared pieces |
| `ui/Theme.kt`, `ui/Windows.kt` | Colours, and hiding Android's bars |

## Navigation

The bottom menu has **Home, Explore, Search, Guide** and **More**. Search is in the middle, where the thumb is. The first four are side by side: swipe or tap.

**More** opens a sheet with Recordings, Account and Settings. These are opened less often, and a phone's menu has room for five items.

- Recordings shows only for accounts with access. A dot on More means that something is recording or storage is running out.
- In Simple mode there is no account. If there are no recordings either, Settings takes More's place.
- Back closes what More opened, then returns to Home, then leaves the app.
- `MobileRoot` keeps the page while the player is open, so closing the player returns to the same place.

## Pages

They show the same as on the TV. See [Pages in the TV's file](../tv/AGENTS.md#pages) for what each one is for. What differs:

| Page | On the phone |
|---|---|
| Home | Hero and rows, with no live preview: it would use data and a stream. The hero's logo is on its picture, not beside the title |
| Search | The keyboard opens when the page comes to rest, not while swiping past it. A star beside the field keeps only favourites |
| Guide | Dragged in both directions. One menu filters it: all channels, favourites, or a group. The star on a row adds or removes the favourite |
| Programme details | A sheet from the bottom, the same one inside and outside the player |
| Settings | The same groups, without Animations, live preview and automatic frame rate |

## Player

Full screen and sideways. When a channel opens, only the spinner shows, never the controls.

| Gesture | What it does |
|---|---|
| Tap | Shows or hides the controls. They hide after 8 seconds |
| Double tap a side | Rewind on the left, forward on the right |
| Hold the left side and drag | Brightness. All the way down gives it back to Android |
| Hold the right side and drag | Volume |
| Pinch | Fill or fit |

- Brightness changes only this window and is restored on leaving.
- Dragging needs a **hold** first, so that a normal swipe from the edge still works.
- **Mute** silences only this app, to follow a match while listening to something else.
- The channel list, tracks, picture size, stream details and Multiview are the TV's, on touch panels.
- In Multiview's picture-in-picture, a double tap on the small picture swaps the two, and dragging moves it to another corner.
- Rewinding shows no message, and catch-up and local rewind look the same.

## In the background

| What the viewer does | What happens |
|---|---|
| Locks the phone or opens another app while watching | Goes on **as sound**, with a card in the notifications. The picture is still decoded for the first minute, so that a short look elsewhere costs nothing. Back in the app with sound and no picture for 5 seconds, the stream is opened again (`PictureReturn`). The other Multiview screens are suspended, and return with the app |
| Leaves while paused | Stops, and frees the stream |
| Leaves while watching a locked channel that needs the PIN | Stops |
| Closes the small picture-in-picture window | Stops |
| Swipes the app away | Stops |

The card shows the programme, with its picture (or the whole channel logo), its channel and how far it is, and has previous channel, play or pause, and next channel. `CardPlayer` puts that over the real player, so a new programme changes the card without touching the stream. Seeking makes no sense there for live TV, so it is removed. The arrows skip channels that need the PIN, as it can't be asked for outside the app.

The small picture-in-picture window has play or pause, and mute (`Pip.kt`); Android adds full screen and close. `container.parental.relock()` locks parental channels again whenever the app leaves the screen.

## Look

Material 3 with the colours from core (`Theme.colors`). Buttons and chips come from `core/.../ui/Buttons.kt`, and the `checkButtons` build check refuses Material's. Movement uses `motion()`.

Layouts must work on small phones, on tablets, in split screen and with large text. Leave room for Android's bars and for the keyboard.

## Tests

| Test | Covers |
|---|---|
| `MobileScreenTest` | Pages, sheets and settings, on the real app |
| `GestureTest` | Taps, double taps, holding and dragging |
| `ProgrammeListTest` | A channel's programmes in the player |

```sh
./gradlew :mobile:testDebugUnitTest
```

## How to…

**Add a page:** add it to `Tab` (bottom menu) or `Over` (under More) in `ui/MainScreen.kt`. The bottom menu is full, so More is the usual place. Take its view model from core.

**Add a setting:** follow [the steps in core](../core/AGENTS.md#how-to), then add a `SettingRow` in the matching group of `SettingsScreen.kt`. On/off settings are switches. Changes wait in the draft for **Save**.

**Add a gesture:** put it in `PlayerGestures.kt` with a test, and make sure it doesn't take over Android's own edge swipes. Then update the table above and the one in `README.md`.

**Try it on a device:** `./gradlew :mobile:assembleDebug`, then `adb install -r mobile/build/outputs/apk/debug/mobile-debug.apk`.

## Easy to get wrong

- Opening a stream without `hasFreeSlot()`.
- Leaving sound playing after a paused stream or a closed window. The account's slot stays taken.
- Starting the playback service from the background. Android refuses.
- Fixing something here that belongs in `core`, so the TV keeps the bug.
