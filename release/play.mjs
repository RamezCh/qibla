// Sends a signed app bundle and its release notes to the closed test on Google Play.
//   node release/play.mjs notes                  checks the notes, needs no sign-in
//   node release/play.mjs check   <file.aab>     tries everything on Google Play, then throws it away
//   node release/play.mjs release <file.aab>     sends it to the testers
import { appendFileSync, readdirSync, readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const APP = 'io.github.ramezch.qibla'
const API = 'https://androidpublisher.googleapis.com'
const LANGUAGES = ['ar', 'bn-BD', 'de-DE', 'en-US', 'fr-FR', 'hi-IN', 'id', 'tr-TR', 'ur']
const LIMIT = 500 // Google's limit for each language
const NOT_CLOSED = ['production', 'beta', 'internal', 'qa'] // public, open and internal

/** The newest folder in release-notes is the version. app/build.gradle.kts uses the same rule. */
export function readRelease(dir = fileURLToPath(new URL('../release-notes/', import.meta.url))) {
  const versions = readdirSync(dir).filter(name => /^\d+\.\d+\.\d+$/.test(name)).map(name => name.split('.').map(Number))
  if (!versions.length) throw new Error('release-notes has no version folder, such as 0.9.4.')
  const parts = versions.sort((a, b) => a[0] - b[0] || a[1] - b[1] || a[2] - b[2]).at(-1)
  const version = parts.join('.')
  if (parts[1] > 99 || parts[2] > 99) throw new Error(`${version}: the second and third numbers can go up to 99.`)
  const notes = {}
  for (const file of readdirSync(`${dir}/${version}`)) {
    const language = file.replace(/\.txt$/, '')
    if (!LANGUAGES.includes(language)) throw new Error(`release-notes/${version}/${file}: expected one of ${LANGUAGES.join(', ')}, ending in .txt.`)
    const text = readFileSync(`${dir}/${version}/${file}`, 'utf8').replaceAll('\r\n', '\n').trim()
    const length = [...text].length
    if (!length || length > LIMIT) throw new Error(`release-notes/${version}/${file} has ${length} characters. Allowed are 1 to ${LIMIT}.`)
    notes[language] = text
  }
  const missing = LANGUAGES.filter(language => !notes[language])
  if (missing.length) throw new Error(`release-notes/${version} is missing ${missing.join(', ')}.`)
  return { version, code: parts[0] * 10000 + parts[1] * 100 + parts[2], notes }
}

/** Finds the closed test, and never picks a public one. */
export function closedTrack(tracks, wanted) {
  const closed = tracks.filter(t => !NOT_CLOSED.includes(t.track) && !t.track.includes(':'))
  const names = closed.map(t => t.track).join(', ') || 'none'
  if (wanted) {
    const found = closed.find(t => t.track === wanted)
    if (!found) throw new Error(`"${wanted}" is not a closed test. Closed tests on Google Play: ${names}.`)
    return found
  }
  const used = closed.filter(t => t.releases?.length)
  if (used.length !== 1) throw new Error(`Can't tell which closed test to use. Set the GitHub variable PLAY_TRACK to one of: ${names}.`)
  return used[0]
}

/** Keeps the notes to the languages of the store page, so en-US notes also serve an en-GB page. */
export function notesFor(notes, listed) {
  const base = tag => tag.split('-')[0]
  const releaseNotes = listed.flatMap(language => {
    const key = notes[language] ? language : Object.keys(notes).find(k => base(k) === base(language))
    return key ? [{ language, text: notes[key] }] : []
  })
  if (!releaseNotes.length) throw new Error(`The store page has none of the languages of the notes. It has: ${listed.join(', ') || 'none'}.`)
  const unused = Object.keys(notes).filter(k => !listed.some(l => base(l) === base(k)))
  return { releaseNotes, unused }
}

export async function send({ release, bundle, publish, token, wanted, fetch = globalThis.fetch, say = console.log }) {
  const { version, code, notes } = release
  const call = async (method, path, body, upload = false) => {
    const response = await fetch(`${API}${upload ? '/upload' : ''}/androidpublisher/v3/applications/${APP}/edits${path}`, {
      method,
      headers: { authorization: `Bearer ${token}`, ...(body && { 'content-type': upload ? 'application/octet-stream' : 'application/json' }) },
      body: upload ? body : body && JSON.stringify(body),
      signal: AbortSignal.timeout(300_000),
    })
    const text = await response.text()
    if (response.ok) return text ? JSON.parse(text) : {}
    if (text.includes('CHANGES_ALREADY_IN_REVIEW')) throw new Error('Google is still reviewing an earlier change. Nothing was sent. Try again when that review is finished.')
    throw new Error(`Google Play answered ${response.status} to ${method} ${path || '/'}: ${text.slice(0, 1500)}`)
  }

  // Everything below happens in a draft that testers never see until it is committed.
  const { id } = await call('POST', '', {})
  let committed = false
  try {
    const { tracks = [] } = await call('GET', `/${id}/tracks`)
    const { track } = closedTrack(tracks, wanted)
    say(`Closed test: ${track}`)

    const all = tracks.flatMap(t => t.releases ?? [])
    const codes = all.flatMap(r => r.versionCodes ?? []).map(Number)
    const newest = Math.max(0, ...codes)
    const known = codes.includes(code) || all.some(r => r.name?.match(/\d+(\.\d+)+/g)?.includes(version))
    if (known || newest >= code) {
      const problem = known ? `${version} is already on Google Play. Add release notes for a new version first.` : `Google Play already has version code ${newest}, which is not lower than ${code}.`
      if (publish) throw new Error(problem)
      say(`Note: ${problem}`)
    }

    const { listings = [] } = await call('GET', `/${id}/listings`)
    const { releaseNotes, unused } = notesFor(notes, listings.map(l => l.language))
    say(`Release notes: ${releaseNotes.map(n => n.language).join(', ')}`)
    if (unused.length) say(`Left out, because the store page doesn't have these languages: ${unused.join(', ')}`)

    const uploaded = await call('POST', `/${id}/bundles?uploadType=media`, bundle, true)
    if (uploaded.versionCode !== code) throw new Error(`The bundle has version code ${uploaded.versionCode}, expected ${code}.`)
    await call('PUT', `/${id}/tracks/${encodeURIComponent(track)}`, {
      track,
      releases: [{ name: `${code} (${version})`, versionCodes: [String(code)], status: 'completed', releaseNotes }],
    })
    await call('POST', `/${id}:validate`)
    if (!publish) return say(`Google Play accepts ${version} (${code}). This was only a check, so nothing was sent.`)

    // Without this, Google would cancel a review that is still running and start again.
    await call('POST', `/${id}:commit?changesInReviewBehavior=ERROR_IF_IN_REVIEW`)
    committed = true
    say(`${version} (${code}) was sent to the closed test. Testers get it after Google's review.`)
  } finally {
    if (!committed) await call('DELETE', `/${id}`).catch(() => {}) // an abandoned draft also expires by itself
  }
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const say = line => {
    console.log(line)
    if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, `${line}\n\n`)
  }
  try {
    const [mode, file] = process.argv.slice(2)
    const release = readRelease()
    if (mode === 'notes') say(`Release notes for ${release.version} (${release.code}) are fine.`)
    else if (['check', 'release'].includes(mode) && file) {
      if (!process.env.PLAY_TOKEN) throw new Error('PLAY_TOKEN is missing.')
      await send({ release, bundle: readFileSync(file), publish: mode === 'release', token: process.env.PLAY_TOKEN, wanted: process.env.PLAY_TRACK, say })
    } else throw new Error('Use: notes, check <file.aab> or release <file.aab>')
  } catch (error) {
    say(`Stopped: ${error.message}`)
    process.exitCode = 1
  }
}
