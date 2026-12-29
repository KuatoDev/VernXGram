package id.vern.zetagram.feature.dialog

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Date
import java.util.zip.ZipFile

class ArchiveAttachmentTest {
    @Test
    fun archiveNameIsZipWithTimestamp() {
        val name = archiveFileName(Date(0L))
        assertTrue(name.startsWith("archive-"))
        assertTrue(name.endsWith(".zip"))
    }

    @Test
    fun entryNamesStripPathsAndDedupe() {
        val used = mutableSetOf<String>()
        assertEquals("photo.jpg", archiveEntryName("/dcim/photo.jpg", used))
        assertEquals("photo (2).jpg", archiveEntryName("other\\photo.jpg", used))
        assertEquals("file", archiveEntryName("..", used))
        assertEquals("README", archiveEntryName("README", used))
        assertEquals("README (2)", archiveEntryName("README", used))
    }

    @Test
    fun createsRealZipWithSourceContents() = runBlocking {
        val dir = Files.createTempDirectory("archive-test").toFile()
        try {
            val first = File(dir, "a.txt").apply { writeText("hello") }
            val second = File(dir, "b.txt").apply { writeText("world") }
            val zip = createArchiveZip(
                dir,
                "archive-test.zip",
                listOf(ArchiveSource("a.txt", first), ArchiveSource("a.txt", second)),
            )
            assertNotNull(zip)
            assertTrue(zip!!.name.startsWith("attach-"))
            assertTrue(zip.length() > 0L)
            ZipFile(zip).use { archive ->
                val entries = archive.entries().toList()
                assertEquals(listOf("a.txt", "a (2).txt"), entries.map { it.name })
                assertEquals(
                    "hello",
                    archive.getInputStream(entries[0]).readBytes().decodeToString(),
                )
                assertEquals(
                    "world",
                    archive.getInputStream(entries[1]).readBytes().decodeToString(),
                )
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun missingSourceFailsInsteadOfPartialArchive() = runBlocking {
        val dir = Files.createTempDirectory("archive-partial").toFile()
        try {
            val present = File(dir, "a.txt").apply { writeText("hello") }
            assertNull(
                createArchiveZip(
                    dir,
                    "archive-test.zip",
                    listOf(
                        ArchiveSource("a.txt", present),
                        ArchiveSource("gone.txt", File(dir, "gone.txt")),
                    ),
                )
            )
            assertTrue(dir.listFiles().orEmpty().none { it.name.startsWith("attach-") })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun emptySelectionCreatesNothing() = runBlocking {
        val dir = Files.createTempDirectory("archive-empty").toFile()
        try {
            assertNull(createArchiveZip(dir, "archive-test.zip", emptyList()))
            assertNull(
                createArchiveZip(
                    dir,
                    "archive-test.zip",
                    listOf(ArchiveSource("gone.txt", File(dir, "gone.txt"))),
                )
            )
            assertTrue(dir.listFiles().isNullOrEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
