import assert from 'node:assert/strict'
import test from 'node:test'
import * as chapterRequests from '../src/views/chapterRequests.ts'
import { createChapterRequestSession } from '../src/views/chapterRequests.ts'

test('a later chapter jump rejects the earlier response even when it finishes last', () => {
  const session = createChapterRequestSession()
  session.startBook('book-a')
  const requestB = session.startJump('book-a')
  const requestC = session.startJump('book-a')

  assert.equal(session.isCurrent(requestC), true)
  assert.equal(session.isCurrent(requestB), false)
})

test('scroll requests append each chapter once and in catalog order', () => {
  const session = createChapterRequestSession()
  session.startBook('book-a')
  const activeJump = session.startJump('book-a')
  assert.equal(session.claimAppend(activeJump, 0), true)
  assert.equal(session.finish(activeJump), true)
  const firstScroll = session.startScroll('book-a', 1)

  assert.ok(firstScroll)
  assert.equal(session.startScroll('book-a', 1), undefined)
  assert.equal(session.claimAppend(firstScroll, 1), true)
  assert.equal(session.claimAppend(firstScroll, 1), false)
  assert.equal(session.startScroll('book-a', 2), undefined)
  assert.equal(session.finish(firstScroll), true)

  const nextScroll = session.startScroll('book-a', 2)
  assert.ok(nextScroll)
  assert.equal(session.isCurrent(activeJump), true)
  assert.equal(session.claimAppend(nextScroll, 2), true)
})

test('switching books rejects old directory, content, errors, and loading completion', () => {
  const session = createChapterRequestSession()
  const bookA = session.startBook('book-a')
  const oldContent = session.startJump('book-a')
  const bookB = session.startBook('book-b')
  const newContent = session.startJump('book-b')

  assert.equal(session.isCurrent(bookA), false)
  assert.equal(session.isCurrent(oldContent), false)
  assert.equal(session.finish(oldContent), false)
  assert.equal(session.isCurrent(bookB), true)
  assert.equal(session.isCurrent(newContent), true)
  assert.equal(session.finish(newContent), true)
})

test('unmounting invalidates a pending catalog request', () => {
  const session = createChapterRequestSession()
  const pendingCatalog = session.startBook('book-a')

  session.startBook('')

  assert.equal(session.isCurrent(pendingCatalog), false)
})

test('stale success, error, and finish callbacks leave chapter UI untouched', async () => {
  const session = createChapterRequestSession()
  session.startBook('book-a')
  const request = session.startJump('book-a', 0)
  const dispatch = chapterRequests.createChapterRequestDispatch(
    session,
    request,
    0,
  )
  const content = []
  const notifications = []
  let closed = 0
  let resolveRequest
  const pendingRequest = new Promise((resolve, reject) => {
    resolveRequest = resolve
  })
  const finish = pendingRequest
    .then(value => dispatch.success(() => content.push(value)))
    .catch(error => {
      const handled = dispatch.error(() => notifications.push(error.message))
      if (!handled && !session.isCurrent(request)) return
      throw error
    })
    .finally(() => dispatch.finish(() => closed++))

  session.startJump('book-a', 1)
  resolveRequest('old content')
  await finish

  assert.deepEqual(content, [])
  assert.deepEqual(notifications, [])
  assert.equal(closed, 0)

  const staleErrorSession = createChapterRequestSession()
  staleErrorSession.startBook('book-a')
  const staleErrorToken = staleErrorSession.startJump('book-a', 0)
  const staleErrorDispatch = chapterRequests.createChapterRequestDispatch(
    staleErrorSession,
    staleErrorToken,
    0,
  )
  let staleErrorReject
  let staleErrorClosed = 0
  const staleError = new Promise((resolve, reject) => {
    staleErrorReject = reject
  })
    .catch(error => {
      const handled = staleErrorDispatch.error(() =>
        notifications.push(error.message),
      )
      if (!handled && !staleErrorSession.isCurrent(staleErrorToken)) return
      throw error
    })
    .finally(() => staleErrorDispatch.finish(() => staleErrorClosed++))
  staleErrorSession.startBook('book-b')
  staleErrorReject(new Error('old failure'))
  await staleError

  assert.deepEqual(notifications, [])
  assert.equal(staleErrorClosed, 0)
})

test('current success and error callbacks run and close loading', async () => {
  const session = createChapterRequestSession()
  session.startBook('book-a')
  const request = session.startJump('book-a', 0)
  const dispatch = chapterRequests.createChapterRequestDispatch(
    session,
    request,
    0,
  )
  const content = []
  let closed = 0
  const successRequest = Promise.resolve('current content')
    .then(value => dispatch.success(() => content.push(value)))
    .finally(() => dispatch.finish(() => closed++))
  await successRequest

  assert.deepEqual(content, ['current content'])
  assert.equal(closed, 1)

  const errorToken = session.startJump('book-a', 1)
  const errorDispatch = chapterRequests.createChapterRequestDispatch(
    session,
    errorToken,
    1,
  )
  const errors = []
  await Promise.reject(new Error('current failure'))
    .catch(error => {
      errorDispatch.error(() => errors.push(error.message))
    })
    .finally(() => errorDispatch.finish(() => closed++))

  assert.deepEqual(errors, ['current failure'])
  assert.equal(closed, 2)
})
