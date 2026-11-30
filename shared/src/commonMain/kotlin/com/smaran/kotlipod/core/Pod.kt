package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState
import kotlin.random.Random

// The device as a whole
class Pod(
    private val services: PlatformServices,
    private val random: Random = Random.Default,
) : MenuActions {
    // Renderer redraws wihle something finishes in the background (a scan, a track loading).
    var onChanged: () -> Unit = {}

    private var songs: List<Song> = emptyList()
    private var playlists: List<Playlist> = emptyList()
    private var folder: PickedFolder? = null
    private var scanning = false

    // Choosing a second folder before the first is scanned must not let the slower,
    // older result overwrite the newer one.
    private var scanGeneration = 0

    private val queue = PlayQueue(random)
    private var showingNowPlaying = false

    // Only one load runs at a time, so a slow older track can never replace a newer one in the player.
    // The player must also be left alone meanwhile, because it may block until decoding finishes.
    private var loading = false
    private var requestedTrack = 0
    private var playWhenLoaded = true

    private val navigator = Navigator(
        MenuTree.build(
            songs = { songs },
            playlists = { playlists },
            musicFolderLabel = { folderLabel() },
            actions = this,
            hasNowPlaying = { queue.current != null },
            shuffleMode = { queue.shuffle },
            repeatMode = { queue.repeat },
        ),
    )

    init {
        // The player reports from an audio thread; the task runner brings it back to the UI thread.
        services.audioPlayer.onTrackEnded = { services.taskRunner.submit({}) { trackEnded() } }
    }

    val screen: Screen
        get() {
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
                playback = playback(),
            )
        }

    fun handle(input: Input) {
        when (input) {
            Input.PlayPause -> togglePlayback()
            Input.Next -> skipForward()
            Input.Previous -> skipBack()
            Input.Back -> if (showingNowPlaying) {
                showingNowPlaying = false
                navigator.refresh()
            } else {
                navigator.handle(input)
            }
            Input.Select, is Input.Scroll -> if (!showingNowPlaying) navigator.handle(input)
        }
        onChanged()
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

        val scan = {
            val found = services.libraryScanner.scan(picked.location)
            found to services.libraryScanner.scanPlaylists(picked.location, found)
        }
        services.taskRunner.submit(scan) { result ->
            if (generation != scanGeneration) return@submit
            scanning = false
            result
                .onSuccess { (found, lists) ->
                    songs = found
                    playlists = lists
                }
                .onFailure {
                    songs = emptyList()
                    playlists = emptyList()
                    services.report("Could not read ${picked.name}: ${it.message}")
                }
            navigator.refresh()
            onChanged()
        }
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

    // Skipping while paused stays paused.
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
    }
}
