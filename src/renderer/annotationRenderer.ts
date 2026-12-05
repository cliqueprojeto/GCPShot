import type { ArrowStyle, StrokeLineStyle } from '../shared/capture'

export type Point2D = { x: number; y: number }

export function dashArrayForLineStyle(style: StrokeLineStyle | undefined, strokeWidth: number): number[] {
  if (style === 'dashed') return [strokeWidth * 3.2, strokeWidth * 2]
  if (style === 'dotted') return [strokeWidth * 0.4, strokeWidth * 2.1]
  return []
}

export function svgDashArrayForLineStyle(style: StrokeLineStyle | undefined, strokeWidth: number): string | undefined {
  const arr = dashArrayForLineStyle(style, strokeWidth)
  return arr.length ? arr.join(' ') : undefined
}

/**
 * Computes the closed SVG/Canvas polygon for a Snagit-style tapered arrow
 * (sleek narrow rounded tail tapering smoothly into a crisp wide arrowhead).
 */
export function buildSnagitArrowPolygon(from: Point2D, to: Point2D, size: number, scale = 1): Point2D[] {
  const dx = to.x - from.x
  const dy = to.y - from.y
  const len = Math.hypot(dx, dy)
  if (len < 2) return []

  const ux = dx / len
  const uy = dy / len
  const px = -uy
  const py = ux

  const base = Math.max(4, size) * scale
  const headLen = Math.min(len * 0.58, Math.max(20 * scale, base * 4.4))
  const headHalfW = Math.max(11 * scale, base * 2.45)
  const neckHalfW = Math.max(3.6 * scale, base * 0.92)
  const tailHalfW = Math.max(1.8 * scale, base * 0.34)
  const neckBack = headLen * 0.84

  const neckX = to.x - ux * neckBack
  const neckY = to.y - uy * neckBack
  const wingX = to.x - ux * headLen
  const wingY = to.y - uy * headLen

  return [
    { x: from.x + px * tailHalfW, y: from.y + py * tailHalfW },
    { x: neckX + px * neckHalfW, y: neckY + py * neckHalfW },
    { x: wingX + px * headHalfW, y: wingY + py * headHalfW },
    { x: to.x, y: to.y },
    { x: wingX - px * headHalfW, y: wingY - py * headHalfW },
    { x: neckX - px * neckHalfW, y: neckY - py * neckHalfW },
    { x: from.x - px * tailHalfW, y: from.y - py * tailHalfW }
  ]
}

/**
 * Computes the closed polygon for a bold presentation Wide/Block arrow.
 */
export function buildWideArrowPolygon(from: Point2D, to: Point2D, size: number, scale = 1): Point2D[] {
  const dx = to.x - from.x
  const dy = to.y - from.y
  const len = Math.hypot(dx, dy)
  if (len < 2) return []

  const ux = dx / len
  const uy = dy / len
  const px = -uy
  const py = ux

  const base = Math.max(4, size) * scale
  const headLen = Math.min(len * 0.52, Math.max(22 * scale, base * 4.2))
  const headHalfW = Math.max(14 * scale, base * 2.8)
  const shaftHalfW = Math.max(5.5 * scale, base * 1.15)
  const neckX = to.x - ux * headLen
  const neckY = to.y - uy * headLen

  return [
    { x: from.x + px * shaftHalfW, y: from.y + py * shaftHalfW },
    { x: neckX + px * shaftHalfW, y: neckY + py * shaftHalfW },
    { x: neckX + px * headHalfW, y: neckY + py * headHalfW },
    { x: to.x, y: to.y },
    { x: neckX - px * headHalfW, y: neckY - py * headHalfW },
    { x: neckX - px * shaftHalfW, y: neckY - py * shaftHalfW },
    { x: from.x - px * shaftHalfW, y: from.y - py * shaftHalfW }
  ]
}

function drawHead(
  ctx: CanvasRenderingContext2D,
  tip: Point2D,
  angle: number,
  headLen: number,
  style: ArrowStyle,
  color: string,
  lineWidth: number
): void {
  if (style === 'open') {
    const spread = Math.PI / 5.5
    ctx.beginPath()
    ctx.moveTo(tip.x - headLen * Math.cos(angle - spread), tip.y - headLen * Math.sin(angle - spread))
    ctx.lineTo(tip.x, tip.y)
    ctx.lineTo(tip.x - headLen * Math.cos(angle + spread), tip.y - headLen * Math.sin(angle + spread))
    ctx.strokeStyle = color
    ctx.lineWidth = lineWidth
    ctx.stroke()
    return
  }

  const headAngle = style === 'stealth' ? Math.PI / 8 : Math.PI / 6.2
  const notchRatio = style === 'stealth' ? 0.62 : 0.78
  ctx.beginPath()
  ctx.moveTo(tip.x, tip.y)
  ctx.lineTo(tip.x - headLen * Math.cos(angle - headAngle), tip.y - headLen * Math.sin(angle - headAngle))
  ctx.lineTo(tip.x - headLen * notchRatio * Math.cos(angle), tip.y - headLen * notchRatio * Math.sin(angle))
  ctx.lineTo(tip.x - headLen * Math.cos(angle + headAngle), tip.y - headLen * Math.sin(angle + headAngle))
  ctx.closePath()
  ctx.fillStyle = color
  ctx.fill()
}

export function drawStyledArrowOnCanvas(
  ctx: CanvasRenderingContext2D,
  from: Point2D,
  to: Point2D,
  options: {
    color: string
    size: number
    scale?: number
    style?: ArrowStyle
    lineStyle?: StrokeLineStyle
    shadow?: boolean
  }
): void {
  const scale = options.scale ?? 1
  const style: ArrowStyle = options.style ?? 'snagit'
  const color = options.color
  const shadow = options.shadow !== false
  const len = Math.hypot(to.x - from.x, to.y - from.y)
  if (len < 2) return

  ctx.save()
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'

  if (shadow) {
    ctx.shadowColor = 'rgba(0, 0, 0, 0.42)'
    ctx.shadowBlur = 10 * scale
    ctx.shadowOffsetX = 0
    ctx.shadowOffsetY = 4 * scale
  }

  if (style === 'snagit' || style === 'wide') {
    const pts = style === 'snagit'
      ? buildSnagitArrowPolygon(from, to, options.size, scale)
      : buildWideArrowPolygon(from, to, options.size, scale)
    if (pts.length) {
      ctx.beginPath()
      ctx.moveTo(pts[0]!.x, pts[0]!.y)
      for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i]!.x, pts[i]!.y)
      ctx.closePath()
      ctx.fillStyle = color
      ctx.fill()

      // Crisp white Snagit halo outline so arrow pops on both dark and light screenshots
      if (shadow) {
        ctx.shadowColor = 'transparent'
        ctx.strokeStyle = 'rgba(255, 255, 255, 0.92)'
        ctx.lineWidth = Math.max(1.6 * scale, Math.min(3 * scale, options.size * 0.28 * scale))
        ctx.stroke()
      }
    }
    ctx.restore()
    return
  }

  const angle = Math.atan2(to.y - from.y, to.x - from.x)
  const lineWidth = Math.max(2, options.size) * scale
  const headLen = Math.max(18 * scale, lineWidth * 4.2)
  const dash = dashArrayForLineStyle(options.lineStyle, lineWidth)

  const shaftEndX = style === 'open' ? to.x : to.x - Math.cos(angle) * (headLen * 0.65)
  const shaftEndY = style === 'open' ? to.y : to.y - Math.sin(angle) * (headLen * 0.65)
  const shaftStartX = style === 'double' ? from.x + Math.cos(angle) * (headLen * 0.65) : from.x
  const shaftStartY = style === 'double' ? from.y + Math.sin(angle) * (headLen * 0.65) : from.y

  ctx.strokeStyle = color
  ctx.lineWidth = lineWidth
  ctx.setLineDash(dash)
  ctx.beginPath()
  ctx.moveTo(shaftStartX, shaftStartY)
  ctx.lineTo(shaftEndX, shaftEndY)
  ctx.stroke()

  ctx.setLineDash([])
  drawHead(ctx, to, angle, headLen, style, color, lineWidth)
  if (style === 'double') {
    drawHead(ctx, from, angle + Math.PI, headLen, 'classic', color, lineWidth)
  }

  ctx.restore()
}
