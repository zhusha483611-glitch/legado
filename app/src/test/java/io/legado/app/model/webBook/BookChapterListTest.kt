package io.legado.app.model.webBook

import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.ChapterWordCount
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.GSON
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

class BookChapterListTest {
    @Test
    fun currentAndNextSelectsNextChapterAndWrapsAtEnd() {
        val chapters = listOf(
            BookChapter(index = 0, title = "第一章", url = "first"),
            BookChapter(index = 1, title = "第二章", url = "second"),
            BookChapter(index = 2, title = "第三章", url = "third")
        )

        assertEquals("second", BookChapterList.currentAndNext(chapters, 0).second.url)
        assertEquals("third", BookChapterList.currentAndNext(chapters, 1).second.url)
        assertEquals("first", BookChapterList.currentAndNext(chapters, 2).second.url)
        assertEquals("first", BookChapterList.currentAndNext(chapters.take(1), 0).second.url)
    }

    @Test
    fun refreshKeepsTitleMd5InJsonWhenSavedWordCountsAreEmpty() {
        val chapter = BookChapter(index = 0, title = "新章节")

        BookChapterList.restoreWordCounts(listOf(chapter), emptyList())

        val titleMd5 = MD5Utils.md5Encode16(chapter.title)
        assertEquals(titleMd5, chapter.titleMD5)
        val json = JsonParser.parseString(GSON.toJson(chapter)).asJsonObject
        assertEquals(titleMd5, json["titleMD5"].asString)
    }

    @Test
    fun refreshInitializesTitleMd5ForUnmatchedChaptersWithPartialWordCounts() {
        val chapters = listOf(
            BookChapter(index = 0, title = "改名"),
            BookChapter(index = 1, title = "匹配")
        )

        BookChapterList.restoreWordCounts(
            chapters,
            listOf(ChapterWordCount(1, "匹配", "100"))
        )

        assertEquals(MD5Utils.md5Encode16("改名"), chapters[0].titleMD5)
        assertEquals(MD5Utils.md5Encode16("匹配"), chapters[1].titleMD5)
        assertEquals("100", chapters[1].wordCount)
    }


    @Test
    fun restoresWordCountsOnlyAtMatchingIndexAndTitle() {
        val chapters = listOf(
            BookChapter(index = 0, title = "正文"),
            BookChapter(index = 1, title = "改名"),
            BookChapter(index = 2, title = "正文", url = "new")
        )
        val saved = listOf(
            ChapterWordCount(3, "已删除", "300"),
            ChapterWordCount(2, "正文", "200"),
            ChapterWordCount(1, "原名", "100")
        )

        BookChapterList.restoreWordCounts(chapters, saved)

        assertEquals(listOf(null, null, "200"), chapters.map { it.wordCount })
    }
}
