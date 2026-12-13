package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState
import kotlin.random.Random

// The whole device. Not thread-safe: call it only from the UI thread.
class Pod(
    private val services: PlatformServices,
    private val random: Random = Random.Default,
) : MenuActions {
    // Called after any change to `screen`, including when background work finishes.
    var onChanged: () -> Unit = {}

    private var songs: List<Song> = emptyList()
    private var playlists: List<Playlist> = emptyList()
    private var notes: List<Note> = emptyList()
    private var photos: List<Photo> = emptyList()
    private var contacts: List<Contact> = emptyList()
    private var folder: PickedFolder? = null
    private var scanning = false

    // Discards the result of a scan that a newer folder choice has replaced.
    private var scanGeneration = 0

    private val queue = PlayQueue(random)
    private var showingNowPlaying = false
    private var page: Page? = null
    private var scrubbing = false
    private var lockCode: String? = null
    private var backlight = Backlight.Always
    private var contrast = 0.5f
    private var lastInputMs = services.clock.monotonicMs()
    private var litUntilMs = 0L
    private val stopwatch = Stopwatch(services.clock)

    // A null value records a photo that failed to load or is loading.
    private val thumbnails = mutableMapOf<Photo, PixelImage?>()

    // One load at a time, so an older track cannot replace a newer one.
    // The player is not touched during a load because it may block until decoding finishes.
    private var loading = false
    private var requestedTrack = 0
    private var playWhenLoaded = true

    private val navigator = Navigator(
        MenuTree.build(
            songs = { songs },
            playlists = { playlists },
            notes = { notes },
            contacts = { contacts },
            musicFolderLabel = { folderLabel() },
            actions = this,
            hasNowPlaying = { queue.current != null },
            shuffleMode = { queue.shuffle },
            repeatMode = { queue.repeat },
            backlight = { backlight },
        ),
    )

    init {
        // The player reports from an audio thread; the task runner brings it back to the UI thread.
        services.audioPlayer.onTrackEnded = { services.taskRunner.submit({}) { trackEnded() } }
    }

    // Pages and Now Playing count as one level deeper than the menu beneath them.
    val depth: Int get() = navigator.depth + if (page != null || showingNowPlaying) 1 else 0

    val display: Display
        get() {
            val timeout = backlight.timeoutMs
            val lit = timeout == null || services.clock.monotonicMs() < maxOf(litUntilMs, lastInputMs + timeout)
            return Display(backlit = lit, contrast = contrast, timed = timeout != null && lit)
        }

    val screen: Screen
        get() {
            page?.let { return it.screen(playback()) }
            val song = queue.current
            if (!showingNowPlaying || song == null) return navigator.screen.copy(playback = playback())
            val player = services.audioPlayer
            return NowPlayingScreen(
                songTitle = song.title,
                artist = song.artist,
                album = song.album,
                trackNumber = queue.trackNumber,
                trackCount = queue.trackCount,
                positionMs = if (loading) 0L else player.positionMs,
                durationMs = if (loading) song.durationSeconds * 1000L else player.durationMs,
                shuffle = queue.shuffle,
                repeat = queue.repeat,
                scrubbing = scrubbing,
                playback = playback(),
            )
        }

    fun handle(input: Input) {
        lastInputMs = services.clock.monotonicMs()
        when (input) {
            Input.PlayPause -> togglePlayback()
            Input.Next -> if (page?.usesSkipButtons == true) page?.scroll(2) else skipForward()
            Input.Previous -> if (page?.usesSkipButtons == true) page?.scroll(-2) else skipBack()
            is Input.Replace -> page?.replace(input.text)
            Input.Back, Input.Select, is Input.Scroll -> navigate(input)
        }
        onChanged()
    }

    private fun navigate(input: Input) {
        val open = page
        when {
            open != null -> when (input) {
                Input.Back -> if (!open.back()) page = null
                Input.Select -> open.select()
                is Input.Scroll -> open.scroll(input.detents)
                else -> Unit
            }
            !showingNowPlaying -> navigator.handle(input)
            else -> when (input) {
                Input.Back -> if (scrubbing) {
                    scrubbing = false
                } else {
                    showingNowPlaying = false
                    navigator.refresh()
                }
                Input.Select -> if (queue.current != null && !loading) scrubbing = !scrubbing
                is Input.Scroll -> if (scrubbing) scrub(input.detents)
                else -> Unit
            }
        }
        if (page?.finished == true) page = null
    }

    private fun scrub(detents: Int) {
        if (loading) return
        val player = services.audioPlayer
        val duration = player.durationMs
        if (duration <= 0L) return
        val step = maxOf(1_000L, duration / 60)
        player.seekTo((player.positionMs + detents * step).coerceIn(0L, duration))
    }

    override fun openClock() {
        page = ClockPage(services.clock)
    }

    override fun openStopwatch() {
        page = StopwatchPage(stopwatch)
    }

    override fun openCalendar() {
        page = CalendarPage(services.clock)
    }

    override fun openNote(note: Note) {
        page = NotePage(note, editable = true) { rememberNote(it, replacing = note.name) }
    }

    override fun newNote() {
        val taken = notes.map { it.name.lowercase() }.toSet()
        val name = generateSequence(1) { it + 1 }.map { "Note $it" }.first { it.lowercase() !in taken }
        val note = Note(name, "")
        page = NotePage(note, editable = true) { rememberNote(it, replacing = name) }.also { it.select() }
    }

    override fun openContact(contact: Contact) {
        page = NotePage(Note(contact.name, contact.details()))
    }

    override fun openAbout() {
        val text = "KotliPod\nA first-generation iPod nano emulator.\n\nSongs: ${songs.size}\nPlaylists: ${playlists.size}\nPhotos: ${photos.size}"
        page = NotePage(Note("About", text))
    }

    override fun openLock() {
        page = LockPage(lockCode) { lockCode = it }
    }

    override fun openContrast() {
        page = ContrastPage(contrast) { contrast = it }
    }

    override fun cycleBacklight() {
        backlight = Backlight.entries[(backlight.ordinal + 1) % Backlight.entries.size]
        navigator.refresh()
    }

    override fun lightBacklight() {
        litUntilMs = services.clock.monotonicMs() + BACKLIGHT_BUTTON_MS
    }

    override fun openBrick() {
        page = BrickPage(BrickGame(), services.clock)
    }

    // Edits last until the app closes or another folder is chosen.
    private fun rememberNote(note: Note, replacing: String) {
        val index = notes.indexOfFirst { it.name == replacing }
        notes = if (index >= 0) notes.toMutableList().also { it[index] = note } else notes + note
        navigator.refresh()
    }

    override fun openPhotos() {
        page = PhotosPage(photos, { thumbnails[it] }, ::loadFullPhoto)
        loadThumbnails(photos)
    }

    // One at a time, so that only one full-size image is in memory.
    private fun loadThumbnails(remaining: List<Photo>) {
        val index = remaining.indexOfFirst { it !in thumbnails }
        if (index < 0) return
        val photo = remaining[index]
        val generation = scanGeneration
        thumbnails[photo] = null
        val work = {
            services.libraryScanner.loadImage(photo.path)?.let { boxDownscale(it, THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT) }
        }
        services.taskRunner.submit(work) { result ->
            if (generation != scanGeneration) return@submit
            thumbnails[photo] = result.getOrNull()
            onChanged()
            loadThumbnails(remaining.subList(index + 1, remaining.size))
        }
    }

    private fun loadFullPhoto(photo: Photo, onLoaded: (PixelImage?) -> Unit) {
        val work = {
            services.libraryScanner.loadImage(photo.path)?.let { boxDownscale(it, PHOTO_WIDTH, PHOTO_HEIGHT) }
        }
        services.taskRunner.submit(work) { result ->
            onLoaded(result.getOrNull())
            onChanged()
        }
    }

    override fun chooseMusicFolder() {
        services.folderPicker.pickFolder(folder?.location) { picked ->
            if (picked != null) loadFolder(picked)
        }
    }

    private fun loadFolder(picked: PickedFolder) {
        folder = picked
        scanning = true
        val generation = ++scanGeneration
        navigator.refresh()
        onChanged()

        services.taskRunner.submit({ readFolder(picked.location) }) { result ->
            if (generation != scanGeneration) return@submit
            scanning = false
            result
                .onSuccess { show(it) }
                .onFailure {
                    show(FolderContents())
                    services.report("Could not read ${picked.name}: ${it.message}")
                }
            navigator.refresh()
            onChanged()
        }
    }

    private class FolderContents(
        val songs: List<Song> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val notes: List<Note> = emptyList(),
        val photos: List<Photo> = emptyList(),
        val contacts: List<Contact> = emptyList(),
    )

    private fun readFolder(location: String): FolderContents {
        val scanner = services.libraryScanner
        val found = scanner.scan(location)
        return FolderContents(
            songs = found,
            playlists = scanner.scanPlaylists(location, found),
            notes = scanner.scanNotes(location),
            photos = scanner.scanPhotos(location),
            contacts = scanner.scanContacts(location),
        )
    }

    private fun show(contents: FolderContents) {
        songs = contents.songs
        playlists = contents.playlists
        notes = contents.notes
        photos = contents.photos
        contacts = contents.contacts
        thumbnails.clear()
    }

    override fun play(songs: List<Song>, index: Int) {
        queue.start(songs, index)
        showingNowPlaying = true
        startCurrent()
    }

    override fun shuffleAll() {
        if (songs.isEmpty()) return
        queue.start(songs, random.nextInt(songs.size), ShuffleMode.Songs)
        showingNowPlaying = true
        startCurrent()
    }

    override fun showNowPlaying() {
        showingNowPlaying = true
    }

    override fun cycleShuffle() {
        queue.cycleShuffle()
        navigator.refresh()
    }

    override fun cycleRepeat() {
        queue.cycleRepeat()
        navigator.refresh()
    }

    private fun startCurrent(play: Boolean = true) {
        requestedTrack++
        scrubbing = false
        playWhenLoaded = play
        if (!loading) loadCurrent()
    }

    private fun loadCurrent() {
        val song = queue.current ?: return
        val track = requestedTrack
        loading = true
        services.taskRunner.submit({ services.audioPlayer.load(song.path) }) { result ->
            loading = false
            if (track != requestedTrack) {
                loadCurrent()
            } else {
                result
                    .onSuccess { if (playWhenLoaded) services.audioPlayer.play() }
                    .onFailure { services.report("Cannot play ${song.title}: ${it.message}") }
            }
            onChanged()
        }
    }

    private fun playback(): PlaybackState = when {
        !loading -> services.audioPlayer.state
        playWhenLoaded -> PlaybackState.Playing
        else -> PlaybackState.Paused
    }

    private fun togglePlayback() {
        if (loading) {
            playWhenLoaded = !playWhenLoaded
            return
        }
        val player = services.audioPlayer
        if (player.state == PlaybackState.Playing) {
            player.pause()
        } else {
            try {
                player.play()
            } catch (e: IllegalStateException) {
                // Nothing is loaded until the first song is chosen, so there is nothing to resume.
            }
        }
    }

    private fun skipForward() {
        if (queue.current == null) return
        if (queue.next()) changeTrack() else finishQueue()
    }

    // As on the original, Previous first returns to the start of a song that is already under way.
    private fun skipBack() {
        if (queue.current == null) return
        val underWay = !loading && services.audioPlayer.positionMs > RESTART_THRESHOLD_MS
        if (!underWay && queue.previous()) {
            changeTrack()
        } else if (!loading) {
            services.audioPlayer.seekTo(0)
        }
    }

    private fun changeTrack() {
        startCurrent(play = playback() != PlaybackState.Paused)
    }

    private fun trackEnded() {
        // An end reported while another track is loading belongs to the track being replaced.
        if (loading || queue.current == null) return
        when {
            queue.repeat == RepeatMode.One -> {
                services.audioPlayer.seekTo(0)
                services.audioPlayer.play()
            }
            queue.next() -> startCurrent()
            else -> finishQueue()
        }
        onChanged()
    }

    private fun finishQueue() {
        queue.clear()
        requestedTrack++
        scrubbing = false
        if (!loading) services.audioPlayer.stop()
        showingNowPlaying = false
        navigator.refresh()
    }

    private fun folderLabel(): String {
        val current = folder
        return when {
            current == null -> "Select Music Folder"
            scanning -> "Scanning…"
            else -> "Folder: ${current.name} (${songs.size})"
        }
    }

    private companion object {
        const val RESTART_THRESHOLD_MS = 3000L
        const val BACKLIGHT_BUTTON_MS = 10_000L
        const val THUMBNAIL_WIDTH = 38
        const val THUMBNAIL_HEIGHT = 30
        const val PHOTO_WIDTH = 176
        const val PHOTO_HEIGHT = 112
    }
}
