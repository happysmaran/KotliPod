package com.smaran.kotlipod.library

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FolderScannerTest {
    private val folders = mutableListOf<File>()

    @AfterTest
    fun cleanUp() = folders.forEach { it.deleteRecursively() }

    private fun library(vararg relativePaths: String): File {
        val root = Files.createTempDirectory("kotlipod-scan").toFile().also { folders += it }
        relativePaths.forEach { path ->
            File(root, path).apply {
                parentFile.mkdirs()
                writeText("x")
            }
        }
        return root
    }

    private val noTags = TagReader { null }

    @Test
    fun findsSupportedFilesInSubfoldersAndSkipsEverythingElse() {
        val root = library("a.mp3", "b.M4A", "notes.txt", "sub/c.wav", "sub/deeper/d.aiff", "cover.jpg")
        val titles = FolderScanner(noTags).scan(root.path).map { it.title }
        assertEquals(listOf("a", "b", "c", "d"), titles)
    }

    @Test
    fun skipsHiddenFilesAndFolders() {
        val root = library("a.mp3", "._a.mp3", ".Trashes/b.mp3", "sub/.hidden.mp3")
        assertEquals(listOf("a"), FolderScanner(noTags).scan(root.path).map { it.title })
    }

    @Test
    fun fallsBackToTheFileNameWhenTagsAreMissing() {
        val root = library("Some Song.mp3")
        val song = FolderScanner(noTags).scan(root.path).single()
        assertEquals("Some Song", song.title)
        assertEquals("Unknown Artist", song.artist)
        assertEquals("Unknown Album", song.album)
        assertEquals("Unknown", song.genre)
        assertEquals(File(root, "Some Song.mp3").absolutePath, song.path)
    }

    @Test
    fun usesTagsWhenPresentAndFallsBackPerField() {
        val root = library("x.m4a")
        val reader = TagReader { SongTags("Real Title", "  ", "Real Album", null, 215) }
        val song = FolderScanner(reader).scan(root.path).single()
        assertEquals("Real Title", song.title)
        assertEquals("Unknown Artist", song.artist)
        assertEquals("Real Album", song.album)
        assertEquals(215, song.durationSeconds)
    }

    @Test
    fun aFileWhoseTagsCannotBeReadIsStillListed() {
        val root = library("broken.mp3")
        val reader = TagReader { throw IllegalStateException("corrupt tag") }
        assertEquals(listOf("broken"), FolderScanner(reader).scan(root.path).map { it.title })
    }

    @Test
    fun scanningNeverModifiesTheFolder() {
        val root = library("a.mp3", "sub/b.m4a")
        fun snap() = root.walkTopDown().map { "${it.path}|${it.length()}|${it.lastModified()}" }.toList()
        val before = snap()
        FolderScanner(noTags).scan(root.path)
        assertEquals(before, snap())
    }

    @Test
    fun aMissingFolderIsAnError() {
        assertFailsWith<IllegalArgumentException> { FolderScanner(noTags).scan("/definitely/not/here") }
    }

    @Test
    fun playlistsKeepTheirOrderAndDropEntriesThatAreNotInTheLibrary() {
        val root = library("a.mp3", "sub/b.mp3")
        File(root, "lists").mkdirs()
        File(root, "lists/Mix.m3u").writeText("../sub/b.mp3\n..\\a.mp3\nmissing.mp3\n")
        val scanner = FolderScanner(noTags)
        val playlist = scanner.scanPlaylists(root.path, scanner.scan(root.path)).single()
        assertEquals("Mix", playlist.name)
        assertEquals(listOf("b", "a"), playlist.songs.map { it.title })
    }

    @Test
    fun notesAndPhotosComeOnlyFromTheirSubfolders() {
        val root = library("readme.txt", "cover.jpg", "notes/Todo.txt", "Photos/trip/a.png", "Photos/x.txt")
        val scanner = FolderScanner(noTags)
        assertEquals(listOf("Todo"), scanner.scanNotes(root.path).map { it.name })
        assertEquals(listOf("a"), scanner.scanPhotos(root.path).map { it.name })
    }

    @Test
    fun scanningNotesNeverModifiesTheFolder() {
        val root = library("Notes/Todo.txt")
        fun snap() = root.walkTopDown().map { "${it.path}|${it.length()}|${it.lastModified()}" }.toList()
        val before = snap()
        FolderScanner(noTags).scanNotes(root.path)
        assertEquals(before, snap())
    }

    @Test
    fun contactsComeFromVcfFilesInTheContactsFolder() {
        val root = library("outside.vcf")
        File(root, "outside.vcf").writeText("BEGIN:VCARD\nFN:Nope\nEND:VCARD")
        File(root, "Contacts").mkdirs()
        File(root, "Contacts/book.vcf").writeText("BEGIN:VCARD\nFN:Yes\nTEL:1\nEND:VCARD")
        assertEquals(listOf("Yes"), FolderScanner(noTags).scanContacts(root.path).map { it.name })
    }
}
