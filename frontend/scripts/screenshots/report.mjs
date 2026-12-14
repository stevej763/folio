/**
 * Writes docs/design/screens/index.html: every current screenshot, grouped by page, with what differs
 * from the base branch (and its before image) and what the last run found. Open it in a browser
 * straight from the checkout; it needs no server. Gitignored, like before-after.md.
 */
import { writeFile } from 'node:fs/promises'

const FONTS = '../../../frontend/src/assets/fonts'
const THEMES = ['light', 'dark']

const esc = (s) =>
  String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c])

function lastRunLabel(result) {
  if (!result) return null
  if (result.status === 'new') return 'new'
  if (result.status === 'resized') return `resized ${result.from} → ${result.to}`
  if (result.status === 'changed') return `changed (${result.percent})`
  return 'unchanged'
}

function card({ page, size, theme, file, exists, vsBase, before, lastRun }) {
  const label = `${size} · ${theme}`
  const badges = [
    vsBase === 'changed' ? '<span class="badge changed" title="Differs from the base branch">changed</span>' : '',
    vsBase === 'new' ? '<span class="badge new">new</span>' : '',
    lastRun
      ? `<span class="badge run" title="What the last run of the script found">run: ${esc(lastRunLabel(lastRun))}</span>`
      : '',
  ].join('')
  const toggle = before
    ? `<div class="seg" role="group" aria-label="Version">
         <button type="button" aria-pressed="true" data-src="${esc(file)}">After</button>
         <button type="button" aria-pressed="false" data-src="${esc(before)}">Before</button>
       </div>`
    : ''
  const body = exists
    ? `<a class="shot" href="${esc(file)}" target="_blank"><img src="${esc(file)}" alt="${esc(`${page} ${label}`)}" loading="lazy"></a>`
    : '<p class="missing">Not generated yet</p>'
  return `<figure class="card ${size}" data-size="${size}" data-theme="${theme}" data-diff="${vsBase ? 'yes' : 'no'}">
    <figcaption><div class="cap-top"><span class="label">${esc(label)}</span>${badges}</div><div class="cap-tools">${toggle}</div></figcaption>
    ${body}
  </figure>`
}

/**
 * `pages` and `sizes` are the script's definitions; `diffs` maps file name -> 'changed' | 'new' for
 * images that differ from `base`; `befores` maps file name -> the before image's path relative to the
 * report; `lastRun` maps file name -> this run's comparison result (with `percent` for changes).
 */
export async function writeReport(file, { pages, sizes, base, branch, diffs, befores, lastRun, existing }) {
  const cards = pages.map((p) => {
    const shots = sizes.flatMap((size) =>
      THEMES.map((theme) => {
        const name = `${p.name}-${size}-${theme}.png`
        return card({
          page: p.name,
          size,
          theme,
          file: name,
          exists: existing.has(name),
          vsBase: diffs.get(name),
          before: befores.get(name),
          lastRun: lastRun.get(name),
        })
      }),
    )
    const differs = sizes.some((s) => THEMES.some((t) => diffs.has(`${p.name}-${s}-${t}.png`)))
    return `<section class="page" data-has-diff="${differs ? 'yes' : 'no'}">
      <h2>${esc(p.name)} <span class="path">${esc(p.path)}${p.auth ? ` · ${esc(p.auth)}` : ''}</span>
        <span class="source">${esc(p.source)}</span></h2>
      <div class="grid">${shots.join('\n')}</div>
    </section>`
  })

  const total = pages.length * sizes.length * THEMES.length
  const ran = [...lastRun.values()]
  const runChanged = ran.filter((r) => r.status !== 'unchanged').length
  const generated = new Date().toLocaleString('en-GB', {
    timeZone: 'Europe/London',
    dateStyle: 'medium',
    timeStyle: 'short',
  })

  const html = `<!DOCTYPE html>
<html lang="en-GB">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Folio screenshots</title>
<style>
  @font-face { font-family: 'IBM Plex Sans'; font-weight: 400; src: url('${FONTS}/ibm-plex-sans-latin-400-normal.woff2') format('woff2'); }
  @font-face { font-family: 'IBM Plex Sans'; font-weight: 600; src: url('${FONTS}/ibm-plex-sans-latin-600-normal.woff2') format('woff2'); }
  @font-face { font-family: 'IBM Plex Mono'; font-weight: 400; src: url('${FONTS}/ibm-plex-mono-latin-400-normal.woff2') format('woff2'); }
  @font-face { font-family: 'IBM Plex Mono'; font-weight: 600; src: url('${FONTS}/ibm-plex-mono-latin-600-normal.woff2') format('woff2'); }
  :root {
    color-scheme: light dark;
    --bg: #eef0f2; --surface: #fff; --surface-2: #f3f4f6; --border: #d3d8de; --border-strong: #aab2bc;
    --text: #0f1216; --muted: #525c69; --accent: #9a5800; --accent-text: #fff;
    --warn-text: #6e4600; --warn-bg: #fff4dc; --warn-border: #e8c77a; --up: #08713b;
    --bar: #0f1216; --bar-text: #d9dee5;
    --sans: 'IBM Plex Sans', system-ui, sans-serif; --mono: 'IBM Plex Mono', ui-monospace, Menlo, monospace;
  }
  @media (prefers-color-scheme: dark) {
    :root {
      --bg: #090b0e; --surface: #10141a; --surface-2: #161b22; --border: #232a33; --border-strong: #38414d;
      --text: #d9dee5; --muted: #8f9aa8; --accent: #f5a524; --accent-text: #090b0e;
      --warn-text: #f3cf7a; --warn-bg: #2a2110; --warn-border: #5a4718; --up: #45d483; --bar: #000;
    }
  }
  * { box-sizing: border-box; }
  body { margin: 0; background: var(--bg); color: var(--text); font: 13px/1.4 var(--sans); }
  header { position: sticky; top: 0; z-index: 2; background: var(--bar); color: var(--bar-text); }
  .bar { display: flex; align-items: center; gap: 16px; padding: 0 16px; height: 48px; }
  .brand { font: 600 15px var(--mono); letter-spacing: 0.12em; }
  .brand b { color: var(--accent); font-weight: 600; }
  .meta { margin-left: auto; font: 12px var(--mono); color: #8f9aa8; display: flex; gap: 16px; flex-wrap: wrap; }
  .meta strong { color: var(--bar-text); font-weight: 400; }
  .tools { display: flex; align-items: center; gap: 16px; flex-wrap: wrap; padding: 8px 16px;
    background: var(--surface); color: var(--text); border-bottom: 1px solid var(--border); }
  .tools .group { display: flex; align-items: center; gap: 8px; }
  .caps { font: 500 11px var(--mono); letter-spacing: 0.06em; text-transform: uppercase; color: var(--muted); }
  .seg { display: inline-flex; border: 1px solid var(--border-strong); border-radius: 2px; }
  .seg button { font: 12px var(--sans); padding: 3px 10px; border: 0; background: var(--surface); color: var(--text); cursor: pointer; }
  .seg button + button { border-left: 1px solid var(--border-strong); }
  .seg button[aria-pressed='true'] { background: var(--accent); color: var(--accent-text); }
  .seg button:focus-visible, input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
  .summary { display: flex; gap: 8px; flex-wrap: wrap; margin-left: auto; }
  main { max-width: 1680px; margin: 0 auto; padding: 16px; }
  .page { background: var(--surface); border: 1px solid var(--border); border-radius: 2px; margin-bottom: 16px; }
  .page h2 { margin: 0; padding: 8px 12px; border-bottom: 1px solid var(--border); background: var(--surface-2);
    font: 600 12px var(--mono); letter-spacing: 0.06em; text-transform: uppercase; display: flex; gap: 12px; align-items: baseline; }
  .page h2 .path { font-weight: 400; text-transform: none; letter-spacing: 0; color: var(--muted); }
  .page h2 .source { margin-left: auto; font-weight: 400; text-transform: none; letter-spacing: 0; color: var(--muted); }
  .grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 12px; padding: 12px; align-items: start; }
  .card { margin: 0; grid-column: span 1; min-width: 0; }
  .card.desktop { grid-column: span 2; }
  figcaption { margin-bottom: 6px; }
  .cap-top { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; min-height: 22px; }
  .cap-tools { display: flex; justify-content: flex-end; min-height: 26px; margin-top: 4px; }
  .label { font: 500 11px var(--mono); letter-spacing: 0.06em; text-transform: uppercase; color: var(--muted); }
  .badge { font: 11px var(--mono); padding: 1px 6px; border-radius: 2px; border: 1px solid var(--border-strong); color: var(--muted); white-space: nowrap; }
  .badge.changed { color: var(--warn-text); background: var(--warn-bg); border-color: var(--warn-border); }
  .badge.new { color: var(--up); border-color: currentColor; }
  .shot { display: block; border: 1px solid var(--border); background: var(--surface-2); }
  .card.phone .shot { max-height: 70vh; overflow-y: auto; }
  .card[data-diff='yes'] .shot { border-color: var(--warn-border); box-shadow: 0 0 0 1px var(--warn-border); }
  .shot img { display: block; width: 100%; height: auto; }
  .missing { margin: 0; padding: 32px 12px; text-align: center; color: var(--muted); border: 1px dashed var(--border-strong); }
  body[data-only-diff='yes'] .card[data-diff='no'], body[data-only-diff='yes'] .page[data-has-diff='no'] { display: none; }
  body[data-size='desktop'] .card.phone, body[data-size='phone'] .card.desktop,
  body[data-theme='light'] .card[data-theme='dark'], body[data-theme='dark'] .card[data-theme='light'] { display: none; }
  body[data-size='phone'] .card.phone { grid-column: span 2; }
  body[data-size='desktop'] .card.desktop { grid-column: span 3; }
  @media (max-width: 900px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } .card.desktop { grid-column: span 2; } }
</style>
</head>
<body data-size="all" data-theme="all" data-only-diff="no">
<header>
  <div class="bar">
    <span class="brand">FOLIO <b>·</b> SCREENSHOTS</span>
    <span class="meta">
      <span>branch <strong>${esc(branch)}</strong></span>
      <span>base <strong>${esc(base)}</strong></span>
      <span>generated <strong>${esc(generated)}</strong></span>
    </span>
  </div>
  <div class="tools">
    <div class="group"><span class="caps">Size</span>
      <div class="seg" data-filter="size"><button type="button" aria-pressed="true" data-value="all">All</button><button type="button" aria-pressed="false" data-value="desktop">Desktop 1440</button><button type="button" aria-pressed="false" data-value="phone">Phone 375</button></div>
    </div>
    <div class="group"><span class="caps">Theme</span>
      <div class="seg" data-filter="theme"><button type="button" aria-pressed="true" data-value="all">Both</button><button type="button" aria-pressed="false" data-value="light">Light</button><button type="button" aria-pressed="false" data-value="dark">Dark</button></div>
    </div>
    <label class="group"><input type="checkbox" id="only-diff"${diffs.size ? '' : ' disabled'}> Only what differs from ${esc(base)}</label>
    <div class="summary">
      <span class="badge">${existing.size} of ${total} images</span>
      <span class="badge${diffs.size ? ' changed' : ''}">${diffs.size} differ from ${esc(base)}</span>
      ${ran.length ? `<span class="badge run">last run: ${ran.length} shot, ${runChanged} rewritten</span>` : ''}
    </div>
  </div>
</header>
<main>
${cards.join('\n')}
</main>
<script>
  for (const seg of document.querySelectorAll('[data-filter]')) {
    seg.addEventListener('click', (e) => {
      const b = e.target.closest('button'); if (!b) return
      for (const x of seg.querySelectorAll('button')) x.setAttribute('aria-pressed', String(x === b))
      document.body.dataset[seg.dataset.filter] = b.dataset.value
    })
  }
  document.getElementById('only-diff').addEventListener('change', (e) => {
    document.body.dataset.onlyDiff = e.target.checked ? 'yes' : 'no'
  })
  // Before/After on images that differ from the base branch.
  for (const seg of document.querySelectorAll('.card .seg')) {
    seg.addEventListener('click', (e) => {
      const b = e.target.closest('button'); if (!b) return
      for (const x of seg.querySelectorAll('button')) x.setAttribute('aria-pressed', String(x === b))
      const card = seg.closest('.card')
      card.querySelector('img').src = b.dataset.src
      card.querySelector('.shot').href = b.dataset.src
    })
  }
</script>
</body>
</html>
`
  await writeFile(file, html)
}
