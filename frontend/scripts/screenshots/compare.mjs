/**
 * Compares a new screenshot with the PNG already on disk, so the script rewrites an image only when it
 * really looks different. Re-encoding the same picture gives different bytes, so the bytes can't be
 * compared; the pixels can.
 */
import { readFile } from 'node:fs/promises'
import pixelmatch from 'pixelmatch'
import { PNG } from 'pngjs'

// pixelmatch's per-pixel colour tolerance (0–1) and anti-aliasing detection absorb rendering noise.
const THRESHOLD = 0.1
// A few stray pixels still don't count as a change: well under one changed character of text.
const MAX_NOISE_PIXELS = 10

/**
 * Returns { status: 'new' } when there's no image yet, { status: 'resized', from, to } when the size
 * changed, or { status: 'changed' | 'unchanged', diffPixels, ratio }.
 */
export async function compareWithFile(file, buffer) {
  let old
  try {
    old = await readFile(file)
  } catch (e) {
    if (e.code === 'ENOENT') return { status: 'new' }
    throw e
  }
  const before = PNG.sync.read(old)
  const after = PNG.sync.read(buffer)
  if (before.width !== after.width || before.height !== after.height) {
    return { status: 'resized', from: `${before.width}×${before.height}`, to: `${after.width}×${after.height}` }
  }
  const diffPixels = pixelmatch(before.data, after.data, null, after.width, after.height, { threshold: THRESHOLD })
  const ratio = diffPixels / (after.width * after.height)
  return { status: diffPixels > MAX_NOISE_PIXELS ? 'changed' : 'unchanged', diffPixels, ratio }
}

/** "0.42%", with more decimals for very small changes so they don't read as 0%. */
export function percent(ratio) {
  const p = ratio * 100
  return `${p >= 1 ? p.toFixed(1) : p >= 0.01 ? p.toFixed(2) : p.toPrecision(1)}%`
}
