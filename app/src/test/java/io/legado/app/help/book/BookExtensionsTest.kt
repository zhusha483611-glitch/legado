package io.legado.app.help.book

import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class BookExtensionsTest {
    @Test
    fun simulatedTotalChapterNumCountsAllDaysAcrossMonths() {
        fun book(startDate: LocalDate, total: Int = 200, enabled: Boolean = true) = Book(
            totalChapterNum = total,
            readConfig = Book.ReadConfig(
                readSimulating = enabled,
                startDate = startDate,
                startChapter = 0,
                dailyChapters = 3
            )
        )

        val startDate = LocalDate.of(2025, 1, 1)
        assertEquals(3, book(startDate).simulatedTotalChapterNum(startDate))
        assertEquals(93, book(startDate).simulatedTotalChapterNum(LocalDate.of(2025, 1, 31)))
        assertEquals(96, book(startDate).simulatedTotalChapterNum(LocalDate.of(2025, 2, 1)))
        assertEquals(
            (ChronoUnit.DAYS.between(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1)) + 1).toInt() * 3,
            book(LocalDate.of(2024, 2, 28)).simulatedTotalChapterNum(LocalDate.of(2024, 3, 1))
        )
        assertEquals(6, book(LocalDate.of(2025, 12, 31)).simulatedTotalChapterNum(LocalDate.of(2026, 1, 1)))
        assertEquals(0, book(LocalDate.of(2025, 1, 2)).simulatedTotalChapterNum(startDate))
        assertEquals(10, book(startDate, total = 10).simulatedTotalChapterNum(LocalDate.of(2025, 1, 31)))
        assertEquals(200, book(startDate, enabled = false).simulatedTotalChapterNum(startDate))

        val decreasingBook = Book(
            totalChapterNum = 200,
            readConfig = Book.ReadConfig(
                readSimulating = true,
                startDate = startDate,
                startChapter = 10,
                dailyChapters = -3
            )
        )
        assertEquals(0, decreasingBook.simulatedTotalChapterNum(LocalDate.of(2025, 1, 5)))
        assertEquals(4, decreasingBook.simulatedTotalChapterNum(LocalDate.of(2025, 1, 2)))
    }

    @Test
    fun simulatedTotalChapterNumClampsWhenElapsedDayProductOverflows() {
        val book = Book(
            totalChapterNum = 200,
            readConfig = Book.ReadConfig(
                readSimulating = true,
                startDate = LocalDate.MIN,
                startChapter = 0,
                dailyChapters = 1_000_000_000
            )
        )

        assertEquals(200, book.simulatedTotalChapterNum(LocalDate.MAX))
    }
}
