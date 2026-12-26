package io.legado.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.legado.app.data.AppDatabase
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.ChapterWordCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookChapterDaoTest {

    @Test
    fun chapterQueriesStayWithinBookAndSkipMissingWordCounts() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).build()
        try {
            val dao = db.bookChapterDao
            db.bookDao.insert(Book(bookUrl = "a", name = "A"), Book(bookUrl = "b", name = "B"))
            val chapter = BookChapter(bookUrl = "a", url = "1", index = 1, title = "正文", wordCount = "123")
            dao.insert(
                BookChapter(bookUrl = "a", url = "0", title = "序"),
                chapter,
                chapter.copy(bookUrl = "b", wordCount = "456")
            )
            assertTrue(dao.hasChapters("a"))
            assertEquals(2, dao.getChapterCount("a"))
            assertEquals(listOf(ChapterWordCount(1, "正文", "123")), dao.getWordCounts("a"))

            dao.delByBook("a")
            assertFalse(dao.hasChapters("a"))
            assertEquals(0, dao.getChapterCount("a"))
            assertTrue(dao.getWordCounts("a").isEmpty())
            assertTrue(dao.hasChapters("b"))
        } finally {
            db.close()
        }
    }
}
