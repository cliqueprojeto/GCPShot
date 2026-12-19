import type { AppLanguage } from './i18n'
import type { UpdateCheckMode } from './updates'
import type { AudioSource, VideoQuality, VideoResolution, WebcamShape } from './record'
import type { AppThemeId } from './themes'
import { DEFAULT_THEME_ID } from './themes'

export type CaptureRect = {
  x: number
  y: number
  width: number
  height: number
}

export type CaptureSegment = {
  dataUrl: string
  x: number
  y: number
  width: number
  height: number
  displayId: number
  label?: string
  scaleFactor?: number
  pixelWidth?: number
  pixelHeight?: number
  isPrimary: boolean
  screenSourceId: string
}

export type CaptureImagePayload = {
  autoCopy?: boolean
  dataUrl: string
  mode: CaptureMode
  segments: CaptureSegment[]
  virtualDesktop: {
    width: number
    height: number
    offsetX: number
    offsetY: number
  }
  display: {
    width: number
    height: number
    scaleFactor: number
  }
  screenSourceId: string
}

export type CaptureResult = {
  ok: boolean
  path?: string
  error?: string
}

export type CaptureMode = 'region' | 'fullscreen' | 'ocr' | 'scroll'
export type RecordMode = 'region' | 'fullscreen'

export type ArrowStyle = 'gcp-pro' | 'curved' | 's-curve' | 'elbow' | 'classic' | 'stealth' | 'wide' | 'double' | 'open'
export type StrokeLineStyle = 'solid' | 'dashed' | 'dotted'
export type ShapeFillMode = 'none' | 'tinted' | 'solid'
export type NumStampStyle = 'circle' | 'rounded' | 'outline'
export type TextBackgroundMode = 'none' | 'pill' | 'card'
export type AnchorSide = 'top' | 'right' | 'bottom' | 'left' | 'center'
export type AnchorRef = { actionId: string; side: AnchorSide }

type TextAction<T extends 'text' | 'bubble'> = {
  id: string
  tool: T
  color: string
  size: number
  at: { x: number; y: number }
  text: string
  bubbleStyle?: 'speech' | 'caption' | 'thought'
  backgroundMode?: 'filled' | 'transparent' | 'outline'
  textBackground?: TextBackgroundMode
  strokeShadow?: boolean
}

export type ShapeTool = 'line' | 'arrow' | 'rect' | 'ellipse' | 'star' | 'magnifier' | 'blur' | 'pixelate' | 'measure'

export type CaptureAction =
  | { id: string; tool: 'pen'; color: string; size: number; points: Array<{ x: number; y: number }>; highlightMode?: boolean; strokeShadow?: boolean }
  | {
      id: string
      tool: ShapeTool
      color: string
      size: number
      from: { x: number; y: number }
      to: { x: number; y: number }
      arrowStyle?: ArrowStyle
      curveDirection?: 1 | -1
      curveAmount?: number
      fromAnchor?: AnchorRef
      toAnchor?: AnchorRef
      lineStyle?: StrokeLineStyle
      strokeShadow?: boolean
      shapeFill?: ShapeFillMode
      cornerRadius?: number
      magnifierMode?: 'ellipse' | 'rectangle'
      magnifierRounded?: boolean
      magnifierCornerRadius?: number
      magnifierZoom?: number
      showOutline?: boolean
      pixelsPerCm?: number
    }
  | TextAction<'text'>
  | TextAction<'bubble'>
  | {
      id: string
      tool: 'stamp'
      color: string
      size: number
      at: { x: number; y: number }
      label: string
      tone: 'approved' | 'review' | 'private' | 'warning' | 'custom'
    }
  | {
      id: string
      tool: 'numStamp'
      color: string
      size: number
      at: { x: number; y: number }
      number: number
      numStampStyle?: NumStampStyle
    }
  | {
      id: string
      tool: 'cursorHighlight' | 'cursorSpotlight'
      color: string
      size: number
      at: { x: number; y: number }
    }

export type ShapeAction = Extract<CaptureAction, { from: { x: number; y: number } }>

export type CaptureExportPayload = {
  dataUrl: string
  rect: CaptureRect
  actions: CaptureAction[]
  exportedDataUrl?: string
  display?: CaptureImagePayload['display']
}

export type AppSettings = {
  startWithWindows: boolean
  minimizeToTray: boolean
  showNotifications: boolean
  autoCopyAfterCapture: boolean
  keepSelectionAfterAction: boolean
  captureCursor: boolean
  captureShortcut: string
  fullscreenShortcut: string
  scrollCaptureShortcut: string
  studioShortcut: string
  liveColorShortcut: string
  recordRegionShortcut: string
  recordFullscreenShortcut: string
  recordPauseShortcut: string
  copyShortcut: string
  saveShortcut: string
  printShortcut: string
  whatsappShortcut: string
  ocrShortcut: string
  undoShortcut: string
  redoShortcut: string
  selectShortcut: string
  moveShortcut: string
  penShortcut: string
  arrowShortcut: string
  magnifierShortcut: string
  blurShortcut: string
  pixelateShortcut: string
  textShortcut: string
  bubbleShortcut: string
  stampShortcut: string
  numStampShortcut: string
  rectShortcut: string
  ellipseShortcut: string
  lineShortcut: string
  starShortcut: string
  cancelShortcut: string
  printScreenShortcut: boolean
  /** Version of the automatic global-shortcut assignment last applied (Linux migrations). */
  desktopKeysVersion?: number
  shortcutScheme?: number
  defaultFormat: 'png' | 'jpg'
  language: AppLanguage
  theme: AppThemeId
  videoQuality: VideoQuality
  videoFps: 24 | 30 | 60
  videoResolution: VideoResolution
  recordAudio: boolean
  audioSource: AudioSource
  microphoneDeviceId: string
  systemAudioDeviceId: string
  microphoneGain: number
  webcamEnabled: boolean
  webcamShape: WebcamShape
  webcamSize: number
  webcamFrameColor: string
  webcamDeviceId: string
  updateCheckMode: UpdateCheckMode
  includePrereleases: boolean
  lastUpdateCheck: string
}

export type SettingsShortcutKey = keyof Pick<
  AppSettings,
  | 'captureShortcut'
  | 'fullscreenShortcut'
  | 'scrollCaptureShortcut'
  | 'studioShortcut'
  | 'liveColorShortcut'
  | 'recordRegionShortcut'
  | 'recordFullscreenShortcut'
  | 'recordPauseShortcut'
  | 'copyShortcut'
  | 'saveShortcut'
  | 'printShortcut'
  | 'whatsappShortcut'
  | 'ocrShortcut'
  | 'undoShortcut'
  | 'redoShortcut'
  | 'selectShortcut'
  | 'moveShortcut'
  | 'penShortcut'
  | 'arrowShortcut'
  | 'magnifierShortcut'
  | 'blurShortcut'
  | 'pixelateShortcut'
  | 'textShortcut'
  | 'bubbleShortcut'
  | 'stampShortcut'
  | 'numStampShortcut'
  | 'rectShortcut'
  | 'ellipseShortcut'
  | 'lineShortcut'
  | 'starShortcut'
  | 'cancelShortcut'
>

export type ExportFormat = 'png' | 'jpeg' | 'jpg' | 'pdf'

export const defaultAppSettings: AppSettings = {
  startWithWindows: false,
  minimizeToTray: true,
  showNotifications: true,
  autoCopyAfterCapture: false,
  keepSelectionAfterAction: false,
  captureCursor: false,
  captureShortcut: 'Alt+Shift+S',
  fullscreenShortcut: 'Alt+Shift+F',
  scrollCaptureShortcut: 'Alt+Shift+L',
  studioShortcut: 'Alt+Shift+E',
  liveColorShortcut: 'Ctrl+Shift+C',
  recordRegionShortcut: 'Alt+Shift+R',
  recordFullscreenShortcut: 'Alt+Shift+V',
  recordPauseShortcut: 'Alt+Shift+P',
  copyShortcut: 'Ctrl+C',
  saveShortcut: 'Ctrl+S',
  printShortcut: 'Ctrl+P',
  whatsappShortcut: 'Ctrl+Shift+W',
  ocrShortcut: 'Ctrl+Shift+O',
  undoShortcut: 'Ctrl+Z',
  redoShortcut: 'Ctrl+Y',
  selectShortcut: 'V',
  moveShortcut: 'M',
  penShortcut: 'P',
  arrowShortcut: 'A',
  magnifierShortcut: 'L',
  blurShortcut: 'B',
  pixelateShortcut: 'X',
  textShortcut: 'T',
  bubbleShortcut: 'U',
  stampShortcut: 'K',
  numStampShortcut: 'N',
  rectShortcut: 'R',
  ellipseShortcut: 'O',
  lineShortcut: 'I',
  starShortcut: 'G',
  cancelShortcut: 'Esc',
  printScreenShortcut: true,
  defaultFormat: 'png',
  language: 'auto',
  theme: DEFAULT_THEME_ID,
  videoQuality: 'balanced',
  videoFps: 30,
  videoResolution: 'auto',
  recordAudio: true,
  audioSource: 'microphone',
  microphoneDeviceId: '',
  systemAudioDeviceId: '',
  microphoneGain: 100,
  webcamEnabled: false,
  webcamShape: 'circle',
  webcamSize: 180,
  webcamFrameColor: '#d94cff',
  webcamDeviceId: '',
  updateCheckMode: 'startup',
  includePrereleases: true,
  lastUpdateCheck: ''
}
