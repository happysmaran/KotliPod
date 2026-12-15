# KotliPod

An emulator of the first-generation iPod nano interface, written in Kotlin with Compose Multiplatform.
See [PROPOSAL.md](PROPOSAL.md) for scope and schedule, [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how it works and how to add a screen, and [RESULTS.md](RESULTS.md) for test and benchmark results.

## Run (desktop)

```
./gradlew :desktopApp:run
```

Drag around the wheel with the mouse to scroll, click the center to select, and click the top of the
wheel for Menu. Keyboard: arrow up/down scroll, Enter selects, Escape or Backspace goes back.

## Music library and playback

The library starts empty. Choose **Settings --> Select Music Folder** (first row) to pick a folder; it is scanned recursively for `.mp3`, `.m4a`, `.wav` and `.aif/.aiff` files, and the songs appear under **Music**. On desktop, `.m3u` and `.m3u8` files in the folder appear under **Music --> Playlists**. Selecting a song plays it from that list and opens **Now Playing**; Play/Pause (Space) toggles playback, Next and Previous (right and left arrows) change tracks, and Previous restarts a song that is more than three seconds in. **Shuffle** (Off, Songs, Albums) and **Repeat** (Off, One, All) are under **Settings**.

On **Now Playing**, use the center button to scrub: the wheel will then move the playback position and Menu returns to normal. **Settings --> Backlight** cycles Off, 2, 5, 10, 20 Secs, and Always On, and the main-menu **Backlight** entry lights the screen for ten seconds if it is set to be not always not. **Settings --> Contrast** is adjusted with the wheel. Both change how the whole display is drawn. **Extras --> Screen Lock** asks you to set a four-digit combination with the wheel, then requires it to unlock. Screens slide in and out as you move through the menus, and a selected title that is too long for the screen scrolls. Settings and the combination last until the app closes, they are not saved anywhere for simplicity's sake.

Music files are only ever read, never modified. Decoding happens in memory, using the first decoder that works: Java Sound (with the MP3/AAC plugins), macOS `afconvert` (writes to a temporary directory that is deleted afterwards), then `ffmpeg` (streams raw PCM over a pipe).

### Android and iOS

Android plays through `MediaPlayer` and reads the folder granted by the system folder picker (a document-tree URI). iOS plays through `AVAudioPlayer`, reads the folder returned by the document picker, and reads tags with AVFoundation, which has no genre. Both read the music in place and never write to it. Run them with the `androidApp` run configuration and by opening `iosApp/iosApp.xcodeproj` in Xcode. Playback stops when the app is closed or sent to the background; there is no background-audio service yet. Furthermore, the iOS System does not actually work on an actual iOS device yet, that requires further Xcode debugging.

## Extras and Photos

**Clock**, **Stopwatch** and **Calendar** are under **Extras**. On desktop images in a `Photos` subfolder appear under **Photos**, and `.vcf` files in a `Contacts` subfolder appear under **Extras --> Contacts**. Notes have some limitations that were kept due to time's sake (see below).

There are games too.:**Brick** is under **Extras --> Games**: the wheel (or the left and right arrows) moves the paddle and the center button launches and pauses.

Notes can be edited: open one and press the center button, then type. On desktop use the keyboard and on phones the system keyboard appears. Press Menu to finish. Edits are kept in memory only: nothing is written to your folder, and they are lost when the app closes or another folder is chosen. **New Note** starts an empty note, which is kept only if it has text.

## Test

```
./gradlew :shared:jvmTest
```

## Layout

- `shared/src/commonMain/.../core`: UI-free logic (click wheel, menu navigation, library model).
- `shared/src/commonMain/.../ui`: Compose `Canvas` rendering of the pod and its wheel.
