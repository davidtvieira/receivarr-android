# tv: the TV app

Read [`../AGENTS.md`](../AGENTS.md) first, for the project, its principles and how to build. The rules behind these screens are in [`../core/AGENTS.md`](../core/AGENTS.md).

**Any change here updates this file**, plus [`README.md`](README.md) (features, remote buttons), the texts in both languages and the tests it affects. The full list is in [the root file](../AGENTS.md#every-change-updates-its-documentation). If the phone has the same feature, change it there too.

Paths below are inside `tv/src/main/java/tv/receivarr/app/`.

## What this module is

The TV app draws the screens and turns remote presses into calls to `core`. It is written in Jetpack Compose with the TV Material library.

Everything here follows from two facts:

- **There is only a remote.** Something must always have the focus, and it must be obvious what. Every action has to be reachable with arrows, OK and Back.
- **People sit three metres away**, often with a slow box. Text is large, screens are calm, and lists are light.

## Map

| Path | What is in it |
|---|---|
| `ReceivarrApp.kt`, `AppContainer.kt` | Process start, and the TV's container: core's plus the Animations setting |
| `MainActivity.kt` | Lifecycle, language, picture-in-picture |
| `ui/AppRoot.kt` | One screen per stage (starting, setup, sign-in, ready), and messages |
| `ui/MainScreen.kt`, `ui/Nav.kt` | Sidebar and pages, and every focus move between them |
| `ui/MainDialogs.kt` | What can be asked over any page: PIN, recording clash, update, password note, exit |
| `ui/Players.kt` | Which full-screen player is open |
| `ui/home`, `explore`, `guide`, `search`, `recordings`, `account`, `settings` | One folder per page |
| `ui/player` | The player, its panels, Multiview, sleep timer, recordings player |
| `ui/details` | A programme's details, and recording it |
| `ui/start` | Setup and sign-in |
| `ui/components` | Cards, rails, dialogs, switches, text fields, menus |
| `ui/theme` | Sizes, type scale, colours |

## Navigation and focus

**This is the part that breaks most easily.** `Nav` in `ui/Nav.kt` owns every move between the sidebar and the page, so two moves can't fight.

- The **sidebar** and the **page** are two zones. Right enters the page. Left at the page's edge returns to the sidebar.
- Choosing a page in the sidebar shows it, but the focus stays in the sidebar until Right is pressed.
- Each page has an **entry**, the item that takes the focus first, and remembers the last focused item.
- **Back** goes page → sidebar → Home → "leave the app?". One press is one step.
- If the focused item disappears, `focusKeeper` puts the focus back in the page.

Rules for new screens:

1. Take the `entry` focus requester as a parameter, and give it to the first item, also while loading and when the page is empty.
2. Never ask for the focus from a page that is not the current one.
3. After deleting an item, decide where the focus goes.
4. Dialogs are windows of their own. Use `TvDialog` or the ones in `ui/components`, so the size is right and the focus returns to where it was.
5. In a question, the safe answer has the focus first, so a stray OK does no harm.

Pages: **Home, Explore, Guide, Search, Recordings, Settings**, and **Account** at the bottom. Recordings shows only for accounts with access. Account is hidden in Simple mode. There is no "More" menu on the TV: there is room for all of them.

## Look

- Sizes are written as on a 1920 × 1080 design, with `.px`: `48.px`. `TvScale` then makes everything 20 % larger, and equal on every TV whatever density it reports.
- Text uses `Theme.type`: display, h1, h2, h3, body. **Never `fontSize`.** Body is the smallest size that reads from a sofa.
- Colours use `Theme.colors`. The focus is near-white on dark and near-black on light.
- Keep content inside `Safe`. Some TVs cut the edges.
- Animations use `motion()`. The app runs its own recomposer with `AppMotion`, so the **Animations** switch stops all of them at once.
- The clock sits in the same place on every page.

`checkTypeScale`, `checkMotion` and `checkButtons` stop a build that breaks these rules.

## Pages

### Home

A hero card stays at the top, and rows scroll under it.

- **Hero:** the focused programme, or the last one watched. If **Live preview** is on, a programme that is on now starts playing there silently after 1.5 seconds. The preview uses a stream, so it needs a free one and stops as soon as the focus moves.
- **On now** and **Coming up**, 50 programmes each, sorted by the favourite categories, then favourite channels, then everything else.
- OK plays or opens the details. Holding OK opens a menu.

### Explore

One row per category for the next 3 hours: favourites first, then A to Z. Rows load ten at a time while scrolling. **Favourite categories** opens a panel to choose, order and clear them. A guide without categories shows channel groups instead.

### Guide

`guide/GuideGrid.kt` draws it, `GuideKeys.kt` reads the remote, and `GuideState.kt` holds the position. The focus is on the grid as a whole. A **cursor** moves by *time*, not from box to box, so going down lands on what is on at that time.

| Button | What it does |
|---|---|
| Arrows | Move the cursor |
| OK | Watch, or open the details |
| Hold OK on a channel, or Red | Add or remove the favourite |
| Info or Menu | Details |
| Yellow or Space | Back to now |

It covers 12 hours back to 24 ahead, 3 hours at a time, with a search and a group filter on top.

### Search

The keyboard opens on OK, not when the field gets the focus. Results are rails: channels, on now, coming up, earlier. An empty search shows recent ones.

### Recordings

Recording now, scheduled, every episode, recorded, then other people's. View-only access hides every change. The list is read more often while this page is open.

### Account

Who is signed in, their role, subscriptions, streams, access and Dispatcharr's IP. **Refresh** asks for everything again. If the two passwords differ, the note with **Try again** is here.

### Settings

Cards, in this order: servers (or the list, in Simple mode), look, channels and guide, player, parental lock, history, about. Choices wait for **Save**. Back goes to the Save button first if something is unsaved.

Servers are only shown. To change them, the viewer removes the connection and sets it up again. Tailscale also only shows its state here.

### Setup and sign-in

Step 1 is Tailscale, optional: the TV shows a **QR code** to sign in with a phone. Step 2 is the server and login. A switch chooses between Dispatcharr and a list of one's own.

## Player

`ui/player/PlayerScreen.kt` puts the layers together, `PlayerUi.kt` says what is open, and `PlayerKeys.kt` decides what each button means.

There are three levels: **picture → banner → controls**. OK goes up one, Back goes down one. They hide after 8 seconds. When a channel opens, only the spinner shows, never the menu.

| Button, on the picture | What it does |
|---|---|
| OK | Banner, then controls |
| Up / Down, CH+ / CH− | Next or previous channel |
| Left | Channel list. Left again: categories. Right on a channel: its programmes |
| Right | Details of what is on |
| Numbers | Go to a channel, 1.5 seconds after the last digit |
| Play / Pause | Pauses |
| Back | One step out |

**Changing channels waits 1 second** after the last press (`Zapper.kt`). Going past ten channels then opens one stream, not ten.

**In Multiview**, Left and Right pick the screen that is heard. In picture-in-picture, Up swaps the pictures and Down moves the small one. Channels change through the list.

Also here:

- `AutoFrameRate.kt` changes the TV's refresh rate to match the stream. It is off by default, because some TVs go black for a moment.
- `SleepTimer.kt` asks after the chosen time without a press, waits 60 seconds, then stops.
- `RewindBar.kt` is the one bar for catch-up and local rewind. They must look the same.
- `RecordingPlayerScreen.kt` plays finished recordings.
- `DebugStats.kt` shows a line of numbers, in debug builds only.

## Leaving the app

`MainActivity.onStop` stops the stream, which frees the account's slot, and locks the parental channels again. The exception is picture-in-picture, which goes on in a small window.

## Tests

They drive the real app with remote presses. `support/FocusTest.kt` has `press(Key…)`, `back()` and `focused()`, which tells what has the focus.

| Test | Covers |
|---|---|
| `NavigationFocusTest`, `PlayerFocusTest`, `SetupFocusTest` | Where the focus goes |
| `RemoteTest`, `GuideNavigatorTest` | What each button does |
| `ScreenTest`, `BrowseTest` | What pages show |
| `AnimationsOffTest`, `ButtonsTest`, `ButtonLoadingTest` | Shared look |

```sh
./gradlew :tv:testDebugUnitTest
```

**A change to focus or to the remote always needs a test.** These bugs are invisible in a code review.

## How to…

**Add a page:** add it to `Page` in `Nav.kt` and to the `when` in `MainScreen.kt`, put it in a folder of its own with an `entry`, and add its name in both languages. Its view model goes in core, so the phone can use it.

**Add a player button:** put it in `PlayerControls.kt`, its action in `core`, and check Back, the 8-second timer and Multiview.

**Change what a button on the remote does:** change `PlayerKeys.kt` or `GuideKeys.kt`, the test, the tables above and the Remote table in `README.md`.

**Try it on a device:** `./gradlew :tv:assembleDebug`, then `adb install -r tv/build/outputs/apk/debug/tv-debug.apk`. Debug builds are several times slower than release ones, so judge speed on a release build.

## Easy to get wrong

- A page with nothing to focus while it loads. The remote seems dead.
- Handling Back on key down without swallowing the key up. One press then goes back two steps.
- Text boxes that open the keyboard when the focus passes over them.
- Assuming the box has a phone's memory or decoder.
