package com.smaran.kotlipod.core

interface MenuActions {
    fun chooseMusicFolder()
    fun play(songs: List<Song>, index: Int)
    fun shuffleAll()
    fun showNowPlaying()
    fun cycleShuffle()
    fun cycleRepeat()
    fun openClock()
    fun openStopwatch()
    fun openCalendar()
    fun openNote(note: Note)
    fun newNote()
    fun openContact(contact: Contact)
    fun openBrick()
    fun openAbout()
    fun openLock()
    fun openContrast()
    fun cycleBacklight()
    fun lightBacklight()
    fun openPhotos()

    companion object {
        val None: MenuActions = object : MenuActions {
            override fun chooseMusicFolder() = Unit
            override fun play(songs: List<Song>, index: Int) = Unit
            override fun shuffleAll() = Unit
            override fun showNowPlaying() = Unit
            override fun cycleShuffle() = Unit
            override fun cycleRepeat() = Unit
            override fun openClock() = Unit
            override fun openStopwatch() = Unit
            override fun openCalendar() = Unit
            override fun openNote(note: Note) = Unit
            override fun newNote() = Unit
            override fun openContact(contact: Contact) = Unit
            override fun openBrick() = Unit
            override fun openAbout() = Unit
            override fun openLock() = Unit
            override fun openContrast() = Unit
            override fun cycleBacklight() = Unit
            override fun lightBacklight() = Unit
            override fun openPhotos() = Unit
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
        backlight: () -> Backlight = { Backlight.Always },
        playlists: () -> List<Playlist> = { emptyList() },
        notes: () -> List<Note> = { emptyList() },
        contacts: () -> List<Contact> = { emptyList() },
    ): MenuNode = MenuNode.branch("iPod") {
        listOfNotNull(
            MenuNode.branch("Music") { musicMenu(songs, playlists, actions) },
            MenuNode.action("Photos") { actions.openPhotos() },
            MenuNode.branch("Extras") { extrasMenu(notes, contacts, actions) },
            MenuNode.branch("Settings") { settingsMenu(musicFolderLabel, shuffleMode, repeatMode, backlight, actions) },
            MenuNode.action("Shuffle Songs") { actions.shuffleAll() },
            MenuNode.action("Backlight") { actions.lightBacklight() },
            if (hasNowPlaying()) MenuNode.action("Now Playing") { actions.showNowPlaying() } else null,
        )
    }

    private fun musicMenu(
        songs: () -> List<Song>,
        playlists: () -> List<Playlist>,
        actions: MenuActions,
    ) = listOf(
        MenuNode.branch("Playlists") { playlistNodes(playlists(), actions) },
        MenuNode.branch("Artists") { artistNodes(songs(), actions) },
        MenuNode.branch("Albums") { albumNodes(songs(), actions) },
        MenuNode.branch("Songs") { songNodes(mergeSortedWith(songs(), TitleOrder), actions) },
        MenuNode.branch("Genres") { genreNodes(songs(), actions) },
    )

    private fun extrasMenu(notes: () -> List<Note>, contacts: () -> List<Contact>, actions: MenuActions) = listOf(
        MenuNode.action("Clock") { actions.openClock() },
        MenuNode.branch("Contacts") {
            mergeSortedWith(contacts(), compareBy(NameOrder) { it.name })
                .map { contact -> MenuNode.action(contact.name) { actions.openContact(contact) } }
        },
        MenuNode.action("Calendar") { actions.openCalendar() },
        MenuNode.branch("Notes") {
            listOf(MenuNode.action("New Note") { actions.newNote() }) +
                mergeSortedWith(notes(), compareBy(NameOrder) { it.name })
                    .map { note -> MenuNode.action(note.name) { actions.openNote(note) } }
        },
        MenuNode.branch("Games") { listOf(MenuNode.action("Brick") { actions.openBrick() }) },
        MenuNode.action("Stopwatch") { actions.openStopwatch() },
        MenuNode.action("Screen Lock") { actions.openLock() },
    )

    private fun settingsMenu(
        musicFolderLabel: () -> String,
        shuffleMode: () -> ShuffleMode,
        repeatMode: () -> RepeatMode,
        backlight: () -> Backlight,
        actions: MenuActions,
    ) = listOf(
        MenuNode.action(musicFolderLabel()) { actions.chooseMusicFolder() },
        MenuNode.action("About") { actions.openAbout() },
        MenuNode.action("Shuffle: ${shuffleMode()}") { actions.cycleShuffle() },
        MenuNode.action("Repeat: ${repeatMode()}") { actions.cycleRepeat() },
        MenuNode.action("Backlight: ${backlight().label}") { actions.cycleBacklight() },
        MenuNode.action("Contrast") { actions.openContrast() },
    )

    private fun songNodes(songs: List<Song>, actions: MenuActions) =
        songs.mapIndexed { index, song -> MenuNode.action(song.title) { actions.play(songs, index) } }

    private fun playlistNodes(playlists: List<Playlist>, actions: MenuActions) =
        mergeSortedWith(playlists, compareBy(NameOrder) { it.name }).map { playlist ->
            MenuNode.branch(playlist.name) { songNodes(playlist.songs, actions) }
        }

    // Grouping is by hash map; only the group names and each group's songs then need sorting.
    private fun <K> sortedGroups(
        songs: List<Song>,
        order: Comparator<K>,
        key: (Song) -> K,
    ): List<Pair<K, List<Song>>> =
        mergeSortedWith(songs.groupBy(key).toList(), Comparator { a, b -> order.compare(a.first, b.first) })

    private fun artistNodes(songs: List<Song>, actions: MenuActions) =
        sortedGroups(songs, NameOrder) { it.artist }.map { (artist, own) ->
            MenuNode.branch(artist) {
                sortedGroups(own, NameOrder) { it.album }.map { (album, tracks) ->
                    albumNode(album, tracks, actions)
                }
            }
        }

    // Keyed by album and artist because different artists can share an album title.
    private fun albumNodes(songs: List<Song>, actions: MenuActions): List<MenuNode> {
        val order = Comparator<Pair<String, String>> { a, b -> NameOrder.compare(a.first, b.first) }
            .thenComparator { a, b -> NameOrder.compare(a.second, b.second) }
        return sortedGroups(songs, order) { it.album to it.artist }.map { (key, tracks) ->
            albumNode(key.first, tracks, actions)
        }
    }

    private fun albumNode(album: String, tracks: List<Song>, actions: MenuActions) =
        MenuNode.branch(album) { songNodes(mergeSortedWith(tracks, AlbumTrackOrder), actions) }

    private fun genreNodes(songs: List<Song>, actions: MenuActions) =
        sortedGroups(songs, NameOrder) { it.genre }.map { (genre, tracks) ->
            MenuNode.branch(genre) { songNodes(mergeSortedWith(tracks, TitleOrder), actions) }
        }
}
