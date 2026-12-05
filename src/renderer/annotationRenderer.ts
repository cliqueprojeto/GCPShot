import type { AnchorRef, AnchorSide, ArrowStyle, CaptureAction, StrokeLineStyle } from '../shared/capture'

export type Point2D = { x: number; y: number }

export type AnchorPoint = {
  actionId: string
  side: AnchorSide
  x: number
  y: number
}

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
 * Computes the closed SVG/Canvas polygon for the GCP Pro tapered arrow
 * (sleek narrow tail tapering smoothly into a crisp wide arrowhead).
 */
export function buildGcpProArrowPolygon(from: Point2D, to: Point2D, size: number, scale = 1): Point2D[] {
  const dx = to.x - from.x
  const dy = to.y - from.y
  const len = Math.hypot(dx, dy)
  if (len < 2) return []

  const ux = dx / len
  const uy = dy / len
  const px = -uy
  const py = ux

  const base = Math.max(3, size) * scale
  const headLen = Math.min(len * 0.58, Math.max(18 * scale, base * 4.3))
  const headHalfW = Math.max(10 * scale, base * 2.4)
  const neckHalfW = Math.max(3.2 * scale, base * 0.9)
  const tailHalfW = Math.max(1.5 * scale, base * 0.34)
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

  const base = Math.max(3, size) * scale
  const headLen = Math.min(len * 0.52, Math.max(20 * scale, base * 4.1))
  const headHalfW = Math.max(13 * scale, base * 2.75)
  const shaftHalfW = Math.max(5 * scale, base * 1.15)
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

export type CurvedArrowPathGeometry = {
  svgPath: string
  endAngle: number
  startAngle: number
  kind: 'quadratic' | 'cubic' | 'elbow'
  cp1: Point2D
  cp2?: Point2D
  midPoints?: Point2D[]
}

function sideNormal(side: AnchorSide | undefined): Point2D | null {
  if (side === 'top') return { x: 0, y: -1 }
  if (side === 'bottom') return { x: 0, y: 1 }
  if (side === 'left') return { x: -1, y: 0 }
  if (side === 'right') return { x: 1, y: 0 }
  return null
}

/**
 * Computes smooth quadratic arc, organic Mind-Map S-curve, or rounded 90-degree elbow connector geometry.
 */
export function buildCurvedArrowGeometry(
  from: Point2D,
  to: Point2D,
  style: 'curved' | 's-curve' | 'elbow',
  curveDirection: 1 | -1 = 1,
  curveAmount = 0.28,
  fromSide?: AnchorSide,
  toSide?: AnchorSide
): CurvedArrowPathGeometry {
  const dx = to.x - from.x
  const dy = to.y - from.y
  const len = Math.max(1, Math.hypot(dx, dy))

  if (style === 'curved') {
    const midX = (from.x + to.x) * 0.5
    const midY = (from.y + to.y) * 0.5
    const px = (-dy / len) * curveDirection
    const py = (dx / len) * curveDirection
    const offset = Math.max(24, len * curveAmount)
    const cp = { x: midX + px * offset, y: midY + py * offset }
    const endAngle = Math.atan2(to.y - cp.y, to.x - cp.x)
    const startAngle = Math.atan2(cp.y - from.y, cp.x - from.x)
    return {
      svgPath: `M ${from.x.toFixed(1)} ${from.y.toFixed(1)} Q ${cp.x.toFixed(1)} ${cp.y.toFixed(1)} ${to.x.toFixed(1)} ${to.y.toFixed(1)}`,
      endAngle,
      startAngle,
      kind: 'quadratic',
      cp1: cp
    }
  }

  if (style === 's-curve') {
    const horizontalDominant = Math.abs(dx) >= Math.abs(dy)
    const n1 = sideNormal(fromSide) ?? (horizontalDominant ? { x: Math.sign(dx) || 1, y: 0 } : { x: 0, y: Math.sign(dy) || 1 })
    const n2 = sideNormal(toSide) ?? (horizontalDominant ? { x: -(Math.sign(dx) || 1), y: 0 } : { x: 0, y: -(Math.sign(dy) || 1) })
    const tension = Math.max(36, Math.min(220, len * 0.46))
    const cp1 = { x: from.x + n1.x * tension, y: from.y + n1.y * tension }
    const cp2 = { x: to.x + n2.x * tension, y: to.y + n2.y * tension }
    const endAngle = Math.atan2(to.y - cp2.y, to.x - cp2.x)
    const startAngle = Math.atan2(cp1.y - from.y, cp1.x - from.x)
    return {
      svgPath: `M ${from.x.toFixed(1)} ${from.y.toFixed(1)} C ${cp1.x.toFixed(1)} ${cp1.y.toFixed(1)}, ${cp2.x.toFixed(1)} ${cp2.y.toFixed(1)}, ${to.x.toFixed(1)} ${to.y.toFixed(1)}`,
      endAngle,
      startAngle,
      kind: 'cubic',
      cp1,
      cp2
    }
  }

  // Orthogonal 90-degree rounded elbow connector
  const horizontalFirst =
    fromSide === 'left' || fromSide === 'right'
      ? true
      : fromSide === 'top' || fromSide === 'bottom'
        ? false
        : Math.abs(dx) >= Math.abs(dy)

  const midX = (from.x + to.x) * 0.5
  const midY = (from.y + to.y) * 0.5
  const p1 = horizontalFirst ? { x: midX, y: from.y } : { x: from.x, y: midY }
  const p2 = horizontalFirst ? { x: midX, y: to.y } : { x: to.x, y: midY }
  const pts = [from, p1, p2, to]

  // Build rounded corners along the 3 orthogonal segments
  const rMax = Math.min(18, Math.abs(dx) * 0.25, Math.abs(dy) * 0.25)
  let svgPath = `M ${from.x.toFixed(1)} ${from.y.toFixed(1)}`
  if (rMax >= 3) {
    const seg1dx = p1.x - from.x
    const seg1dy = p1.y - from.y
    const seg1Len = Math.hypot(seg1dx, seg1dy) || 1
    const seg2dx = p2.x - p1.x
    const seg2dy = p2.y - p1.y
    const seg2Len = Math.hypot(seg2dx, seg2dy) || 1
    const seg3dx = to.x - p2.x
    const seg3dy = to.y - p2.y
    const seg3Len = Math.hypot(seg3dx, seg3dy) || 1
    const r = Math.min(rMax, seg1Len * 0.4, seg2Len * 0.4, seg3Len * 0.4)

    const c1In = { x: p1.x - (seg1dx / seg1Len) * r, y: p1.y - (seg1dy / seg1Len) * r }
    const c1Out = { x: p1.x + (seg2dx / seg2Len) * r, y: p1.y + (seg2dy / seg2Len) * r }
    const c2In = { x: p2.x - (seg2dx / seg2Len) * r, y: p2.y - (seg2dy / seg2Len) * r }
    const c2Out = { x: p2.x + (seg3dx / seg3Len) * r, y: p2.y + (seg3dy / seg3Len) * r }

    svgPath += ` L ${c1In.x.toFixed(1)} ${c1In.y.toFixed(1)} Q ${p1.x.toFixed(1)} ${p1.y.toFixed(1)} ${c1Out.x.toFixed(1)} ${c1Out.y.toFixed(1)}`
    svgPath += ` L ${c2In.x.toFixed(1)} ${c2In.y.toFixed(1)} Q ${p2.x.toFixed(1)} ${p2.y.toFixed(1)} ${c2Out.x.toFixed(1)} ${c2Out.y.toFixed(1)}`
    svgPath += ` L ${to.x.toFixed(1)} ${to.y.toFixed(1)}`
  } else {
    svgPath += ` L ${p1.x.toFixed(1)} ${p1.y.toFixed(1)} L ${p2.x.toFixed(1)} ${p2.y.toFixed(1)} L ${to.x.toFixed(1)} ${to.y.toFixed(1)}`
  }

  const endAngle = Math.hypot(to.x - p2.x, to.y - p2.y) > 1
    ? Math.atan2(to.y - p2.y, to.x - p2.x)
    : Math.atan2(dy, dx)
  const startAngle = Math.hypot(p1.x - from.x, p1.y - from.y) > 1
    ? Math.atan2(p1.y - from.y, p1.x - from.x)
    : Math.atan2(dy, dx)

  return {
    svgPath,
    endAngle,
    startAngle,
    kind: 'elbow',
    cp1: p1,
    cp2: p2,
    midPoints: pts
  }
}

/**
 * Computes magnetic connection anchor points on shapes, text boxes, bubbles, stamps, and numbered badges
 * so arrows snap cleanly to borders and follow shapes like a Mind Map.
 */
export function getActionAnchorPoints(action: CaptureAction): AnchorPoint[] {
  if (action.tool === 'rect' || action.tool === 'ellipse' || action.tool === 'star') {
    const left = Math.min(action.from.x, action.to.x)
    const right = Math.max(action.from.x, action.to.x)
    const top = Math.min(action.from.y, action.to.y)
    const bottom = Math.max(action.from.y, action.to.y)
    const cx = (left + right) * 0.5
    const cy = (top + bottom) * 0.5
    return [
      { actionId: action.id, side: 'top', x: cx, y: top },
      { actionId: action.id, side: 'right', x: right, y: cy },
      { actionId: action.id, side: 'bottom', x: cx, y: bottom },
      { actionId: action.id, side: 'left', x: left, y: cy }
    ]
  }

  if (action.tool === 'numStamp') {
    const r = Math.max(15, action.size * 2.8)
    return [
      { actionId: action.id, side: 'top', x: action.at.x, y: action.at.y - r },
      { actionId: action.id, side: 'right', x: action.at.x + r, y: action.at.y },
      { actionId: action.id, side: 'bottom', x: action.at.x, y: action.at.y + r },
      { actionId: action.id, side: 'left', x: action.at.x - r, y: action.at.y }
    ]
  }

  if (action.tool === 'text') {
    const fontSize = Math.max(16, action.size * 4.5)
    const estW = Math.max(44, action.text.length * fontSize * 0.56 + 24)
    const estH = fontSize + 16
    const left = action.at.x - 10
    const right = left + estW
    const top = action.at.y - fontSize - 6
    const bottom = top + estH
    const cx = (left + right) * 0.5
    const cy = (top + bottom) * 0.5
    return [
      { actionId: action.id, side: 'top', x: cx, y: top },
      { actionId: action.id, side: 'right', x: right, y: cy },
      { actionId: action.id, side: 'bottom', x: cx, y: bottom },
      { actionId: action.id, side: 'left', x: left, y: cy }
    ]
  }

  if (action.tool === 'bubble') {
    const w = Math.max(120, Math.min(340, action.text.length * 10 + 44))
    const h = 58
    const left = action.at.x
    const top = action.at.y - h
    return [
      { actionId: action.id, side: 'top', x: left + w * 0.5, y: top },
      { actionId: action.id, side: 'right', x: left + w, y: top + h * 0.5 },
      { actionId: action.id, side: 'bottom', x: left + w * 0.5, y: top + h },
      { actionId: action.id, side: 'left', x: left, y: top + h * 0.5 }
    ]
  }

  if (action.tool === 'stamp') {
    const w = Math.max(90, action.label.length * (action.size * 0.62) + 34)
    const h = Math.max(32, action.size * 1.4)
    return [
      { actionId: action.id, side: 'top', x: action.at.x, y: action.at.y - h * 0.5 },
      { actionId: action.id, side: 'right', x: action.at.x + w * 0.5, y: action.at.y },
      { actionId: action.id, side: 'bottom', x: action.at.x, y: action.at.y + h * 0.5 },
      { actionId: action.id, side: 'left', x: action.at.x - w * 0.5, y: action.at.y }
    ]
  }

  return []
}

export function getAllConnectorAnchors(actions: CaptureAction[], excludeId?: string): AnchorPoint[] {
  const result: AnchorPoint[] = []
  for (const action of actions) {
    if (action.id === excludeId) continue
    const pts = getActionAnchorPoints(action)
    if (pts.length) result.push(...pts)
  }
  return result
}

export function findNearestAnchor(
  point: Point2D,
  actions: CaptureAction[],
  threshold = 30,
  excludeId?: string
): AnchorPoint | null {
  let best: AnchorPoint | null = null
  let bestDist = threshold
  for (const anchor of getAllConnectorAnchors(actions, excludeId)) {
    const d = Math.hypot(anchor.x - point.x, anchor.y - point.y)
    if (d < bestDist) {
      bestDist = d
      best = anchor
    }
  }
  return best
}

export function resolveAnchorPoint(ref: AnchorRef | undefined, actions: CaptureAction[]): Point2D | null {
  if (!ref) return null
  const target = actions.find((a) => a.id === ref.actionId)
  if (!target) return null
  const match = getActionAnchorPoints(target).find((pt) => pt.side === ref.side)
  return match ? { x: match.x, y: match.y } : null
}

/**
 * Re-aligns all connected arrows whenever their anchored shapes are moved.
 */
export function syncConnectedArrows(actions: CaptureAction[]): CaptureAction[] {
  let changed = false
  const next = actions.map((action) => {
    if (action.tool !== 'arrow' || (!action.fromAnchor && !action.toAnchor)) return action
    const resolvedFrom = resolveAnchorPoint(action.fromAnchor, actions)
    const resolvedTo = resolveAnchorPoint(action.toAnchor, actions)
    const nextFrom = resolvedFrom ?? action.from
    const nextTo = resolvedTo ?? action.to
    if (
      nextFrom.x !== action.from.x ||
      nextFrom.y !== action.from.y ||
      nextTo.x !== action.to.x ||
      nextTo.y !== action.to.y
    ) {
      changed = true
      return { ...action, from: nextFrom, to: nextTo }
    }
    return action
  })
  return changed ? next : actions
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
    curveDirection?: 1 | -1
    curveAmount?: number
    fromSide?: AnchorSide
    toSide?: AnchorSide
  }
): void {
  const scale = options.scale ?? 1
  const style: ArrowStyle = options.style ?? 'gcp-pro'
  const lineWidth = Math.max(2, options.size) * scale
  const dx = to.x - from.x
  const dy = to.y - from.y
  const len = Math.hypot(dx, dy)
  if (len < 2) return

  ctx.save()
  if (options.shadow !== false) {
    ctx.shadowColor = 'rgba(0, 0, 0, 0.42)'
    ctx.shadowBlur = 10 * scale
    ctx.shadowOffsetX = 0
    ctx.shadowOffsetY = 3 * scale
  }
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'

  if (style === 'gcp-pro' || style === 'wide') {
    const pts = style === 'gcp-pro'
      ? buildGcpProArrowPolygon(from, to, options.size, scale)
      : buildWideArrowPolygon(from, to, options.size, scale)
    if (pts.length >= 3) {
      ctx.beginPath()
      ctx.moveTo(pts[0]!.x, pts[0]!.y)
      for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i]!.x, pts[i]!.y)
      ctx.closePath()
      ctx.fillStyle = options.color
      ctx.fill()

      ctx.shadowColor = 'transparent'
      ctx.lineWidth = Math.max(1.5, 2.1 * scale)
      ctx.strokeStyle = 'rgba(255, 255, 255, 0.92)'
      ctx.stroke()
    }
    ctx.restore()
    return
  }

  const headLen = Math.max(16 * scale, lineWidth * 3.8)
  const dashes = dashArrayForLineStyle(options.lineStyle, lineWidth)

  if (style === 'curved' || style === 's-curve' || style === 'elbow') {
    const geom = buildCurvedArrowGeometry(
      from,
      to,
      style,
      options.curveDirection ?? 1,
      options.curveAmount ?? 0.28,
      options.fromSide,
      options.toSide
    )

    // Draw subtle white halo behind curve when shadow/border enabled
    if (options.shadow !== false) {
      ctx.save()
      ctx.setLineDash(dashes)
      ctx.strokeStyle = 'rgba(255, 255, 255, 0.85)'
      ctx.lineWidth = lineWidth + 2.4 * scale
      strokeCurvePathOnCanvas(ctx, from, to, geom, scale)
      ctx.restore()
    }

    ctx.save()
    ctx.setLineDash(dashes)
    ctx.strokeStyle = options.color
    ctx.lineWidth = lineWidth
    strokeCurvePathOnCanvas(ctx, from, to, geom, scale)
    ctx.restore()

    drawHead(ctx, to, geom.endAngle, headLen, 'classic', options.color, lineWidth)
    ctx.restore()
    return
  }

  const angle = Math.atan2(dy, dx)
  const trimEnd = style === 'open' ? 0 : headLen * 0.65
  const trimStart = style === 'double' ? headLen * 0.65 : 0
  const ux = dx / len
  const uy = dy / len

  ctx.save()
  ctx.setLineDash(dashes)
  ctx.beginPath()
  ctx.moveTo(from.x + ux * trimStart, from.y + uy * trimStart)
  ctx.lineTo(to.x - ux * trimEnd, to.y - uy * trimEnd)
  ctx.strokeStyle = options.color
  ctx.lineWidth = lineWidth
  ctx.stroke()
  ctx.restore()

  drawHead(ctx, to, angle, headLen, style, options.color, lineWidth)
  if (style === 'double') {
    drawHead(ctx, from, angle + Math.PI, headLen, 'classic', options.color, lineWidth)
  }
  ctx.restore()
}

function strokeCurvePathOnCanvas(
  ctx: CanvasRenderingContext2D,
  from: Point2D,
  to: Point2D,
  geom: CurvedArrowPathGeometry,
  scale: number
): void {
  ctx.beginPath()
  ctx.moveTo(from.x, from.y)
  if (geom.kind === 'quadratic') {
    ctx.quadraticCurveTo(geom.cp1.x, geom.cp1.y, to.x, to.y)
  } else if (geom.kind === 'cubic' && geom.cp2) {
    ctx.bezierCurveTo(geom.cp1.x, geom.cp1.y, geom.cp2.x, geom.cp2.y, to.x, to.y)
  } else if (geom.midPoints && geom.midPoints.length === 4) {
    const [p0, p1, p2, p3] = geom.midPoints
    const dx = p3!.x - p0!.x
    const dy = p3!.y - p0!.y
    const r = Math.min(18 * scale, Math.abs(dx) * 0.25, Math.abs(dy) * 0.25)
    if (r >= 3) {
      ctx.arcTo(p1!.x, p1!.y, p2!.x, p2!.y, r)
      ctx.arcTo(p2!.x, p2!.y, p3!.x, p3!.y, r)
      ctx.lineTo(p3!.x, p3!.y)
    } else {
      ctx.lineTo(p1!.x, p1!.y)
      ctx.lineTo(p2!.x, p2!.y)
      ctx.lineTo(p3!.x, p3!.y)
    }
  }
  ctx.stroke()
}
