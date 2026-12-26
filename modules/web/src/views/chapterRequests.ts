type RequestToken = {
  bookUrl: string
  bookId: number
  jumpId: number
  id: number
  kind: 'book' | 'jump' | 'scroll'
  index?: number
}

export const createChapterRequestSession = () => {
  let bookUrl = ''
  let bookId = 0
  let jumpId = 0
  let nextId = 0
  let lastIndex = -1
  const active = new Map<number, RequestToken>()
  const scrolling = new Set<number>()
  const appended = new Set<number>()

  const isCurrent = (token: RequestToken) =>
    token.bookUrl === bookUrl &&
    token.bookId === bookId &&
    (token.kind === 'book' || token.jumpId === jumpId)

  return {
    startBook(url: string) {
      bookUrl = url
      bookId++
      jumpId++
      active.clear()
      scrolling.clear()
      appended.clear()
      lastIndex = -1
      const token: RequestToken = {
        bookUrl,
        bookId,
        jumpId,
        id: ++nextId,
        kind: 'book',
      }
      active.set(token.id, token)
      return token
    },
    startJump(url: string, index = 0) {
      if (url !== bookUrl) return undefined
      jumpId++
      active.clear()
      scrolling.clear()
      appended.clear()
      lastIndex = index
      const token: RequestToken = {
        bookUrl,
        bookId,
        jumpId,
        id: ++nextId,
        kind: 'jump',
        index,
      }
      active.set(token.id, token)
      return token
    },
    startScroll(url: string, index: number) {
      if (
        url !== bookUrl ||
        index !== lastIndex + 1 ||
        scrolling.size > 0 ||
        [...active.values()].some(token => token.kind === 'jump')
      )
        return undefined
      const token: RequestToken = {
        bookUrl,
        bookId,
        jumpId,
        id: ++nextId,
        kind: 'scroll',
        index,
      }
      scrolling.add(index)
      active.set(token.id, token)
      return token
    },
    isCurrent,
    claimAppend(token: RequestToken, index: number) {
      if (!isCurrent(token) || index !== token.index || appended.has(index))
        return false
      if (token.kind === 'scroll' && index !== lastIndex + 1) return false
      appended.add(index)
      if (token.kind === 'scroll') lastIndex = index
      return true
    },
    finish(token: RequestToken) {
      if (!isCurrent(token)) return false
      active.delete(token.id)
      if (token.kind === 'scroll') scrolling.delete(token.index as number)
      return active.size === 0
    },
  }
}

export const createChapterRequestDispatch = (
  session: ReturnType<typeof createChapterRequestSession>,
  token: RequestToken,
  index: number,
) => ({
  success(callback: () => void) {
    if (!session.isCurrent(token) || !session.claimAppend(token, index))
      return false
    callback()
    return true
  },
  error(callback: () => void) {
    if (!session.isCurrent(token) || !session.claimAppend(token, index))
      return false
    callback()
    return true
  },
  finish(callback: () => void) {
    if (!session.finish(token)) return false
    callback()
    return true
  },
})
