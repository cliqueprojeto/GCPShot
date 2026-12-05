import { filterPresetToCanvasFilter, type ImageFilterPreset } from './studioCollage'

export type FrameBackgroundId = 'none' | 'aurora' | 'sunset' | 'ocean' | 'emerald' | 'midnight' | 'paper' | 'solid'

export type PhotoAdjustments = {
  brightness: number
  exposure: number
  contrast: number
  saturation: number
  highlights: number
  shadows: number
  warmth: number
  tint: number
  vignette: number
  rotation: number
  flipHorizontal: boolean
  flipVertical: boolean
  filterPreset: ImageFilterPreset
  frameBg: FrameBackgroundId
  frameSolidColor: string
  framePadding: number
  frameRadius: number
  frameShadow: number
  frameWindowBar: boolean
}

export const originalPhoto: PhotoAdjustments = {
  brightness: 0,
  exposure: 0,
  contrast: 0,
  saturation: 0,
  highlights: 0,
  shadows: 0,
  warmth: 0,
  tint: 0,
  vignette: 0,
  rotation: 0,
  flipHorizontal: false,
  flipVertical: false,
  filterPreset: 'none',
  frameBg: 'none',
  frameSolidColor: '#1b1e2e',
  framePadding: 0,
  frameRadius: 0,
  frameShadow: 0,
  frameWindowBar: false
}

export const FRAME_BACKGROUNDS: ReadonlyArray<{ id: FrameBackgroundId; label: string; css: string; stops?: [string, string, string] }> = [
  { id: 'none', label: 'Sem fundo', css: 'transparent' },
  { id: 'aurora', label: 'Aurora', css: 'linear-gradient(135deg, #2d1b69 0%, #6d4aff 52%, #d94cff 100%)', stops: ['#2d1b69', '#6d4aff', '#d94cff'] },
  { id: 'sunset', label: 'Sunset', css: 'linear-gradient(135deg, #f97316 0%, #ec4899 52%, #6366f1 100%)', stops: ['#f97316', '#ec4899', '#6366f1'] },
  { id: 'ocean', label: 'Oceano', css: 'linear-gradient(135deg, #0f172a 0%, #1d4ed8 55%, #06b6d4 100%)', stops: ['#0f172a', '#1d4ed8', '#06b6d4'] },
  { id: 'emerald', label: 'Esmeralda', css: 'linear-gradient(135deg, #064e3b 0%, #059669 55%, #34d399 100%)', stops: ['#064e3b', '#059669', '#34d399'] },
  { id: 'midnight', label: 'Obsidian', css: 'linear-gradient(135deg, #090a10 0%, #1d1f33 55%, #312e81 100%)', stops: ['#090a10', '#1d1f33', '#312e81'] },
  { id: 'paper', label: 'Alabaster', css: 'linear-gradient(135deg, #f8fafc 0%, #eef2ff 52%, #e2e8f0 100%)', stops: ['#f8fafc', '#eef2ff', '#e2e8f0'] },
  { id: 'solid', label: 'Cor sólida', css: '#1b1e2e' }
]

export async function loadPhoto(url: string): Promise<HTMLImageElement> {
  const image = new Image()
  image.src = url
  await image.decode()
  return image
}

export function photoCanvas(width: number, height: number): HTMLCanvasElement {
  const canvas = document.createElement('canvas')
  canvas.width = Math.max(1, Math.round(width))
  canvas.height = Math.max(1, Math.round(height))
  return canvas
}

export function computeOutputDimensions(naturalWidth: number, naturalHeight: number, values: PhotoAdjustments): { width: number; height: number } {
  const angle = (values.rotation * Math.PI) / 180
  const baseW = Math.round(Math.abs(naturalWidth * Math.cos(angle)) + Math.abs(naturalHeight * Math.sin(angle)))
  const baseH = Math.round(Math.abs(naturalHeight * Math.cos(angle)) + Math.abs(naturalWidth * Math.sin(angle)))
  const hasFrame = values.frameBg !== 'none' || values.framePadding > 0 || values.frameWindowBar
  if (!hasFrame) {
    return { width: Math.max(1, baseW), height: Math.max(1, baseH) }
  }
  const pad = Math.max(0, Math.round(values.framePadding))
  const barH = values.frameWindowBar ? Math.max(28, Math.round(Math.min(baseW, baseH) * 0.045)) : 0
  return {
    width: Math.max(1, baseW + pad * 2),
    height: Math.max(1, baseH + pad * 2 + barH)
  }
}

export async function renderPhoto(url: string, values: PhotoAdjustments, maxSide = Infinity): Promise<HTMLCanvasElement> {
  const image = await loadPhoto(url)
  const angle = (values.rotation * Math.PI) / 180
  const rotW = Math.abs(image.naturalWidth * Math.cos(angle)) + Math.abs(image.naturalHeight * Math.sin(angle))
  const rotH = Math.abs(image.naturalHeight * Math.cos(angle)) + Math.abs(image.naturalWidth * Math.sin(angle))

  const hasFrame = values.frameBg !== 'none' || values.framePadding > 0 || values.frameRadius > 0 || values.frameWindowBar
  const rawPad = hasFrame ? Math.max(0, values.framePadding) : 0
  const rawBarH = values.frameWindowBar ? Math.max(28, Math.round(Math.min(rotW, rotH) * 0.045)) : 0
  const totalW = rotW + rawPad * 2
  const totalH = rotH + rawPad * 2 + rawBarH
  const scale = Math.min(1, maxSide / Math.max(totalW, totalH))

  const innerCanvas = photoCanvas(rotW * scale, rotH * scale)
  const innerCtx = innerCanvas.getContext('2d', { willReadFrequently: true })!
  innerCtx.save()
  innerCtx.translate(innerCanvas.width / 2, innerCanvas.height / 2)
  innerCtx.rotate(angle)
  innerCtx.scale(values.flipHorizontal ? -1 : 1, values.flipVertical ? -1 : 1)
  innerCtx.filter = filterPresetToCanvasFilter(values.filterPreset, values)
  innerCtx.drawImage(
    image,
    (-image.naturalWidth * scale) / 2,
    (-image.naturalHeight * scale) / 2,
    image.naturalWidth * scale,
    image.naturalHeight * scale
  )
  innerCtx.restore()

  if (values.exposure || values.highlights || values.shadows || values.warmth || values.tint || values.vignette) {
    const pixels = innerCtx.getImageData(0, 0, innerCanvas.width, innerCanvas.height)
    const data = pixels.data
    const exposure = 2 ** (values.exposure / 50)
    for (let y = 0; y < innerCanvas.height; y++) {
      for (let x = 0; x < innerCanvas.width; x++) {
        const i = (y * innerCanvas.width + x) * 4
        const luma = (data[i] * 0.2126 + data[i + 1] * 0.7152 + data[i + 2] * 0.0722) / 255
        const light = values.shadows * (1 - luma) ** 2 * 0.8 + values.highlights * luma ** 2 * 0.8
        const distance = Math.min(1, ((x / innerCanvas.width - 0.5) ** 2 + (y / innerCanvas.height - 0.5) ** 2) * 2)
        const vignette = 1 - (values.vignette / 100) * distance
        data[i] = (data[i] + light + values.warmth * 0.45 + values.tint * 0.15) * exposure * vignette
        data[i + 1] = (data[i + 1] + light - values.tint * 0.3) * exposure * vignette
        data[i + 2] = (data[i + 2] + light - values.warmth * 0.45 + values.tint * 0.15) * exposure * vignette
      }
    }
    innerCtx.putImageData(pixels, 0, 0)
  }

  if (!hasFrame) {
    return innerCanvas
  }

  const pad = Math.round(rawPad * scale)
  const barH = Math.round(rawBarH * scale)
  const radius = Math.min(Math.round(values.frameRadius * scale), Math.floor(Math.min(innerCanvas.width, innerCanvas.height) / 2))
  const out = photoCanvas(innerCanvas.width + pad * 2, innerCanvas.height + pad * 2 + barH)
  const ctx = out.getContext('2d')!

  // Frame backdrop
  if (values.frameBg === 'solid') {
    ctx.fillStyle = values.frameSolidColor || '#1b1e2e'
    ctx.fillRect(0, 0, out.width, out.height)
  } else if (values.frameBg !== 'none') {
    const preset = FRAME_BACKGROUNDS.find((item) => item.id === values.frameBg)
    if (preset?.stops) {
      const grad = ctx.createLinearGradient(0, 0, out.width, out.height)
      grad.addColorStop(0, preset.stops[0])
      grad.addColorStop(0.52, preset.stops[1])
      grad.addColorStop(1, preset.stops[2])
      ctx.fillStyle = grad
      ctx.fillRect(0, 0, out.width, out.height)
    }
  }

  const cardX = pad
  const cardY = pad
  const cardW = innerCanvas.width
  const cardH = innerCanvas.height + barH

  // Soft drop shadow behind framed screenshot
  if (values.frameShadow > 0) {
    ctx.save()
    ctx.shadowColor = `rgba(5, 6, 14, ${Math.min(0.65, (values.frameShadow / 100) * 0.58)})`
    ctx.shadowBlur = Math.max(8, values.frameShadow * 0.72 * scale)
    ctx.shadowOffsetY = Math.max(4, values.frameShadow * 0.24 * scale)
    ctx.fillStyle = values.frameWindowBar ? '#1b1d2b' : '#000000'
    ctx.beginPath()
    ctx.roundRect(cardX, cardY, cardW, cardH, radius)
    ctx.fill()
    ctx.restore()
  }

  // Clipped card contents (optional macOS-style titlebar + image)
  ctx.save()
  ctx.beginPath()
  ctx.roundRect(cardX, cardY, cardW, cardH, radius)
  ctx.clip()

  if (values.frameWindowBar && barH > 0) {
    ctx.fillStyle = '#1b1d2b'
    ctx.fillRect(cardX, cardY, cardW, barH)
    const dotR = Math.max(3, Math.round(barH * 0.19))
    const dotY = cardY + barH / 2
    const dotStart = cardX + Math.max(12, Math.round(barH * 0.55))
    const dotGap = Math.max(dotR * 3.1, 10)
    const dotColors = ['#ff5f57', '#febc2e', '#28c840']
    dotColors.forEach((fill, idx) => {
      ctx.beginPath()
      ctx.fillStyle = fill
      ctx.arc(dotStart + idx * dotGap, dotY, dotR, 0, Math.PI * 2)
      ctx.fill()
    })
  }

  ctx.drawImage(innerCanvas, cardX, cardY + barH)
  ctx.restore()

  // Crisp subtle hairline border on card
  if (values.frameBg !== 'none' || values.frameWindowBar) {
    ctx.save()
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.18)'
    ctx.lineWidth = Math.max(1, scale)
    ctx.beginPath()
    ctx.roundRect(cardX + 0.5, cardY + 0.5, cardW - 1, cardH - 1, radius)
    ctx.stroke()
    ctx.restore()
  }

  return out
}

// Flood only connected pixels: matching colors inside the subject stay untouched.
export function backgroundMask(canvas: HTMLCanvasElement, tolerance: number, seed: { x: number; y: number }): HTMLCanvasElement {
  const ctx = canvas.getContext('2d', { willReadFrequently: true })!
  const pixels = ctx.getImageData(0, 0, canvas.width, canvas.height)
  const data = pixels.data
  const count = canvas.width * canvas.height
  const x = Math.min(canvas.width - 1, Math.max(0, Math.round(seed.x * (canvas.width - 1))))
  const y = Math.min(canvas.height - 1, Math.max(0, Math.round(seed.y * (canvas.height - 1))))
  const start = y * canvas.width + x
  const offset = start * 4
  const color = [data[offset], data[offset + 1], data[offset + 2]]
  const transparentSeed = data[offset + 3] === 0
  const visited = new Uint8Array(count)
  const queue = new Uint32Array(count)
  let head = 0
  let tail = 1
  queue[0] = start
  visited[start] = 1
  const add = (index: number) => {
    if (!visited[index]) {
      visited[index] = 1
      queue[tail++] = index
    }
  }
  while (head < tail) {
    const index = queue[head++]
    const i = index * 4
    if (transparentSeed && data[i + 3] > 0) continue
    const distance = Math.sqrt((data[i] - color[0]) ** 2 + (data[i + 1] - color[1]) ** 2 + (data[i + 2] - color[2]) ** 2)
    if (data[i + 3] && distance > tolerance * 4.42) continue
    data[i + 3] = 0
    if (index % canvas.width > 0) add(index - 1)
    if (index % canvas.width < canvas.width - 1) add(index + 1)
    if (index >= canvas.width) add(index - canvas.width)
    if (index < count - canvas.width) add(index + canvas.width)
  }
  const result = photoCanvas(canvas.width, canvas.height)
  result.getContext('2d')!.putImageData(pixels, 0, 0)
  return result
}
