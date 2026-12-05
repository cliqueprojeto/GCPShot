import { forwardRef, useEffect, useImperativeHandle, useRef, useState, type PointerEvent } from 'react'
import ReactCrop, { type PercentCrop } from 'react-image-crop'
import {
  ArrowUpRight,
  Brush,
  Check,
  Columns2,
  Copy,
  Crop,
  Eraser,
  FlipHorizontal2,
  FlipVertical2,
  Frame,
  Grid2x2,
  Highlighter,
  Image as ImageIcon,
  Layers,
  Lock,
  Pen,
  Redo2,
  RotateCcw,
  RotateCw,
  Ruler,
  Save,
  Scan,
  ScanText,
  SlidersHorizontal,
  Square,
  Stamp,
  Sun,
  Undo2,
  Unlock,
  WandSparkles,
  X,
  ZoomIn,
  ZoomOut
} from 'lucide-react'
import { defaultPixelsPerCm, drawMeasurement, measureLabel, validMeasureScale } from '../shared/measurement'
import { MeasurementLine } from './MeasurementLine'
import { drawStyledArrowOnCanvas } from './annotationRenderer'
import {
  backgroundMask,
  computeOutputDimensions,
  FRAME_BACKGROUNDS,
  loadPhoto,
  originalPhoto,
  photoCanvas,
  renderPhoto,
  type FrameBackgroundId,
  type PhotoAdjustments
} from './photoEngine'
import 'react-image-crop/dist/ReactCrop.css'
import './photo-editor.css'

type Snapshot = { url: string; values: PhotoAdjustments }
type Point = { x: number; y: number }
type Tool = 'crop' | 'light' | 'filters' | 'frame' | 'draw' | 'measure' | 'retouch' | 'background'
type BrushKind = 'pen' | 'highlight' | 'arrow' | 'rect' | 'erase' | 'clone' | 'soften' | 'pixelate'

export type PhotoEditorHandle = { exportImage: () => Promise<string> }

const tools = [
  { id: 'crop', label: 'Recorte', icon: Crop },
  { id: 'light', label: 'Luz e cor', icon: Sun },
  { id: 'filters', label: 'Filtros', icon: SlidersHorizontal },
  { id: 'frame', label: 'Moldura', icon: Frame },
  { id: 'draw', label: 'Marcação', icon: Brush },
  { id: 'measure', label: 'Medir', icon: Ruler },
  { id: 'retouch', label: 'Retoque local', icon: Stamp },
  { id: 'background', label: 'Fundo', icon: ImageIcon }
] as const

const presets = [
  ['none', 'Original'],
  ['vivid', 'Vívido'],
  ['cinema', 'Cinema'],
  ['pb', 'P&B'],
  ['noir', 'Noir'],
  ['film', 'Filme'],
  ['warm', 'Quente'],
  ['cool', 'Frio'],
  ['retro', 'Retrô'],
  ['chrome', 'Chrome'],
  ['matte', 'Fosco'],
  ['sepia', 'Sépia']
] as const

const sliders = [
  ['brightness', 'Brilho'],
  ['exposure', 'Exposição'],
  ['contrast', 'Contraste'],
  ['highlights', 'Destaques'],
  ['shadows', 'Sombras'],
  ['saturation', 'Saturação'],
  ['warmth', 'Temperatura'],
  ['tint', 'Matiz'],
  ['vignette', 'Vinheta']
] as const

const inkSwatches = ['#5F42EB', '#EF4444', '#F97316', '#FACC15', '#10B981', '#06B6D4', '#EC4899', '#FFFFFF', '#111827']

type PhotoEditorProps = {
  source: string
  name: string
  onSave: () => void
  onLayer: () => void
  onCopy?: () => void
  onOcr?: () => void
}

export const PhotoEditor = forwardRef<PhotoEditorHandle, PhotoEditorProps>(function PhotoEditor(
  { source, name, onSave, onLayer, onCopy, onOcr },
  ref
) {
  const [doc, setDoc] = useState<Snapshot>({ url: source, values: { ...originalPhoto } })
  const documentRef = useRef(doc)
  documentRef.current = doc
  const [history, setHistory] = useState<{ undo: Snapshot[]; redo: Snapshot[] }>({ undo: [], redo: [] })
  const [tool, setTool] = useState<Tool>('light')
  const [preview, setPreview] = useState('')
  const [compareOriginal, setCompareOriginal] = useState(false)
  const [dimensions, setDimensions] = useState({ width: 1, height: 1 })
  const [resizeW, setResizeW] = useState(0)
  const [resizeH, setResizeH] = useState(0)
  const [resizeLock, setResizeLock] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [zoom, setZoom] = useState<number | null>(null)
  const [fit, setFit] = useState(1)
  const [crop, setCrop] = useState<PercentCrop>()
  const [aspect, setAspect] = useState<number>()
  const [ink, setInk] = useState('#5F42EB')
  const [brushSize, setBrushSize] = useState(18)
  const [brush, setBrush] = useState<BrushKind>('pen')
  const [points, setPoints] = useState<Point[]>([])
  const [measurement, setMeasurement] = useState<{ from: Point; to: Point } | null>(null)
  const [pixelsPerCm, setPixelsPerCm] = useState(defaultPixelsPerCm)
  const [referenceCm, setReferenceCm] = useState(1)
  const stroke = useRef<Point[]>([])
  const strokeId = useRef<number | null>(null)
  const [clonePoint, setClonePoint] = useState<Point>({ x: 0.5, y: 0.5 })
  const [seed, setSeed] = useState<Point>({ x: 0, y: 0 })
  const [selectSeed, setSelectSeed] = useState(false)
  const [tolerance, setTolerance] = useState(12)
  const [background, setBackground] = useState('#ffffff')
  const [blur, setBlur] = useState(16)
  const viewport = useRef<HTMLDivElement>(null)
  const operation = useRef({ key: '', time: 0 })
  const request = useRef(0)

  useImperativeHandle(
    ref,
    () => ({
      exportImage: async () => {
        if (busy || strokeId.current !== null || measurement) {
          throw new Error('Aplique ou cancele a medicao antes de exportar.')
        }
        const current = documentRef.current
        return (await renderPhoto(current.url, current.values)).toDataURL('image/png')
      }
    }),
    [busy, measurement]
  )

  useEffect(() => {
    const id = ++request.current
    setError('')
    const timer = setTimeout(() => {
      void renderPhoto(doc.url, doc.values, 1400)
        .then((canvas) => {
          if (request.current !== id) return
          setPreview(canvas.toDataURL('image/png'))
        })
        .catch(() => {
          if (request.current === id) setError('Não foi possível renderizar esta imagem.')
        })
      void loadPhoto(doc.url)
        .then((image) => {
          if (request.current !== id) return
          const nextDims = computeOutputDimensions(image.naturalWidth, image.naturalHeight, doc.values)
          setDimensions(nextDims)
          setResizeW(nextDims.width)
          setResizeH(nextDims.height)
        })
        .catch(() => {})
    }, 65)
    return () => {
      clearTimeout(timer)
      request.current++
    }
  }, [doc])

  useEffect(() => {
    const node = viewport.current
    if (!node) return
    const resize = () =>
      setFit(
        Math.min(
          1,
          Math.max(1, node.clientWidth - 48) / dimensions.width,
          Math.max(1, node.clientHeight - 48) / dimensions.height
        )
      )
    const observer = new ResizeObserver(resize)
    observer.observe(node)
    resize()
    return () => observer.disconnect()
  }, [dimensions])

  function commit(next: Snapshot, key = ''): void {
    setMeasurement(null)
    const now = Date.now()
    const previous = documentRef.current
    if (!key || key !== operation.current.key || now - operation.current.time > 600) {
      setHistory((current) => ({ undo: [...current.undo.slice(-15), previous], redo: [] }))
    }
    operation.current = { key, time: now }
    documentRef.current = next
    setDoc(next)
  }

  function adjust(patch: Partial<PhotoAdjustments>, key = ''): void {
    commit({ ...documentRef.current, values: { ...documentRef.current.values, ...patch } }, key)
    setCrop(undefined)
  }

  function moveHistory(direction: 'undo' | 'redo'): void {
    const entries = history[direction]
    const next = entries.at(-1)
    if (!next) return
    setHistory(
      direction === 'undo'
        ? { undo: entries.slice(0, -1), redo: [...history.redo, documentRef.current] }
        : { redo: entries.slice(0, -1), undo: [...history.undo, documentRef.current] }
    )
    operation.current = { key: '', time: 0 }
    documentRef.current = next
    setDoc(next)
    setCrop(undefined)
  }

  async function rasterEdit(edit: (canvas: HTMLCanvasElement) => HTMLCanvasElement | void): Promise<void> {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      const canvas = await renderPhoto(documentRef.current.url, documentRef.current.values)
      const result = edit(canvas) || canvas
      commit({ url: result.toDataURL('image/png'), values: { ...originalPhoto } })
      setCrop(undefined)
    } catch {
      setError('Não foi possível aplicar a edição. Sua imagem foi preservada.')
    } finally {
      setBusy(false)
    }
  }

  function applyCrop(): void {
    if (!crop || crop.width <= 0 || crop.height <= 0) return
    void rasterEdit((canvas) => {
      const x = Math.round((crop.x / 100) * canvas.width)
      const y = Math.round((crop.y / 100) * canvas.height)
      const output = photoCanvas(
        Math.min(canvas.width - x, (canvas.width * crop.width) / 100),
        Math.min(canvas.height - y, (canvas.height * crop.height) / 100)
      )
      output.getContext('2d')!.drawImage(canvas, x, y, output.width, output.height, 0, 0, output.width, output.height)
      return output
    })
  }

  function applyResize(): void {
    const targetW = Math.max(16, Math.min(8000, Math.round(resizeW)))
    const targetH = Math.max(16, Math.min(8000, Math.round(resizeH)))
    if (targetW === dimensions.width && targetH === dimensions.height) return
    void rasterEdit((canvas) => {
      const out = photoCanvas(targetW, targetH)
      const ctx = out.getContext('2d')!
      ctx.imageSmoothingEnabled = true
      ctx.imageSmoothingQuality = 'high'
      ctx.drawImage(canvas, 0, 0, targetW, targetH)
      return out
    })
  }

  function point(event: PointerEvent<HTMLDivElement>): Point {
    const bounds = event.currentTarget.getBoundingClientRect()
    return {
      x: Math.max(0, Math.min(1, (event.clientX - bounds.left) / bounds.width)),
      y: Math.max(0, Math.min(1, (event.clientY - bounds.top) / bounds.height))
    }
  }

  function beginStroke(event: PointerEvent<HTMLDivElement>): void {
    if (busy || event.button !== 0 || compareOriginal) return
    const start = point(event)
    if (selectSeed && tool === 'background') {
      setSeed(start)
      setSelectSeed(false)
      return
    }
    if (tool !== 'draw' && tool !== 'retouch' && tool !== 'measure') return
    if (tool === 'retouch' && event.altKey) {
      setClonePoint(start)
      return
    }
    event.currentTarget.setPointerCapture(event.pointerId)
    strokeId.current = event.pointerId
    stroke.current = [start]
    setPoints([start])
  }

  function endStroke(event: PointerEvent<HTMLDivElement>): void {
    if (strokeId.current !== event.pointerId) return
    strokeId.current = null
    const path = [...stroke.current]
    const selectedBrush = brush
    stroke.current = []
    setPoints([])
    if (tool === 'measure') {
      if (path.length) setMeasurement({ from: path[0]!, to: point(event) })
      return
    }
    const endPoint = point(event)
    void rasterEdit((canvas) => {
      const ctx = canvas.getContext('2d')!
      const radius = brushSize / Math.max(0.01, zoom ?? fit) / 2
      const backup = photoCanvas(canvas.width, canvas.height)
      backup.getContext('2d')!.drawImage(canvas, 0, 0)

      if (selectedBrush === 'arrow' && path.length) {
        const from = { x: path[0]!.x * canvas.width, y: path[0]!.y * canvas.height }
        const to = { x: endPoint.x * canvas.width, y: endPoint.y * canvas.height }
        drawStyledArrowOnCanvas(ctx, from, to, {
          color: ink,
          size: Math.max(4, radius * 0.55),
          style: 'gcp-pro',
          shadow: true
        })
        return
      }

      if (selectedBrush === 'rect' && path.length) {
        const x1 = path[0]!.x * canvas.width
        const y1 = path[0]!.y * canvas.height
        const x2 = endPoint.x * canvas.width
        const y2 = endPoint.y * canvas.height
        ctx.save()
        ctx.strokeStyle = ink
        ctx.lineWidth = Math.max(3, radius * 0.65)
        ctx.shadowColor = 'rgba(0,0,0,0.35)'
        ctx.shadowBlur = 8
        ctx.beginPath()
        ctx.roundRect(Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1), Math.abs(y2 - y1), 8)
        ctx.stroke()
        ctx.restore()
        return
      }

      if (selectedBrush === 'pixelate' && path.length) {
        const x1 = path[0]!.x * canvas.width
        const y1 = path[0]!.y * canvas.height
        const x2 = endPoint.x * canvas.width
        const y2 = endPoint.y * canvas.height
        const rx = Math.max(0, Math.round(Math.min(x1, x2)))
        const ry = Math.max(0, Math.round(Math.min(y1, y2)))
        const rw = Math.max(4, Math.round(Math.abs(x2 - x1)))
        const rh = Math.max(4, Math.round(Math.abs(y2 - y1)))
        const block = Math.max(8, Math.round(radius * 0.85))
        const sw = Math.max(1, Math.ceil(rw / block))
        const sh = Math.max(1, Math.ceil(rh / block))
        const small = photoCanvas(sw, sh)
        const sctx = small.getContext('2d')!
        sctx.imageSmoothingEnabled = false
        sctx.drawImage(backup, rx, ry, rw, rh, 0, 0, sw, sh)
        ctx.save()
        ctx.imageSmoothingEnabled = false
        ctx.drawImage(small, 0, 0, sw, sh, rx, ry, rw, rh)
        ctx.restore()
        return
      }

      ctx.lineCap = 'round'
      ctx.lineJoin = 'round'
      ctx.lineWidth = radius * 2
      ctx.strokeStyle = ink
      if (selectedBrush === 'erase') ctx.globalCompositeOperation = 'destination-out'
      if (selectedBrush === 'highlight') ctx.globalAlpha = 0.35

      if (selectedBrush === 'clone' || selectedBrush === 'soften') {
        const dx = (clonePoint.x - path[0]!.x) * canvas.width
        const dy = (clonePoint.y - path[0]!.y) * canvas.height
        const spacing = Math.max(1, radius / 3)
        for (let index = 0; index < path.length; index++) {
          const from = path[Math.max(0, index - 1)]!
          const to = path[index]!
          const steps = Math.max(
            1,
            Math.ceil(Math.hypot((to.x - from.x) * canvas.width, (to.y - from.y) * canvas.height) / spacing)
          )
          for (let step = 0; step <= steps; step++) {
            const x = (from.x + ((to.x - from.x) * step) / steps) * canvas.width
            const y = (from.y + ((to.y - from.y) * step) / steps) * canvas.height
            ctx.save()
            ctx.beginPath()
            ctx.arc(x, y, radius, 0, Math.PI * 2)
            ctx.clip()
            if (selectedBrush === 'soften') {
              ctx.filter = `blur(${Math.max(2, radius / 3)}px)`
              ctx.drawImage(backup, 0, 0)
            } else {
              ctx.drawImage(backup, -dx, -dy)
            }
            ctx.restore()
          }
        }
      } else {
        ctx.beginPath()
        ctx.moveTo(path[0]!.x * canvas.width, path[0]!.y * canvas.height)
        for (const item of path) ctx.lineTo(item.x * canvas.width, item.y * canvas.height)
        if (path.length === 1) ctx.lineTo(path[0]!.x * canvas.width + 0.01, path[0]!.y * canvas.height)
        ctx.stroke()
      }
    })
  }

  function applyBackground(mode: 'remove' | 'blur' | 'replace'): void {
    void rasterEdit((canvas) => {
      const foreground = backgroundMask(canvas, tolerance, seed)
      if (mode === 'remove') return foreground
      const output = photoCanvas(canvas.width, canvas.height)
      const ctx = output.getContext('2d')!
      if (mode === 'replace') {
        ctx.fillStyle = background
        ctx.fillRect(0, 0, output.width, output.height)
      } else {
        ctx.filter = `blur(${blur}px)`
        ctx.drawImage(canvas, -blur * 2, -blur * 2, canvas.width + blur * 4, canvas.height + blur * 4)
        ctx.filter = 'none'
      }
      ctx.drawImage(foreground, 0, 0)
      return output
    })
  }

  function applyFramePreset(bgId: FrameBackgroundId): void {
    if (bgId === 'none') {
      adjust({ frameBg: 'none', framePadding: 0, frameRadius: 0, frameShadow: 0, frameWindowBar: false })
      return
    }
    adjust({
      frameBg: bgId,
      framePadding: doc.values.framePadding || 48,
      frameRadius: doc.values.frameRadius || 16,
      frameShadow: doc.values.frameShadow || 65
    })
  }

  const scale = zoom ?? fit
  const rotation = (((doc.values.rotation + 180) % 360) + 360) % 360 - 180
  const changeTool = (next: Tool) => {
    setTool(next)
    setSelectSeed(false)
    setCompareOriginal(false)
    if (next !== 'measure') setMeasurement(null)
    if (next === 'draw') setBrush('pen')
    if (next === 'retouch') setBrush('clone')
  }

  const displayedSrc = compareOriginal ? source : preview

  return (
    <section className="photo-editor" aria-label="Editor de imagem">
      <div className="photo-toolbar" role="toolbar" aria-label="Ferramentas de imagem">
        {tools.map(({ id, label, icon: Icon }) => (
          <button
            type="button"
            key={id}
            title={label}
            aria-label={label}
            aria-pressed={tool === id}
            onClick={() => changeTool(id)}
          >
            <Icon size={17} />
            <span>{label}</span>
          </button>
        ))}
      </div>

      <div className="photo-stage">
        <div className="photo-view-controls">
          <div className="photo-control-cluster">
            <button type="button" title="Diminuir zoom" aria-label="Diminuir zoom" onClick={() => setZoom(Math.max(0.05, scale / 1.25))}>
              <ZoomOut size={16} />
            </button>
            <output>{Math.round(scale * 100)}%</output>
            <button type="button" title="Aumentar zoom" aria-label="Aumentar zoom" onClick={() => setZoom(Math.min(8, scale * 1.25))}>
              <ZoomIn size={16} />
            </button>
            <button type="button" title="Tamanho real (1:1)" aria-label="Tamanho real" onClick={() => setZoom(1)}>
              1:1
            </button>
            <button type="button" title="Ajustar à tela" aria-label="Ajustar à tela" onClick={() => setZoom(null)}>
              <Scan size={16} />
            </button>
          </div>

          <i />

          <div className="photo-control-cluster">
            <button type="button" title="Desfazer" aria-label="Desfazer edição" disabled={!history.undo.length || busy} onClick={() => moveHistory('undo')}>
              <Undo2 size={16} />
            </button>
            <button type="button" title="Refazer" aria-label="Refazer edição" disabled={!history.redo.length || busy} onClick={() => moveHistory('redo')}>
              <Redo2 size={16} />
            </button>
            <button
              type="button"
              title="Restaurar original"
              aria-label="Restaurar original"
              disabled={busy}
              onClick={() => {
                commit({ url: source, values: { ...originalPhoto } })
                setCrop(undefined)
                setCompareOriginal(false)
              }}
            >
              <RotateCcw size={16} />
            </button>
          </div>

          <div className="photo-control-cluster right">
            <button
              type="button"
              className={compareOriginal ? 'active' : ''}
              title="Comparar com original"
              onClick={() => setCompareOriginal((current) => !current)}
            >
              <Columns2 size={15} />
              <span>{compareOriginal ? 'Original' : 'Comparar'}</span>
            </button>
            {onOcr && (
              <button type="button" title="Extrair texto (OCR)" onClick={onOcr}>
                <ScanText size={15} />
                <span>OCR</span>
              </button>
            )}
            {onCopy && (
              <button type="button" title="Copiar imagem editada" onClick={onCopy}>
                <Copy size={15} />
                <span>Copiar</span>
              </button>
            )}
          </div>
        </div>

        <div className="photo-viewport" ref={viewport}>
          {displayedSrc && (
            <div className="photo-image-frame" style={{ width: dimensions.width * scale, height: dimensions.height * scale }}>
              {tool === 'crop' && !compareOriginal ? (
                <ReactCrop crop={crop} aspect={aspect} ruleOfThirds onChange={(_, percent) => setCrop(percent)}>
                  <img src={displayedSrc} alt={name} draggable={false} />
                </ReactCrop>
              ) : (
                <div
                  className={
                    !compareOriginal && (tool === 'draw' || tool === 'retouch' || tool === 'measure' || selectSeed)
                      ? 'photo-paint active'
                      : 'photo-paint'
                  }
                  onPointerDown={beginStroke}
                  onPointerMove={(event) => {
                    if (strokeId.current === event.pointerId) {
                      stroke.current.push(point(event))
                      setPoints([...stroke.current])
                    }
                  }}
                  onPointerUp={endStroke}
                  onPointerCancel={() => {
                    strokeId.current = null
                    stroke.current = []
                    setPoints([])
                  }}
                >
                  <img src={displayedSrc} alt={name} draggable={false} />

                  {points.length > 0 && tool !== 'measure' && (brush === 'arrow' || brush === 'rect' || brush === 'pixelate') ? (
                    <svg viewBox="0 0 1000 1000" preserveAspectRatio="none" aria-hidden>
                      {brush === 'arrow' ? (
                        <line
                          x1={points[0]!.x * 1000}
                          y1={points[0]!.y * 1000}
                          x2={points.at(-1)!.x * 1000}
                          y2={points.at(-1)!.y * 1000}
                          stroke={ink}
                          vectorEffect="non-scaling-stroke"
                          strokeWidth={Math.max(4, brushSize * 0.45)}
                          strokeLinecap="round"
                        />
                      ) : (
                        <rect
                          x={Math.min(points[0]!.x, points.at(-1)!.x) * 1000}
                          y={Math.min(points[0]!.y, points.at(-1)!.y) * 1000}
                          width={Math.abs(points.at(-1)!.x - points[0]!.x) * 1000}
                          height={Math.abs(points.at(-1)!.y - points[0]!.y) * 1000}
                          fill={brush === 'pixelate' ? 'rgba(95,66,235,0.22)' : 'none'}
                          stroke={ink}
                          strokeDasharray={brush === 'pixelate' ? '6 4' : undefined}
                          vectorEffect="non-scaling-stroke"
                          strokeWidth={Math.max(2, brushSize * 0.3)}
                        />
                      )}
                    </svg>
                  ) : (
                    points.length > 0 &&
                    tool !== 'measure' && (
                      <svg viewBox="0 0 1000 1000" preserveAspectRatio="none" aria-hidden>
                        <polyline
                          points={points.map((p) => `${p.x * 1000},${p.y * 1000}`).join(' ')}
                          fill="none"
                          stroke={brush === 'erase' ? '#ffffff' : ink}
                          strokeOpacity={brush === 'highlight' ? 0.35 : 0.85}
                          vectorEffect="non-scaling-stroke"
                          strokeWidth={brushSize}
                          strokeLinecap="round"
                          strokeLinejoin="round"
                        />
                      </svg>
                    )
                  )}

                  {(measurement || (tool === 'measure' && points.length > 0)) &&
                    (() => {
                      const line = tool === 'measure' && points.length ? { from: points[0]!, to: points.at(-1)! } : measurement!
                      return (
                        <svg viewBox={`0 0 ${dimensions.width} ${dimensions.height}`} aria-label="Medicao em centimetros">
                          <MeasurementLine
                            from={{ x: line.from.x * dimensions.width, y: line.from.y * dimensions.height }}
                            to={{ x: line.to.x * dimensions.width, y: line.to.y * dimensions.height }}
                            color={ink}
                            size={Math.max(2, dimensions.width / 600)}
                            pixelsPerCm={pixelsPerCm}
                          />
                        </svg>
                      )
                    })()}
                  {tool === 'background' && <span className="photo-seed" style={{ left: `${seed.x * 100}%`, top: `${seed.y * 100}%` }} />}
                  {tool === 'retouch' && brush === 'clone' && (
                    <span className="photo-seed clone" style={{ left: `${clonePoint.x * 100}%`, top: `${clonePoint.y * 100}%` }} />
                  )}
                </div>
              )}
            </div>
          )}
          {!preview && !error && <span className="photo-loading">Carregando imagem…</span>}
        </div>

        <div className="photo-status">
          <span>
            {dimensions.width} × {dimensions.height} px
          </span>
          <span role="status">{busy ? 'Aplicando edição…' : compareOriginal ? 'Visualizando original' : error || name}</span>
        </div>
      </div>

      <aside className="photo-properties" aria-label="Propriedades da imagem">
        <div className="photo-properties-scroll">
          <h3>{tools.find((item) => item.id === tool)?.label}</h3>
          <fieldset disabled={busy}>
            {tool === 'measure' && (
              <>
                <label>
                  Escala (px por cm)
                  <input
                    aria-label="Escala da imagem"
                    type="number"
                    min="0.01"
                    max="1000000"
                    step="0.01"
                    value={Number(pixelsPerCm.toFixed(6))}
                    onChange={(event) => {
                      const value = Number(event.target.value)
                      if (validMeasureScale(value)) setPixelsPerCm(value)
                    }}
                  />
                </label>
                <label>
                  Referencia conhecida (cm)
                  <input
                    aria-label="Referencia da imagem em cm"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={referenceCm}
                    onChange={(event) => setReferenceCm(Number(event.target.value))}
                  />
                </label>
                <button
                  type="button"
                  className="photo-wide"
                  disabled={!measurement || !(referenceCm > 0)}
                  onClick={() => {
                    if (!measurement) return
                    const value =
                      Math.hypot(
                        (measurement.to.x - measurement.from.x) * dimensions.width,
                        (measurement.to.y - measurement.from.y) * dimensions.height
                      ) / referenceCm
                    if (validMeasureScale(value)) setPixelsPerCm(value)
                  }}
                >
                  Calibrar pela medida
                </button>
                <label>
                  Cor da medida
                  <input aria-label="Cor da medida" type="color" value={ink} onChange={(event) => setInk(event.target.value)} />
                </label>
                <p className="photo-note">96 px/pol por padrao. Calibre para medidas fisicas reais.</p>
                {measurement && (
                  <output aria-label="Distancia medida">
                    {measureLabel(
                      { x: measurement.from.x * dimensions.width, y: measurement.from.y * dimensions.height },
                      { x: measurement.to.x * dimensions.width, y: measurement.to.y * dimensions.height },
                      pixelsPerCm
                    )}
                  </output>
                )}
                <button
                  type="button"
                  className="photo-wide primary"
                  disabled={!measurement}
                  onClick={() => {
                    if (!measurement) return
                    const line = measurement
                    void rasterEdit((canvas) => {
                      const from = { x: line.from.x * canvas.width, y: line.from.y * canvas.height }
                      const to = { x: line.to.x * canvas.width, y: line.to.y * canvas.height }
                      drawMeasurement(
                        canvas.getContext('2d')!,
                        from,
                        to,
                        measureLabel(from, to, pixelsPerCm),
                        ink,
                        Math.max(2, canvas.width / 600)
                      )
                    })
                  }}
                >
                  Aplicar medida
                </button>
                <button type="button" className="photo-wide" disabled={!measurement} onClick={() => setMeasurement(null)}>
                  Cancelar medida
                </button>
              </>
            )}

            {tool === 'crop' && (
              <>
                <label>
                  Proporção
                  <select
                    aria-label="Proporção do recorte"
                    value={aspect || 0}
                    onChange={(event) => {
                      const ratio = Number(event.target.value) || undefined
                      setAspect(ratio)
                      if (!ratio) return
                      const height = Math.min(90, (90 * dimensions.width) / (ratio * dimensions.height))
                      const width = (height * ratio * dimensions.height) / dimensions.width
                      setCrop({ unit: '%', x: (100 - width) / 2, y: (100 - height) / 2, width, height })
                    }}
                  >
                    <option value={0}>Livre</option>
                    <option value={1}>1:1</option>
                    <option value={4 / 3}>4:3</option>
                    <option value={3 / 2}>3:2</option>
                    <option value={16 / 9}>16:9</option>
                    <option value={9 / 16}>9:16</option>
                    <option value={4 / 5}>4:5</option>
                  </select>
                </label>
                <div className="photo-button-row">
                  <button type="button" title="Girar à esquerda" aria-label="Girar à esquerda" onClick={() => adjust({ rotation: doc.values.rotation - 90 })}>
                    <RotateCcw size={17} />
                  </button>
                  <button type="button" title="Girar à direita" aria-label="Girar à direita" onClick={() => adjust({ rotation: doc.values.rotation + 90 })}>
                    <RotateCw size={17} />
                  </button>
                  <button
                    type="button"
                    title="Espelhar horizontalmente"
                    aria-label="Espelhar horizontalmente"
                    onClick={() => adjust({ flipHorizontal: !doc.values.flipHorizontal })}
                  >
                    <FlipHorizontal2 size={17} />
                  </button>
                  <button
                    type="button"
                    title="Espelhar verticalmente"
                    aria-label="Espelhar verticalmente"
                    onClick={() => adjust({ flipVertical: !doc.values.flipVertical })}
                  >
                    <FlipVertical2 size={17} />
                  </button>
                </div>
                <label>
                  Endireitar <output>{rotation}°</output>
                  <input
                    aria-label="Endireitar"
                    type="range"
                    min={-180}
                    max={180}
                    step={0.5}
                    value={rotation}
                    onDoubleClick={() => adjust({ rotation: 0 })}
                    onChange={(event) => adjust({ rotation: Number(event.target.value) }, 'rotation')}
                  />
                </label>
                <div className="photo-button-row">
                  <button type="button" className="primary" disabled={!crop} onClick={applyCrop}>
                    <Check size={16} />
                    Aplicar recorte
                  </button>
                  <button type="button" title="Cancelar recorte" aria-label="Cancelar recorte" onClick={() => setCrop(undefined)}>
                    <X size={16} />
                  </button>
                </div>

                <div className="photo-divider" />
                <p className="photo-section-label">Redimensionar imagem</p>
                <div className="photo-resize-row">
                  <label>
                    L (px)
                    <input
                      type="number"
                      min={16}
                      max={8000}
                      value={resizeW}
                      onChange={(event) => {
                        const w = Number(event.target.value)
                        setResizeW(w)
                        if (resizeLock && dimensions.width > 0) {
                          setResizeH(Math.max(16, Math.round((w * dimensions.height) / dimensions.width)))
                        }
                      }}
                    />
                  </label>
                  <button
                    type="button"
                    className={resizeLock ? 'photo-lock-btn active' : 'photo-lock-btn'}
                    title={resizeLock ? 'Proporção travada' : 'Proporção livre'}
                    onClick={() => setResizeLock((current) => !current)}
                  >
                    {resizeLock ? <Lock size={14} /> : <Unlock size={14} />}
                  </button>
                  <label>
                    A (px)
                    <input
                      type="number"
                      min={16}
                      max={8000}
                      value={resizeH}
                      onChange={(event) => {
                        const h = Number(event.target.value)
                        setResizeH(h)
                        if (resizeLock && dimensions.height > 0) {
                          setResizeW(Math.max(16, Math.round((h * dimensions.width) / dimensions.height)))
                        }
                      }}
                    />
                  </label>
                </div>
                <button type="button" className="photo-wide" onClick={applyResize}>
                  Aplicar redimensionamento
                </button>
              </>
            )}

            {tool === 'light' && (
              <>
                <button
                  type="button"
                  className="photo-wide"
                  onClick={() => adjust({ brightness: 5, contrast: 12, saturation: 8, shadows: 12, highlights: -10 })}
                >
                  <WandSparkles size={16} />
                  Aprimorar automaticamente
                </button>
                {sliders.map(([key, label]) => (
                  <label key={key}>
                    {label}
                    <output>{doc.values[key]}</output>
                    <input
                      aria-label={label}
                      type="range"
                      min={key === 'vignette' ? 0 : -100}
                      max={100}
                      value={doc.values[key]}
                      onDoubleClick={() => adjust({ [key]: 0 })}
                      onChange={(event) => adjust({ [key]: Number(event.target.value) }, key)}
                    />
                  </label>
                ))}
              </>
            )}

            {tool === 'filters' && (
              <>
                <button
                  type="button"
                  className="photo-wide"
                  onClick={() => adjust({ brightness: 5, contrast: 12, saturation: 8, shadows: 12, highlights: -10 })}
                >
                  <WandSparkles size={16} />
                  Aprimorar
                </button>
                <div className="photo-filter-grid">
                  {presets.map(([id, label]) => (
                    <button
                      type="button"
                      key={id}
                      className={doc.values.filterPreset === id ? 'active' : ''}
                      onClick={() => adjust({ filterPreset: id })}
                    >
                      <img className={`filter-${id}`} src={source} alt="" />
                      <span>{label}</span>
                    </button>
                  ))}
                </div>
              </>
            )}

            {tool === 'frame' && (
              <>
                <p className="photo-note">Transforme sua captura em apresentação pronta para redes, slides e documentação.</p>
                <div className="photo-frame-grid">
                  {FRAME_BACKGROUNDS.map((bg) => (
                    <button
                      type="button"
                      key={bg.id}
                      className={doc.values.frameBg === bg.id ? 'photo-frame-swatch active' : 'photo-frame-swatch'}
                      onClick={() => applyFramePreset(bg.id)}
                    >
                      <span
                        className="photo-frame-chip"
                        style={{
                          background: bg.id === 'solid' ? doc.values.frameSolidColor : bg.css
                        }}
                      />
                      <small>{bg.label}</small>
                    </button>
                  ))}
                </div>
                {doc.values.frameBg === 'solid' && (
                  <label>
                    Cor do fundo
                    <input
                      type="color"
                      value={doc.values.frameSolidColor}
                      onChange={(event) => adjust({ frameSolidColor: event.target.value }, 'frameColor')}
                    />
                  </label>
                )}
                <label>
                  Margem <output>{doc.values.framePadding} px</output>
                  <input
                    type="range"
                    min={0}
                    max={140}
                    value={doc.values.framePadding}
                    onChange={(event) => adjust({ framePadding: Number(event.target.value) }, 'framePadding')}
                  />
                </label>
                <label>
                  Cantos <output>{doc.values.frameRadius} px</output>
                  <input
                    type="range"
                    min={0}
                    max={36}
                    value={doc.values.frameRadius}
                    onChange={(event) => adjust({ frameRadius: Number(event.target.value) }, 'frameRadius')}
                  />
                </label>
                <label>
                  Sombra <output>{doc.values.frameShadow}%</output>
                  <input
                    type="range"
                    min={0}
                    max={100}
                    value={doc.values.frameShadow}
                    onChange={(event) => adjust({ frameShadow: Number(event.target.value) }, 'frameShadow')}
                  />
                </label>
                <label className="photo-check-row">
                  <input
                    type="checkbox"
                    checked={doc.values.frameWindowBar}
                    onChange={(event) => adjust({ frameWindowBar: event.target.checked })}
                  />
                  <span>Barra de janela estilo estúdio</span>
                </label>
              </>
            )}

            {(tool === 'draw' || tool === 'retouch') && (
              <>
                <div className="photo-button-row">
                  {(tool === 'draw'
                    ? [
                        { id: 'pen', label: 'Caneta', icon: Pen },
                        { id: 'highlight', label: 'Marca-texto', icon: Highlighter },
                        { id: 'arrow', label: 'Seta', icon: ArrowUpRight },
                        { id: 'rect', label: 'Retângulo', icon: Square },
                        { id: 'erase', label: 'Borracha', icon: Eraser }
                      ]
                    : [
                        { id: 'clone', label: 'Clonar', icon: Stamp },
                        { id: 'soften', label: 'Suavizar', icon: Brush },
                        { id: 'pixelate', label: 'Pixelar', icon: Grid2x2 }
                      ]
                  ).map(({ id, label, icon: Icon }) => (
                    <button
                      type="button"
                      key={id}
                      title={label}
                      aria-label={label}
                      className={brush === id ? 'active' : ''}
                      onClick={() => setBrush(id as BrushKind)}
                    >
                      <Icon size={17} />
                    </button>
                  ))}
                </div>
                {tool === 'draw' && (
                  <>
                    <div className="photo-swatch-row">
                      {inkSwatches.map((swatch) => (
                        <button
                          type="button"
                          key={swatch}
                          className={ink.toLowerCase() === swatch.toLowerCase() ? 'photo-ink-dot active' : 'photo-ink-dot'}
                          style={{ background: swatch }}
                          title={swatch}
                          onClick={() => setInk(swatch)}
                        />
                      ))}
                    </div>
                    <label>
                      Cor
                      <input aria-label="Cor da marcação" type="color" value={ink} onChange={(event) => setInk(event.target.value)} />
                    </label>
                  </>
                )}
                <label>
                  Tamanho do pincel
                  <output>{brushSize} px</output>
                  <input
                    aria-label="Tamanho do pincel"
                    type="range"
                    min={2}
                    max={100}
                    value={brushSize}
                    onChange={(event) => setBrushSize(Number(event.target.value))}
                  />
                </label>
                {tool === 'retouch' && brush === 'clone' && (
                  <p className="photo-note">Alt + clique define a origem da clonagem. Retoque local instantâneo.</p>
                )}
                {tool === 'retouch' && brush === 'pixelate' && (
                  <p className="photo-note">Arraste sobre áreas sensíveis para aplicar mosaico de privacidade.</p>
                )}
              </>
            )}

            {tool === 'background' && (
              <>
                <button
                  type="button"
                  className={selectSeed ? 'photo-wide active' : 'photo-wide'}
                  onClick={() => setSelectSeed(!selectSeed)}
                >
                  Selecionar cor de fundo
                </button>
                <label>
                  Tolerância
                  <output>{tolerance}%</output>
                  <input
                    aria-label="Tolerância do fundo"
                    type="range"
                    min={1}
                    max={65}
                    value={tolerance}
                    onChange={(event) => setTolerance(Number(event.target.value))}
                  />
                </label>
                <button type="button" className="photo-wide" onClick={() => applyBackground('remove')}>
                  Remover fundo
                </button>
                <label>
                  Desfoque
                  <output>{blur} px</output>
                  <input
                    aria-label="Desfoque de fundo"
                    type="range"
                    min={2}
                    max={50}
                    value={blur}
                    onChange={(event) => setBlur(Number(event.target.value))}
                  />
                </label>
                <button type="button" className="photo-wide" onClick={() => applyBackground('blur')}>
                  Desfocar fundo
                </button>
                <label>
                  Cor de substituição
                  <input aria-label="Cor de substituição" type="color" value={background} onChange={(event) => setBackground(event.target.value)} />
                </label>
                <button type="button" className="photo-wide" onClick={() => applyBackground('replace')}>
                  Substituir fundo
                </button>
                <p className="photo-note">Seleção de área contínua por cor. Refine as bordas com a borracha em Marcação.</p>
              </>
            )}
          </fieldset>
        </div>

        <div className="photo-save-actions">
          <button type="button" className="photo-wide" disabled={busy} onClick={onLayer}>
            <Layers size={16} />
            Adicionar como camada
          </button>
          <button type="button" className="photo-wide primary" disabled={busy || !preview} onClick={onSave}>
            <Save size={16} />
            Salvar cópia na biblioteca
          </button>
        </div>
      </aside>
    </section>
  )
})
