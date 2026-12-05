import type { CaptureAction, ShapeAction } from '../shared/capture'
import { buildCurvedArrowGeometry, type AnchorPoint, type Point2D } from './annotationRenderer'

export type ElementHandleId = 'from' | 'to' | 'nw' | 'ne' | 'sw' | 'se' | 'scale'

export type ActionBounds = {
  x: number
  y: number
  width: number
  height: number
}

export type ElementHandle = {
  id: ElementHandleId
  x: number
  y: number
  cursor: string
}

function pointToSegmentDist(p: Point2D, a: Point2D, b: Point2D): number {
  const dx = b.x - a.x
  const dy = b.y - a.y
  const lenSq = dx * dx + dy * dy
  if (lenSq < 0.0001) return Math.hypot(p.x - a.x, p.y - a.y)
  const t = Math.max(0, Math.min(1, ((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq))
  return Math.hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

function sampleArrowPoints(action: ShapeAction): Point2D[] {
  const style = action.arrowStyle ?? 'gcp-pro'
  if (style === 'curved' || style === 's-curve' || style === 'elbow') {
    const geom = buildCurvedArrowGeometry(
      action.from,
      action.to,
      style,
      action.curveDirection ?? 1,
      action.curveAmount ?? 0.28,
      action.fromAnchor?.side,
      action.toAnchor?.side
    )
    if (geom.kind === 'elbow' && geom.midPoints) return geom.midPoints
    const pts: Point2D[] = []
    const steps = 16
    for (let i = 0; i <= steps; i++) {
      const t = i / steps
      const mt = 1 - t
      if (geom.kind === 'quadratic') {
        pts.push({
          x: mt * mt * action.from.x + 2 * mt * t * geom.cp1.x + t * t * action.to.x,
          y: mt * mt * action.from.y + 2 * mt * t * geom.cp1.y + t * t * action.to.y
        })
      } else if (geom.kind === 'cubic' && geom.cp2) {
        pts.push({
          x: mt * mt * mt * action.from.x + 3 * mt * mt * t * geom.cp1.x + 3 * mt * t * t * geom.cp2.x + t * t * t * action.to.x,
          y: mt * mt * mt * action.from.y + 3 * mt * mt * t * geom.cp1.y + 3 * mt * t * t * geom.cp2.y + t * t * t * action.to.y
        })
      }
    }
    return pts
  }
  return [action.from, action.to]
}

export function getActionBounds(action: CaptureAction): ActionBounds {
  if (action.tool === 'pen') {
    if (!action.points.length) return { x: 0, y: 0, width: 0, height: 0 }
    let minX = Infinity
    let minY = Infinity
    let maxX = -Infinity
    let maxY = -Infinity
    for (const pt of action.points) {
      if (pt.x < minX) minX = pt.x
      if (pt.y < minY) minY = pt.y
      if (pt.x > maxX) maxX = pt.x
      if (pt.y > maxY) maxY = pt.y
    }
    const pad = Math.max(8, action.size * 0.6)
    return { x: minX - pad, y: minY - pad, width: Math.max(16, maxX - minX + pad * 2), height: Math.max(16, maxY - minY + pad * 2) }
  }

  if ('from' in action) {
    if (action.tool === 'arrow') {
      const pts = sampleArrowPoints(action)
      let minX = Infinity
      let minY = Infinity
      let maxX = -Infinity
      let maxY = -Infinity
      for (const pt of pts) {
        if (pt.x < minX) minX = pt.x
        if (pt.y < minY) minY = pt.y
        if (pt.x > maxX) maxX = pt.x
        if (pt.y > maxY) maxY = pt.y
      }
      const pad = Math.max(10, action.size * 2)
      return { x: minX - pad, y: minY - pad, width: Math.max(20, maxX - minX + pad * 2), height: Math.max(20, maxY - minY + pad * 2) }
    }
    const x = Math.min(action.from.x, action.to.x)
    const y = Math.min(action.from.y, action.to.y)
    return { x, y, width: Math.max(12, Math.abs(action.to.x - action.from.x)), height: Math.max(12, Math.abs(action.to.y - action.from.y)) }
  }

  if (action.tool === 'numStamp') {
    const r = Math.max(16, action.size * 4)
    return { x: action.at.x - r, y: action.at.y - r, width: r * 2, height: r * 2 }
  }

  if (action.tool === 'text') {
    const textBg = action.textBackground ?? 'none'
    const approxW = Math.max(64, action.text.length * action.size * 0.58)
    const padX = textBg === 'pill' ? 14 : 12
    const padY = textBg === 'pill' ? 7 : 8
    const boxH = action.size + padY * 2
    return { x: action.at.x - padX, y: action.at.y - action.size - padY * 0.6, width: approxW + padX * 2, height: boxH }
  }

  if (action.tool === 'bubble') {
    const w = Math.max(130, Math.min(340, action.text.length * 10 + 48))
    const h = 62
    return { x: action.at.x, y: action.at.y - h, width: w, height: h }
  }

  if (action.tool === 'stamp') {
    const w = Math.max(100, action.label.length * (action.size * 0.62) + 38)
    const h = Math.max(36, action.size * 1.45)
    return { x: action.at.x - w * 0.5, y: action.at.y - h * 0.5, width: w, height: h }
  }

  return { x: action.at.x - 24, y: action.at.y - 24, width: 48, height: 48 }
}

export function hitTestAction(point: Point2D, action: CaptureAction, tolerance = 14): boolean {
  if (action.tool === 'pen') {
    if (action.points.length === 1) {
      return Math.hypot(point.x - action.points[0]!.x, point.y - action.points[0]!.y) <= Math.max(tolerance, action.size)
    }
    const thresh = Math.max(tolerance, action.size * 0.8 + 6)
    for (let i = 1; i < action.points.length; i++) {
      if (pointToSegmentDist(point, action.points[i - 1]!, action.points[i]!) <= thresh) return true
    }
    return false
  }

  if (action.tool === 'arrow') {
    const pts = sampleArrowPoints(action)
    const thresh = Math.max(tolerance, action.size * 1.4 + 8)
    for (let i = 1; i < pts.length; i++) {
      if (pointToSegmentDist(point, pts[i - 1]!, pts[i]!) <= thresh) return true
    }
    return false
  }

  if (action.tool === 'line' || action.tool === 'measure') {
    return pointToSegmentDist(point, action.from, action.to) <= Math.max(tolerance, action.size + 8)
  }

  const b = getActionBounds(action)
  return (
    point.x >= b.x - 8 &&
    point.x <= b.x + b.width + 8 &&
    point.y >= b.y - 8 &&
    point.y <= b.y + b.height + 8
  )
}

export function hitTestActions(point: Point2D, actions: CaptureAction[], tolerance = 14): CaptureAction | null {
  for (let i = actions.length - 1; i >= 0; i--) {
    const action = actions[i]!
    if (hitTestAction(point, action, tolerance)) return action
  }
  return null
}

export function getActionHandles(action: CaptureAction): ElementHandle[] {
  if (action.tool === 'arrow' || action.tool === 'line' || action.tool === 'measure') {
    return [
      { id: 'from', x: action.from.x, y: action.from.y, cursor: 'grab' },
      { id: 'to', x: action.to.x, y: action.to.y, cursor: 'grab' }
    ]
  }

  const b = getActionBounds(action)
  if (action.tool === 'text' || action.tool === 'bubble' || action.tool === 'stamp' || action.tool === 'numStamp') {
    return [{ id: 'scale', x: b.x + b.width, y: b.y + b.height, cursor: 'nwse-resize' }]
  }

  return [
    { id: 'nw', x: b.x, y: b.y, cursor: 'nwse-resize' },
    { id: 'ne', x: b.x + b.width, y: b.y, cursor: 'nesw-resize' },
    { id: 'sw', x: b.x, y: b.y + b.height, cursor: 'nesw-resize' },
    { id: 'se', x: b.x + b.width, y: b.y + b.height, cursor: 'nwse-resize' }
  ]
}

export function hitTestElementHandle(point: Point2D, action: CaptureAction, radius = 12): ElementHandleId | null {
  for (const h of getActionHandles(action)) {
    if (Math.hypot(point.x - h.x, point.y - h.y) <= radius) return h.id
  }
  return null
}

export function resizeActionByHandle(
  origin: CaptureAction,
  handle: ElementHandleId,
  dx: number,
  dy: number,
  pointer: Point2D,
  snappedAnchor?: AnchorPoint | null
): CaptureAction {
  if (origin.tool === 'arrow' || origin.tool === 'line' || origin.tool === 'measure') {
    const nextPt = snappedAnchor ? { x: snappedAnchor.x, y: snappedAnchor.y } : pointer
    if (handle === 'from') {
      return {
        ...origin,
        from: nextPt,
        fromAnchor: origin.tool === 'arrow' && snappedAnchor
          ? { actionId: snappedAnchor.actionId, side: snappedAnchor.side }
          : origin.tool === 'arrow'
            ? undefined
            : origin.fromAnchor
      }
    }
    if (handle === 'to') {
      return {
        ...origin,
        to: nextPt,
        toAnchor: origin.tool === 'arrow' && snappedAnchor
          ? { actionId: snappedAnchor.actionId, side: snappedAnchor.side }
          : origin.tool === 'arrow'
            ? undefined
            : origin.toAnchor
      }
    }
    return origin
  }

  if (origin.tool === 'text' || origin.tool === 'bubble' || origin.tool === 'stamp' || origin.tool === 'numStamp') {
    const delta = (dx + dy) * 0.14
    if (origin.tool === 'numStamp') {
      return { ...origin, size: Math.max(2, Math.min(20, Math.round(origin.size + delta * 0.35))) }
    }
    if (origin.tool === 'stamp') {
      return { ...origin, size: Math.max(18, Math.min(96, Math.round(origin.size + delta * 1.4))) }
    }
    return { ...origin, size: Math.max(12, Math.min(96, Math.round(origin.size + delta))) }
  }

  if (origin.tool === 'pen') {
    const b = getActionBounds(origin)
    const oldW = Math.max(12, b.width)
    const oldH = Math.max(12, b.height)
    let left = b.x
    let top = b.y
    let right = b.x + b.width
    let bottom = b.y + b.height
    if (handle === 'nw' || handle === 'sw') left = Math.min(right - 16, left + dx)
    if (handle === 'ne' || handle === 'se') right = Math.max(left + 16, right + dx)
    if (handle === 'nw' || handle === 'ne') top = Math.min(bottom - 16, top + dy)
    if (handle === 'sw' || handle === 'se') bottom = Math.max(top + 16, bottom + dy)
    const newW = right - left
    const newH = bottom - top
    return {
      ...origin,
      points: origin.points.map((pt) => ({
        x: left + ((pt.x - b.x) / oldW) * newW,
        y: top + ((pt.y - b.y) / oldH) * newH
      }))
    }
  }

  if ('from' in origin) {
    let left = Math.min(origin.from.x, origin.to.x)
    let top = Math.min(origin.from.y, origin.to.y)
    let right = Math.max(origin.from.x, origin.to.x)
    let bottom = Math.max(origin.from.y, origin.to.y)
    if (handle === 'nw' || handle === 'sw') left = Math.min(right - 16, left + dx)
    if (handle === 'ne' || handle === 'se') right = Math.max(left + 16, right + dx)
    if (handle === 'nw' || handle === 'ne') top = Math.min(bottom - 16, top + dy)
    if (handle === 'sw' || handle === 'se') bottom = Math.max(top + 16, bottom + dy)
    return { ...origin, from: { x: left, y: top }, to: { x: right, y: bottom } }
  }

  return origin
}
