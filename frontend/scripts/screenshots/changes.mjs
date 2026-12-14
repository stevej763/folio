/**
 * Git helpers for the screenshot script: which screenshot pages the branch's changes touch (--changed),
 * and the before/after table of changed images for the PR description.
 */
import { execFileSync } from 'node:child_process'
import { existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { join, posix, relative } from 'node:path'

function git(args, cwd) {
  return execFileSync('git', args, { cwd, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] })
}

const lines = (text) => text.split('\n').filter(Boolean)

function repoRoot(dir) {
  return git(['rev-parse', '--show-toplevel'], dir).trim()
}

/** The commit this branch left `base` (e.g. origin/main) at: the "before" for the screenshots. */
function baseCommit(root, base) {
  try {
    return git(['merge-base', base, 'HEAD'], root).trim()
  } catch {
    throw new Error(`Can't find ${base}.${base.startsWith('origin/') ? ' Run git fetch origin first.' : ''}`)
  }
}

/**
 * Files changed on this branch since `base`, plus uncommitted and untracked ones, as paths relative
 * to `frontendDir`. Files outside it (backend, docs) are left out.
 */
export function changedFrontendFiles(frontendDir, base) {
  const root = repoRoot(frontendDir)
  const all = [
    ...lines(git(['diff', '--name-only', baseCommit(root, base), 'HEAD'], root)),
    ...lines(git(['diff', '--name-only', 'HEAD'], root)),
    ...lines(git(['ls-files', '--others', '--exclude-standard'], root)),
  ]
  const prefix = `${relative(root, frontendDir)}/`
  return [...new Set(all.filter((f) => f.startsWith(prefix)).map((f) => f.slice(prefix.length)))].sort()
}

// ---- Which pages a file shows up on, from the imports under src/ ----

const IMPORT = /(?:\bfrom|\bimport)\s*\(?\s*['"](\.{1,2}\/[^'"]+)['"]/g
const EXTENSIONS = ['', '.ts', '.tsx', '/index.ts', '/index.tsx']

function sourceFiles(frontendDir, dir = 'src') {
  return readdirSync(join(frontendDir, dir), { withFileTypes: true }).flatMap((entry) => {
    const path = posix.join(dir, entry.name)
    if (entry.isDirectory()) return sourceFiles(frontendDir, path)
    return /\.tsx?$/.test(entry.name) && !/\.test\.tsx?$/.test(entry.name) ? [path] : []
  })
}

/** src file -> the src files it imports (relative imports only). */
function importGraph(frontendDir) {
  const graph = new Map()
  for (const file of sourceFiles(frontendDir)) {
    const text = readFileSync(join(frontendDir, file), 'utf8')
    const deps = []
    for (const [, spec] of text.matchAll(IMPORT)) {
      const base = posix.normalize(posix.join(posix.dirname(file), spec))
      const hit = EXTENSIONS.map((ext) => base + ext).find((p) => existsSync(join(frontendDir, p)) && /\.tsx?$/.test(p))
      if (hit) deps.push(hit)
    }
    graph.set(file, deps)
  }
  return graph
}

/** Every file reachable from `start`, without following imports into the files in `stopAt`. */
function reachable(graph, start, stopAt) {
  const seen = new Set([start])
  const queue = [start]
  while (queue.length) {
    for (const dep of graph.get(queue.shift()) ?? []) {
      if (seen.has(dep) || stopAt.has(dep)) continue
      seen.add(dep)
      queue.push(dep)
    }
  }
  return seen
}

/**
 * Works out which pages to shoot for the changed files. `pages` are the script's page definitions
 * (each with a `source` file), `allPages` the rules for files that change every page, and `shell` the
 * component around every page; files it imports also change every page.
 *
 * Returns { all, byPage, ignored }: `all` and each byPage entry list [file, reason] pairs.
 */
export function pagesForFiles(files, { frontendDir, pages, allPages, shell }) {
  const graph = importGraph(frontendDir)
  const sources = new Set(pages.map((p) => p.source))
  const shellFiles = reachable(graph, shell, sources)
  const pageFiles = pages.map((p) => [p, reachable(graph, p.source, new Set())])

  const all = []
  const byPage = new Map()
  const ignored = []
  for (const file of files) {
    const rule = allPages.find((r) => r.match.test(file))
    if (rule) {
      all.push([file, rule.why])
      continue
    }
    if (shellFiles.has(file)) {
      all.push([file, `used by the app shell (${shell})`])
      continue
    }
    const hits = pageFiles.filter(([, reach]) => reach.has(file)).map(([p]) => p)
    if (!hits.length) {
      ignored.push(file)
      continue
    }
    for (const p of hits) {
      const why = file === p.source ? 'the page itself' : `used by ${posix.basename(p.source)}`
      byPage.set(p.name, [...(byPage.get(p.name) ?? []), [file, why]])
    }
  }
  return { all, byPage, ignored }
}

// ---- Before/after table for the PR description ----

/** The current branch, or the commit when HEAD is detached. */
export function currentBranch(dir) {
  const abbrev = git(['rev-parse', '--abbrev-ref', 'HEAD'], dir).trim()
  return abbrev === 'HEAD' ? git(['rev-parse', 'HEAD'], dir).trim() : abbrev
}

/**
 * Copies the base version of each changed (not new) image into `destDir`, emptied first, so the
 * report can show before and after side by side without a network. Returns file name -> path.
 */
export function extractBefores(screensDir, images, base, destDir) {
  const root = repoRoot(screensDir)
  const commit = baseCommit(root, base)
  rmSync(destDir, { recursive: true, force: true })
  const paths = new Map()
  for (const { file, path, isNew } of images) {
    if (isNew) continue
    mkdirSync(destDir, { recursive: true })
    const png = execFileSync('git', ['show', `${commit}:${path}`], { cwd: root, maxBuffer: 64 * 1024 * 1024 })
    writeFileSync(join(destDir, file), png)
    paths.set(file, join(destDir, file))
  }
  return paths
}

function githubRepo(root) {
  const url = git(['remote', 'get-url', 'origin'], root).trim()
  const match = url.match(/github\.com[:/]([^/]+\/[^/]+?)(?:\.git)?$/)
  if (!match) throw new Error(`origin isn't a GitHub repository: ${url}`)
  return match[1]
}

/**
 * The PNGs in `screensDir` that differ from `base` (committed on this branch or not), as
 * [{ file, path, isNew }], in name order.
 */
export function imagesChangedFrom(screensDir, base) {
  const root = repoRoot(screensDir)
  const dir = relative(root, screensDir)
  const commit = baseCommit(root, base)
  const changed = lines(git(['diff', '--name-only', '--diff-filter=AM', commit, '--', `${dir}/*.png`], root))
  const untracked = lines(git(['ls-files', '--others', '--exclude-standard', '--', `${dir}/*.png`], root))
  const existed = new Set(lines(git(['ls-tree', '--name-only', commit, '--', `${dir}/`], root)))
  return [...new Set([...changed, ...untracked])]
    .sort()
    .map((path) => ({ file: posix.basename(path), path, isNew: !existed.has(path) }))
}

/**
 * Markdown for the PR description: one row per changed image, with the before image from `base`
 * (pinned to the commit the branch started from) and the after image from this branch.
 */
export function beforeAfterTable(screensDir, images, base) {
  const root = repoRoot(screensDir)
  const repo = githubRepo(root)
  const commit = baseCommit(root, base)
  const branch = currentBranch(root)
  const raw = (ref, path) => `https://raw.githubusercontent.com/${repo}/${ref}/${path}`
  const img = (url, file) => `<img src="${url}" width="${file.includes('-phone-') ? 180 : 400}">`
  const rows = images.map(({ file, path, isNew }) => {
    const before = isNew ? 'new' : img(raw(commit, path), file)
    return `| \`${file.replace(/\.png$/, '')}\` | ${before} | ${img(raw(branch, path), file)} |`
  })
  return [
    `<!-- Screenshots that differ from ${base}. The After column shows the images pushed to ${branch}. -->`,
    '| Screen | Before | After |',
    '| --- | --- | --- |',
    ...rows,
    '',
  ].join('\n')
}
