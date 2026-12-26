type SearchBook = { bookUrl: string }

export function createSearchResultSession() {
  let currentRequest = 0
  return {
    start: () => ++currentRequest,
    isCurrent: (request: number) => request === currentRequest,
  }
}

export function searchResultsForShelf<T extends SearchBook>(
  books: T[],
  shelf: SearchBook[],
): T[] {
  return books.filter(book =>
    shelf.every(item => item.bookUrl !== book.bookUrl),
  )
}
