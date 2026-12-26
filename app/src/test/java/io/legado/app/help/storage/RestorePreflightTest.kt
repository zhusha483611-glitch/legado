package io.legado.app.help.storage

import java.nio.file.Files
import org.junit.Assert.assertThrows
import org.junit.Test

class RestorePreflightTest {
    @Test
    fun preflightRejectsMalformedBookshelf() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookshelf.json").writeText("[{\"bookUrl\":]")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun preflightRejectsNullBookshelfMembers() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookshelf.json").writeText("[null]")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun preflightRejectsInvalidBookshelfStringFields() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookshelf.json").writeText("[{\"bookUrl\":{\"bad\":true}}]")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun preflightRejectsNullRequiredBookFields() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookshelf.json").writeText("[{\"bookUrl\":\"book\",\"tocUrl\":\"toc\",\"origin\":null,\"originName\":\"source\",\"name\":\"name\",\"author\":\"author\"}]")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun preflightRejectsMalformedReadConfigFields() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookshelf.json").writeText("[{\"readConfig\":{\"reverseToc\":{\"bad\":true}}}]")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun preflightRejectsInvalidBookmarkFieldTypes() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookmark.json").writeText("[{\"time\":{\"bad\":true}}]")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun missingMembersAndEmptyBookshelfAreAccepted() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookshelf.json").writeText("[]")

        Restore.preflightBackup(backup.path)
    }

    @Test
    fun legacyBookSourceListRemainsAccepted() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookSource.json")
            .writeText("[{\"bookSourceUrl\":\"legacy\",\"bookSourceType\":\"AUDIO\"}]")

        Restore.preflightBackup(backup.path)
    }

    @Test
    fun malformedLegacyBookSourceRejectsWholeList() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookSource.json").writeText(
            "[{\"bookSourceUrl\":\"legacy\",\"bookSourceType\":\"AUDIO\",\"ruleSearch\":123}," +
                "{\"bookSourceName\":\"missing url\",\"bookSourceType\":\"AUDIO\"}]"
        )

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }

    @Test
    fun emptyEntityListsAreAccepted() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        listOf(
            "bookmark.json",
            "bookGroup.json",
            "bookSource.json",
            "rssSources.json",
            "rssStar.json",
            "replaceRule.json",
            "searchHistory.json",
            "sourceSub.json",
            "txtTocRule.json",
            "httpTTS.json",
            "dictRule.json",
            "keyboardAssists.json",
            "readRecord.json"
        ).forEach { backup.resolve(it).writeText("[]") }

        Restore.preflightBackup(backup.path)
    }

    @Test
    fun preflightRejectsNonArrayBookSourceRoot() {
        val backup = Files.createTempDirectory("restore-preflight").toFile()
        backup.resolve("bookSource.json").writeText("{\"bookSourceUrl\":\"invalid\"}")

        assertThrows(Exception::class.java) {
            Restore.preflightBackup(backup.path)
        }
    }
}
