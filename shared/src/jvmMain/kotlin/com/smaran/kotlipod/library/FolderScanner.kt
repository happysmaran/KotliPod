package com.smaran.kotlipod.library

import com.smaran.kotlipod.core.Contact
import com.smaran.kotlipod.core.LibraryScanner
import com.smaran.kotlipod.core.Note
import com.smaran.kotlipod.core.Photo
import com.smaran.kotlipod.core.PixelImage
import com.smaran.kotlipod.core.Playlist
import com.smaran.kotlipod.core.Song
import java.io.File
import javax.imageio.ImageIO

// Tag parsing is the only part of scanning that needs a third-party library, so it sits behind
// this interface and the folder-walking rules can be tested without audio files.
fun interface TagReader {
    fun read(file: File): SongTags?
}

class FolderScanner(private val tagReader: TagReader) : LibraryScanner {
    override fun scan(folderPath: String): List<Song> {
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

    override fun scanNotes(folderPath: String): List<Note> =
        filesIn(folderPath, "Notes", setOf("txt")).mapNotNull { file ->
            // Keeps a stray log file out of memory.
            if (file.length() > MAX_NOTE_BYTES) return@mapNotNull null
            runCatching { Note(file.nameWithoutExtension, file.readText()) }.getOrNull()
        }

    override fun scanContacts(folderPath: String): List<Contact> =
        filesIn(folderPath, "Contacts", setOf("vcf")).flatMap { file ->
            runCatching { parseVCards(file.readText()) }.getOrDefault(emptyList())
        }

    override fun scanPhotos(folderPath: String): List<Photo> =
        filesIn(folderPath, "Photos", setOf("jpg", "jpeg", "png", "bmp", "gif"))
            .map { Photo(it.nameWithoutExtension, it.absolutePath) }

    override fun loadImage(path: String): PixelImage? {
        val image = ImageIO.read(File(path)) ?: return null
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        return PixelImage(image.width, image.height, pixels)
    }

    private fun filesIn(folderPath: String, subfolder: String, extensions: Set<String>): List<File> {
        val directory = File(folderPath).listFiles().orEmpty()
            .firstOrNull { it.isDirectory && it.name.equals(subfolder, ignoreCase = true) }
            ?: return emptyList()
        return filesBelow(directory.path) { !it.startsWith(".") && it.substringAfterLast('.', "").lowercase() in extensions }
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

    private companion object {
        const val MAX_NOTE_BYTES = 64 * 1024L
    }
}
