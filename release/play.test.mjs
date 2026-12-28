import assert from 'node:assert/strict'
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { closedTrack, notesFor, readRelease, send } from './play.mjs'

const all = ['ar', 'bn-BD', 'de-DE', 'en-US', 'fr-FR', 'hi-IN', 'id', 'tr-TR', 'ur']
const release = { version: '0.9.4', code: 904, notes: { 'en-US': 'Hello', ar: 'مرحبا', ur: 'سلام' } }

/** A stand-in for Google Play that remembers what it was asked. */
function play({ tracks, commit = { status: 200, body: {} }, versionCode = 904 } = {}) {
  const calls = []
  tracks ??= [{ track: 'production' }, { track: 'alpha', releases: [{ name: '12 (0.9.3)', versionCodes: ['12'], status: 'completed' }] }]
  const fetch = async (url, { method, body, headers }) => {
    const path = url.split('/edits')[1]
    calls.push({ method, path, url, headers, body: typeof body === 'string' ? JSON.parse(body) : body })
    let status = 200, answer = {}
    if (path === '') answer = { id: 'e1' }
    else if (method === 'GET' && path === '/e1/tracks') answer = { tracks }
    else if (path === '/e1/listings') answer = { listings: [{ language: 'en-GB' }, { language: 'ar' }] }
    else if (path.startsWith('/e1/bundles')) answer = { versionCode }
    else if (path.startsWith('/e1:commit')) ({ status, body: answer } = commit)
    else if (method === 'DELETE') return new Response(null, { status: 204 })
    return new Response(JSON.stringify(answer), { status })
  }
  const run = publish => send({ release, bundle: Buffer.from('aab'), publish, token: 't', fetch, say() {} })
  return { calls, run, did: start => calls.some(c => `${c.method} ${c.path}`.startsWith(start)) }
}

test('a check never commits and throws the draft away', async () => {
  const google = play()
  await google.run(false)
  assert(google.did('POST /e1:validate') && google.did('DELETE /e1') && !google.did('POST /e1:commit'))
})

test('a release goes to the closed test only, with notes, and never cancels a review', async () => {
  const google = play()
  await google.run(true)
  const puts = google.calls.filter(c => c.method === 'PUT')
  assert.deepEqual(puts.map(c => c.path), ['/e1/tracks/alpha'])
  assert.deepEqual(puts[0].body.releases, [{ name: '904 (0.9.4)', versionCodes: ['904'], status: 'completed',
    releaseNotes: [{ language: 'en-GB', text: 'Hello' }, { language: 'ar', text: 'مرحبا' }] }])
  assert(google.did('POST /e1:commit?changesInReviewBehavior=ERROR_IF_IN_REVIEW') && !google.did('DELETE'))
  assert(google.calls.find(c => c.path.startsWith('/e1/bundles')).url.includes('/upload/androidpublisher/'))
})

test('a running review stops the release in plain words', async () => {
  const google = play({ commit: { status: 400, body: { error: { details: [{ reason: 'CHANGES_ALREADY_IN_REVIEW' }] } } } })
  await assert.rejects(google.run(true), /still reviewing/)
  assert(google.did('DELETE /e1'))
})

test('a version that is already there is refused before uploading, but a check may go on', async () => {
  const tracks = [{ track: 'alpha', releases: [{ name: 'Version 0.9.4', versionCodes: ['13'] }] }]
  const google = play({ tracks })
  await assert.rejects(google.run(true), /already on Google Play/)
  assert(!google.did('POST /e1/bundles') && google.did('DELETE /e1'))
  await play({ tracks }).run(false)
})

test('0.9.40 on Google Play is not mistaken for 0.9.4, but its higher code stops the release', async () => {
  const google = play({ tracks: [{ track: 'alpha', releases: [{ name: '0.9.40', versionCodes: ['940'] }] }] })
  await assert.rejects(google.run(true), /version code 940/)
})

test('a bundle with another version code is refused', async () => {
  await assert.rejects(play({ versionCode: 12 }).run(true), /expected 904/)
})

test('only a closed test can be chosen', () => {
  const used = [{ versionCodes: ['1'] }]
  const tracks = ['production', 'beta', 'internal', 'wear:alpha', 'alpha', 'friends'].map(track => ({ track, releases: used }))
  assert.throws(() => closedTrack(tracks), /alpha, friends/)
  assert.equal(closedTrack(tracks, 'friends').track, 'friends')
  for (const name of ['production', 'beta', 'internal', 'wear:alpha']) assert.throws(() => closedTrack(tracks, name), /not a closed test/)
  assert.equal(closedTrack([{ track: 'alpha' }, { track: 'friends', releases: used }]).track, 'friends')
})

test('notes follow the languages of the store page', () => {
  assert.deepEqual(notesFor(release.notes, ['en-GB', 'ar']).unused, ['ur'])
  assert.throws(() => notesFor(release.notes, ['fr-FR']), /none of the languages/)
})

test('the newest folder is the version, and bad notes are refused', t => {
  const dir = mkdtempSync(join(tmpdir(), 'notes-'))
  t.after(() => rmSync(dir, { recursive: true }))
  const write = (version, language, text) => {
    mkdirSync(join(dir, version), { recursive: true })
    writeFileSync(join(dir, version, `${language}.txt`), text)
  }
  for (const version of ['0.9.9', '0.10.0']) for (const language of all) write(version, language, 'x\r\ny\n')
  const read = readRelease(dir)
  assert.deepEqual([read.version, read.code, read.notes.ar], ['0.10.0', 1000, 'x\ny'])
  write('0.10.0', 'ar', '🧭'.repeat(500)); readRelease(dir)
  write('0.10.0', 'ar', 'x'.repeat(501)); assert.throws(() => readRelease(dir), /501 characters/)
  rmSync(join(dir, '0.10.0', 'ar.txt')); assert.throws(() => readRelease(dir), /missing ar/)
})

test('the notes in this repository are fine', () => { readRelease() })
