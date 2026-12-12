/**
 * Pixel-exact vertical scroll stitcher (shared by the desktop capture flow; same algorithm as the
 * Android ScrollStitcher).
 *
 * 1. Each frame becomes a row signature: one entry per screen row (full vertical resolution) with
 *    the row split into BINS horizontal luminance bins, so the offset found is exact to the pixel.
 * 2. Fixed bands (title/address bars, sticky headers, taskbars, bottom tabs) are rows identical
 *    between frames; the header is printed once from the first frame, the footer once from the last.
 * 3. The scroll offset is the shift with the lowest texture-weighted difference over the whole
 *    overlapping content (coarse-to-fine). Overlaps made only of flat background are never trusted.
 * 4. The seam goes on the row inside the overlap where both frames are pixel-identical, away from the
 *    edges (shadows, scrollbars, floating buttons) instead of being glued at the frame border.
 * 5. Frames that cannot be aligned with confidence end the capture instead of producing repeated or
 *    missing pieces.
 */

export type RgbaFrame = {
  width: number
  height: number
  /** RGBA or BGRA 4-byte-per-pixel flat buffer */
  data: Uint8Array | Uint8ClampedArray
}

export type OverlapMatch = {
  /** Number of new scrolled rows introduced by `next` below `prev` */
  deltaY: number
  /** Texture-weighted mean channel difference of the chosen alignment (0 = identical) */
  diffScore: number
  /** True when `next` did not move (end of page) or could not be aligned with confidence */
  reachedEnd: boolean
  fixedTop: number
  fixedBottom: number
  /** False when the frames could not be aligned reliably */
  confident: boolean
}

export type FixedBands = { fixedTop: number; fixedBottom: number }

const BINS = 64
const MAX_CONFIDENT_SCORE = 12
const FIXED_ROW_THRESHOLD = 1.6

type Signature = { height: number; data: Float32Array; texture: Float32Array }

const sigCache = new WeakMap<object, Signature>()

function signature(frame: RgbaFrame): Signature {
  const cached = sigCache.get(frame.data)
  if (cached) return cached
  const { width: w, height: h, data: px } = frame
  const data = new Float32Array(h * BINS)
  const texture = new Float32Array(h)
  const x0 = Math.floor(w * 0.04)
  const x1 = Math.min(w, Math.max(x0 + BINS, Math.floor(w * 0.94)))
  const span = x1 - x0
  const step = w >= 720 ? 2 : 1
  for (let y = 0; y < h; y++) {
    const rowOff = y * w * 4
    const off = y * BINS
    for (let b = 0; b < BINS; b++) {
      const bs = x0 + Math.floor((b * span) / BINS)
      const be = Math.max(bs + 1, x0 + Math.floor(((b + 1) * span) / BINS))
      let s = 0
      let c = 0
      for (let x = bs; x < be; x += step) {
        const i = rowOff + x * 4
        s += ((px[i] ?? 0) * 77 + (px[i + 1] ?? 0) * 150 + (px[i + 2] ?? 0) * 29) >> 8
        c++
      }
      data[off + b] = c > 0 ? s / c : 0
    }
    let t = 0
    for (let b = 1; b < BINS; b++) t += Math.abs(data[off + b]! - data[off + b - 1]!)
    if (y > 0) {
      const prevOff = off - BINS
      for (let b = 0; b < BINS; b++) t += Math.abs(data[off + b]! - data[prevOff + b]!)
    }
    texture[y] = t / BINS
  }
  const sig = { height: h, data, texture }
  sigCache.set(frame.data, sig)
  return sig
}

function sigDist(a: Signature, rowA: number, b: Signature, rowB: number): number {
  const oa = rowA * BINS
  const ob = rowB * BINS
  let sum = 0
  for (let i = 0; i < BINS; i++) sum += Math.abs(a.data[oa + i]! - b.data[ob + i]!)
  return sum / BINS
}

function bandsOf(a: Signature, b: Signature): FixedBands {
  const h = Math.min(a.height, b.height)
  const maxTop = Math.floor(h * 0.4)
  const maxBottom = Math.floor(h * 0.3)
  let top = 0
  while (top < maxTop && sigDist(a, top, b, top) <= FIXED_ROW_THRESHOLD) top++
  let bottom = 0
  while (bottom < maxBottom && sigDist(a, h - 1 - bottom, b, h - 1 - bottom) <= FIXED_ROW_THRESHOLD) bottom++
  return { fixedTop: top, fixedBottom: bottom }
}

/** Detects sticky header / footer rows that stay unchanged between two frames. */
export function detectFixedBands(prev: RgbaFrame, next: RgbaFrame): FixedBands {
  return bandsOf(signature(prev), signature(next))
}

type DeltaResult = { delta: number; score: number; noMovement: boolean; confident: boolean }

function findDelta(prev: Signature, next: Signature, top: number, bottom: number, expectedDelta?: number): DeltaResult {
  const content = bottom - top
  if (content < 32) return { delta: 0, score: Infinity, noMovement: false, confident: false }

  const score = (d: number, rowStep: number): number => {
    let sum = 0
    let wsum = 0
    let textured = 0
    let sampled = 0
    const end = bottom - d
    for (let y = top; y < end; y += rowStep) {
      const tex = prev.texture[y + d]! + next.texture[y]!
      if (tex > 4) textured++
      sampled++
      const w = 1 + Math.min(tex, 48) * 0.5
      sum += sigDist(prev, y + d, next, y) * w
      wsum += w
    }
    if (wsum <= 0) return Infinity
    const minTextured = Math.max(2, Math.min(8, Math.floor(sampled / 20)))
    return sum / wsum + (textured < minTextured ? 40 : 0)
  }

  let informative = 0
  for (let y = top; y < bottom; y++) if (next.texture[y]! > 2) informative++
  const score0 = score(0, 2)
  if (score0 <= 1 || informative === 0) return { delta: 0, score: score0, noMovement: true, confident: true }

  const minOverlap = Math.max(40, Math.floor(content * 0.1))
  const maxD = content - minOverlap
  if (maxD < 2) return { delta: 0, score: score0, noMovement: false, confident: false }

  const coarse = new Float32Array(maxD + 2).fill(Infinity)
  const coarseStep = content > 900 ? 4 : 2
  for (let d = 1; d <= maxD; d++) coarse[d] = score(d, coarseStep)

  const minima: number[] = []
  for (let d = 1; d <= maxD; d++) {
    const c = coarse[d]!
    if ((d === 1 || c <= coarse[d - 1]!) && (d === maxD || c <= coarse[d + 1]!)) minima.push(d)
  }
  minima.sort((a, b) => coarse[a]! - coarse[b]!)

  const refined = new Map<number, number>()
  for (const m of minima.slice(0, 8)) {
    for (let d = Math.max(1, m - 3); d <= Math.min(maxD, m + 3); d++) {
      if (!refined.has(d)) refined.set(d, score(d, 1))
    }
  }
  if (refined.size === 0) return { delta: 0, score: score0, noMovement: false, confident: false }

  let bestD = 0
  let bestS = Infinity
  for (const [d, s] of refined) {
    if (s < bestS) {
      bestS = s
      bestD = d
    }
  }
  let chosenD = bestD
  let chosenS = bestS
  if (expectedDelta !== undefined) {
    const tolerance = Math.max(0.5, bestS * 0.2)
    let bestGap = Infinity
    for (const [d, s] of refined) {
      const isMin = s <= (refined.get(d - 1) ?? Infinity) && s <= (refined.get(d + 1) ?? Infinity)
      if (s <= bestS + tolerance && isMin && Math.abs(d - expectedDelta) < bestGap) {
        bestGap = Math.abs(d - expectedDelta)
        chosenD = d
        chosenS = s
      }
    }
  }
  return { delta: chosenD, score: chosenS, noMovement: false, confident: chosenS <= MAX_CONFIDENT_SCORE }
}

function exactRowDiff(a: RgbaFrame, rowA: number, b: RgbaFrame, rowB: number): number {
  const w = Math.min(a.width, b.width)
  const oa = rowA * a.width * 4
  const ob = rowB * b.width * 4
  let sum = 0
  for (let x = 0; x < w; x++) {
    const i = oa + x * 4
    const j = ob + x * 4
    sum +=
      Math.abs((a.data[i] ?? 0) - (b.data[j] ?? 0)) +
      Math.abs((a.data[i + 1] ?? 0) - (b.data[j + 1] ?? 0)) +
      Math.abs((a.data[i + 2] ?? 0) - (b.data[j + 2] ?? 0))
  }
  return sum / (w * 3)
}

function chooseSeam(
  prev: RgbaFrame,
  prevSig: Signature,
  next: RgbaFrame,
  nextSig: Signature,
  delta: number,
  lo: number,
  hi: number
): number {
  if (hi <= lo) return lo
  const len = hi - lo
  const centre = lo + len / 2
  const ranked: Array<[number, number]> = []
  for (let s = lo; s < hi; s++) {
    let d = 0
    let n = 0
    for (let k = -1; k <= 1; k++) {
      const r = s + k
      if (r >= lo && r < hi) {
        d += sigDist(prevSig, r + delta, nextSig, r)
        n++
      }
    }
    ranked.push([s, d / Math.max(1, n) + (Math.abs(s - centre) / len) * 0.8])
  }
  ranked.sort((a, b) => a[1] - b[1])
  let bestS = ranked[0]![0]
  let bestV = Infinity
  for (const [s] of ranked.slice(0, 12)) {
    let v = 0
    let n = 0
    for (let k = -1; k <= 1; k++) {
      const r = s + k
      if (r >= lo && r < hi) {
        v += exactRowDiff(prev, r + delta, next, r)
        n++
      }
    }
    const total = v / Math.max(1, n) + (Math.abs(s - centre) / len) * 0.5
    if (total < bestV) {
      bestV = total
      bestS = s
    }
  }
  return bestS
}

/**
 * Finds how many rows the content scrolled from `prev` to `next`.
 * `reachedEnd` is true at the end of the page and also when the alignment is not trustworthy,
 * so callers stop scrolling instead of stitching a wrong piece.
 */
export function findVerticalOverlap(prev: RgbaFrame, next: RgbaFrame, overrideFixed?: FixedBands): OverlapMatch {
  const a = signature(prev)
  const b = signature(next)
  const bands = overrideFixed ?? bandsOf(a, b)
  const h = Math.min(prev.height, next.height)
  const top = bands.fixedTop
  const bottom = Math.max(top + 32, h - bands.fixedBottom)
  const r = findDelta(a, b, top, bottom)
  return {
    deltaY: r.noMovement || !r.confident ? 0 : r.delta,
    diffScore: r.score,
    reachedEnd: r.noMovement || !r.confident,
    fixedTop: bands.fixedTop,
    fixedBottom: bands.fixedBottom,
    confident: r.confident
  }
}

type Slice = { frame: number; start: number; end: number }

/** Stitches consecutive scroll frames into one tall frame, pixel-exactly. */
export function stitchRgbaFrames(frames: RgbaFrame[], maxOutputHeight = 24000, expectedDelta?: number): RgbaFrame {
  if (frames.length === 0) throw new Error('At least one frame required')
  if (frames.length === 1) return frames[0]!

  const width = frames[0]!.width
  const height = frames[0]!.height
  const slices: Slice[] = []
  let fixedTop = -1
  let fixedBottom = -1
  let prevIndex = 0
  let prevStart = 0
  let emitted = 0

  for (let i = 1; i < frames.length; i++) {
    const prev = frames[prevIndex]!
    const next = frames[i]!
    if (next.width !== width || next.height !== height) break
    const ps = signature(prev)
    const ns = signature(next)
    const bands = bandsOf(ps, ns)
    fixedTop = fixedTop < 0 ? bands.fixedTop : Math.min(fixedTop, bands.fixedTop)
    fixedBottom = fixedBottom < 0 ? bands.fixedBottom : Math.min(fixedBottom, bands.fixedBottom)
    const top = fixedTop
    const bottom = Math.max(top + 32, height - fixedBottom)
    const r = findDelta(ps, ns, top, bottom, expectedDelta)
    if (r.noMovement || !r.confident) break
    const d = r.delta
    const lo = Math.max(top, prevStart - d + 1)
    const hi = bottom - d
    if (hi - lo < 1) break
    const overlap = hi - lo
    const cLo = lo + Math.floor(overlap * 0.2)
    const cHi = Math.max(cLo + 1, hi - Math.floor(overlap * 0.2))
    const seam = chooseSeam(prev, ps, next, ns, d, cLo, cHi)
    const finished: Slice = { frame: prevIndex, start: prevStart, end: seam + d }
    if (emitted + (finished.end - finished.start) + (height - seam) > maxOutputHeight) break
    slices.push(finished)
    emitted += finished.end - finished.start
    prevIndex = i
    prevStart = seam
  }
  slices.push({ frame: prevIndex, start: prevStart, end: height })

  const totalHeight = slices.reduce((acc, s) => acc + (s.end - s.start), 0)
  const rowBytes = width * 4
  const out = new Uint8Array(rowBytes * totalHeight)
  let dst = 0
  for (const s of slices) {
    const src = frames[s.frame]!.data
    const bytes = (s.end - s.start) * rowBytes
    out.set(src.subarray(s.start * rowBytes, s.start * rowBytes + bytes), dst)
    dst += bytes
  }
  return { width, height: totalHeight, data: out }
}
