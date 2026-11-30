package com.smaran.kotlipod.library

import com.smaran.kotlipod.core.LibraryScanner
import com.smaran.kotlipod.core.Playlist
import com.smaran.kotlipod.core.Song
import java.io.File

// Tag parsing is the only part of scanning that needs a third-party library, so it sits behind
// this interface and the folder-walking rules can be tested without audio files.
fun interface TagReader {
    fun read(file: File): SongTags?
}

class FolderScanner(private val tagReader: TagReader) : LibraryScanner {
    override fun scan(folderPath: String): List<Song> {
        // macOS leaves "._name.mp3" companion files next to copied music; they carry the
        // extension of the actual file but contain no audio. For some reason.
        return filesBelow(folderPath, ::isAudioFileName).map { toSong(it) }
    }

    // Entries that do not match a scanned song (missing files, web streams) are left out.
    override fun scanPlaylists(folderPath: String, songs: List<Song>): List<Playlist> {
        val byPath = songs.associateBy { File(it.path).normalize().path }
        return filesBelow(folderPath, ::isPlaylistFileName).mapNotNull { file ->
            // One unreadable playlist must not cost the user the whole library.
            val text = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
            val listed = parseM3u(text).mapNotNull { entry ->
                // Playlists written on Windows use backslashes.
                val path = File(entry.replace('\\', '/'))
                val resolved = if (path.isAbsolute) path else File(file.absoluteFile.parentFile, path.path)
                byPath[resolved.normalize().path]
            }
            Playlist(file.nameWithoutExtension, listed)
        }
    }

    private fun filesBelow(folderPath: String, accepts: (String) -> Boolean): List<File> {
        val root = File(folderPath)
        require(root.isDirectory) { "Not a folder: $folderPath" }
        return root.walkTopDown()
            .onEnter { it == root || !it.name.startsWith(".") }
            .filter { it.isFile && accepts(it.name) }
            .sortedBy { it.path }
            .toList()
    }

    private fun toSong(file: File): Song {
        val tags = try {
            tagReader.read(file)
        } catch (e: Exception) {
            null
        }
        return buildSong(file.name, file.absolutePath, tags)
    }
}
