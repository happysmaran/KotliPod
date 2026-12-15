# KotliPod architecture

KotliPod emulates the first-generation iPod nano interface. Its architecture separates application logic from drawing and platform-specific services. The core, as a result, knows nothing about Compose, files, or audio APIs, making it independently testable.

(All paths are under `shared/src/`)

## Where things are

| Location | Responsibility |
|---|---|
| `commonMain/.../core` | Inputs, menus, navigation, playback, sorting, games and pages. |
| `commonMain/.../library` | Shared music-file rules, tag fallbacks, M3U and vCard parsing. |
| `commonMain/.../ui` | Compose drawing and input handling. |
| `jvmMain`, `androidMain`, `iosMain` | File picking, scanning, audio, clocks and background work. |
| `commonTest`, `jvmTest` | Core tests, rendering tests and benchmarks. |

**The key rule: `core` never imports Compose or platform APIs.**

## Input and rendering

The flow from user input to drawing is deliberately one-way:

```
Input → Pod.handle() → state changes → Pod.screen() → PodView draws
```

1. `PodView` translates pointer gestures and key presses into an `Input`.
2. `Pod.handle` routes the input to playback or the active screen.
3. `Pod.screen` produces a plain `Screen` description.
4. `PodView` draws that description without making application decisions.

`Input` and `Screen` are sealed interfaces. This gives the core a defined input vocabulary and ensures every screen type is handled by the renderer.

`Pod.onChanged` notifies the UI when it needs to redraw. Time-dependent screens are refreshed by `App.kt` at intervals appropriate to the current screen.

## Main components

- **Navigator and MenuNode** (`Navigator.kt`, `MenuNode.kt`): Menus form a lazily built tree. A navigation stack remembers each list's selection and scroll position, restoring them when going back.
- **Page** (`Pages.kt`): Represents a full-screen feature rather than a menu. Pages produce a `Screen` and react to input. Only one page can be open at a time.
- **MenuActions** (`MenuTree.kt`): Connects menu entries to `Pod` through an interface, allowing menu tests to use a no-op implementation.
- **PlayQueue** (`PlayQueue.kt`): Stores songs once and maintains a separate list of playback indices.
- **PlatformServices** (`PlatformServices.kt`): Supplies the folder picker, library scanner, audio player, task runner and device clock. Platforms provide implementations; tests provide fakes.
- **Display** (`DisplaySettings.kt`): Holds backlight and contrast settings.

While a page is open, Scroll, Select and Menu are normally handled by the page. Playback controls continue to work unless the page explicitly handles them, as Brick does.

## Background work and threading

`Pod` is accessed only from the UI thread. Slow operations run through `TaskRunner` and deliver their results back to that thread.

Two race conditions are explicitly handled:

- **Folder changes during scanning:** Each scan has a generation number. Results from older scans are discarded.
- **Track changes during loading:** Only one audio load runs at a time. When it finishes, the latest requested track is loaded if necessary.

Track-ended callbacks are also dispatched through `TaskRunner`, keeping all `Pod` state changes on the UI thread.

## Drawing

The display uses a fixed 176×132 coordinate system (`PodLayout.kt`) and scales as one unit to fit the window.

`drawFrame` in `PodView.kt` draws the background, screen content and title bar. Shared rendering features include:

- **Backlight and contrast:** Applied through an offscreen colour layer.
- **Transitions:** Screens slide horizontally when navigation depth changes, over 220 ms.
- **Marquee:** Long selected rows and titles pause, scroll and restart. Other overflowing rows are truncated.

## Algorithms

Let *n* be the number of items being processed. Detailed measurements are in `RESULTS.md`.

| Component | Algorithm | Complexity / property |
|---|---|---|
| Wheel (`WheelTracker.kt`) | Angle tracking, acceleration and 15° detents | O(1) per event |
| Navigation (`Navigator.kt`) | Stack of menu frames | O(1) scrolling |
| Sorting (`MergeSort.kt`) | Stable merge sort | O(n log n), O(n) space |
| Grouping (`MenuTree.kt`) | Hash maps, then sorted group names | Expected O(n + g log g) |
| Shuffle (`Shuffle.kt`) | Fisher–Yates | O(n), unbiased |
| Playback (`PlayQueue.kt`) | Song list plus playback indices | Preserves original order when shuffle is disabled |
| Calendar (`CalendarMath.kt`) | Sakamoto's weekday algorithm | O(1) |
| Photos (`PixelImage.kt`) | Box-filter downsampling | O(source pixels) |
| Brick (`BrickGame.kt`) | Sub-stepped collision detection | Prevents passing through bricks between frames |

### Sorting and playback details

Sort orders use comparator chains:

- `TitleOrder`: title, artist, album.
- `AlbumTrackOrder`: disc, track, title.
- `NameOrder`: case-insensitive name.

Merge sort is stable, preserving the original order of equal elements.

Shuffle supports three modes:

- **Off:** Original list order.
- **Songs:** Current song first, followed by the remaining songs shuffled.
- **Albums:** Current album first, followed by other albums in random order, preserving track order within each album.

Repeat One restarts the current track. Repeat All wraps at the end. Previous restarts the current track if more than three seconds have elapsed; otherwise it selects the preceding track.

On Now Playing, the centre button enables scrubbing, with each detent moving approximately 1/60 of the track duration.

## Adding a screen

The modular system makes adding and modifying things very easy. Adding a full-screen feature requires minor changes in six places. The following example adds **Coin Flip** to Extras.

### 1. Define the screen (`core/Screen.kt`)

A screen contains only the information required for drawing.

```kotlin
data class CoinScreen(
    val result: String,
    val flips: Int,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Coin Flip"
}
```

### 2. Implement the page (`core/Pages.kt`)

A page owns its state and responds to input. Unused `Page` methods have default implementatons.

```kotlin
internal class CoinPage(private val random: Random) : Page {
    private var heads: Boolean? = null
    private var flips = 0

    override fun screen(playback: PlaybackState): Screen {
        val result = when (heads) {
            null -> "Press to flip"
            true -> "Heads"
            false -> "Tails"
        }
        return CoinScreen(result, flips, playback)
    }

    override fun select() {
        heads = random.nextBoolean()
        flips++
    }
}
```

### 3. Adding a menu action (`core/MenuTree.kt`)

Add `openCoin()` to `MenuActions` and its no-op `None` implementation.

Then add the entry to `extrasMenu`:

```kotlin
MenuNode.action("Coin Flip") { actions.openCoin() }
```

Prefer appending new entries to the end of the menu. Existing tests may depend on row numbers.

### 4. Open the page (`core/Pod.kt`)

`Pod` implements `MenuActions`, so opening the page is straightforward:

```kotlin
override fun openCoin() {
    page = CoinPage(random)
}
```

### 5. Draw the screen (`ui/ExtraScreens.kt`, `ui/PodView.kt`)

Add a drawing function:

```kotlin
internal fun DrawScope.drawCoin(
    screen: CoinScreen,
    text: TextMeasurer
) {
    drawLabel(
        text, screen.result, CENTER_X, TOP + 45f,
        WIDTH, style(24f, bold = true), centered = true
    )
    drawLabel(
        text, "Flips: ${screen.flips}", CENTER_X, TOP + 80f,
        WIDTH, style(12f), centered = true
    )
}
```

Then add a branch to the `when` in `drawFrame`:

```kotlin
is CoinScreen -> drawCoin(screen, text)
```

Because `Screen` is sealed, the compiler identifies any missing renderer branches.

### 6. Test it (`commonTest/.../core`)

The core can be tested without opening a window. A seeded random generator makes the test repeatable.

```kotlin
@Test
fun selectFlipsTheCoinAndCountsFlips() {
    val pod = Pod(PlatformServices.Unavailable, Random(1))

    pod.handle(Input.Scroll(2))
    pod.handle(Input.Select)
    pod.handle(Input.Scroll(10))
    pod.handle(Input.Select)

    assertEquals("Coin Flip", pod.screen.title)

    pod.handle(Input.Select)
    pod.handle(Input.Select)

    val screen = pod.screen as CoinScreen
    assertEquals(2, screen.flips)
    assertTrue(screen.result == "Heads" || screen.result == "Tails")

    pod.handle(Input.Back)
    assertEquals("Extras", pod.screen.title)
}
```

### What comes for free?

A new page automatically gets:

- The title bar, battery and playback indicator.
- Navigation and slide transitions.
- Backlight and contrast settings.
- Return to the previous menu selection.
- Standard Menu-button behaviour.

A page that changes over time also needs a refresh interval in `App.kt`. It should use `DeviceClock` rather than the system clock so its behaviour remains testable.

## Other kinds of changes

| Requirement | Where to change |
|---|---|
| New menu entry | `MenuTree.kt` |
| New full-screen feature | The six steps above |
| New input or gesture | `Input`, `PodView.kt` and `Pod.handle` |
| New platform capability | `PlatformServices` and each platform implementation |

## Testing

```bash
./gradlew :shared:jvmTest
./gradlew :shared:jvmBenchmark
```

`Pod` uses fake platform services in tests, allowing menus, playback and games to run without actual devices.

`RenderTest` draws the interface offscreen, checks pixels and writes screen images to `shared/build/render-check/`.

## Known limitations

- Playlists, Notes, Photos and Contacts are desktop-only.
- Track numbers are not read on iOS (the iOS build is in shambles).
- Note edits are kept in memory only.
- Compilations with multiple track artists appear as separate albums.
- Settings and lock combinations reset when the app closes.