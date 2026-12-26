package io.legado.app.help.storage

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.runBlocking

class BackupPublicationTest {
    @Test
    fun safAlternateNameReturnsAfterSuccessfulRename() {
        val dir = Files.createTempDirectory("backup-saf-publication").toFile()
        val oldBackup = File(dir, "backup.zip").apply { writeText("previous backup") }
        val staging = File(dir, "staging.tmp").apply { writeText("new backup") }
        val finalName = "backup-20261226-123456.zip"

        val result = publishSafBackup(finalName, true) { name ->
            staging.renameTo(File(dir, name))
        }

        assertEquals(finalName, result)
        assertEquals("previous backup", oldBackup.readText())
        assertEquals("new backup", File(dir, finalName).readText())
    }

    @Test
    fun interruptedCopyKeepsPreviousBackup() = runBlocking {
        val dir = Files.createTempDirectory("backup-publication").toFile()
        val source = File(dir, "new.zip").apply {
            ZipOutputStream(outputStream()).use {
                it.putNextEntry(ZipEntry("data"))
                it.write(ByteArray(32) { 7 })
                it.closeEntry()
            }
        }
        val target = File(dir, "backup.zip").apply { writeBytes("previous backup".toByteArray()) }
        val previous = target.readBytes()

        try {
            publishBackupFile(source, target) { input, output ->
                output.write(input.readNBytes(4))
                throw IOException("injected interruption")
            }
        } catch (_: IOException) {
        }

        assertArrayEquals(previous, target.readBytes())
    }

    @Test
    fun completeZipReplacesPreviousBackup() = runBlocking {
        val dir = Files.createTempDirectory("backup-publication").toFile()
        val source = File(dir, "new.zip").apply {
            ZipOutputStream(outputStream()).use {
                it.putNextEntry(ZipEntry("data"))
                it.write("new backup".toByteArray())
                it.closeEntry()
            }
        }
        val target = File(dir, "backup.zip").apply { writeText("previous backup") }

        publishBackupFile(source, target)

        ZipFile(target).use { zip ->
            assertArrayEquals("new backup".toByteArray(), zip.getInputStream(zip.getEntry("data")).readBytes())
        }
    }
}
