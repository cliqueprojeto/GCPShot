import { useEffect, useMemo, useRef, useState } from 'react'
import type {
  AppSettings,
  ArrowStyle,
  CaptureAction,
  ShapeAction,
  CaptureExportPayload,
  CaptureImagePayload,
  CaptureMode,
  CaptureRect,
  CaptureSegment,
  NumStampStyle,
  SettingsShortcutKey,
  ShapeFillMode,
  StrokeLineStyle,
  TextBackgroundMode
} from '../shared/capture'
import { LiveColorOverlay } from './LiveColorOverlay'
import { defaultAppSettings } from '../shared/capture'
import type { AppLanguage } from '../shared/i18n'
import { t } from '../shared/i18n'
import { applyThemeToDocument } from '../shared/themes'
import type { UpdateStatus } from '../shared/updates'
import type { Palette as ColorLabPalette } from '../shared/colors'
import { cleanOcrText, type OcrResult } from '../shared/ocr'
import packageJson from '../../package.json'
import appIcon from '../../build/icon.png'
import {
  ArrowUpRight,
  CopyPlus,
  Crop,
  Crosshair,
  GripVertical,
  Images,
  Layers,
  Monitor,
  Palette,
  Pencil,
  Pipette,
  Scan,
  ScanText,
  ScrollText,
  SlidersHorizontal,
  Sparkles,
  SquareDashed,
  Trash2
} from 'lucide-react'
import { WorkspaceShell } from './WorkspaceShell'
import { ContributionPanel } from './ContributionPanel'
import { SupportModal } from './SupportModal'
import { OcrModal, preprocessImageForOcr } from './OcrModal'
import { CaptureSubOptions, type StampPreset, type StampTone } from './CaptureSubOptions'
import {
  buildCurvedArrowGeometry,
  buildGcpProArrowPolygon,
  buildWideArrowPolygon,
  dashArrayForLineStyle,
  drawStyledArrowOnCanvas,
  findNearestAnchor,
  getAllConnectorAnchors,
  svgDashArrayForLineStyle,
  syncConnectedArrows,
  type AnchorPoint
} from './annotationRenderer'
import {
  getActionBounds,
  getActionHandles,
  hitTestActions,
  hitTestElementHandle,
  resizeActionByHandle,
  type ElementHandleId
} from './actionManipulation'
import { Studio } from './Studio'
import { ColorLab } from './ColorLab'
import {
  clampToolbarPosition,
  cursorForResizeHandle,
  eventMatchesShortcut,
  getSelectionHandlePositions,
  getSelectionResizeHandle,
  getToolbarPositionForRect,
  resizeSelectionRect,
  type Point,
  type ResizeHandle
} from './captureUtils'
import { ActionIcon, ToolIcon, type EditorTool } from './icons'
import { SettingsPanel, type SettingsTab } from './SettingsPanel'
import { defaultPixelsPerCm, drawMeasurement, measureLabel, validMeasureScale } from '../shared/measurement'
import { MeasurementLine } from './MeasurementLine'

type PendingText = {
  tool: 'text' | 'bubble' | 'stamp'
  at: Point
  value: string
  editingActionId?: string
}
type ElementDragState = {
  mode: 'move' | 'resize'
  actionId: string
  handle?: ElementHandleId
  startPoint: Point
  originAction: CaptureAction
  moved?: boolean
}
type ToolbarMenu = 'shapes' | 'colors' | 'size' | 'tool-options' | 'measure' | null
type SelectionAdjustState = {
  handle: ResizeHandle
  startPoint: Point
  originRect: CaptureRect
  originActions: CaptureAction[]
}

const isCaptureMode = new URLSearchParams(window.location.search).get('capture') === '1'
const isLiveColorMode = new URLSearchParams(window.location.search).get('livecolor') === '1'
const isStudioMode = new URLSearchParams(window.location.search).get('studio') === '1'
const initialColorView = new URLSearchParams(window.location.search).has('palettes') ? 'palettes' : new URLSearchParams(window.location.search).has('colors') ? 'colors' : null
const initialCaptureMode = (new URLSearchParams(window.location.search).get('mode') ?? 'region') as CaptureMode

const palettes = {
  Destaque: ['#ef4444', '#f97316', '#facc15', '#10b981', '#2563eb', '#ffffff', '#0f172a'],
  GCP: ['#7b2ff7', '#d94cff', '#3b82f6', '#06b6d4', '#f59e0b', '#ffffff', '#111827'],
  'Mapa Mental': ['#8b5cf6', '#0ea5e9', '#10b981', '#f43f5e', '#f59e0b', '#ec4899', '#64748b'],
  Editorial: ['#be123c', '#c2410c', '#ca8a04', '#047857', '#0369a1', '#f8fafc', '#1e293b'],
  Neon: ['#00f5d4', '#ff2a85', '#a3e635', '#a855f7', '#fbbf24', '#f8fafc', '#09090b']
}

const toolOptions = [
  'select',
  'move',
  'pen',
  'arrow',
  'magnifier',
  'blur',
  'pixelate',
  'text',
  'bubble',
  'stamp',
  'numStamp'
] as const
const shapeOptions = ['rect', 'ellipse', 'line', 'star'] as const
const stampPresets: readonly StampPreset[] = [
  { label: 'APROVADO', tone: 'approved' },
  { label: 'REVISAR', tone: 'review' },
  { label: 'CONFIDENCIAL', tone: 'private' },
  { label: 'ATENÇÃO', tone: 'warning' },
  { label: 'GCP', tone: 'custom' }
] as const

const toolsWithOptions: EditorTool[] = [
  'pen',
  'arrow',
  'rect',
  'ellipse',
  'line',
  'star',
  'text',
  'bubble',
  'stamp',
  'numStamp',
  'magnifier',
  'blur',
  'pixelate'
]
const toolsWithOutlineToggle: EditorTool[] = ['blur', 'pixelate', 'magnifier']

function getMagnifierCornerRadius(
  action: { magnifierMode?: 'ellipse' | 'rectangle'; magnifierCornerRadius?: number; magnifierRounded?: boolean },
  width: number,
  height: number
): number {
  if (action.magnifierMode !== 'rectangle') {
    return 0
  }

  if (typeof action.magnifierCornerRadius === 'number') {
    return Math.min(action.magnifierCornerRadius, width / 2, height / 2)
  }

  if (action.magnifierRounded) {
    return Math.min(22, width / 5, height / 5)
  }

  return 0
}

function clampMagnifierAnchor(anchor: Point, rect: CaptureRect, width: number, height: number): Point {
  return {
    x: Math.max(rect.x, Math.min(anchor.x, rect.x + rect.width - width)),
    y: Math.max(rect.y, Math.min(anchor.y, rect.y + rect.height - height))
  }
}

function magnifierAnchorFromPoint(point: Point, rect: CaptureRect, width: number, height: number): Point {
  return clampMagnifierAnchor(
    {
      x: point.x - width / 2,
      y: point.y - height / 2
    },
    rect,
    width,
    height
  )
}

async function compositeCaptureSegments(segments: CaptureSegment[], width: number, height: number): Promise<string> {
  const scale = Math.max(1, ...segments.map((segment) => (segment.pixelWidth ?? segment.width) / segment.width))
  const canvas = document.createElement('canvas')
  canvas.width = Math.max(1, Math.round(width * scale))
  canvas.height = Math.max(1, Math.round(height * scale))
  const context = canvas.getContext('2d')

  if (!context) {
    return segments[0]?.dataUrl ?? ''
  }

  for (const segment of segments) {
    const image = new Image()
    image.src = segment.dataUrl
    await image.decode()
    context.drawImage(image, segment.x * scale, segment.y * scale, segment.width * scale, segment.height * scale)
  }

  return canvas.toDataURL('image/png')
}

function createRect(start: Point, end: Point): CaptureRect {
  const x = Math.min(start.x, end.x)
  const y = Math.min(start.y, end.y)

  return {
    x,
    y,
    width: Math.abs(end.x - start.x),
    height: Math.abs(end.y - start.y)
  }
}

const editorToolShortcutMap: Array<[SettingsShortcutKey, EditorTool]> = [
  ['selectShortcut', 'select'],
  ['moveShortcut', 'move'],
  ['penShortcut', 'pen'],
  ['arrowShortcut', 'arrow'],
  ['magnifierShortcut', 'magnifier'],
  ['blurShortcut', 'blur'],
  ['pixelateShortcut', 'pixelate'],
  ['textShortcut', 'text'],
  ['bubbleShortcut', 'bubble'],
  ['stampShortcut', 'stamp'],
  ['numStampShortcut', 'numStamp'],
  ['rectShortcut', 'rect'],
  ['ellipseShortcut', 'ellipse'],
  ['lineShortcut', 'line'],
  ['starShortcut', 'star']
]

const editorToolToShortcutKey = Object.fromEntries(
  editorToolShortcutMap.map(([shortcutKey, editorTool]) => [editorTool, shortcutKey])
) as Partial<Record<EditorTool, SettingsShortcutKey>>

function formatTooltip(label: string, shortcut?: string): string {
  return shortcut ? `${label} (${shortcut})` : label
}

function toolTooltip(language: AppLanguage, tool: EditorTool, settings: AppSettings): string {
  const shortcutKey = editorToolToShortcutKey[tool]
  return formatTooltip(toolLabel(language, tool), shortcutKey ? settings[shortcutKey] : undefined)
}

function actionTooltip(
  language: AppLanguage,
  labelKey: Parameters<typeof t>[1],
  shortcutKey: SettingsShortcutKey,
  settings: AppSettings
): string {
  return formatTooltip(t(language, labelKey), settings[shortcutKey])
}

function toolLabel(language: AppLanguage, tool: EditorTool): string {
  if (tool === 'measure') return 'Medir distancia (cm)'
  const map: Partial<Record<EditorTool, Parameters<typeof t>[1]>> = {
    select: 'toolSelect',
    move: 'toolMove',
    pen: 'toolPen',
    arrow: 'toolArrow',
    magnifier: 'toolMagnifier',
    blur: 'toolBlur',
    pixelate: 'toolPixelate',
    text: 'toolText',
    bubble: 'toolBubble',
    stamp: 'toolStamp',
    numStamp: 'toolNumStamp',
    rect: 'toolRect',
    ellipse: 'toolEllipse',
    line: 'toolLine',
    star: 'toolStar'
  }

  const key = map[tool]
  return key ? t(language, key) : tool
}

function hexWithAlpha(hex: string, alpha: number): string {
  const clean = hex.replace('#', '')
  if (clean.length === 6) {
    const r = parseInt(clean.slice(0, 2), 16)
    const g = parseInt(clean.slice(2, 4), 16)
    const b = parseInt(clean.slice(4, 6), 16)
    return `rgba(${r}, ${g}, ${b}, ${alpha})`
  }
  return hex
}

function Landing(): JSX.Element {
  const [view, setView] = useState<'home' | 'studio' | 'colors' | 'palettes'>(initialColorView ?? (isStudioMode ? 'studio' : 'home'))
  const [settings, setSettings] = useState<AppSettings>(defaultAppSettings)
  const [settingsOpen, setSettingsOpen] = useState(false)
  const [supportOpen, setSupportOpen] = useState(false)
  const [settingsTab, setSettingsTab] = useState<SettingsTab>('general')
  const [recordingShortcut, setRecordingShortcut] = useState<SettingsShortcutKey | null>(null)
  const [updateStatus, setUpdateStatus] = useState<UpdateStatus | null>(null)
  const [status, setStatus] = useState('')
  const [recent, setRecent] = useState<import('../shared/studio').StoredCapture[]>([])
  const language = settings.language

  useEffect(() => {
    void window.gcpshot.getSettings().then((loaded) => {
      setSettings(loaded)
      applyThemeToDocument(loaded.theme)
    })
    void window.gcpshot.getUpdateStatus().then(setUpdateStatus).catch(() => {})
    const offSettings = window.gcpshot.onSettingsUpdated((next) => {
      setSettings(next)
      applyThemeToDocument(next.theme)
    })
    const offUpdates = window.gcpshot.onUpdateStatus(setUpdateStatus)
    return () => {
      offSettings()
      offUpdates()
    }
  }, [])

  useEffect(() => {
    applyThemeToDocument(settings.theme)
  }, [settings.theme])

  useEffect(() => { setStatus(t(language, 'readyToCapture', { shortcut: settings.captureShortcut })) }, [language, settings.captureShortcut])
  useEffect(() => window.gcpshot.onOpenSettings(() => setSettingsOpen(true)), [])
  useEffect(() => window.gcpshot.onOpenStudio(() => { setSettingsOpen(false); setView('studio') }), [])
  useEffect(() => window.gcpshot.onOpenColors((next) => { setSettingsOpen(false); setView(next) }), [])
  useEffect(() => {
    if (view === 'home') void window.gcpshot.getStoredCaptures().then((images) => setRecent(images.slice(0, 3))).catch(() => {})
  }, [view])

  async function startCapture(mode: CaptureMode): Promise<void> {
    const result = await window.gcpshot.beginCapture(mode)
    if (!result.ok) setStatus(result.error ?? t(language, 'copyFailed'))
  }
  async function liveColor(): Promise<void> {
    const result = await window.gcpshot.pickColor()
    if (result.error) setStatus(result.error)
  }
  async function updateSetting(patch: Partial<AppSettings>): Promise<void> {
    const next = await window.gcpshot.updateSettings(patch)
    setSettings(next)
    applyThemeToDocument(next.theme)
    setStatus(t(language, 'settingsUpdated'))
  }
  async function resetSettings(): Promise<void> {
    const next = await window.gcpshot.resetSettings()
    setSettings(next)
    applyThemeToDocument(next.theme)
    setRecordingShortcut(null)
    setStatus(t(language, 'settingsReset'))
  }

  const tools = [
    { title: 'Capturar região', detail: 'Seleção livre com setas curvas, conectores e anotações', shortcut: settings.captureShortcut, icon: Scan, tone: 'primary', action: () => void startCapture('region') },
    { title: 'Tela inteira', detail: 'Capture o monitor completo sem bordas', shortcut: settings.fullscreenShortcut, icon: Monitor, tone: 'screen', action: () => void startCapture('fullscreen') },
    { title: 'Página inteira (Rolagem)', detail: 'Rola sites/apps até o final com costura automática', shortcut: settings.scrollCaptureShortcut, icon: ScrollText, tone: 'studio', action: () => void startCapture('scroll') },
    { title: 'Capturar texto (OCR)', detail: 'Escaneia e copia o texto automaticamente', shortcut: settings.ocrShortcut, icon: ScanText, tone: 'ocr', action: () => void startCapture('ocr') },
    { title: 'Estúdio de imagem', detail: 'Molduras, filtros, PDF com OCR e camadas', shortcut: settings.studioShortcut, icon: Images, tone: 'studio', action: () => setView('studio') },
    { title: 'Color Lab', detail: 'Cores, harmonias e contraste WCAG', shortcut: '', icon: Pipette, tone: 'color', action: () => setView('colors') },
    { title: 'Minhas Paletas', detail: 'Sua biblioteca de cores em JSON e CSS', shortcut: '', icon: Palette, tone: 'palette', action: () => setView('palettes') },
    { title: 'Live Color', detail: 'Conta-gotas com lupa em tempo real', shortcut: settings.liveColorShortcut, icon: Crosshair, tone: 'live', action: () => void liveColor() }
  ]

  return <>
    <WorkspaceShell
      view={view}
      version={packageJson.version}
      shortcut={settings.liveColorShortcut}
      language={language}
      themeId={settings.theme}
      updateStatus={updateStatus}
      onNavigate={setView}
      onLiveColor={() => void liveColor()}
      onQuickOcr={() => void startCapture('ocr')}
      onSettings={() => setSettingsOpen(true)}
      onOpenSupport={() => setSupportOpen(true)}
      onLanguageChange={(nextLang) => void updateSetting({ language: nextLang })}
      onThemeChange={(nextTheme) => void updateSetting({ theme: nextTheme })}
      onInstallUpdate={() => void window.gcpshot.installUpdate().catch(() => setSettingsOpen(true))}
    >
      {view === 'studio' ? <Studio language={language} settings={settings} onBack={() => setView('home')} onOpenSettings={() => setSettingsOpen(true)} />
        : view === 'colors' || view === 'palettes' ? <ColorLab view={view} shortcut={settings.liveColorShortcut} onNavigate={setView} onSettings={() => setSettingsOpen(true)} />
        : <main className="workspace-home">
          <header className="workspace-page-heading">
            <div>
              <small>SEU WORKSPACE</small>
              <h1>O que vamos criar hoje?</h1>
              <p>Capturas precisas, OCR embutido offline, PDF pesquisável e estúdio completo.</p>
            </div>
            <img src={appIcon} alt="" />
          </header>
          <section className="workspace-tools" aria-label="Ferramentas">
            {tools.map((item) => (
              <button
                key={item.title}
                aria-label={'Abrir ' + item.title}
                className={
                  'workspace-tool' +
                  (item.tone === 'primary' ? ' workspace-tool-primary' : ` tool-tone-${item.tone}`)
                }
                onClick={item.action}
              >
                <item.icon size={22} strokeWidth={1.8} />
                <span>
                  <strong>{item.title}</strong>
                  <small>{item.detail}</small>
                  {item.shortcut && <kbd>{item.shortcut}</kbd>}
                </span>
                <ArrowUpRight size={17} />
              </button>
            ))}
          </section>
          <p role="status" className="workspace-home-status">{status}</p>
          <section className="workspace-recents">
            <header className="workspace-section-heading">
              <h2>Capturas recentes</h2>
              <button onClick={() => setView('studio')}>Ver no Estúdio</button>
            </header>
            {recent.length ? (
              <div className="workspace-recent-list">
                {recent.map((image) => (
                  <div key={image.id} className="workspace-recent-card">
                    <button onClick={() => setView('studio')}>
                      <img src={image.dataUrl} alt={image.name} />
                      <span>{image.name}</span>
                    </button>
                  </div>
                ))}
              </div>
            ) : (
              <p className="workspace-empty">Suas próximas capturas aparecerão aqui.</p>
            )}
          </section>
          <section className="workspace-support" aria-labelledby="workspace-support-title">
            <h2 id="workspace-support-title">Apoie o GCPShot</h2>
            <ContributionPanel language={language} />
          </section>
        </main>}
    </WorkspaceShell>
    {settingsOpen && <SettingsPanel settings={settings} language={language} settingsTab={settingsTab} recordingShortcut={recordingShortcut} onTabChange={setSettingsTab} onClose={() => setSettingsOpen(false)} onUpdateSetting={updateSetting} onReset={() => void resetSettings()} onRecordingShortcutChange={setRecordingShortcut} />}
    {supportOpen && <SupportModal onClose={() => setSupportOpen(false)} />}
  </>
}

function CaptureOverlay(): JSX.Element {
  const autoCopyStarted = useRef(false)
  const captureActionInProgress = useRef(false)
  const [payload, setPayload] = useState<CaptureImagePayload | null>(null)
  const [backdropDataUrl, setBackdropDataUrl] = useState<string | null>(null)
  const [settings, setSettings] = useState<AppSettings>(defaultAppSettings)
  const [settingsOpen, setSettingsOpen] = useState(false)
  const [settingsTab, setSettingsTab] = useState<SettingsTab>('general')
  const [recordingShortcut, setRecordingShortcut] = useState<SettingsShortcutKey | null>(null)
  const [start, setStart] = useState<Point | null>(null)
  const [current, setCurrent] = useState<Point | null>(null)
  const [selectedRect, setSelectedRect] = useState<CaptureRect | null>(null)
  const [tool, setTool] = useState<EditorTool>('select')
  const [openMenu, setOpenMenu] = useState<ToolbarMenu>(null)
  const [paletteName, setPaletteName] = useState<keyof typeof palettes>('Destaque')
  const [userPalettes, setUserPalettes] = useState<ColorLabPalette[]>([])
  const [color, setColor] = useState('#ef4444')
  const [size, setSize] = useState(4)
  const [arrowStyle, setArrowStyle] = useState<ArrowStyle>('gcp-pro')
  const [curveDirection, setCurveDirection] = useState<1 | -1>(1)
  const [autoConnect, setAutoConnect] = useState(true)
  const [hoveredAnchor, setHoveredAnchor] = useState<AnchorPoint | null>(null)
  const [lineStyle, setLineStyle] = useState<StrokeLineStyle>('solid')
  const [strokeShadow, setStrokeShadow] = useState(true)
  const [shapeFill, setShapeFill] = useState<ShapeFillMode>('none')
  const [rectCornerRadius, setRectCornerRadius] = useState(8)
  const [highlightMode, setHighlightMode] = useState(false)
  const [textBackground, setTextBackground] = useState<TextBackgroundMode>('pill')
  const [numStampStyle, setNumStampStyle] = useState<NumStampStyle>('circle')
  const [magnifierZoom, setMagnifierZoom] = useState(2.15)
  const [privacyIntensity, setPrivacyIntensity] = useState(8)
  const [bubbleStyle, setBubbleStyle] = useState<'speech' | 'caption' | 'thought'>('speech')
  const [bubbleBackground, setBubbleBackground] = useState<'filled' | 'transparent' | 'outline'>('filled')
  const [magnifierMode, setMagnifierMode] = useState<'ellipse' | 'rectangle'>('rectangle')
  const [magnifierCornerRadius, setMagnifierCornerRadius] = useState(18)
  const [magnifierWidth, setMagnifierWidth] = useState(260)
  const [magnifierHeight, setMagnifierHeight] = useState(160)
  const [showToolOutline, setShowToolOutline] = useState(true)
  const [magnifierHover, setMagnifierHover] = useState<Point | null>(null)
  const [stampLabel, setStampLabel] = useState('APROVADO')
  const [stampTone, setStampTone] = useState<StampTone>('approved')
  const [stampSize, setStampSize] = useState(34)
  const [customStampPresets, setCustomStampPresets] = useState<StampPreset[]>([])
  const [nextNumStamp, setNextNumStamp] = useState(1)
  const [actions, setActions] = useState<CaptureAction[]>([])
  const [redoStack, setRedoStack] = useState<CaptureAction[]>([])
  const [draftAction, setDraftAction] = useState<CaptureAction | null>(null)
  const [pixelsPerCm, setPixelsPerCm] = useState(defaultPixelsPerCm)
  const [referenceCm, setReferenceCm] = useState(1)
  const [fullscreenActive, setFullscreenActive] = useState(initialCaptureMode === 'fullscreen')
  const [ocrScanning, setOcrScanning] = useState(false)
  const [ocrModalImage, setOcrModalImage] = useState<string | null>(null)
  const [ocrInitialResult, setOcrInitialResult] = useState<OcrResult | null>(null)

  function changeMeasureScale(value: number): void {
    if (!validMeasureScale(value)) return
    setPixelsPerCm(value)
    setActions((current) => current.map((action) => action.tool === 'measure' ? { ...action, pixelsPerCm: value } : action))
  }
  const [selectedActionId, setSelectedActionId] = useState<string | null>(null)
  const [elementDrag, setElementDrag] = useState<ElementDragState | null>(null)
  const [elementHoverCursor, setElementHoverCursor] = useState<string | null>(null)
  const [selectionAdjust, setSelectionAdjust] = useState<SelectionAdjustState | null>(null)
  const [selectionHoverHandle, setSelectionHoverHandle] = useState<ResizeHandle | null>(null)
  const [toolbarPosition, setToolbarPosition] = useState<Point | null>(null)
  const [toolbarDrag, setToolbarDrag] = useState<{ origin: Point; start: Point } | null>(null)
  const [pendingText, setPendingText] = useState<PendingText | null>(null)
  const [status, setStatus] = useState('')

  const selectedAction = useMemo(
    () => (selectedActionId ? actions.find((a) => a.id === selectedActionId) ?? null : null),
    [actions, selectedActionId]
  )

  function patchSelectedAction(updater: (current: CaptureAction) => CaptureAction): void {
    if (!selectedActionId) return
    setActions((currentActions) =>
      syncConnectedArrows(currentActions.map((item) => (item.id === selectedActionId ? updater(item) : item)))
    )
  }

  function applyColor(nextColor: string): void {
    setColor(nextColor)
    if (selectedActionId) {
      patchSelectedAction((item) => ({ ...item, color: nextColor }))
    }
  }

  function applySize(nextSize: number): void {
    setSize(nextSize)
    if (selectedActionId) {
      patchSelectedAction((item) => {
        if (item.tool === 'text' || item.tool === 'bubble') {
          return { ...item, size: Math.max(14, nextSize * 4) }
        }
        if (item.tool === 'stamp') {
          return { ...item, size: Math.max(18, nextSize * 5) }
        }
        return { ...item, size: nextSize }
      })
    }
  }

  function applyArrowStyle(nextStyle: ArrowStyle): void {
    setArrowStyle(nextStyle)
    if (selectedAction?.tool === 'arrow') {
      patchSelectedAction((item) => (item.tool === 'arrow' ? { ...item, arrowStyle: nextStyle } : item))
    }
  }

  function applyFlipCurve(): void {
    setCurveDirection((d) => (d === 1 ? -1 : 1))
    if (selectedAction?.tool === 'arrow') {
      patchSelectedAction((item) =>
        item.tool === 'arrow' ? { ...item, curveDirection: (item.curveDirection ?? 1) === 1 ? -1 : 1 } : item
      )
    }
  }

  function applyLineStyle(nextStyle: StrokeLineStyle): void {
    setLineStyle(nextStyle)
    if (selectedAction && 'lineStyle' in selectedAction) {
      patchSelectedAction((item) => ('from' in item ? { ...item, lineStyle: nextStyle } : item))
    }
  }

  function applyStrokeShadow(nextShadow: boolean): void {
    setStrokeShadow(nextShadow)
    if (selectedAction) {
      patchSelectedAction((item) => ({ ...item, strokeShadow: nextShadow }) as CaptureAction)
    }
  }

  function applyShapeFill(nextFill: ShapeFillMode): void {
    setShapeFill(nextFill)
    if (selectedAction && (selectedAction.tool === 'rect' || selectedAction.tool === 'ellipse' || selectedAction.tool === 'star')) {
      patchSelectedAction((item) =>
        item.tool === 'rect' || item.tool === 'ellipse' || item.tool === 'star'
          ? { ...item, shapeFill: nextFill }
          : item
      )
    }
  }

  function applyRectCornerRadius(nextRadius: number): void {
    setRectCornerRadius(nextRadius)
    if (selectedAction?.tool === 'rect') {
      patchSelectedAction((item) => (item.tool === 'rect' ? { ...item, cornerRadius: nextRadius } : item))
    }
  }

  function applyTextBackground(nextBg: TextBackgroundMode): void {
    setTextBackground(nextBg)
    if (selectedAction?.tool === 'text') {
      patchSelectedAction((item) => (item.tool === 'text' ? { ...item, textBackground: nextBg } : item))
    }
  }

  function applyBubbleStyle(nextStyle: 'speech' | 'caption' | 'thought'): void {
    setBubbleStyle(nextStyle)
    if (selectedAction?.tool === 'bubble') {
      patchSelectedAction((item) => (item.tool === 'bubble' ? { ...item, bubbleStyle: nextStyle } : item))
    }
  }

  function applyBubbleBackground(nextBg: 'filled' | 'transparent' | 'outline'): void {
    setBubbleBackground(nextBg)
    if (selectedAction?.tool === 'bubble') {
      patchSelectedAction((item) => (item.tool === 'bubble' ? { ...item, backgroundMode: nextBg } : item))
    }
  }

  function applyNumStampStyle(nextStyle: NumStampStyle): void {
    setNumStampStyle(nextStyle)
    if (selectedAction?.tool === 'numStamp') {
      patchSelectedAction((item) => (item.tool === 'numStamp' ? { ...item, numStampStyle: nextStyle } : item))
    }
  }

  function deleteSelectedAction(): void {
    if (!selectedActionId) return
    const target = actions.find((a) => a.id === selectedActionId)
    if (!target) {
      setSelectedActionId(null)
      return
    }
    setActions((currentActions) => currentActions.filter((a) => a.id !== selectedActionId))
    setRedoStack((currentRedo) => [...currentRedo, target])
    setSelectedActionId(null)
    setStatus(`Elemento excluído (${settings.undoShortcut} para desfazer).`)
  }

  function duplicateSelectedAction(): void {
    if (!selectedAction) return
    const shifted = translateAction(selectedAction, 22, 22)
    const cloned: CaptureAction =
      shifted.tool === 'arrow'
        ? { ...shifted, id: crypto.randomUUID(), fromAnchor: undefined, toAnchor: undefined }
        : { ...shifted, id: crypto.randomUUID() }
    setActions((currentActions) => [...currentActions, cloned])
    setRedoStack([])
    setSelectedActionId(cloned.id)
    setStatus('Elemento duplicado.')
  }

  function bringSelectedToFront(): void {
    if (!selectedActionId) return
    setActions((currentActions) => {
      const target = currentActions.find((a) => a.id === selectedActionId)
      if (!target) return currentActions
      return [...currentActions.filter((a) => a.id !== selectedActionId), target]
    })
    setStatus('Elemento trazido para frente.')
  }

  function startEditActionText(action: CaptureAction): void {
    if (action.tool === 'text' || action.tool === 'bubble') {
      setPendingText({
        tool: action.tool,
        at: action.at,
        value: action.text,
        editingActionId: action.id
      })
      setSelectedActionId(action.id)
      setStatus(action.tool === 'bubble' ? t(language, 'enterBubbleText') : t(language, 'enterText'))
      return
    }
    if (action.tool === 'stamp') {
      setPendingText({
        tool: 'stamp',
        at: action.at,
        value: action.label,
        editingActionId: action.id
      })
      setSelectedActionId(action.id)
      setStatus('Edite o texto do carimbo e pressione Enter.')
    }
  }

  const language = settings.language
  const showToolOptions = toolsWithOptions.includes(tool)
  const showOutlineToggle = toolsWithOutlineToggle.includes(tool)
  const hasOptionsRow = openMenu === 'tool-options' && showToolOptions
  const allStampPresets = useMemo<StampPreset[]>(
    () => [
      ...stampPresets,
      ...customStampPresets.filter(
        (custom) => !stampPresets.some((preset) => preset.label === custom.label && preset.tone === custom.tone)
      )
    ],
    [customStampPresets]
  )

  const activeRect = useMemo(() => {
    if (selectedRect) {
      return selectedRect
    }

    if (start && current) {
      return createRect(start, current)
    }

    return null
  }, [current, selectedRect, start])

  useEffect(() => {
    void window.gcpshot.getSettings().then((loaded) => {
      setSettings(loaded)
      applyThemeToDocument(loaded.theme)
    })
    void window.gcpshot.getColorLibrary().then((lib) => setUserPalettes(lib.palettes.slice(0, 6))).catch(() => {})
    return window.gcpshot.onSettingsUpdated((next) => {
      setSettings(next)
      applyThemeToDocument(next.theme)
    })
  }, [])

  useEffect(() => {
    return window.gcpshot.onCaptureImage((nextPayload) => {
      setPayload(nextPayload)
      setBackdropDataUrl(null)
    })
  }, [])

  useEffect(() => {
    if (!payload?.segments.length) {
      setBackdropDataUrl(payload?.dataUrl || null)
      return
    }

    let cancelled = false

    void compositeCaptureSegments(
      payload.segments,
      payload.virtualDesktop.width,
      payload.virtualDesktop.height
    ).then((dataUrl) => {
      if (!cancelled) {
        setBackdropDataUrl(dataUrl)
      }
    })

    return () => {
      cancelled = true
    }
  }, [payload])

  const captureBackdrop = backdropDataUrl ?? payload?.dataUrl ?? ''

  useEffect(() => {
    if (!selectedRect || !captureBackdrop || !(payload?.autoCopy || settings.autoCopyAfterCapture) || autoCopyStarted.current || initialCaptureMode === 'ocr') return
    autoCopyStarted.current = true
    void copySelection()
  }, [selectedRect, captureBackdrop, payload?.autoCopy, settings.autoCopyAfterCapture])

  useEffect(() => {
    setStatus(
      initialCaptureMode === 'ocr'
        ? 'Arraste para selecionar o texto — OCR automático e cópia instantânea.'
        : t(language, 'dragSelect')
    )
  }, [language])

  useEffect(() => {
    try {
      const saved = JSON.parse(localStorage.getItem('gcpshot-editor-settings') ?? '{}') as Partial<{
        paletteName: keyof typeof palettes
        color: string
        size: number
        arrowStyle: ArrowStyle
        lineStyle: StrokeLineStyle
        strokeShadow: boolean
        shapeFill: ShapeFillMode
        rectCornerRadius: number
        highlightMode: boolean
        textBackground: TextBackgroundMode
        numStampStyle: NumStampStyle
        magnifierZoom: number
        privacyIntensity: number
        bubbleStyle: typeof bubbleStyle
        bubbleBackground: typeof bubbleBackground
        magnifierMode: typeof magnifierMode
        magnifierCornerRadius: number
        magnifierRounded: boolean
        showToolOutline: boolean
        magnifierWidth: number
        magnifierHeight: number
        stampLabel: string
        stampTone: StampTone
        stampSize: number
        customStampPresets: StampPreset[]
      }>

      if (saved.paletteName && palettes[saved.paletteName]) setPaletteName(saved.paletteName)
      if (saved.color) setColor(saved.color)
      if (saved.size) setSize(saved.size)
      if (saved.arrowStyle) {
        const allowed: ArrowStyle[] = ['gcp-pro', 'curved', 's-curve', 'elbow', 'classic', 'stealth', 'wide', 'double', 'open']
        setArrowStyle(allowed.includes(saved.arrowStyle) ? saved.arrowStyle : 'gcp-pro')
      }
      if (saved.lineStyle) setLineStyle(saved.lineStyle)
      if (typeof saved.strokeShadow === 'boolean') setStrokeShadow(saved.strokeShadow)
      if (saved.shapeFill) setShapeFill(saved.shapeFill)
      if (typeof saved.rectCornerRadius === 'number') setRectCornerRadius(saved.rectCornerRadius)
      if (typeof saved.highlightMode === 'boolean') setHighlightMode(saved.highlightMode)
      if (saved.textBackground) setTextBackground(saved.textBackground)
      if (saved.numStampStyle) setNumStampStyle(saved.numStampStyle)
      if (typeof saved.magnifierZoom === 'number') setMagnifierZoom(saved.magnifierZoom)
      if (saved.privacyIntensity) setPrivacyIntensity(saved.privacyIntensity)
      if (saved.bubbleStyle) setBubbleStyle(saved.bubbleStyle)
      if (saved.bubbleBackground) setBubbleBackground(saved.bubbleBackground)
      if (saved.magnifierMode) setMagnifierMode(saved.magnifierMode)
      if (typeof saved.magnifierCornerRadius === 'number') setMagnifierCornerRadius(saved.magnifierCornerRadius)
      else if (typeof saved.magnifierRounded === 'boolean') setMagnifierCornerRadius(saved.magnifierRounded ? 18 : 0)
      if (typeof saved.showToolOutline === 'boolean') setShowToolOutline(saved.showToolOutline)
      if (saved.magnifierWidth) setMagnifierWidth(saved.magnifierWidth)
      if (saved.magnifierHeight) setMagnifierHeight(saved.magnifierHeight)
      if (saved.stampLabel) setStampLabel(saved.stampLabel)
      if (saved.stampTone) setStampTone(saved.stampTone)
      if (saved.stampSize) setStampSize(saved.stampSize)
      if (Array.isArray(saved.customStampPresets)) setCustomStampPresets(saved.customStampPresets)
    } catch {
      // Keep defaults if persisted editor settings are malformed.
    }
  }, [])

  useEffect(() => {
    localStorage.setItem(
      'gcpshot-editor-settings',
      JSON.stringify({
        paletteName,
        color,
        size,
        arrowStyle,
        lineStyle,
        strokeShadow,
        shapeFill,
        rectCornerRadius,
        highlightMode,
        textBackground,
        numStampStyle,
        magnifierZoom,
        privacyIntensity,
        bubbleStyle,
        bubbleBackground,
        magnifierMode,
        magnifierCornerRadius,
        showToolOutline,
        magnifierWidth,
        magnifierHeight,
        stampLabel,
        stampTone,
        stampSize,
        customStampPresets
      })
    )
  }, [
    arrowStyle,
    bubbleBackground,
    bubbleStyle,
    color,
    customStampPresets,
    highlightMode,
    lineStyle,
    magnifierCornerRadius,
    magnifierHeight,
    magnifierMode,
    magnifierWidth,
    magnifierZoom,
    numStampStyle,
    paletteName,
    privacyIntensity,
    rectCornerRadius,
    shapeFill,
    showToolOutline,
    size,
    stampLabel,
    stampSize,
    stampTone,
    strokeShadow,
    textBackground
  ])

  useEffect(() => {
    if (!payload || !fullscreenActive) {
      return
    }

    if (payload.segments.length > 1) {
      if (selectedRect) {
        return
      }
      setStatus('Escolha qual monitor capturar.')
      return
    }

    // The monitor size, not the window size at load time: Wayland may still be resizing the fullscreen window.
    const monitor = payload.segments[0]
    const fullRect = { x: 0, y: 0, width: monitor?.width || window.innerWidth, height: monitor?.height || window.innerHeight }
    setSelectedRect(fullRect)
    setToolbarPosition(getToolbarPositionForRect(fullRect))
    setTool('arrow')
    setOpenMenu(null)
    setStatus(t(language, 'fullscreenSelected'))
  }, [payload, language, selectedRect, fullscreenActive])

  useEffect(() => {
    function onKeyDown(event: KeyboardEvent): void {
      if (settingsOpen || ocrModalImage || ocrScanning) {
        return
      }

      if (eventMatchesShortcut(event, settings.cancelShortcut)) {
        if (pendingText) {
          setPendingText(null)
          return
        }
        if (selectedActionId !== null) {
          setSelectedActionId(null)
          return
        }
        if (openMenu !== null) {
          setOpenMenu(null)
          if (selectedRect && !toolbarDrag) {
            setToolbarPosition(getToolbarPositionForRect(selectedRect, false))
          }
          return
        }
        void window.gcpshot.cancelCapture()
        return
      }

      if (event.key === 'Enter' && pendingText) {
        event.preventDefault()
        commitPendingText()
        return
      }

      const editingControl = event.target instanceof HTMLElement && (event.target.isContentEditable || event.target.closest('input, textarea, select, button, a, [role="button"]'))
      if (event.key === 'Enter' && !event.repeat && !event.ctrlKey && !event.metaKey && !event.altKey && !event.shiftKey && !editingControl && selectedRect && payload) {
        event.preventDefault()
        void copySelection()
        return
      }

      if (event.key === 'Delete' && event.altKey && selectedRect) {
        event.preventDefault()
        clearAllActions()
        return
      }

      const isTypingInput = event.target instanceof HTMLElement && (event.target.isContentEditable || Boolean(event.target.closest('input, textarea, select')))
      if ((event.key === 'Delete' || event.key === 'Backspace') && !event.altKey && !event.ctrlKey && !event.metaKey && !isTypingInput && selectedActionId && selectedRect) {
        event.preventDefault()
        deleteSelectedAction()
        return
      }

      if (eventMatchesShortcut(event, settings.copyShortcut) && selectedRect && payload) {
        event.preventDefault()
        void copySelection()
        return
      }

      if (eventMatchesShortcut(event, settings.saveShortcut) && selectedRect && payload) {
        event.preventDefault()
        void saveSelection()
        return
      }

      if (eventMatchesShortcut(event, settings.printShortcut) && selectedRect && payload) {
        event.preventDefault()
        void printSelection()
        return
      }

      if (eventMatchesShortcut(event, settings.whatsappShortcut) && selectedRect && payload) {
        event.preventDefault()
        void shareWhatsApp()
        return
      }

      if (eventMatchesShortcut(event, settings.ocrShortcut) && selectedRect && payload) {
        event.preventDefault()
        void extractTextFromSelection()
        return
      }

      if (eventMatchesShortcut(event, settings.undoShortcut)) {
        event.preventDefault()
        undo()
        return
      }

      if (eventMatchesShortcut(event, settings.redoShortcut)) {
        event.preventDefault()
        redo()
        return
      }

      if (!selectedRect || pendingText) {
        return
      }

      const toolShortcutMap = editorToolShortcutMap

      for (const [shortcutKey, nextTool] of toolShortcutMap) {
        if (eventMatchesShortcut(event, settings[shortcutKey])) {
          event.preventDefault()
          chooseTool(nextTool)
          return
        }
      }
    }

    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [actions, language, ocrModalImage, ocrScanning, openMenu, payload, pendingText, redoStack, selectedActionId, selectedRect, settings, settingsOpen, toolbarDrag])

  function chooseTool(nextTool: EditorTool): void {
    setTool((currentTool) => {
      if (currentTool === nextTool) {
        setOpenMenu(null)
        if (selectedRect && !toolbarDrag) {
          setToolbarPosition(getToolbarPositionForRect(selectedRect, false))
        }
        return 'select'
      }

      syncPrivacyIntensityFromActions(nextTool, actions)

      if (nextTool === 'select' && selectedRect) {
        setStatus(t(language, 'adjustSelection'))
      }

      if (toolsWithOptions.includes(nextTool)) {
        setOpenMenu('tool-options')
        if (selectedRect && !toolbarDrag) {
          setToolbarPosition(getToolbarPositionForRect(selectedRect, true))
        }
      } else {
        setOpenMenu(null)
        if (selectedRect && !toolbarDrag) {
          setToolbarPosition(getToolbarPositionForRect(selectedRect, false))
        }
      }

      return nextTool
    })
  }

  function toggleMenu(menu: ToolbarMenu): void {
    setOpenMenu((current) => {
      const next = current === menu ? null : menu

      if (selectedRect && !toolbarDrag && (menu === 'tool-options' || current === 'tool-options')) {
        setToolbarPosition(getToolbarPositionForRect(selectedRect, next === 'tool-options'))
      }

      return next
    })
  }

  function repositionToolbar(rect: CaptureRect, optionsOpen = false): void {
    setToolbarPosition(getToolbarPositionForRect(rect, optionsOpen))
  }

  async function updateSetting(patch: Partial<AppSettings>): Promise<void> {
    const nextSettings = await window.gcpshot.updateSettings(patch)
    setSettings(nextSettings)
  }

  async function resetSettings(): Promise<void> {
    const nextSettings = await window.gcpshot.resetSettings()
    setSettings(nextSettings)
    setRecordingShortcut(null)
  }

  function saveCurrentStampPreset(): void {
    const label = stampLabel.trim().toUpperCase()
    if (!label) {
      return
    }

    setStampLabel(label)
    setStampTone('custom')
    setCustomStampPresets((current) => {
      if (current.some((preset) => preset.label === label)) {
        return current
      }

      return [...current, { label, tone: 'custom' }]
    })
  }

  function pointInsideSelection(point: Point): boolean {
    if (!selectedRect) {
      return false
    }

    return (
      point.x >= selectedRect.x &&
      point.x <= selectedRect.x + selectedRect.width &&
      point.y >= selectedRect.y &&
      point.y <= selectedRect.y + selectedRect.height
    )
  }

  function createAction(point: Point): CaptureAction | null {
    if (!selectedRect || tool === 'select' || tool === 'move' || !pointInsideSelection(point)) {
      return null
    }

    if (tool === 'stamp') {
      return {
        id: crypto.randomUUID(),
        tool,
        color,
        size: stampSize,
        at: point,
        label: stampLabel,
        tone: stampTone
      }
    }

    if (tool === 'numStamp') {
      return {
        id: crypto.randomUUID(),
        tool: 'numStamp',
        color,
        size,
        at: point,
        number: nextNumStamp,
        numStampStyle
      }
    }

    if (tool === 'pen') {
      return {
        id: crypto.randomUUID(),
        tool,
        color,
        size: highlightMode ? Math.max(12, size * 3) : size,
        points: [point],
        highlightMode,
        strokeShadow
      }
    }

    if (tool === 'magnifier') {
      const anchor = magnifierAnchorFromPoint(point, selectedRect, magnifierWidth, magnifierHeight)

      return {
        id: crypto.randomUUID(),
        tool,
        color,
        size,
        from: anchor,
        to: {
          x: anchor.x + magnifierWidth,
          y: anchor.y + magnifierHeight
        },
        magnifierMode,
        magnifierCornerRadius: magnifierMode === 'rectangle' ? magnifierCornerRadius : 0,
        magnifierZoom,
        showOutline: showToolOutline
      }
    }

    if (tool === 'text' || tool === 'bubble' || tool === 'cursorHighlight' || tool === 'cursorSpotlight') return null

    const startAnchor = tool === 'arrow' && autoConnect ? findNearestAnchor(point, actions, 30) : null
    const startPoint = startAnchor ? { x: startAnchor.x, y: startAnchor.y } : point

    return {
      id: crypto.randomUUID(),
      tool,
      color,
      size: tool === 'blur' || tool === 'pixelate' ? privacyIntensity : size,
      from: startPoint,
      to: startPoint,
      arrowStyle: tool === 'arrow' ? arrowStyle : undefined,
      curveDirection: tool === 'arrow' ? curveDirection : undefined,
      curveAmount: tool === 'arrow' ? 0.28 : undefined,
      fromAnchor: startAnchor ? { actionId: startAnchor.actionId, side: startAnchor.side } : undefined,
      lineStyle: tool === 'arrow' || tool === 'line' || tool === 'rect' || tool === 'ellipse' || tool === 'star' ? lineStyle : undefined,
      strokeShadow: tool === 'arrow' || tool === 'line' || tool === 'rect' || tool === 'ellipse' || tool === 'star' ? strokeShadow : undefined,
      shapeFill: tool === 'rect' || tool === 'ellipse' || tool === 'star' ? shapeFill : undefined,
      cornerRadius: tool === 'rect' ? rectCornerRadius : undefined,
      showOutline: tool === 'blur' || tool === 'pixelate' ? showToolOutline : undefined,
      pixelsPerCm: tool === 'measure' ? pixelsPerCm : undefined
    }
  }

  function updatePrivacyIntensity(nextIntensity: number): void {
    setPrivacyIntensity(nextIntensity)
    setDraftAction((currentDraft) => {
      if (!currentDraft || (currentDraft.tool !== 'blur' && currentDraft.tool !== 'pixelate')) {
        return currentDraft
      }

      return { ...currentDraft, size: nextIntensity }
    })

    if (tool !== 'blur' && tool !== 'pixelate') {
      return
    }

    setActions((currentActions) =>
      currentActions.map((action) =>
        action.tool === tool ? { ...action, size: nextIntensity } : action
      )
    )
  }

  function syncPrivacyIntensityFromActions(nextTool: EditorTool, currentActions: CaptureAction[]): void {
    if (nextTool !== 'blur' && nextTool !== 'pixelate') {
      return
    }

    const lastMatch = [...currentActions].reverse().find((action) => action.tool === nextTool)
    if (lastMatch && (lastMatch.tool === 'blur' || lastMatch.tool === 'pixelate')) {
      setPrivacyIntensity(lastMatch.size)
    }
  }

  function onMouseDown(event: React.MouseEvent<HTMLDivElement>): void {
    if (event.button !== 0) {
      return
    }

    if (openMenu !== null) {
      setOpenMenu(null)
      if (selectedRect && !toolbarDrag) {
        repositionToolbar(selectedRect, false)
      }
    }

    const point = { x: event.clientX, y: event.clientY }

    // Allow dragging resize handles of the currently selected element from any tool
    if (selectedRect && selectedAction) {
      const elHandle = hitTestElementHandle(point, selectedAction, 14)
      if (elHandle) {
        setElementDrag({
          mode: 'resize',
          actionId: selectedAction.id,
          handle: elHandle,
          startPoint: point,
          originAction: selectedAction
        })
        setStatus('Redimensionando elemento…')
        return
      }
    }

    // Alt+Click on any existing element selects & drags it immediately regardless of active tool
    if (selectedRect && event.altKey) {
      const hit = hitTestActions(point, actions)
      if (hit) {
        setSelectedActionId(hit.id)
        setElementDrag({
          mode: 'move',
          actionId: hit.id,
          startPoint: point,
          originAction: hit
        })
        setStatus(t(language, 'moveElement'))
        return
      }
    }

    if (selectedRect && tool === 'select') {
      const handle = getSelectionResizeHandle(point, selectedRect)
      if (handle && handle !== 'move') {
        setSelectedActionId(null)
        setSelectionAdjust({
          handle,
          startPoint: point,
          originRect: selectedRect,
          originActions: actions
        })
        setStatus(t(language, 'adjustSelection'))
        return
      }

      const hit = hitTestActions(point, actions)
      if (hit) {
        setSelectedActionId(hit.id)
        setElementDrag({
          mode: 'move',
          actionId: hit.id,
          startPoint: point,
          originAction: hit
        })
        setStatus(t(language, 'moveElement'))
        return
      }

      setSelectedActionId(null)
      if (!handle) {
        return
      }

      setSelectionAdjust({
        handle,
        startPoint: point,
        originRect: selectedRect,
        originActions: actions
      })
      setStatus(t(language, 'adjustSelection'))
      return
    }

    if (selectedRect && tool === 'move') {
      const hit = hitTestActions(point, actions)
      if (hit) {
        setSelectedActionId(hit.id)
        setElementDrag({
          mode: 'move',
          actionId: hit.id,
          startPoint: point,
          originAction: hit
        })
        setStatus(t(language, 'moveElement'))
        return
      }
      setSelectedActionId(null)
      return
    }

    if (selectedRect && tool !== 'select') {
      if (tool === 'text' || tool === 'bubble') {
        const hitText = hitTestActions(point, actions)
        if (hitText && (hitText.tool === 'text' || hitText.tool === 'bubble' || hitText.tool === 'stamp')) {
          startEditActionText(hitText)
          return
        }
        if (pointInsideSelection(point)) {
          setSelectedActionId(null)
          setPendingText({ tool, at: point, value: '' })
          setStatus(tool === 'bubble' ? t(language, 'enterBubbleText') : t(language, 'enterText'))
        }
        return
      }

      if (tool === 'magnifier') {
        const action = createAction(point)
        if (!action) {
          return
        }

        setActions((currentActions) => [...currentActions, action])
        setSelectedActionId(action.id)
        setRedoStack([])
        setStatus(t(language, 'annotationAdded'))
        return
      }

      const action = createAction(point)
      if (!action) {
        return
      }

      if (action.tool === 'text' || action.tool === 'bubble' || action.tool === 'stamp' || action.tool === 'numStamp') {
        setActions((currentActions) => [...currentActions, action])
        setSelectedActionId(action.id)
        setRedoStack([])
        if (action.tool === 'numStamp') {
          setNextNumStamp((current) => current + 1)
        }
        setStatus(t(language, 'annotationAdded'))
        return
      }

      setSelectedActionId(null)
      setDraftAction(action)
      setStatus(t(language, 'drawing'))
      return
    }

    if (selectedRect) {
      return
    }

    setStart(point)
    setCurrent(point)
    setSelectedRect(null)
    setSelectedActionId(null)
    setActions([])
    setRedoStack([])
    setDraftAction(null)
    setNextNumStamp(1)
    setStatus(t(language, 'confirmArea'))
  }

  function onDoubleClick(event: React.MouseEvent<HTMLDivElement>): void {
    if (!selectedRect) return
    const point = { x: event.clientX, y: event.clientY }
    const hit = hitTestActions(point, actions)
    if (!hit) return
    if (hit.tool === 'text' || hit.tool === 'bubble' || hit.tool === 'stamp') {
      startEditActionText(hit)
      return
    }
    setSelectedActionId(hit.id)
    setTool('move')
    setStatus('Elemento selecionado: arraste, redimensione pelas alças ou pressione Delete para excluir.')
  }

  function onMouseMove(event: React.MouseEvent<HTMLDivElement>): void {
    const point = { x: event.clientX, y: event.clientY }

    if (selectedRect && tool === 'magnifier' && pointInsideSelection(point)) {
      setMagnifierHover(point)
    } else if (magnifierHover) {
      setMagnifierHover(null)
    }

    if (toolbarDrag) {
      const dx = event.clientX - toolbarDrag.start.x
      const dy = event.clientY - toolbarDrag.start.y
      setToolbarPosition(clampToolbarPosition({ x: toolbarDrag.origin.x + dx, y: toolbarDrag.origin.y + dy }, hasOptionsRow))
      return
    }

    if (selectionAdjust) {
      const dx = point.x - selectionAdjust.startPoint.x
      const dy = point.y - selectionAdjust.startPoint.y
      const viewport = { width: window.innerWidth, height: window.innerHeight }
      const nextRect = resizeSelectionRect(
        selectionAdjust.originRect,
        selectionAdjust.handle,
        dx,
        dy,
        viewport
      )

      setSelectedRect(nextRect)

      if (selectionAdjust.handle === 'move') {
        setActions(
          selectionAdjust.originActions.map((action) => translateAction(action, dx, dy))
        )
      }

      repositionToolbar(nextRect, openMenu === 'tool-options')
      return
    }

    if (elementDrag) {
      const dx = point.x - elementDrag.startPoint.x
      const dy = point.y - elementDrag.startPoint.y
      const hasMoved = Math.abs(dx) > 1 || Math.abs(dy) > 1
      if (hasMoved && !elementDrag.moved) {
        setElementDrag((prev) => (prev ? { ...prev, moved: true } : null))
      }

      let snappedAnchor: AnchorPoint | null = null
      if (elementDrag.mode === 'resize' && elementDrag.originAction.tool === 'arrow' && autoConnect) {
        snappedAnchor = findNearestAnchor(point, actions, 30, elementDrag.actionId)
        setHoveredAnchor(snappedAnchor)
      }

      setActions((currentActions) => {
        const updated = currentActions.map((item) => {
          if (item.id !== elementDrag.actionId) return item
          if (elementDrag.mode === 'move') {
            return translateAction(elementDrag.originAction, dx, dy)
          }
          return resizeActionByHandle(
            elementDrag.originAction,
            elementDrag.handle ?? 'se',
            dx,
            dy,
            point,
            snappedAnchor
          )
        })
        return syncConnectedArrows(updated)
      })
      return
    }

    // Hover feedback for selected element handles or selectable elements
    if (selectedRect) {
      let nextCursor: string | null = null
      if (selectedAction) {
        const handleId = hitTestElementHandle(point, selectedAction, 14)
        if (handleId) {
          const found = getActionHandles(selectedAction).find((h) => h.id === handleId)
          nextCursor = found?.cursor ?? 'nwse-resize'
        }
      }
      if (!nextCursor && (tool === 'select' || tool === 'move')) {
        const hit = hitTestActions(point, actions)
        if (hit) {
          nextCursor = 'move'
        }
      }
      if (nextCursor !== elementHoverCursor) {
        setElementHoverCursor(nextCursor)
      }
    } else if (elementHoverCursor) {
      setElementHoverCursor(null)
    }

    if (selectedRect && tool === 'select' && !selectionAdjust) {
      setSelectionHoverHandle(getSelectionResizeHandle(point, selectedRect))
    } else if (selectionHoverHandle) {
      setSelectionHoverHandle(null)
    }

    if (selectedRect && tool === 'arrow' && autoConnect) {
      const nearest = findNearestAnchor(point, actions, 30, draftAction?.id)
      setHoveredAnchor(nearest)
    } else if (hoveredAnchor) {
      setHoveredAnchor(null)
    }

    if (draftAction) {
      const point = { x: event.clientX, y: event.clientY }

      setDraftAction((currentDraft) => {
        if (!currentDraft) {
          return null
        }

        if (currentDraft.tool === 'pen') {
          return { ...currentDraft, points: [...currentDraft.points, point] }
        }

        if (currentDraft.tool === 'text' || currentDraft.tool === 'bubble' || currentDraft.tool === 'stamp' || currentDraft.tool === 'numStamp') {
          return currentDraft
        }

        if (currentDraft.tool === 'arrow' && autoConnect) {
          const endAnchor = findNearestAnchor(point, actions, 30, currentDraft.id)
          if (endAnchor && endAnchor.actionId !== currentDraft.fromAnchor?.actionId) {
            return {
              ...currentDraft,
              to: { x: endAnchor.x, y: endAnchor.y },
              toAnchor: { actionId: endAnchor.actionId, side: endAnchor.side }
            }
          }
          return { ...currentDraft, to: point, toAnchor: undefined }
        }

        return { ...currentDraft, to: point }
      })
      return
    }

    if (!start) {
      return
    }

    setCurrent({ x: event.clientX, y: event.clientY })
  }

  function onMouseUp(): void {
    if (toolbarDrag) {
      setToolbarDrag(null)
      return
    }

    if (selectionAdjust) {
      setSelectionAdjust(null)
      setStatus(t(language, 'selectionResizeDone'))
      return
    }

    if (elementDrag) {
      const wasResize = elementDrag.mode === 'resize'
      if (elementDrag.moved) {
        setRedoStack([])
      }
      setElementDrag(null)
      setHoveredAnchor(null)
      setStatus(wasResize ? 'Elemento redimensionado.' : t(language, 'elementMoved'))
      return
    }

    if (draftAction) {
      const createdId = draftAction.id
      setActions((currentActions) => [...currentActions, draftAction])
      setSelectedActionId(createdId)
      setRedoStack([])
      setDraftAction(null)
      setStatus(t(language, 'annotationAdded'))
      return
    }

    if (!start || !current) {
      return
    }

    const rect = createRect(start, current)
    setStart(null)
    setCurrent(null)

    if (rect.width < 12 || rect.height < 12) {
      setSelectedRect(null)
      setStatus(t(language, 'selectionTooSmall'))
      return
    }

    setSelectedRect(rect)
    repositionToolbar(rect, false)
    setTool('pen')
    setOpenMenu(null)
    if (initialCaptureMode === 'ocr') {
      setStatus(t(language, 'ocrRunning'))
      void extractTextFromSelection(rect)
      return
    }
    setStatus(t(language, 'areaSelected'))
  }

  function undo(): void {
    setActions((currentActions) => {
      const lastAction = currentActions.at(-1)
      if (lastAction) {
        setRedoStack((currentRedoStack) => [...currentRedoStack, lastAction])
        if (lastAction.id === selectedActionId) {
          setSelectedActionId(null)
        }
      }
      return currentActions.slice(0, -1)
    })
    setStatus(t(language, 'undoDone'))
  }

  function redo(): void {
    setRedoStack((currentRedoStack) => {
      const action = currentRedoStack.at(-1)
      if (action) {
        setActions((currentActions) => [...currentActions, action])
      }
      return currentRedoStack.slice(0, -1)
    })
    setStatus(t(language, 'redoDone'))
  }

  function clearAllActions(): void {
    if (actions.length === 0 && redoStack.length === 0 && !pendingText) {
      return
    }

    setActions([])
    setRedoStack([])
    setDraftAction(null)
    setSelectedActionId(null)
    setPendingText(null)
    setMagnifierHover(null)
    setStatus(t(language, 'clearAllDone'))
  }

  function translateAction(action: CaptureAction, dx: number, dy: number): CaptureAction {
    const movePoint = (point: Point): Point => ({ x: point.x + dx, y: point.y + dy })

    if (action.tool === 'pen') {
      return { ...action, points: action.points.map(movePoint) }
    }

    if (!('from' in action)) {
      return { ...action, at: movePoint(action.at) }
    }

    return { ...action, from: movePoint(action.from), to: movePoint(action.to) }
  }

  function commitPendingText(): void {
    if (!pendingText || !pendingText.value.trim()) {
      setPendingText(null)
      return
    }

    const trimmed = pendingText.value.trim()
    if (pendingText.editingActionId) {
      const editId = pendingText.editingActionId
      setActions((currentActions) =>
        syncConnectedArrows(
          currentActions.map((item) => {
            if (item.id !== editId) return item
            if (item.tool === 'stamp') {
              return { ...item, label: trimmed.toUpperCase() }
            }
            if (item.tool === 'text' || item.tool === 'bubble') {
              return { ...item, text: trimmed }
            }
            return item
          })
        )
      )
      setSelectedActionId(editId)
      setPendingText(null)
      setStatus('Texto atualizado.')
      return
    }

    if (pendingText.tool === 'stamp') {
      setPendingText(null)
      return
    }

    const action: CaptureAction = {
      id: crypto.randomUUID(),
      tool: pendingText.tool,
      color,
      size: Math.max(16, size * 4),
      at: pendingText.at,
      text: trimmed,
      bubbleStyle: pendingText.tool === 'bubble' ? bubbleStyle : undefined,
      backgroundMode: pendingText.tool === 'bubble' ? bubbleBackground : undefined,
      textBackground: pendingText.tool === 'text' ? textBackground : undefined,
      strokeShadow
    }

    setActions((currentActions) => [...currentActions, action])
    setSelectedActionId(action.id)
    setRedoStack([])
    setPendingText(null)
    setTool('move')
    setStatus(t(language, 'annotationAdded'))
  }

  function drawBubble(
    context: CanvasRenderingContext2D,
    action: Extract<CaptureAction, { tool: 'bubble' }>,
    point: Point,
    scale: number
  ): void {
    const padding = 12 * scale
    const tail = 18 * scale
    context.font = `700 ${action.size * scale}px Segoe UI`
    const width = Math.max(130 * scale, context.measureText(action.text).width + padding * 2)
    const height = action.size * scale + padding * 2
    const x = point.x
    const y = point.y - height
    const radius = 15 * scale
    const fill = action.backgroundMode === 'transparent' || action.backgroundMode === 'outline'
      ? 'rgba(255,255,255,0)'
      : 'rgba(255,255,255,0.96)'

    context.save()
    context.fillStyle = fill
    context.strokeStyle = action.color
    context.lineWidth = Math.max(2, action.size * 0.18 * scale)
    context.beginPath()
    context.roundRect(x, y, width, height, radius)
    if (action.backgroundMode !== 'outline') {
      context.fill()
    }
    context.stroke()

    if (action.bubbleStyle === 'speech') {
      context.beginPath()
      context.moveTo(x + 28 * scale, y + height - 2)
      context.lineTo(x + 16 * scale, y + height + tail)
      context.lineTo(x + 54 * scale, y + height - 2)
      context.closePath()
      if (action.backgroundMode !== 'outline') {
        context.fill()
      }
      context.stroke()
    }

    if (action.bubbleStyle === 'thought') {
      context.beginPath()
      context.arc(x + 32 * scale, y + height + 12 * scale, 7 * scale, 0, Math.PI * 2)
      context.arc(x + 18 * scale, y + height + 25 * scale, 4 * scale, 0, Math.PI * 2)
      if (action.backgroundMode !== 'outline') {
        context.fill()
      }
      context.stroke()
    }

    context.fillStyle = '#1d1028'
    context.fillText(action.text, x + padding, y + padding + action.size * scale)
    context.restore()
  }

  function getCanvasRect(from: Point, to: Point): CaptureRect {
    return {
      x: Math.min(from.x, to.x),
      y: Math.min(from.y, to.y),
      width: Math.max(1, Math.abs(to.x - from.x)),
      height: Math.max(1, Math.abs(to.y - from.y))
    }
  }

  function getStarPoints(centerX: number, centerY: number, radius: number): Point[] {
    return Array.from({ length: 10 }, (_, index) => {
      const angle = -Math.PI / 2 + (index * Math.PI) / 5
      const currentRadius = index % 2 === 0 ? radius : radius * 0.45

      return {
        x: centerX + Math.cos(angle) * currentRadius,
        y: centerY + Math.sin(angle) * currentRadius
      }
    })
  }

  function drawNumStamp(
    context: CanvasRenderingContext2D,
    action: Extract<CaptureAction, { tool: 'numStamp' }>,
    point: Point,
    scale: number
  ): void {
    const radius = Math.max(16 * scale, action.size * 4 * scale)
    const style = action.numStampStyle ?? 'circle'
    context.save()
    context.shadowColor = 'rgba(0,0,0,0.36)'
    context.shadowBlur = 10 * scale
    context.shadowOffsetY = 3 * scale
    context.beginPath()
    if (style === 'rounded') {
      context.roundRect(point.x - radius, point.y - radius, radius * 2, radius * 2, radius * 0.42)
    } else {
      context.arc(point.x, point.y, radius, 0, Math.PI * 2)
    }
    if (style === 'outline') {
      context.fillStyle = 'rgba(16, 17, 26, 0.85)'
      context.fill()
      context.shadowColor = 'transparent'
      context.lineWidth = Math.max(3, 3.2 * scale)
      context.strokeStyle = action.color
      context.stroke()
      context.fillStyle = action.color
    } else {
      context.fillStyle = action.color
      context.fill()
      context.shadowColor = 'transparent'
      context.lineWidth = Math.max(2.6, 3 * scale)
      context.strokeStyle = '#ffffff'
      context.stroke()
      context.fillStyle = '#ffffff'
    }
    context.font = `900 ${Math.max(16, action.size * 3) * scale}px Segoe UI`
    context.textAlign = 'center'
    context.textBaseline = 'middle'
    context.fillText(String(action.number), point.x, point.y + 1)
    context.restore()
  }

  function drawStamp(context: CanvasRenderingContext2D, action: Extract<CaptureAction, { tool: 'stamp' }>, point: Point, scale: number): void {
    const paddingX = 14 * scale
    const paddingY = 9 * scale
    const angle = -9 * (Math.PI / 180)
    context.save()
    context.font = `900 ${action.size * scale}px Segoe UI`
    const textWidth = context.measureText(action.label).width
    const width = textWidth + paddingX * 2
    const height = action.size * scale + paddingY * 2
    context.translate(point.x, point.y)
    context.rotate(angle)
    context.globalAlpha = 0.94
    context.strokeStyle = action.color
    context.fillStyle = 'rgba(255,255,255,0.08)'
    context.lineWidth = Math.max(3, action.size * 0.18 * scale)
    context.beginPath()
    context.roundRect(0, -height, width, height, 8 * scale)
    context.fill()
    context.stroke()
    context.fillStyle = action.color
    context.fillText(action.label, paddingX, -paddingY)
    context.restore()
  }

  function applyPrivacyEffect(
    context: CanvasRenderingContext2D,
    rect: CaptureRect,
    effect: 'blur' | 'pixelate',
    strength: number
  ): void {
    const x = Math.max(0, Math.round(rect.x))
    const y = Math.max(0, Math.round(rect.y))
    const width = Math.max(1, Math.round(rect.width))
    const height = Math.max(1, Math.round(rect.height))
    const temp = document.createElement('canvas')
    temp.width = width
    temp.height = height
    const tempContext = temp.getContext('2d')

    if (!tempContext) {
      return
    }

    tempContext.drawImage(context.canvas, x, y, width, height, 0, 0, width, height)

    if (effect === 'blur') {
      context.save()
      context.filter = `blur(${Math.max(4, strength * 1.6)}px)`
      context.drawImage(temp, x, y)
      context.restore()
      return
    }

    const pixelSize = Math.max(6, strength * 3)
    const smallWidth = Math.max(1, Math.ceil(width / pixelSize))
    const smallHeight = Math.max(1, Math.ceil(height / pixelSize))
    const mosaic = document.createElement('canvas')
    mosaic.width = smallWidth
    mosaic.height = smallHeight
    const mosaicContext = mosaic.getContext('2d')

    if (!mosaicContext) {
      return
    }

    mosaicContext.imageSmoothingEnabled = false
    mosaicContext.drawImage(temp, 0, 0, smallWidth, smallHeight)
    context.save()
    context.imageSmoothingEnabled = false
    context.drawImage(mosaic, 0, 0, smallWidth, smallHeight, x, y, width, height)
    context.restore()
  }

  function drawAction(
    context: CanvasRenderingContext2D,
    action: CaptureAction,
    scaleX: number,
    scaleY: number,
    sourceImage: HTMLImageElement,
    rectOverride?: CaptureRect
  ): void {
    const targetRect = rectOverride ?? selectedRect
    if (!targetRect) {
      return
    }

    const toCanvas = (point: Point): Point => ({
      x: (point.x - targetRect.x) * scaleX,
      y: (point.y - targetRect.y) * scaleY
    })

    const scale = Math.max(scaleX, scaleY)
    context.save()
    context.strokeStyle = action.color
    context.fillStyle = action.color
    context.lineCap = 'round'
    context.lineJoin = 'round'
    context.lineWidth = action.size * scale

    if (action.tool === 'pen') {
      const [first, ...rest] = action.points.map(toCanvas)
      if (!first) {
        context.restore()
        return
      }
      if (action.highlightMode) {
        context.globalAlpha = 0.36
      } else if (action.strokeShadow) {
        context.shadowColor = 'rgba(0,0,0,0.34)'
        context.shadowBlur = 6 * scale
        context.shadowOffsetY = 2 * scale
      }
      context.beginPath()
      context.moveTo(first.x, first.y)
      rest.forEach((point) => context.lineTo(point.x, point.y))
      context.stroke()
      context.restore()
      return
    }

    if (action.tool === 'text') {
      const point = toCanvas(action.at)
      const fontSize = action.size * scale
      context.font = `700 ${fontSize}px Segoe UI`
      const textBg = action.textBackground ?? 'none'
      if (textBg !== 'none') {
        const metrics = context.measureText(action.text)
        const padX = (textBg === 'pill' ? 14 : 12) * scale
        const padY = (textBg === 'pill' ? 7 : 8) * scale
        const boxW = metrics.width + padX * 2
        const boxH = fontSize + padY * 2
        const bx = point.x - padX
        const by = point.y - fontSize - padY * 0.6
        if (action.strokeShadow !== false) {
          context.shadowColor = 'rgba(0,0,0,0.38)'
          context.shadowBlur = 10 * scale
          context.shadowOffsetY = 3 * scale
        }
        context.fillStyle = textBg === 'pill' ? action.color : 'rgba(18, 20, 32, 0.92)'
        context.beginPath()
        context.roundRect(bx, by, boxW, boxH, (textBg === 'pill' ? boxH / 2 : 10 * scale))
        context.fill()
        if (textBg === 'card') {
          context.shadowColor = 'transparent'
          context.strokeStyle = action.color
          context.lineWidth = Math.max(2, 2.2 * scale)
          context.stroke()
        }
        context.shadowColor = 'transparent'
        context.fillStyle = '#ffffff'
        context.fillText(action.text, point.x, point.y)
      } else {
        if (action.strokeShadow !== false) {
          context.shadowColor = 'rgba(0,0,0,0.55)'
          context.shadowBlur = 8 * scale
          context.shadowOffsetY = 2 * scale
        }
        context.fillText(action.text, point.x, point.y)
      }
      context.restore()
      return
    }

    if (action.tool === 'bubble') {
      drawBubble(context, action, toCanvas(action.at), scale)
      context.restore()
      return
    }

    if (action.tool === 'stamp') {
      drawStamp(context, action, toCanvas(action.at), scale)
      context.restore()
      return
    }

    if (action.tool === 'numStamp') {
      drawNumStamp(context, action, toCanvas(action.at), scale)
      context.restore()
      return
    }

    if (!('from' in action)) {
      context.restore()
      return
    }
    const from = toCanvas(action.from)
    const to = toCanvas(action.to)

    if (action.tool === 'measure') {
      drawMeasurement(context, from, to, measureLabel(action.from, action.to, action.pixelsPerCm), action.color, action.size * scale, scale)
      context.restore()
      return
    }

    if (action.tool === 'blur' || action.tool === 'pixelate') {
      applyPrivacyEffect(context, getCanvasRect(from, to), action.tool, action.size)
      if (action.showOutline !== false) {
        context.strokeStyle = action.color
        context.setLineDash([8 * scale, 6 * scale])
        context.strokeRect(Math.min(from.x, to.x), Math.min(from.y, to.y), Math.abs(to.x - from.x), Math.abs(to.y - from.y))
      }
      context.restore()
      return
    }

    if (action.tool === 'arrow') {
      drawStyledArrowOnCanvas(context, from, to, {
        color: action.color,
        size: action.size,
        scale,
        style: action.arrowStyle ?? 'gcp-pro',
        lineStyle: action.lineStyle,
        shadow: action.strokeShadow !== false,
        curveDirection: action.curveDirection,
        curveAmount: action.curveAmount,
        fromSide: action.fromAnchor?.side,
        toSide: action.toAnchor?.side
      })
      context.restore()
      return
    }

    if (action.strokeShadow !== false && (action.tool === 'rect' || action.tool === 'ellipse' || action.tool === 'star' || action.tool === 'line')) {
      context.shadowColor = 'rgba(0,0,0,0.38)'
      context.shadowBlur = 9 * scale
      context.shadowOffsetY = 3 * scale
    }
    const dash = dashArrayForLineStyle(action.lineStyle, action.size * scale)
    if (dash.length) context.setLineDash(dash)

    if (action.tool === 'rect') {
      const rect = getCanvasRect(from, to)
      const rad = Math.min((action.cornerRadius ?? 6) * scale, rect.width / 2, rect.height / 2)
      context.beginPath()
      context.roundRect(rect.x, rect.y, rect.width, rect.height, rad)
      if (action.shapeFill === 'tinted') {
        context.fillStyle = hexWithAlpha(action.color, 0.2)
        context.fill()
      } else if (action.shapeFill === 'solid') {
        context.fillStyle = action.color
        context.fill()
      }
      context.stroke()
      context.restore()
      return
    }

    if (action.tool === 'star') {
      const centerX = (from.x + to.x) / 2
      const centerY = (from.y + to.y) / 2
      const radius = Math.max(10 * scale, Math.min(Math.abs(to.x - from.x), Math.abs(to.y - from.y)) / 2)
      const [firstPoint, ...points] = getStarPoints(centerX, centerY, radius)

      if (!firstPoint) {
        context.restore()
        return
      }

      context.beginPath()
      context.moveTo(firstPoint.x, firstPoint.y)
      points.forEach((point) => context.lineTo(point.x, point.y))
      context.closePath()
      if (action.shapeFill === 'tinted') {
        context.fillStyle = hexWithAlpha(action.color, 0.22)
        context.fill()
      } else if (action.shapeFill === 'solid') {
        context.fillStyle = action.color
        context.fill()
      }
      context.stroke()
      context.restore()
      return
    }

    if (action.tool === 'magnifier') {
      const rect = getCanvasRect(from, to)
      const centerX = rect.x + rect.width / 2
      const centerY = rect.y + rect.height / 2
      const zoom = action.magnifierZoom ?? 2.15
      const sourceRatioX = sourceImage.naturalWidth / ((payload?.virtualDesktop.width || window.innerWidth) * scaleX)
      const sourceRatioY = sourceImage.naturalHeight / ((payload?.virtualDesktop.height || window.innerHeight) * scaleY)
      const sourceCenterX = (targetRect.x * scaleX + centerX) * sourceRatioX
      const sourceCenterY = (targetRect.y * scaleY + centerY) * sourceRatioY
      const screenWidth = Math.abs(to.x - from.x)
      const screenHeight = Math.abs(to.y - from.y)
      const radius = getMagnifierCornerRadius(action, screenWidth, screenHeight) * scale

      context.save()
      context.beginPath()
      if (action.magnifierMode === 'rectangle') {
        context.roundRect(rect.x, rect.y, rect.width, rect.height, radius)
      } else {
        context.ellipse(centerX, centerY, rect.width / 2, rect.height / 2, 0, 0, Math.PI * 2)
      }
      context.clip()
      context.drawImage(
        sourceImage,
        sourceCenterX - (rect.width * sourceRatioX) / zoom / 2,
        sourceCenterY - (rect.height * sourceRatioY) / zoom / 2,
        (rect.width * sourceRatioX) / zoom,
        (rect.height * sourceRatioY) / zoom,
        rect.x,
        rect.y,
        rect.width,
        rect.height
      )
      context.restore()

      if (action.showOutline !== false) {
        context.beginPath()
        if (action.magnifierMode === 'rectangle') {
          context.roundRect(rect.x, rect.y, rect.width, rect.height, radius)
        } else {
          context.ellipse(centerX, centerY, rect.width / 2, rect.height / 2, 0, 0, Math.PI * 2)
        }
        context.stroke()
      }
      context.restore()
      return
    }

    if (action.tool === 'ellipse') {
      const centerX = (from.x + to.x) / 2
      const centerY = (from.y + to.y) / 2
      const radiusX = Math.max(10 * scale, Math.abs(to.x - from.x) / 2)
      const radiusY = Math.max(10 * scale, Math.abs(to.y - from.y) / 2)

      context.beginPath()
      context.ellipse(centerX, centerY, radiusX, radiusY, 0, 0, Math.PI * 2)
      if (action.shapeFill === 'tinted') {
        context.fillStyle = hexWithAlpha(action.color, 0.2)
        context.fill()
      } else if (action.shapeFill === 'solid') {
        context.fillStyle = action.color
        context.fill()
      }
      context.stroke()
      context.restore()
      return
    }

    context.beginPath()
    context.moveTo(from.x, from.y)
    context.lineTo(to.x, to.y)
    context.stroke()
    context.restore()
  }

  async function composeExport(overrideRect?: CaptureRect, includeActions = true): Promise<CaptureExportPayload | null> {
    const rect = overrideRect ?? selectedRect
    if (!payload || !rect || !captureBackdrop) {
      return null
    }

    const image = new Image()
    image.src = captureBackdrop
    await image.decode()

    const monitor = payload.segments.find((segment) => rect.x >= segment.x && rect.y >= segment.y && rect.x + rect.width <= segment.x + segment.width && rect.y + rect.height <= segment.y + segment.height)
    const sourceScaleX = monitor ? (monitor.pixelWidth || monitor.width) / monitor.width : image.naturalWidth / payload.virtualDesktop.width
    const sourceScaleY = monitor ? (monitor.pixelHeight || monitor.height) / monitor.height : image.naturalHeight / payload.virtualDesktop.height
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(rect.width * sourceScaleX))
    canvas.height = Math.max(1, Math.round(rect.height * sourceScaleY))

    const context = canvas.getContext('2d')
    if (!context) {
      return null
    }

    if (payload.segments.length) {
      for (const segment of payload.segments) {
        if (segment.x >= rect.x + rect.width || segment.y >= rect.y + rect.height || segment.x + segment.width <= rect.x || segment.y + segment.height <= rect.y) continue
        const original = new Image()
        original.src = segment.dataUrl
        await original.decode()
        context.drawImage(original, (segment.x - rect.x) * sourceScaleX, (segment.y - rect.y) * sourceScaleY, segment.width * sourceScaleX, segment.height * sourceScaleY)
      }
    } else {
      context.drawImage(image, rect.x * sourceScaleX, rect.y * sourceScaleY, rect.width * sourceScaleX, rect.height * sourceScaleY, 0, 0, canvas.width, canvas.height)
    }

    if (includeActions) {
      actions.forEach((action) => drawAction(context, action, sourceScaleX, sourceScaleY, image, rect))
    }

    return {
      dataUrl: captureBackdrop,
      rect,
      actions,
      exportedDataUrl: canvas.toDataURL('image/png'),
      display: payload.display
    }
  }

  async function extractTextFromSelection(overrideRect?: CaptureRect): Promise<void> {
    if (ocrScanning) return
    const exportPayload = await composeExport(overrideRect, false)
    if (!exportPayload?.exportedDataUrl) return

    setOpenMenu(null)
    setOcrScanning(true)
    setStatus(t(language, 'ocrRunning'))

    try {
      const scanDelay = new Promise((resolve) => setTimeout(resolve, 520))
      const prepared = await preprocessImageForOcr(exportPayload.exportedDataUrl)
      const [ocr] = await Promise.all([
        window.gcpshot.recognizeOcr({ imageDataUrl: prepared, uiLanguage: language }),
        scanDelay
      ])
      const cleaned = cleanOcrText(ocr.text || '')
      if (ocr.ok && cleaned) {
        await window.gcpshot.copyOcrText(cleaned, false).catch(() => {})
        setStatus('Texto extraído e copiado automaticamente para a área de transferência!')
      } else {
        setStatus(ocr.error || t(language, 'ocrEmpty'))
      }
      setOcrInitialResult(ocr)
      setOcrModalImage(exportPayload.exportedDataUrl)
    } catch {
      setStatus(t(language, 'ocrFailed'))
    } finally {
      setOcrScanning(false)
    }
  }

  async function copySelection(): Promise<void> {
    return performSelectionAction('copy')
  }

  async function performSelectionAction(action: 'copy' | 'save' | 'print' | 'whatsapp'): Promise<void> {
    if (captureActionInProgress.current) return
    captureActionInProgress.current = true
    try {
      const exportPayload = await composeExport()
      if (!exportPayload) return
      const start = { copy: 'copying', save: 'saving', print: 'printing', whatsapp: 'whatsappOpening' } as const
      const failed = { copy: 'copyFailed', save: 'saveFailed', print: 'printFailed', whatsapp: 'whatsappFailed' } as const
      setStatus(t(language, start[action]))
      const commands = { copy: window.gcpshot.copyCapture, save: window.gcpshot.saveCapture, print: window.gcpshot.printCapture, whatsapp: window.gcpshot.shareWhatsApp }
      const result = await commands[action](exportPayload)
      if (!result.ok) setStatus(result.error ?? t(language, failed[action]))
    } catch {
      const failed = { copy: 'copyFailed', save: 'saveFailed', print: 'printFailed', whatsapp: 'whatsappFailed' } as const
      setStatus(t(language, failed[action]))
    } finally { captureActionInProgress.current = false }
  }

  async function saveSelection(): Promise<void> {
    return performSelectionAction('save')
  }

  async function printSelection(): Promise<void> {
    return performSelectionAction('print')
  }

  async function shareWhatsApp(): Promise<void> {
    return performSelectionAction('whatsapp')
  }

  const visibleActions = draftAction ? [...actions, draftAction] : actions

  const magnifierPreviewAction = useMemo((): CaptureAction | null => {
    if (tool !== 'magnifier' || !selectedRect || !magnifierHover) {
      return null
    }

    const anchor = magnifierAnchorFromPoint(magnifierHover, selectedRect, magnifierWidth, magnifierHeight)

    return {
      id: 'magnifier-preview',
      tool: 'magnifier',
      color,
      size,
      from: anchor,
      to: {
        x: anchor.x + magnifierWidth,
        y: anchor.y + magnifierHeight
      },
      magnifierMode,
      magnifierCornerRadius: magnifierMode === 'rectangle' ? magnifierCornerRadius : 0,
      magnifierZoom,
      showOutline: showToolOutline
    }
  }, [
    color,
    magnifierCornerRadius,
    magnifierHeight,
    magnifierHover,
    magnifierMode,
    magnifierWidth,
    magnifierZoom,
    selectedRect,
    showToolOutline,
    size,
    tool
  ])

  const renderedActions = magnifierPreviewAction ? [...visibleActions, magnifierPreviewAction] : visibleActions
  const selectedBounds = selectedAction ? getActionBounds(selectedAction) : null
  const selectedHandles = selectedAction ? getActionHandles(selectedAction) : []
  const overlayCursor =
    elementDrag
      ? elementDrag.mode === 'move'
        ? 'grabbing'
        : 'nwse-resize'
      : elementHoverCursor ??
        (tool === 'select' && selectedRect && selectionHoverHandle
          ? cursorForResizeHandle(selectionHoverHandle)
          : undefined)
  const scrimRect = selectedRect ?? activeRect
  const isFullscreenSelected = fullscreenActive && selectedRect !== null

  return (
    <main
      className={isFullscreenSelected ? 'capture-overlay fullscreen-captured' : 'capture-overlay'}
      style={overlayCursor ? { cursor: overlayCursor } : undefined}
      onMouseDown={onMouseDown}
      onDoubleClick={onDoubleClick}
      onMouseMove={onMouseMove}
      onMouseUp={onMouseUp}
    >
      {payload && (
        <>
          {!scrimRect && payload.segments.map((segment, index) => (
            <div key={`label-${segment.displayId}`} className="capture-display-label" style={{ left: segment.x + 18, top: segment.y + 18 }}>
              <Monitor size={16} /><span>{segment.label || `Monitor ${index + 1}`}{segment.isPrimary ? ' · Principal' : ''}</span>
              <small>{segment.pixelWidth || segment.width} × {segment.pixelHeight || segment.height} · {Math.round((segment.scaleFactor || 1) * 100)}%</small>
            </div>
          ))}
          {!backdropDataUrl &&
            payload.segments.map((segment) => (
              <img
                key={segment.displayId}
                className="screen-backdrop-segment"
                src={segment.dataUrl}
                alt=""
                draggable={false}
                style={{
                  left: segment.x,
                  top: segment.y,
                  width: segment.width,
                  height: segment.height
                }}
              />
            ))}
          {captureBackdrop && <img className="screen-backdrop" src={captureBackdrop} alt="" draggable={false} />}
        </>
      )}

      {!isFullscreenSelected && (
        scrimRect ? (
          <div className="capture-scrim-cutout" aria-hidden>
            <span style={{ left: 0, top: 0, width: '100vw', height: scrimRect.y }} />
            <span style={{ left: 0, top: scrimRect.y, width: scrimRect.x, height: scrimRect.height }} />
            <span
              style={{
                left: scrimRect.x + scrimRect.width,
                top: scrimRect.y,
                width: `calc(100vw - ${scrimRect.x + scrimRect.width}px)`,
                height: scrimRect.height
              }}
            />
            <span
              style={{
                left: 0,
                top: scrimRect.y + scrimRect.height,
                width: '100vw',
                height: `calc(100vh - ${scrimRect.y + scrimRect.height}px)`
              }}
            />
          </div>
        ) : (
          <div className="capture-scrim" />
        )
      )}

      {!scrimRect && initialCaptureMode === 'ocr' && (
        <div className="capture-help capture-help-ocr" aria-live="polite">
          <ScanText size={16} />
          <strong>Modo OCR automático</strong>
          <span>Arraste sobre qualquer texto para escanear e copiar instantaneamente</span>
        </div>
      )}

      {scrimRect && (
        <div
          className={isFullscreenSelected ? 'selection-box selection-box-fullscreen' : 'selection-box'}
          style={{
            left: scrimRect.x,
            top: scrimRect.y,
            width: scrimRect.width,
            height: scrimRect.height
          }}
        />
      )}

      {scrimRect && !isFullscreenSelected && !selectedRect && (
        <span
          className="selection-size-label"
          style={{
            left: Math.max(8, scrimRect.x + 8),
            top: Math.max(8, scrimRect.y - 30)
          }}
        >
          {Math.round(scrimRect.width)} × {Math.round(scrimRect.height)} px
        </span>
      )}

      {isFullscreenSelected && selectedRect && (
        <div
          className="fullscreen-capture-bar"
          onMouseDown={(event) => event.stopPropagation()}
          onMouseUp={(event) => event.stopPropagation()}
        >
          <Monitor size={15} />
          <strong>Tela inteira</strong>
          <span>{Math.round(selectedRect.width)} × {Math.round(selectedRect.height)} px</span>
          <button
            type="button"
            onClick={() => {
              setFullscreenActive(false)
              setSelectedRect(null)
              setActions([])
              setRedoStack([])
              setTool('select')
              setStatus(t(language, 'dragSelect'))
            }}
          >
            <Crop size={13} /> Recortar região
          </button>
          {payload && payload.segments.length > 1 && (
            <button
              type="button"
              onClick={() => {
                setSelectedRect(null)
                setActions([])
                setRedoStack([])
                setStatus('Escolha qual monitor capturar.')
              }}
            >
              Trocar monitor
            </button>
          )}
        </div>
      )}

      {selectedRect && ocrScanning && (
        <div
          className="ocr-scan-overlay"
          style={{
            left: selectedRect.x,
            top: selectedRect.y,
            width: selectedRect.width,
            height: selectedRect.height
          }}
          aria-live="polite"
        >
          <span className="ocr-scan-beam" />
          <i className="ocr-corner tl" />
          <i className="ocr-corner tr" />
          <i className="ocr-corner bl" />
          <i className="ocr-corner br" />
          <div className="ocr-scan-badge">
            <Sparkles size={15} className="ocr-pulse" />
            <span>Escaneando texto (OCR)…</span>
          </div>
        </div>
      )}

      {selectedRect && !isFullscreenSelected && tool === 'select' && (
        <div className="selection-adjust-layer" aria-hidden>
          {getSelectionHandlePositions(selectedRect).map((item) => (
            <span
              key={item.handle}
              className="selection-handle"
              data-handle={item.handle}
              style={{
                left: item.x,
                top: item.y,
                cursor: cursorForResizeHandle(item.handle)
              }}
            />
          ))}
          <span
            className="selection-size-label"
            style={{
              left: selectedRect.x + 8,
              top: Math.max(8, selectedRect.y - 30)
            }}
          >
            {Math.round(selectedRect.width)} × {Math.round(selectedRect.height)} px
          </span>
        </div>
      )}

      {selectedRect && (
        <svg className="annotation-layer">
          <defs>
            <filter id="gcp-drop-shadow" x="-30%" y="-30%" width="160%" height="160%">
              <feDropShadow dx="0" dy="3" stdDeviation="4" floodColor="#000000" floodOpacity="0.44" />
            </filter>
            <pattern id="pixel-pattern" width="12" height="12" patternUnits="userSpaceOnUse">
              <rect width="6" height="6" fill="rgba(255,255,255,0.28)" />
              <rect x="6" y="6" width="6" height="6" fill="rgba(255,255,255,0.18)" />
              <rect x="6" width="6" height="6" fill="rgba(16,7,25,0.28)" />
              <rect y="6" width="6" height="6" fill="rgba(16,7,25,0.18)" />
            </pattern>
          </defs>
          {renderedActions.map((action) => {
            if (action.tool === 'pen') {
              return (
                <polyline
                  key={action.id}
                  points={action.points.map((point) => `${point.x},${point.y}`).join(' ')}
                  fill="none"
                  stroke={action.color}
                  strokeOpacity={action.highlightMode ? 0.36 : 1}
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  strokeWidth={action.size}
                  filter={!action.highlightMode && action.strokeShadow ? 'url(#gcp-drop-shadow)' : undefined}
                />
              )
            }

            if (action.tool === 'text') {
              const textBg = action.textBackground ?? 'none'
              const approxW = Math.max(64, action.text.length * action.size * 0.58)
              const padX = textBg === 'pill' ? 14 : 12
              const padY = textBg === 'pill' ? 7 : 8
              const boxH = action.size + padY * 2
              return (
                <g key={action.id} filter={action.strokeShadow !== false ? 'url(#gcp-drop-shadow)' : undefined}>
                  {textBg !== 'none' && (
                    <rect
                      x={action.at.x - padX}
                      y={action.at.y - action.size - padY * 0.6}
                      width={approxW + padX * 2}
                      height={boxH}
                      rx={textBg === 'pill' ? boxH / 2 : 10}
                      fill={textBg === 'pill' ? action.color : 'rgba(18, 20, 32, 0.92)'}
                      stroke={textBg === 'card' ? action.color : 'none'}
                      strokeWidth={textBg === 'card' ? 2 : 0}
                    />
                  )}
                  <text
                    x={action.at.x}
                    y={action.at.y}
                    fill={textBg !== 'none' ? '#ffffff' : action.color}
                    fontSize={action.size}
                    fontWeight="800"
                  >
                    {action.text}
                  </text>
                </g>
              )
            }

            if (action.tool === 'bubble') {
              const width = Math.max(150, action.text.length * action.size * 0.62 + 28)
              const height = action.size + 26
              const x = action.at.x
              const y = action.at.y - height
              const bubbleFill =
                action.backgroundMode === 'transparent' || action.backgroundMode === 'outline'
                  ? 'rgba(255,255,255,0)'
                  : 'rgba(255,255,255,0.96)'

              return (
                <g key={action.id} filter="url(#gcp-drop-shadow)">
                  <rect
                    x={x}
                    y={y}
                    width={width}
                    height={height}
                    rx="14"
                    fill={bubbleFill}
                    stroke={action.color}
                    strokeWidth={Math.max(2, action.size * 0.14)}
                  />
                  {action.bubbleStyle === 'speech' && (
                    <path
                      d={`M ${x + 28} ${y + height - 1} L ${x + 16} ${y + height + 18} L ${x + 55} ${y + height - 1} Z`}
                      fill={bubbleFill}
                      stroke={action.color}
                      strokeWidth={Math.max(2, action.size * 0.14)}
                    />
                  )}
                  {action.bubbleStyle === 'thought' && (
                    <>
                      <circle cx={x + 34} cy={y + height + 12} r="7" fill={bubbleFill} stroke={action.color} strokeWidth="2" />
                      <circle cx={x + 19} cy={y + height + 25} r="4" fill={bubbleFill} stroke={action.color} strokeWidth="2" />
                    </>
                  )}
                  <text x={x + 14} y={y + 14 + action.size} fill="#1d1028" fontSize={action.size} fontWeight="800">
                    {action.text}
                  </text>
                </g>
              )
            }

            if (action.tool === 'stamp') {
              return (
                <g key={action.id} transform={`translate(${action.at.x} ${action.at.y}) rotate(-9)`}>
                  <rect
                    x="0"
                    y={-action.size - 18}
                    width={Math.max(92, action.label.length * action.size * 0.66 + 28)}
                    height={action.size + 18}
                    rx="8"
                    fill="rgba(255,255,255,0.08)"
                    stroke={action.color}
                    strokeWidth={Math.max(3, action.size * 0.18)}
                  />
                  <text x="14" y="-9" fill={action.color} fontSize={action.size} fontWeight="900">
                    {action.label}
                  </text>
                </g>
              )
            }

            if (action.tool === 'numStamp') {
              const radius = Math.max(16, action.size * 4)
              const style = action.numStampStyle ?? 'circle'
              return (
                <g key={action.id} filter="url(#gcp-drop-shadow)">
                  {style === 'rounded' ? (
                    <rect
                      x={action.at.x - radius}
                      y={action.at.y - radius}
                      width={radius * 2}
                      height={radius * 2}
                      rx={radius * 0.42}
                      fill={action.color}
                      stroke="#fff"
                      strokeWidth="3"
                    />
                  ) : (
                    <circle
                      cx={action.at.x}
                      cy={action.at.y}
                      r={radius}
                      fill={style === 'outline' ? 'rgba(16,17,26,0.85)' : action.color}
                      stroke={style === 'outline' ? action.color : '#fff'}
                      strokeWidth="3"
                    />
                  )}
                  <text
                    x={action.at.x}
                    y={action.at.y + 1}
                    fill={style === 'outline' ? action.color : '#fff'}
                    fontSize={Math.max(16, action.size * 3)}
                    fontWeight="900"
                    textAnchor="middle"
                    dominantBaseline="central"
                  >
                    {action.number}
                  </text>
                </g>
              )
            }

            if (action.tool === 'blur' || action.tool === 'pixelate') {
              const x = Math.min(action.from.x, action.to.x)
              const y = Math.min(action.from.y, action.to.y)
              const width = Math.abs(action.to.x - action.from.x)
              const height = Math.abs(action.to.y - action.from.y)
              const outlineProps =
                action.showOutline === false
                  ? {}
                  : {
                      stroke: action.color,
                      strokeDasharray: '8 6',
                      strokeWidth: Math.max(2, action.size * 0.6)
                    }

              return (
                <g key={action.id}>
                  <rect x={x} y={y} width={width} height={height} fill="none" {...outlineProps} />
                </g>
              )
            }

            if (action.tool === 'rect') {
              const fillColor =
                action.shapeFill === 'solid'
                  ? action.color
                  : action.shapeFill === 'tinted'
                    ? hexWithAlpha(action.color, 0.2)
                    : 'none'
              return (
                <rect
                  key={action.id}
                  x={Math.min(action.from.x, action.to.x)}
                  y={Math.min(action.from.y, action.to.y)}
                  width={Math.abs(action.to.x - action.from.x)}
                  height={Math.abs(action.to.y - action.from.y)}
                  fill={fillColor}
                  stroke={action.color}
                  strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                  strokeWidth={action.size}
                  rx={action.cornerRadius ?? 6}
                  filter={action.strokeShadow !== false ? 'url(#gcp-drop-shadow)' : undefined}
                />
              )
            }

            if (action.tool === 'star') {
              const x = Math.min(action.from.x, action.to.x)
              const y = Math.min(action.from.y, action.to.y)
              const width = Math.abs(action.to.x - action.from.x)
              const height = Math.abs(action.to.y - action.from.y)
              const centerX = x + width / 2
              const centerY = y + height / 2
              const radius = Math.max(10, Math.min(width, height) / 2)
              const fillColor =
                action.shapeFill === 'solid'
                  ? action.color
                  : action.shapeFill === 'tinted'
                    ? hexWithAlpha(action.color, 0.22)
                    : 'none'

              return (
                <polygon
                  key={action.id}
                  points={getStarPoints(centerX, centerY, radius).map((point) => `${point.x},${point.y}`).join(' ')}
                  fill={fillColor}
                  stroke={action.color}
                  strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                  strokeLinejoin="round"
                  strokeWidth={action.size}
                  filter={action.strokeShadow !== false ? 'url(#gcp-drop-shadow)' : undefined}
                />
              )
            }

            if (action.tool === 'magnifier') {
              const x = Math.min(action.from.x, action.to.x)
              const y = Math.min(action.from.y, action.to.y)
              const width = Math.abs(action.to.x - action.from.x)
              const height = Math.abs(action.to.y - action.from.y)
              const centerX = x + width / 2
              const centerY = y + height / 2
              const clipId = `magnifier-${action.id}`
              const radius = getMagnifierCornerRadius(action, width, height)
              const previewOpacity = action.id === 'magnifier-preview' ? 0.72 : 1

              if (!captureBackdrop) {
                return null
              }

              const zoom = action.magnifierZoom ?? 2.15
              const isRectangle = action.magnifierMode === 'rectangle'
              const outlineProps =
                action.showOutline === false
                  ? {}
                  : {
                      stroke: action.color,
                      strokeWidth: Math.max(3, action.size)
                    }

              return (
                <g key={action.id} opacity={previewOpacity}>
                  <defs>
                    <clipPath id={clipId}>
                      {isRectangle ? (
                        <rect x={x} y={y} width={width} height={height} rx={radius} />
                      ) : (
                        <ellipse cx={centerX} cy={centerY} rx={Math.max(10, width / 2)} ry={Math.max(10, height / 2)} />
                      )}
                    </clipPath>
                  </defs>
                  <image
                    href={captureBackdrop}
                    x={centerX - centerX * zoom}
                    y={centerY - centerY * zoom}
                    width={window.innerWidth * zoom}
                    height={window.innerHeight * zoom}
                    preserveAspectRatio="none"
                    clipPath={`url(#${clipId})`}
                  />
                  {isRectangle ? (
                    <rect x={x} y={y} width={width} height={height} rx={radius} fill="none" {...outlineProps} />
                  ) : (
                    <ellipse
                      cx={centerX}
                      cy={centerY}
                      rx={Math.max(10, width / 2)}
                      ry={Math.max(10, height / 2)}
                      fill="none"
                      {...outlineProps}
                    />
                  )}
                </g>
              )
            }

            if (action.tool === 'ellipse') {
              const x = Math.min(action.from.x, action.to.x)
              const y = Math.min(action.from.y, action.to.y)
              const width = Math.abs(action.to.x - action.from.x)
              const height = Math.abs(action.to.y - action.from.y)
              const centerX = x + width / 2
              const centerY = y + height / 2
              const fillColor =
                action.shapeFill === 'solid'
                  ? action.color
                  : action.shapeFill === 'tinted'
                    ? hexWithAlpha(action.color, 0.2)
                    : 'none'

              return (
                <ellipse
                  key={action.id}
                  cx={centerX}
                  cy={centerY}
                  rx={Math.max(10, width / 2)}
                  ry={Math.max(10, height / 2)}
                  fill={fillColor}
                  stroke={action.color}
                  strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                  strokeWidth={action.size}
                  filter={action.strokeShadow !== false ? 'url(#gcp-drop-shadow)' : undefined}
                />
              )
            }

            if (!('from' in action)) return null
            if (action.tool === 'measure') {
              return <MeasurementLine key={action.id} from={action.from} to={action.to} pixelsPerCm={action.pixelsPerCm} color={action.color} size={action.size} />
            }

            if (action.tool === 'arrow') {
              const style = action.arrowStyle ?? 'gcp-pro'
              const shadowFilter = action.strokeShadow !== false ? 'url(#gcp-drop-shadow)' : undefined

              if (style === 'gcp-pro' || style === 'wide') {
                const pts = style === 'gcp-pro'
                  ? buildGcpProArrowPolygon(action.from, action.to, action.size, 1)
                  : buildWideArrowPolygon(action.from, action.to, action.size, 1)
                if (!pts.length) return null
                return (
                  <polygon
                    key={action.id}
                    points={pts.map((p) => `${p.x},${p.y}`).join(' ')}
                    fill={action.color}
                    stroke={action.strokeShadow !== false ? 'rgba(255,255,255,0.92)' : 'none'}
                    strokeWidth={Math.max(1.6, Math.min(3, action.size * 0.28))}
                    strokeLinejoin="round"
                    filter={shadowFilter}
                  />
                )
              }

              const headLen = Math.max(18, action.size * 4.2)
              const headPoints = (tip: Point, ang: number, stealth: boolean) => {
                const spread = stealth ? Math.PI / 8 : Math.PI / 6.2
                const notch = stealth ? 0.62 : 0.78
                const l = { x: tip.x - headLen * Math.cos(ang - spread), y: tip.y - headLen * Math.sin(ang - spread) }
                const n = { x: tip.x - headLen * notch * Math.cos(ang), y: tip.y - headLen * notch * Math.sin(ang) }
                const r = { x: tip.x - headLen * Math.cos(ang + spread), y: tip.y - headLen * Math.sin(ang + spread) }
                return `${tip.x},${tip.y} ${l.x},${l.y} ${n.x},${n.y} ${r.x},${r.y}`
              }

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
                return (
                  <g key={action.id} filter={shadowFilter}>
                    {action.strokeShadow !== false && (
                      <path
                        d={geom.svgPath}
                        fill="none"
                        stroke="rgba(255,255,255,0.85)"
                        strokeWidth={action.size + 2.4}
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                      />
                    )}
                    <path
                      d={geom.svgPath}
                      fill="none"
                      stroke={action.color}
                      strokeWidth={action.size}
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                    />
                    <polygon points={headPoints(action.to, geom.endAngle, false)} fill={action.color} />
                  </g>
                )
              }

              const angle = Math.atan2(action.to.y - action.from.y, action.to.x - action.from.x)
              const shaftEndX = style === 'open' ? action.to.x : action.to.x - Math.cos(angle) * (headLen * 0.65)
              const shaftEndY = style === 'open' ? action.to.y : action.to.y - Math.sin(angle) * (headLen * 0.65)
              const shaftStartX = style === 'double' ? action.from.x + Math.cos(angle) * (headLen * 0.65) : action.from.x
              const shaftStartY = style === 'double' ? action.from.y + Math.sin(angle) * (headLen * 0.65) : action.from.y

              return (
                <g key={action.id} filter={shadowFilter}>
                  <line
                    x1={shaftStartX}
                    y1={shaftStartY}
                    x2={shaftEndX}
                    y2={shaftEndY}
                    stroke={action.color}
                    strokeLinecap="round"
                    strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                    strokeWidth={action.size}
                  />
                  {style === 'open' ? (
                    <polyline
                      points={`${action.to.x - headLen * Math.cos(angle - Math.PI / 5.5)},${action.to.y - headLen * Math.sin(angle - Math.PI / 5.5)} ${action.to.x},${action.to.y} ${action.to.x - headLen * Math.cos(angle + Math.PI / 5.5)},${action.to.y - headLen * Math.sin(angle + Math.PI / 5.5)}`}
                      fill="none"
                      stroke={action.color}
                      strokeWidth={action.size}
                      strokeLinecap="round"
                      strokeLinejoin="round"
                    />
                  ) : (
                    <>
                      <polygon points={headPoints(action.to, angle, style === 'stealth')} fill={action.color} />
                      {style === 'double' && (
                        <polygon points={headPoints(action.from, angle + Math.PI, false)} fill={action.color} />
                      )}
                    </>
                  )}
                </g>
              )
            }

            return (
              <line
                key={action.id}
                x1={action.from.x}
                y1={action.from.y}
                x2={action.to.x}
                y2={action.to.y}
                stroke={action.color}
                strokeLinecap="round"
                strokeDasharray={svgDashArrayForLineStyle(action.lineStyle, action.size)}
                strokeWidth={action.size}
                filter={action.strokeShadow !== false ? 'url(#gcp-drop-shadow)' : undefined}
              />
            )
          })}
          {tool === 'arrow' && autoConnect && getAllConnectorAnchors(actions, draftAction?.id).map((anchor) => {
            const active = hoveredAnchor?.actionId === anchor.actionId && hoveredAnchor?.side === anchor.side
            return (
              <circle
                key={`${anchor.actionId}-${anchor.side}`}
                className={active ? 'connector-anchor-dot active' : 'connector-anchor-dot'}
                cx={anchor.x}
                cy={anchor.y}
                r={active ? 7 : 4.2}
              />
            )
          })}
          {selectedAction && selectedBounds && (
            <g className="element-selection-group">
              <rect
                className="element-selection-box"
                x={selectedBounds.x - 4}
                y={selectedBounds.y - 4}
                width={selectedBounds.width + 8}
                height={selectedBounds.height + 8}
                rx={6}
              />
              {selectedHandles.map((h) => (
                <circle
                  key={`handle-${h.id}`}
                  className="element-handle-dot"
                  data-element-handle={h.id}
                  cx={h.x}
                  cy={h.y}
                  r={6.5}
                />
              ))}
            </g>
          )}
        </svg>
      )}

      {selectedRect && selectedAction && selectedBounds && !elementDrag && !pendingText && (
        <div
          className="element-quick-bar"
          style={{
            left: Math.max(12, Math.min(window.innerWidth - 260, selectedBounds.x)),
            top: selectedBounds.y > 54 ? selectedBounds.y - 44 : Math.min(window.innerHeight - 56, selectedBounds.y + selectedBounds.height + 12)
          }}
          onMouseDown={(event) => event.stopPropagation()}
          onMouseUp={(event) => event.stopPropagation()}
          onDoubleClick={(event) => event.stopPropagation()}
        >
          {(selectedAction.tool === 'text' || selectedAction.tool === 'bubble' || selectedAction.tool === 'stamp') && (
            <button
              type="button"
              onClick={() => startEditActionText(selectedAction)}
              title="Editar texto (duplo clique)"
            >
              <Pencil size={13} />
              <span>Editar</span>
            </button>
          )}
          <button
            type="button"
            onClick={duplicateSelectedAction}
            title="Duplicar elemento"
          >
            <CopyPlus size={13} />
            <span>Duplicar</span>
          </button>
          <button
            type="button"
            onClick={bringSelectedToFront}
            title="Trazer para frente"
          >
            <Layers size={13} />
            <span>Frente</span>
          </button>
          <button
            type="button"
            className="danger"
            onClick={deleteSelectedAction}
            title="Excluir elemento (Delete)"
            aria-label="Excluir elemento"
          >
            <Trash2 size={13} />
            <span>Excluir</span>
          </button>
        </div>
      )}

      {payload &&
        visibleActions
          .filter((action): action is ShapeAction & { tool: 'blur' | 'pixelate' } => action.tool === 'blur' || action.tool === 'pixelate')
          .map((action) => {
            const x = Math.min(action.from.x, action.to.x)
            const y = Math.min(action.from.y, action.to.y)
            const width = Math.abs(action.to.x - action.from.x)
            const height = Math.abs(action.to.y - action.from.y)
            const pixelSize = Math.max(6, action.size * 3)

            return (
              <div
                key={`privacy-${action.id}`}
                className={
                  action.showOutline === false
                    ? action.tool === 'blur'
                      ? 'privacy-preview blur-preview no-outline'
                      : 'privacy-preview pixel-preview no-outline'
                    : action.tool === 'blur'
                      ? 'privacy-preview blur-preview'
                      : 'privacy-preview pixel-preview'
                }
                style={{
                  left: x,
                  top: y,
                  width,
                  height,
                  borderColor: action.color,
                  ['--privacy-strength' as string]: `${Math.max(3, action.size * 1.6)}px`,
                  ['--privacy-pixel-size' as string]: `${Math.max(6, action.size * 3)}px`
                }}
              >
                <span
                  style={{
                    backgroundImage: `url(${captureBackdrop})`,
                    backgroundPosition:
                      action.tool === 'pixelate'
                        ? `-${x / pixelSize}px -${y / pixelSize}px`
                        : `-${x}px -${y}px`,
                    backgroundSize:
                      action.tool === 'pixelate'
                        ? `${window.innerWidth / pixelSize}px ${window.innerHeight / pixelSize}px`
                        : `${window.innerWidth}px ${window.innerHeight}px`,
                    width: action.tool === 'pixelate' ? width / pixelSize : '100%',
                    height: action.tool === 'pixelate' ? height / pixelSize : '100%',
                    transform: action.tool === 'pixelate' ? `scale(${pixelSize})` : undefined
                  }}
                />
              </div>
            )
          })}

      {selectedRect && (
        <div
          className="capture-toolbar-wrap"
          style={{
            left: toolbarPosition?.x ?? getToolbarPositionForRect(selectedRect, hasOptionsRow).x,
            top: toolbarPosition?.y ?? getToolbarPositionForRect(selectedRect, hasOptionsRow).y
          }}
          onMouseDown={(event) => event.stopPropagation()}
          onMouseUp={(event) => {
            event.stopPropagation()
            setToolbarDrag(null)
          }}
        >
          <div className="capture-toolbar">
            <button
              className="toolbar-drag-handle"
              title={t(language, 'moveToolbar')}
              onMouseDown={(event) => {
                event.stopPropagation()
                const origin = toolbarPosition ?? getToolbarPositionForRect(selectedRect, hasOptionsRow)
                setToolbarDrag({ origin, start: { x: event.clientX, y: event.clientY } })
              }}
            >
              <GripVertical size={15} />
            </button>
            {toolOptions.map((item) => (
              <button
                key={item}
                className={tool === item ? 'active icon-tool' : 'icon-tool'}
                onClick={() => chooseTool(item)}
                title={toolTooltip(language, item, settings)}
              >
                <ToolIcon tool={item} />
              </button>
            ))}

            <div className="toolbar-menu">
              <button
                type="button"
                className={openMenu === 'shapes' ? 'toolbar-menu-button active' : 'toolbar-menu-button'}
                title={t(language, 'toolShapes')}
                onClick={() => toggleMenu('shapes')}
              >
                {shapeOptions.includes(tool as (typeof shapeOptions)[number]) ? (
                  <ToolIcon tool={tool} />
                ) : (
                  <ActionIcon type="shapes" />
                )}
              </button>
              {openMenu === 'shapes' && (
                <div className="toolbar-popover shape-popover toolbar-popover-up">
                  {shapeOptions.map((shape) => (
                    <button
                      key={shape}
                      className={tool === shape ? 'active icon-tool' : 'icon-tool'}
                      onClick={() => {
                        chooseTool(shape)
                        setOpenMenu('tool-options')
                      }}
                      title={toolTooltip(language, shape, settings)}
                    >
                      <ToolIcon tool={shape} />
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className="toolbar-menu">
              <button type="button" className={tool === 'measure' ? 'active icon-tool' : 'icon-tool'} title="Medir distancia (cm)" aria-label="Medir distancia (cm)" onClick={() => { chooseTool('measure'); setOpenMenu(openMenu === 'measure' ? null : 'measure') }}><ToolIcon tool="measure" /></button>
              {openMenu === 'measure' && <div className="toolbar-popover toolbar-popover-up measurement-options">
                <label>Escala (px por cm)<input aria-label="Escala de medicao" type="number" min="0.01" max="1000000" step="0.01" value={Number(pixelsPerCm.toFixed(6))} onChange={(event) => changeMeasureScale(Number(event.target.value))} /></label>
                <label>Referencia conhecida (cm)<input aria-label="Referencia em cm" type="number" min="0.01" step="0.01" value={referenceCm} onChange={(event) => setReferenceCm(Number(event.target.value))} /></label>
                <button type="button" onClick={() => { const last = [...actions].reverse().find((action) => action.tool === 'measure'); if (last && 'from' in last && referenceCm > 0) changeMeasureScale(Math.hypot(last.to.x - last.from.x, last.to.y - last.from.y) / referenceCm) }}>Calibrar pela ultima medida</button>
                <small>96 px/pol por padrao. Calibre a escala para medidas fisicas reais.</small>
              </div>}
            </div>

            <div className="toolbar-menu">
              <button
                type="button"
                className={openMenu === 'colors' ? 'toolbar-menu-button active' : 'toolbar-menu-button'}
                title={t(language, 'toolColors')}
                onClick={() => toggleMenu('colors')}
              >
                <span className="current-color" style={{ background: color }} />
              </button>
              {openMenu === 'colors' && (
                <div className="toolbar-popover color-studio-popover toolbar-popover-up">
                  <div className="color-palette-tabs">
                    {(Object.keys(palettes) as Array<keyof typeof palettes>).map((palette) => (
                      <button
                        key={palette}
                        type="button"
                        className={paletteName === palette ? 'active' : ''}
                        onClick={() => {
                          setPaletteName(palette)
                          applyColor(palettes[palette][0]!)
                        }}
                      >
                        {palette}
                      </button>
                    ))}
                  </div>
                  <div className="color-dock">
                    {palettes[paletteName].map((item) => (
                      <button
                        key={item}
                        className={color.toLowerCase() === item.toLowerCase() ? 'active color-dot' : 'color-dot'}
                        style={{ background: item }}
                        onClick={() => applyColor(item)}
                        aria-label={`Cor ${item}`}
                      />
                    ))}
                    <label className="custom-color" title="Cor personalizada">
                      <input type="color" value={color} onChange={(event) => applyColor(event.currentTarget.value)} />
                    </label>
                  </div>
                  {userPalettes.length > 0 && (
                    <div className="color-user-palettes">
                      <span>Minhas Paletas</span>
                      {userPalettes.slice(0, 2).map((pal) => (
                        <div key={pal.id} className="color-user-row">
                          <small>{pal.name}</small>
                          <div>
                            {pal.colors.slice(0, 6).map((c) => (
                              <button
                                key={`${pal.id}-${c}`}
                                type="button"
                                className={color.toLowerCase() === c.toLowerCase() ? 'active color-dot small' : 'color-dot small'}
                                style={{ background: c }}
                                onClick={() => applyColor(c)}
                                title={c}
                              />
                            ))}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                  <div className="color-hex-foot">
                    <span>Cor ativa</span>
                    <code>{color.toUpperCase()}</code>
                  </div>
                </div>
              )}
            </div>

            {(tool !== 'blur' && tool !== 'pixelate') && (
              <div className="toolbar-menu">
                <button
                  type="button"
                  className={openMenu === 'size' ? 'toolbar-menu-button active' : 'toolbar-menu-button'}
                  title={t(language, 'toolThickness')}
                  onClick={() => toggleMenu('size')}
                >
                  {size}px
                </button>
                {openMenu === 'size' && (
                  <div className="toolbar-popover thickness-popover toolbar-popover-up">
                    <span className="range-label">{t(language, 'toolThickness')} · {size}px</span>
                    <div className="thickness-dots">
                      {[2, 4, 6, 10, 16].map((preset) => (
                        <button
                          key={preset}
                          type="button"
                          className={size === preset ? 'thickness-dot-btn active' : 'thickness-dot-btn'}
                          onClick={() => applySize(preset)}
                          title={`${preset}px`}
                        >
                          <i style={{ width: Math.min(18, preset + 2), height: Math.min(18, preset + 2) }} />
                        </button>
                      ))}
                    </div>
                    <input
                      className="size-slider"
                      type="range"
                      min="1"
                      max="24"
                      value={size}
                      onChange={(event) => applySize(Number(event.currentTarget.value))}
                    />
                  </div>
                )}
              </div>
            )}

            {showOutlineToggle && (
              <button
                type="button"
                className={showToolOutline ? 'toolbar-menu-button active icon-tool' : 'toolbar-menu-button icon-tool'}
                title={t(language, 'toolOutline')}
                onClick={() => setShowToolOutline((current) => !current)}
              >
                <SquareDashed size={16} />
              </button>
            )}

            {showToolOptions && (
              <button
                type="button"
                className={openMenu === 'tool-options' ? 'toolbar-menu-button active icon-tool' : 'toolbar-menu-button icon-tool'}
                title="Opções da ferramenta"
                onClick={() => toggleMenu('tool-options')}
              >
                <SlidersHorizontal size={15} />
              </button>
            )}

            <span className="toolbar-separator" />
            <button className="icon-tool" onClick={undo} title={actionTooltip(language, 'undoAction', 'undoShortcut', settings)} disabled={actions.length === 0}>
              <ActionIcon type="undo" />
            </button>
            <button className="icon-tool" onClick={redo} title={actionTooltip(language, 'redoAction', 'redoShortcut', settings)} disabled={redoStack.length === 0}>
              <ActionIcon type="redo" />
            </button>
            <button
              className="icon-tool danger"
              onClick={clearAllActions}
              title={`${t(language, 'clearAllAction')} (Alt+Delete)`}
              disabled={actions.length === 0 && redoStack.length === 0 && !pendingText}
            >
              <ActionIcon type="clear" />
            </button>
            <button className="icon-tool" onClick={() => setSettingsOpen(true)} title={t(language, 'settings')}>
              <ActionIcon type="settings" />
            </button>
            <button
              className={ocrScanning ? 'icon-tool ocr-btn active' : 'icon-tool ocr-btn'}
              onClick={() => void extractTextFromSelection()}
              disabled={ocrScanning}
              title={actionTooltip(language, 'ocrAction', 'ocrShortcut', settings)}
              aria-label={t(language, 'ocrAction')}
            >
              <ActionIcon type="ocr" />
            </button>
            <button className="icon-tool strong" onClick={copySelection} title={`${actionTooltip(language, 'copyAction', 'copyShortcut', settings)} / Enter`}>
              <ActionIcon type="copy" />
            </button>
            <button className="icon-tool" onClick={saveSelection} title={actionTooltip(language, 'saveAction', 'saveShortcut', settings)}>
              <ActionIcon type="save" />
            </button>
            <button className="icon-tool" onClick={printSelection} title={actionTooltip(language, 'printAction', 'printShortcut', settings)}>
              <ActionIcon type="print" />
            </button>
            <button className="icon-tool whatsapp" onClick={shareWhatsApp} title={actionTooltip(language, 'whatsappAction', 'whatsappShortcut', settings)}>
              <ActionIcon type="whatsapp" />
            </button>
            <button className="icon-tool danger" onClick={() => window.gcpshot.cancelCapture()} title={actionTooltip(language, 'cancelAction', 'cancelShortcut', settings)}>
              <ActionIcon type="close" />
            </button>
          </div>

          {hasOptionsRow && (
            <CaptureSubOptions
              tool={tool}
              language={language}
              color={color}
              size={size}
              arrowStyle={arrowStyle}
              curveDirection={curveDirection}
              autoConnect={autoConnect}
              lineStyle={lineStyle}
              strokeShadow={strokeShadow}
              shapeFill={shapeFill}
              rectCornerRadius={rectCornerRadius}
              highlightMode={highlightMode}
              textBackground={textBackground}
              numStampStyle={numStampStyle}
              nextNumStamp={nextNumStamp}
              magnifierMode={magnifierMode}
              magnifierWidth={magnifierWidth}
              magnifierHeight={magnifierHeight}
              magnifierCornerRadius={magnifierCornerRadius}
              magnifierZoom={magnifierZoom}
              privacyIntensity={privacyIntensity}
              bubbleStyle={bubbleStyle}
              bubbleBackground={bubbleBackground}
              stampLabel={stampLabel}
              stampTone={stampTone}
              stampSize={stampSize}
              allStampPresets={allStampPresets}
              onSize={applySize}
              onArrowStyle={applyArrowStyle}
              onFlipCurve={applyFlipCurve}
              onAutoConnect={setAutoConnect}
              onLineStyle={applyLineStyle}
              onStrokeShadow={applyStrokeShadow}
              onShapeFill={applyShapeFill}
              onRectCornerRadius={applyRectCornerRadius}
              onHighlightMode={setHighlightMode}
              onTextBackground={applyTextBackground}
              onNumStampStyle={applyNumStampStyle}
              onResetNumStamp={() => setNextNumStamp(1)}
              onMagnifierMode={setMagnifierMode}
              onMagnifierWidth={setMagnifierWidth}
              onMagnifierHeight={setMagnifierHeight}
              onMagnifierCornerRadius={setMagnifierCornerRadius}
              onMagnifierZoom={setMagnifierZoom}
              onPrivacyIntensity={updatePrivacyIntensity}
              onBubbleStyle={applyBubbleStyle}
              onBubbleBackground={applyBubbleBackground}
              onStampSelect={(tone, label) => {
                setStampTone(tone)
                setStampLabel(label)
              }}
              onStampLabel={(value) => {
                setStampLabel(value)
                setStampTone('custom')
              }}
              onStampSize={setStampSize}
              onSaveStampPreset={saveCurrentStampPreset}
              onClose={() => {
                setOpenMenu(null)
                if (selectedRect && !toolbarDrag) {
                  setToolbarPosition(getToolbarPositionForRect(selectedRect, false))
                }
              }}
            />
          )}
        </div>
      )}

      {ocrModalImage && (
        <OcrModal
          imageDataUrl={ocrModalImage}
          uiLanguage={language}
          inCaptureOverlay
          autoCopy
          initialResult={ocrInitialResult}
          onClose={() => {
            setOcrModalImage(null)
            setOcrInitialResult(null)
          }}
          onCopied={() => setStatus(t(language, 'ocrSuccess'))}
        />
      )}

      {settingsOpen && (
        <SettingsPanel
          settings={settings}
          language={language}
          settingsTab={settingsTab}
          recordingShortcut={recordingShortcut}
          overlay
          onTabChange={setSettingsTab}
          onClose={() => setSettingsOpen(false)}
          onUpdateSetting={updateSetting}
          onReset={() => void resetSettings()}
          onRecordingShortcutChange={setRecordingShortcut}
        />
      )}

      {pendingText && (
        <form
          className="text-composer"
          style={{ left: Math.min(pendingText.at.x, window.innerWidth - 320), top: pendingText.at.y }}
          onSubmit={(event) => {
            event.preventDefault()
            commitPendingText()
          }}
          onMouseDown={(event) => event.stopPropagation()}
          onMouseUp={(event) => event.stopPropagation()}
        >
          <input
            autoFocus
            value={pendingText.value}
            placeholder={pendingText.tool === 'bubble' ? t(language, 'enterBubbleText') : t(language, 'enterText')}
            onChange={(event) => setPendingText({ ...pendingText, value: event.currentTarget.value })}
            onKeyDown={(event) => {
              if (event.key === 'Escape') {
                setPendingText(null)
              }
            }}
          />
          <button type="submit">OK</button>
        </form>
      )}

      {fullscreenActive && payload && payload.segments.length > 1 && !selectedRect && (
        <div
          className="monitor-picker capture-monitor-picker"
          onMouseDown={(event) => event.stopPropagation()}
          onMouseUp={(event) => event.stopPropagation()}
        >
          <strong>Escolha qual monitor capturar</strong>
          <span>Clique em uma tela para abrir o modo tela inteira limpo e pronto para anotar ou extrair texto.</span>
          <div className="monitor-picker-grid">
            {payload.segments.map((segment, index) => (
              <button
                key={`${segment.x}-${segment.y}-${segment.width}-${segment.height}`}
                type="button"
                onClick={() => {
                  const rect = { x: segment.x, y: segment.y, width: segment.width, height: segment.height }
                  setSelectedRect(rect)
                  setToolbarPosition(getToolbarPositionForRect(rect))
                  setTool('arrow')
                  setOpenMenu(null)
                  setStatus(t(language, 'fullscreenSelected'))
                }}
              >
                <img src={segment.dataUrl} alt="" />
                <span>{segment.label || `Monitor ${index + 1}`}{segment.isPrimary ? ' · Principal' : ''}</span>
                <small>{segment.pixelWidth || segment.width} × {segment.pixelHeight || segment.height}</small>
              </button>
            ))}
          </div>
          <div className="monitor-picker-actions">
            <button
              type="button"
              className="monitor-picker-all"
              onClick={() => {
                const rect = { x: 0, y: 0, width: payload.virtualDesktop.width, height: payload.virtualDesktop.height }
                setSelectedRect(rect)
                setToolbarPosition(getToolbarPositionForRect(rect))
                setTool('arrow')
                setOpenMenu(null)
                setStatus(t(language, 'fullscreenSelected'))
              }}
            >
              Capturar todos os monitores ({payload.virtualDesktop.width} × {payload.virtualDesktop.height})
            </button>
            <button type="button" className="monitor-picker-cancel" onClick={() => void window.gcpshot.cancelCapture()}>
              Cancelar (Esc)
            </button>
          </div>
        </div>
      )}
    </main>
  )
}

export function App(): JSX.Element {
  if (isLiveColorMode) return <LiveColorOverlay />
  if (isCaptureMode) {
    return <CaptureOverlay />
  }

  return <Landing />
}
