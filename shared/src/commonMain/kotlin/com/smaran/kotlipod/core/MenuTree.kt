package com.smaran.kotlipod.core

interface MenuActions {
    fun chooseMusicFolder()
    fun play(songs: List<Song>, index: Int)
    fun shuffleAll()
    fun showNowPlaying()
    fun cycleShuffle()
    fun cycleRepeat()

    companion object {
        val None: MenuActions = object : MenuActions {
            override fun chooseMusicFolder() = Unit
            override fun play(songs: List<Song>, index: Int) = Unit
            override fun shuffleAll() = Unit
            override fun showNowPlaying() = Unit
            override fun cycleShuffle() = Unit
            override fun cycleRepeat() = Unit
        }
    }
}

// Mirrors the first-generation nano menu hierarchy. Entries without a screen behind
// them yet are leaves, so selecting one does nothing instead of opening an empty list.
object MenuTree {
    // The library and folder label are read when a menu is opened, so a rescan shows up
    // without rebuilding the tree.
    fun build(
        songs: () -> List<Song> = { emptyList() },
        musicFolderLabel: () -> String = { "Select Music Folder" },
        actions: MenuActions = MenuActions.None,
        hasNowPlaying: () -> Boolean = { false },
        shuffleMode: () -> ShuffleMode = { ShuffleMode.Off },
        repeatMode: () -> RepeatMode = { RepeatMode.Off },
    ): MenuNode = MenuNode.branch("iPod") {
        listOfNotNull(
            MenuNode.branch("Music") { musicMenu(songs, actions) },
            MenuNode.leaf("Photos"),
            MenuNode.branch("Extras") { extrasMenu() },
            MenuNode.branch("Settings") { settingsMenu(musicFolderLabel, shuffleMode, repeatMode, actions) },
            MenuNode.action("Shuffle Songs") { actions.shuffleAll() },
            MenuNode.leaf("Backlight"),
            if (hasNowPlaying()) MenuNode.action("Now Playing") { actions.showNowPlaying() } else null,
        )
    }

    private fun musicMenu(songs: () -> List<Song>, actions: MenuActions) = listOf(
        MenuNode.leaf("Playlists"),
        MenuNode.branch("Artists") { artistNodes(songs(), actions) },
        MenuNode.branch("Albums") { albumNodes(songs(), actions) },
        MenuNode.branch("Songs") { songNodes(songs().sortedBy { it.title }, actions) },
        MenuNode.branch("Genres") { genreNodes(songs(), actions) },
    )

    private fun extrasMenu() = listOf(
        MenuNode.leaf("Clock"),
        MenuNode.leaf("Contacts"),
        MenuNode.leaf("Calendar"),
        MenuNode.leaf("Notes"),
        MenuNode.branch("Games") {
            listOf("Brick", "Music Quiz", "Parachute", "Solitaire").map { MenuNode.leaf(it) }
        },
        MenuNode.leaf("Stopwatch"),
        MenuNode.leaf("Screen Lock"),
    )

    private fun settingsMenu(
        musicFolderLabel: () -> String,
        shuffleMode: () -> ShuffleMode,
        repeatMode: () -> RepeatMode,
        actions: MenuActions,
    ) = listOf(
        MenuNode.action(musicFolderLabel()) { actions.chooseMusicFolder() },
        MenuNode.leaf("About"),
        MenuNode.action("Shuffle: ${shuffleMode()}") { actions.cycleShuffle() },
        MenuNode.action("Repeat: ${repeatMode()}") { actions.cycleRepeat() },
        MenuNode.leaf("Backlight"),
        MenuNode.leaf("Brightness"),
    )

    private fun songNodes(songs: List<Song>, actions: MenuActions) =
        songs.mapIndexed { index, song -> MenuNode.action(song.title) { actions.play(songs, index) } }

    private fun artistNodes(songs: List<Song>, actions: MenuActions) =
        songs.groupBy { it.artist }.entries.sortedBy { it.key }.map { (artist, own) ->
            MenuNode.branch(artist) {
                own.groupBy { it.album }.entries.sortedBy { it.key }.map { (album, tracks) ->
                    MenuNode.branch(album) { songNodes(tracks, actions) }
                }
            }
        }

    // Keyed by artist and album because different artists can share an album title.
    private fun albumNodes(songs: List<Song>, actions: MenuActions) =
        songs.groupBy { it.artist to it.album }.entries.sortedBy { it.key.second }.map { (key, tracks) ->
            MenuNode.branch(key.second) { songNodes(tracks, actions) }
        }

    private fun genreNodes(songs: List<Song>, actions: MenuActions) =
        songs.groupBy { it.genre }.entries.sortedBy { it.key }.map { (genre, tracks) ->
            MenuNode.branch(genre) { songNodes(tracks.sortedBy { it.title }, actions) }
        }
}
