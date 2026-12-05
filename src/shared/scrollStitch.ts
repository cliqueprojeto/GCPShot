export type RgbaFrame = {
  width: number
  height: number
  /** RGBA or BGRA 4-byte-per-pixel flat buffer */
  data: Uint8Array | Uint8ClampedArray
}

export type OverlapMatch = {
  /** Number of new scrolled rows introduced by `next` below `prev` */
  deltaY: number
  /** Mean absolute channel difference (0 = identical, 255 = opposite) */
  diffScore: number
  /** True when `next` shows essentially the same content as `prev` (end of page) */
  reachedEnd: boolean
  fixedTop: number
  fixedBottom: number
}

function rowMeanDiff(
  a: Uint8Array | Uint8ClampedArray,
  rowA: number,
  b: Uint8Array | Uint8ClampedArray,
  rowB: number,
  width: number,
  marginX: number,
  stepX: number
): number {
  const rowStride = width * 4
  const offA = rowA * rowStride
  const offB = rowB * rowStride
  const xStart = marginX
  const xEnd = Math.max(xStart + 1, width - marginX)
  let sum = 0
  let count = 0
  for (let x = xStart; x < xEnd; x += stepX) {
    const iA = offA + x * 4
    const iB = offB + x * 4
    sum +=
      Math.abs((a[iA] ?? 0) - (b[iB] ?? 0)) +
      Math.abs((a[iA + 1] ?? 0) - (b[iB + 1] ?? 0)) +
      Math.abs((a[iA + 2] ?? 0) - (b[iB + 2] ?? 0))
    count += 3
  }
  return count > 0 ? sum / count : 0
}

/**
 * Detects sticky header rows (e.g. Chrome URL/tab bar, fixed site navbar) and
 * sticky footer rows (e.g. OS taskbar, bottom navigation) that stay unchanged across scroll frames.
 */
export function detectFixedBands(prev: RgbaFrame, next: RgbaFrame): { fixedTop: number; fixedBottom: number } {
  const width = Math.min(prev.width, next.width)
  const height = Math.min(prev.height, next.height)
  const marginX = Math.floor(width * 0.06)
  const stepX = Math.max(1, Math.floor(width / 120))
  const maxTop = Math.floor(height * 0.36)
  const maxBottom = Math.floor(height * 0.24)
  const identicalThreshold = 2.8

  let fixedTop = 0
  for (let y = 0; y < maxTop; y++) {
    if (rowMeanDiff(prev.data, y, next.data, y, width, marginX, stepX) <= identicalThreshold) {
      fixedTop = y + 1
    } else {
      break
    }
  }

  let fixedBottom = 0
  for (let offset = 0; offset < maxBottom; offset++) {
    const y = height - 1 - offset
    if (rowMeanDiff(prev.data, y, next.data, y, width, marginX, stepX) <= identicalThreshold) {
      fixedBottom = offset + 1
    } else {
      break
    }
  }

  return { fixedTop, fixedBottom }
}

/**
 * Finds the exact vertical scroll offset (`deltaY`) between two consecutive frames
 * inside the scrollable viewport [fixedTop, height - fixedBottom).
 */
export function findVerticalOverlap(prev: RgbaFrame, next: RgbaFrame, overrideFixed?: { fixedTop: number; fixedBottom: number }): OverlapMatch {
  const width = Math.min(prev.width, next.width)
  const height = Math.min(prev.height, next.height)
  const { fixedTop, fixedBottom } = overrideFixed ?? detectFixedBands(prev, next)

  const contentTop = fixedTop
  const contentBottom = Math.max(contentTop + 20, height - fixedBottom)
  const contentHeight = contentBottom - contentTop

  const marginX = Math.floor(width * 0.08)
  const stepX = Math.max(1, Math.floor(width / 96))

  // Check if the entire scrollable area is unchanged (end of scroll reached)
  let unchangedSum = 0
  const checkStep = Math.max(1, Math.floor(contentHeight / 24))
  let checkCount = 0
  for (let y = contentTop; y < contentBottom; y += checkStep) {
    unchangedSum += rowMeanDiff(prev.data, y, next.data, y, width, marginX, stepX)
    checkCount++
  }
  const zeroShiftDiff = checkCount > 0 ? unchangedSum / checkCount : 0
  if (zeroShiftDiff < 2.2) {
    return { deltaY: 0, diffScore: zeroShiftDiff, reachedEnd: true, fixedTop, fixedBottom }
  }

  // Template strip near the bottom of `prev`'s scrollable content
  const stripHeight = Math.max(24, Math.min(72, Math.floor(contentHeight * 0.18)))
  const prevStripStart = Math.max(contentTop, contentBottom - stripHeight - Math.floor(contentHeight * 0.04))

  // Search where `prevStripStart..prevStripStart+stripHeight` appears in `next`
  // When scrolling down by `deltaY > 0`, content moves UP, so nextRow = prevRow - deltaY.
  const maxDelta = Math.max(8, contentHeight - stripHeight - 2)
  const minDelta = 4

  let bestDelta = 0
  let bestScore = Number.POSITIVE_INFINITY

  // Coarse pass (step 2px)
  const sampleRows = Math.min(18, stripHeight)
  const rowStep = Math.max(1, Math.floor(stripHeight / sampleRows))

  const evalDelta = (delta: number, coarse: boolean): number => {
    const nextStripStart = prevStripStart - delta
    if (nextStripStart < contentTop) return Number.POSITIVE_INFINITY
    const sStep = coarse ? rowStep : Math.max(1, Math.floor(stripHeight / 32))
    const xStep = coarse ? stepX : Math.max(1, Math.floor(stepX / 2))
    let total = 0
    let rows = 0
    for (let r = 0; r < stripHeight; r += sStep) {
      total += rowMeanDiff(prev.data, prevStripStart + r, next.data, nextStripStart + r, width, marginX, xStep)
      rows++
    }
    return rows > 0 ? total / rows : Number.POSITIVE_INFINITY
  }

  for (let d = minDelta; d <= maxDelta; d += 2) {
    const score = evalDelta(d, true)
    if (score < bestScore) {
      bestScore = score
      bestDelta = d
    }
  }

  // Fine pass around bestDelta (±3px at 1px precision)
  const fineStart = Math.max(minDelta, bestDelta - 3)
  const fineEnd = Math.min(maxDelta, bestDelta + 3)
  bestScore = Number.POSITIVE_INFINITY
  for (let d = fineStart; d <= fineEnd; d++) {
    const score = evalDelta(d, false)
    if (score < bestScore) {
      bestScore = score
      bestDelta = d
    }
  }

  // Fallback if no strong overlap was found (e.g. fast jump): advance cleanly by 70% of viewport
  if (!Number.isFinite(bestScore) || bestScore > 26) {
    return {
      deltaY: Math.max(16, Math.floor(contentHeight * 0.72)),
      diffScore: bestScore,
      reachedEnd: false,
      fixedTop,
      fixedBottom
    }
  }

  return {
    deltaY: bestDelta,
    diffScore: bestScore,
    reachedEnd: bestDelta <= 4,
    fixedTop,
    fixedBottom
  }
}

/**
 * Stitches an ordered array of vertical scroll frames into one seamless full-page RGBA image.
 * Preserves sticky headers once at the top and sticky footers once at the bottom.
 */
export function stitchRgbaFrames(frames: RgbaFrame[], maxOutputHeight = 24000): RgbaFrame {
  if (frames.length === 0) {
    throw new Error('At least one frame is required to stitch.')
  }
  if (frames.length === 1) {
    return frames[0]!
  }

  const width = frames[0]!.width
  const height = frames[0]!.height
  const rowBytes = width * 4

  // Detect common fixed top/bottom bands from first transition
  const baseBands = detectFixedBands(frames[0]!, frames[1]!)
  const fixedTop = baseBands.fixedTop
  const fixedBottom = baseBands.fixedBottom
  const contentBottom = Math.max(fixedTop + 20, height - fixedBottom)

  const slices: Array<{ frame: RgbaFrame; srcY: number; rows: number }> = [
    { frame: frames[0]!, srcY: 0, rows: contentBottom }
  ]
  let totalHeight = contentBottom

  for (let i = 1; i < frames.length; i++) {
    const prev = frames[i - 1]!
    const next = frames[i]!
    if (next.width !== width || next.height !== height) continue
    const match = findVerticalOverlap(prev, next, baseBands)
    if (match.reachedEnd || match.deltaY <= 4) {
      break
    }
    const available = Math.min(match.deltaY, contentBottom - fixedTop)
    const allowed = Math.min(available, Math.max(0, maxOutputHeight - totalHeight - fixedBottom))
    if (allowed <= 0) break
    const srcY = contentBottom - allowed
    slices.push({ frame: next, srcY, rows: allowed })
    totalHeight += allowed
  }

  // Append sticky footer once from the last frame
  if (fixedBottom > 0) {
    const last = frames[frames.length - 1]!
    slices.push({ frame: last, srcY: height - fixedBottom, rows: fixedBottom })
    totalHeight += fixedBottom
  }

  const out = new Uint8ClampedArray(width * totalHeight * 4)
  let dstRow = 0
  for (const slice of slices) {
    const srcStart = slice.srcY * rowBytes
    const copyLen = slice.rows * rowBytes
    out.set(slice.frame.data.subarray(srcStart, srcStart + copyLen), dstRow * rowBytes)
    dstRow += slice.rows
  }

  return { width, height: totalHeight, data: out }
}
