package io.legado.app.help

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AppWebDavBookProgressTest {
    @Test
    fun missingRemoteFileDoesNotStopLaterBooks() = runBlocking {
        assertEquals(listOf("later"), syncedBooks(listOf("missing", "later")))
    }

    private suspend fun syncedBooks(books: List<String>): List<String> {
        val synced = mutableListOf<String>()
        forEachBookProgressToSync(
            books = books,
            remoteLastModify = mapOf("later" to 1L),
            fileName = { it },
            localSyncTime = { 0L }
        ) { synced += it }
        return synced
    }
}
