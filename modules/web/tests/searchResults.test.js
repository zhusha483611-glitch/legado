import assert from 'node:assert/strict'
import test from 'node:test'
import {
  createSearchResultSession,
  searchResultsForShelf,
} from '../src/store/searchResults.ts'

test('100 cumulative search snapshots leave 100 ordered results and exclude bookshelf books', () => {
  const shelf = [{ bookUrl: 'shelf-book' }]
  const snapshot = []
  let displayedResults = []

  for (let index = 0; index < 100; index++) {
    snapshot.push({ bookUrl: `book-${index}` })
    displayedResults = searchResultsForShelf(
      [...snapshot, { bookUrl: 'shelf-book' }],
      shelf,
    )
  }

  assert.equal(displayedResults.length, 100)
  assert.deepEqual(
    displayedResults.map(book => book.bookUrl),
    Array.from({ length: 100 }, (_, index) => `book-${index}`),
  )
})

test('a new search makes callbacks from the older request stale', () => {
  const session = createSearchResultSession()
  const previousRequest = session.start()
  const currentRequest = session.start()

  assert.equal(session.isCurrent(previousRequest), false)
  assert.equal(session.isCurrent(currentRequest), true)
})
