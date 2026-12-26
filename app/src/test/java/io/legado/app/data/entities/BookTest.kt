package io.legado.app.data.entities

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class BookTest {
    @Test
    fun addDelTagEnablesEachRequestedFlag() {
        val book = Book()

        book.addDelTag(Book.rubyTag)
        book.addDelTag(Book.hTag)

        assertTrue(book.getDelTag(Book.rubyTag))
        assertTrue(book.getDelTag(Book.hTag))

        book.removeDelTag(Book.rubyTag)

        assertFalse(book.getDelTag(Book.rubyTag))
        assertTrue(book.getDelTag(Book.hTag))

    }
}
