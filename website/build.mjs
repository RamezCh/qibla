// Builds the website into website/_site. Needs only Node, no packages.
import fs from 'node:fs'
import path from 'node:path'

const here = import.meta.dirname
const out = path.join(here, '_site')
const { site, repo, email, playUrl } = JSON.parse(fs.readFileSync(path.join(here, 'settings.json'), 'utf8'))
const read = f => fs.readFileSync(path.join(here, f), 'utf8')
const escape = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

const english = JSON.parse(read('text/en.json'))
const others = fs.readdirSync(path.join(here, 'text')).filter(f => f.endsWith('.json') && f !== 'en.json').sort()
const languages = [english, ...others.map(f => {
  const text = JSON.parse(read('text/' + f))
  const missing = Object.keys(english).filter(k => !text[k])
  if (missing.length) throw Error(`text/${f} is missing: ${missing.join(', ')}`)
  return text
})]
const folder = l => l === english ? '' : l.code + '/'

function fill(template, values) {
  return template.replace(/{{(\w+)}}/g, (_, key) => {
    if (values[key] === undefined) throw Error(`Nothing to put in {{${key}}}`)
    return values[key]
  })
}

function footer(l, root) {
  const choices = languages.length < 2 ? '' :
    `<ul aria-label="${escape(l.languageLabel)}">${languages.map(o => `<li><a href="${root}${folder(o) || './'}" lang="${o.code}"${o === l ? ' aria-current="page"' : ''}>${escape(o.name)}</a></li>`).join('')}</ul>`
  return `<footer><div class="wrap"><p>${escape(l.footer)}</p>${choices}<ul><li><a href="${root}privacy/">${escape(l.navPrivacy)}</a></li><li><a href="${repo}">${escape(l.source)}</a></li><li><a href="mailto:${email}">${escape(l.contact)}</a></li></ul></div></footer>`
}

function write(file, html) {
  const target = path.join(out, file)
  fs.mkdirSync(path.dirname(target), { recursive: true })
  fs.writeFileSync(target, html)
}

fs.rmSync(out, { recursive: true, force: true })
fs.cpSync(path.join(here, 'assets'), path.join(out, 'assets'), { recursive: true })

const alternates = languages.length < 2 ? '' :
  languages.map(l => `<link rel="alternate" hreflang="${l.code}" href="${site}${folder(l)}">`).join('\n')
for (const l of languages) {
  const root = l === english ? '' : '../'
  const text = Object.fromEntries(Object.entries(l).map(([k, v]) => [k, escape(v)]))
  write(folder(l) + 'index.html', fill(read('template.html'), {
    ...text, root, site, alternates, home: './', url: site + folder(l), footerHtml: footer(l, root),
    store: playUrl ? `<a class="button main" href="${escape(playUrl)}">${text.play}</a>` : '',
    watchStyle: playUrl ? 'quiet' : 'main',
    status: playUrl ? '' : `<p class="status">${text.soon}</p>`,
  }))
}

// The privacy policy is made from PRIVACY.md, so there is only one text to keep up to date.
const inline = s => escape(s)
  .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
  .replace(/`(.+?)`/g, '<code>$1</code>')
  .replace(/\[(.+?)\]\((https:.+?)\)/g, '<a href="$2">$1</a>')
  .replace(email, `<a href="mailto:${email}">${email}</a>`)
const policy = fs.readFileSync(path.join(here, '..', 'PRIVACY.md'), 'utf8').trim().split(/\r?\n\s*\r?\n/)
  .map(p => p.startsWith('# ') ? `<h1>${inline(p.slice(2))}</h1>` : `<p>${inline(p)}</p>`).join('\n')
write('privacy/index.html', `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Privacy policy for Qibla</title>
<link rel="canonical" href="${site}privacy/">
<link rel="icon" href="../assets/icon.svg" type="image/svg+xml">
<link rel="stylesheet" href="../assets/style.css">
</head>
<body>
<header class="wrap top"><a class="brand" href="../"><img src="../assets/icon.svg" width="36" height="36" alt="">Qibla</a></header>
<main class="wrap policy">
${policy}
</main>
${footer(english, '../')}
</body>
</html>
`)
console.log(`Built ${languages.length} language(s) and the privacy policy into ${out}`)
