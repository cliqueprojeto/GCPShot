import { Highlighter, Pen, RotateCcw, Sparkles } from 'lucide-react'
import type {
  ArrowStyle,
  CaptureAction,
  NumStampStyle,
  ShapeFillMode,
  StrokeLineStyle,
  TextBackgroundMode
} from '../shared/capture'
import type { AppLanguage } from '../shared/i18n'
import { t } from '../shared/i18n'
import type { EditorTool } from './icons'

export type StampTone = Extract<CaptureAction, { tool: 'stamp' }>['tone']
export type StampPreset = { label: string; tone: StampTone }

type Props = {
  tool: EditorTool
  language: AppLanguage
  color: string
  arrowStyle: ArrowStyle
  lineStyle: StrokeLineStyle
  strokeShadow: boolean
  shapeFill: ShapeFillMode
  rectCornerRadius: number
  highlightMode: boolean
  textBackground: TextBackgroundMode
  numStampStyle: NumStampStyle
  nextNumStamp: number
  magnifierMode: 'ellipse' | 'rectangle'
  magnifierWidth: number
  magnifierHeight: number
  magnifierCornerRadius: number
  magnifierZoom: number
  privacyIntensity: number
  bubbleStyle: 'speech' | 'caption' | 'thought'
  bubbleBackground: 'filled' | 'transparent' | 'outline'
  stampLabel: string
  stampTone: StampTone
  stampSize: number
  allStampPresets: StampPreset[]
  onArrowStyle: (value: ArrowStyle) => void
  onLineStyle: (value: StrokeLineStyle) => void
  onStrokeShadow: (value: boolean) => void
  onShapeFill: (value: ShapeFillMode) => void
  onRectCornerRadius: (value: number) => void
  onHighlightMode: (value: boolean) => void
  onTextBackground: (value: TextBackgroundMode) => void
  onNumStampStyle: (value: NumStampStyle) => void
  onResetNumStamp: () => void
  onMagnifierMode: (value: 'ellipse' | 'rectangle') => void
  onMagnifierWidth: (value: number) => void
  onMagnifierHeight: (value: number) => void
  onMagnifierCornerRadius: (value: number) => void
  onMagnifierZoom: (value: number) => void
  onPrivacyIntensity: (value: number) => void
  onBubbleStyle: (value: 'speech' | 'caption' | 'thought') => void
  onBubbleBackground: (value: 'filled' | 'transparent' | 'outline') => void
  onStampSelect: (tone: StampTone, label: string) => void
  onStampLabel: (value: string) => void
  onStampSize: (value: number) => void
  onSaveStampPreset: () => void
}

const ARROW_STYLES: ReadonlyArray<{ id: ArrowStyle; label: string }> = [
  { id: 'snagit', label: 'Snagit' },
  { id: 'classic', label: 'Clássica' },
  { id: 'stealth', label: 'Stealth' },
  { id: 'wide', label: 'Bloco' },
  { id: 'double', label: 'Dupla' },
  { id: 'open', label: 'Aberta' }
]

const LINE_STYLES: ReadonlyArray<{ id: StrokeLineStyle; label: string }> = [
  { id: 'solid', label: 'Sólida' },
  { id: 'dashed', label: 'Tracejada' },
  { id: 'dotted', label: 'Pontilhada' }
]

const SHAPE_FILLS: ReadonlyArray<{ id: ShapeFillMode; label: string }> = [
  { id: 'none', label: 'Contorno' },
  { id: 'tinted', label: 'Translúcido' },
  { id: 'solid', label: 'Sólido' }
]

function ArrowMiniIcon({ style, color }: { style: ArrowStyle; color: string }): JSX.Element {
  if (style === 'snagit') {
    return (
      <svg viewBox="0 0 42 18" className="arrow-mini-svg" aria-hidden="true">
        <polygon
          points="3,10 26,11.8 24,15.5 39,9 24,2.5 26,6.2 3,8"
          fill={color}
          stroke="#ffffff"
          strokeWidth="1.2"
          strokeLinejoin="round"
        />
      </svg>
    )
  }
  if (style === 'wide') {
    return (
      <svg viewBox="0 0 42 18" className="arrow-mini-svg" aria-hidden="true">
        <polygon
          points="3,12 24,12 24,16 39,9 24,2 24,6 3,6"
          fill={color}
          stroke="#ffffff"
          strokeWidth="1.1"
          strokeLinejoin="round"
        />
      </svg>
    )
  }
  if (style === 'stealth') {
    return (
      <svg viewBox="0 0 42 18" className="arrow-mini-svg" aria-hidden="true">
        <line x1="3" y1="9" x2="30" y2="9" stroke={color} strokeWidth="2.6" strokeLinecap="round" />
        <polygon points="39,9 23,3 28,9 23,15" fill={color} />
      </svg>
    )
  }
  if (style === 'double') {
    return (
      <svg viewBox="0 0 42 18" className="arrow-mini-svg" aria-hidden="true">
        <line x1="11" y1="9" x2="31" y2="9" stroke={color} strokeWidth="2.4" strokeLinecap="round" />
        <polygon points="39,9 29,4 31,9 29,14" fill={color} />
        <polygon points="3,9 13,4 11,9 13,14" fill={color} />
      </svg>
    )
  }
  if (style === 'open') {
    return (
      <svg viewBox="0 0 42 18" className="arrow-mini-svg" aria-hidden="true">
        <line x1="3" y1="9" x2="37" y2="9" stroke={color} strokeWidth="2.3" strokeLinecap="round" />
        <polyline points="28,3.5 37,9 28,14.5" fill="none" stroke={color} strokeWidth="2.3" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
    )
  }
  return (
    <svg viewBox="0 0 42 18" className="arrow-mini-svg" aria-hidden="true">
      <line x1="3" y1="9" x2="29" y2="9" stroke={color} strokeWidth="2.6" strokeLinecap="round" />
      <polygon points="39,9 26,3.5 28.5,9 26,14.5" fill={color} />
    </svg>
  )
}

export function CaptureSubOptions(props: Props): JSX.Element {
  const { tool, language, color } = props

  return (
    <div className="toolbar-options-dock">
      {tool === 'arrow' && (
        <>
          <div className="dock-group">
            <span className="dock-group-label">Estilo</span>
            <div className="dock-segmented arrow-style-grid">
              {ARROW_STYLES.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  className={props.arrowStyle === item.id ? 'dock-pill active' : 'dock-pill'}
                  onClick={() => props.onArrowStyle(item.id)}
                  title={item.label}
                >
                  <ArrowMiniIcon style={item.id} color={props.arrowStyle === item.id ? '#ffffff' : color} />
                  <span>{item.label}</span>
                </button>
              ))}
            </div>
          </div>

          {props.arrowStyle !== 'snagit' && props.arrowStyle !== 'wide' && (
            <div className="dock-group">
              <span className="dock-group-label">Traço</span>
              <div className="dock-segmented">
                {LINE_STYLES.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    className={props.lineStyle === item.id ? 'dock-pill active' : 'dock-pill'}
                    onClick={() => props.onLineStyle(item.id)}
                  >
                    {item.label}
                  </button>
                ))}
              </div>
            </div>
          )}

          <button
            type="button"
            className={props.strokeShadow ? 'dock-pill active' : 'dock-pill'}
            onClick={() => props.onStrokeShadow(!props.strokeShadow)}
            title="Sombra e contorno de destaque estilo Snagit"
          >
            <Sparkles size={13} /> Sombra &amp; Borda
          </button>
        </>
      )}

      {tool === 'pen' && (
        <>
          <div className="dock-segmented">
            <button
              type="button"
              className={!props.highlightMode ? 'dock-pill active' : 'dock-pill'}
              onClick={() => props.onHighlightMode(false)}
            >
              <Pen size={13} /> Caneta
            </button>
            <button
              type="button"
              className={props.highlightMode ? 'dock-pill active' : 'dock-pill'}
              onClick={() => props.onHighlightMode(true)}
            >
              <Highlighter size={13} /> Marca-texto
            </button>
          </div>
          <button
            type="button"
            className={props.strokeShadow ? 'dock-pill active' : 'dock-pill'}
            onClick={() => props.onStrokeShadow(!props.strokeShadow)}
          >
            <Sparkles size={13} /> Sombra
          </button>
        </>
      )}

      {(tool === 'rect' || tool === 'ellipse' || tool === 'line' || tool === 'star') && (
        <>
          {tool !== 'line' && (
            <div className="dock-group">
              <span className="dock-group-label">Preenchimento</span>
              <div className="dock-segmented">
                {SHAPE_FILLS.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    className={props.shapeFill === item.id ? 'dock-pill active' : 'dock-pill'}
                    onClick={() => props.onShapeFill(item.id)}
                  >
                    {item.label}
                  </button>
                ))}
              </div>
            </div>
          )}
          <div className="dock-group">
            <span className="dock-group-label">Traço</span>
            <div className="dock-segmented">
              {LINE_STYLES.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  className={props.lineStyle === item.id ? 'dock-pill active' : 'dock-pill'}
                  onClick={() => props.onLineStyle(item.id)}
                >
                  {item.label}
                </button>
              ))}
            </div>
          </div>
          {tool === 'rect' && (
            <label className="dock-slider-row">
              <span>Cantos: {props.rectCornerRadius}px</span>
              <input
                className="dock-slider"
                type="range"
                min="0"
                max="28"
                value={props.rectCornerRadius}
                onChange={(event) => props.onRectCornerRadius(Number(event.currentTarget.value))}
              />
            </label>
          )}
          <button
            type="button"
            className={props.strokeShadow ? 'dock-pill active' : 'dock-pill'}
            onClick={() => props.onStrokeShadow(!props.strokeShadow)}
          >
            <Sparkles size={13} /> Sombra
          </button>
        </>
      )}

      {tool === 'text' && (
        <>
          <div className="dock-group">
            <span className="dock-group-label">Fundo do texto</span>
            <div className="dock-segmented">
              {([
                ['none', 'Livre'],
                ['pill', 'Pílula'],
                ['card', 'Cartão']
              ] as const).map(([id, label]) => (
                <button
                  key={id}
                  type="button"
                  className={props.textBackground === id ? 'dock-pill active' : 'dock-pill'}
                  onClick={() => props.onTextBackground(id)}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>
          <button
            type="button"
            className={props.strokeShadow ? 'dock-pill active' : 'dock-pill'}
            onClick={() => props.onStrokeShadow(!props.strokeShadow)}
          >
            <Sparkles size={13} /> Sombra
          </button>
        </>
      )}

      {tool === 'numStamp' && (
        <>
          <div className="dock-group">
            <span className="dock-group-label">Formato</span>
            <div className="dock-segmented">
              {([
                ['circle', 'Círculo'],
                ['rounded', 'Quadrado'],
                ['outline', 'Contorno']
              ] as const).map(([id, label]) => (
                <button
                  key={id}
                  type="button"
                  className={props.numStampStyle === id ? 'dock-pill active' : 'dock-pill'}
                  onClick={() => props.onNumStampStyle(id)}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>
          <span className="dock-counter-badge">Próximo: #{props.nextNumStamp}</span>
          <button type="button" className="dock-pill" onClick={props.onResetNumStamp} title="Reiniciar numeração em 1">
            <RotateCcw size={13} /> Reiniciar #1
          </button>
        </>
      )}

      {tool === 'magnifier' && (
        <>
          <div className="dock-segmented">
            <button
              type="button"
              className={props.magnifierMode === 'rectangle' ? 'dock-pill active' : 'dock-pill'}
              onClick={() => props.onMagnifierMode('rectangle')}
            >
              {t(language, 'magnifierRect')}
            </button>
            <button
              type="button"
              className={props.magnifierMode === 'ellipse' ? 'dock-pill active' : 'dock-pill'}
              onClick={() => props.onMagnifierMode('ellipse')}
            >
              {t(language, 'magnifierEllipse')}
            </button>
          </div>
          <div className="dock-segmented">
            {[1.5, 2.15, 2.75, 3.5].map((z) => (
              <button
                key={z}
                type="button"
                className={Math.abs(props.magnifierZoom - z) < 0.1 ? 'dock-pill active' : 'dock-pill'}
                onClick={() => props.onMagnifierZoom(z)}
              >
                {z === 2.15 ? '2×' : `${z}×`}
              </button>
            ))}
          </div>
          <label className="dock-slider-row">
            <span>{t(language, 'magnifierWidth')}: {props.magnifierWidth}px</span>
            <input
              className="dock-slider"
              type="range"
              min="80"
              max="900"
              value={props.magnifierWidth}
              onChange={(event) => props.onMagnifierWidth(Number(event.currentTarget.value))}
            />
          </label>
          <label className="dock-slider-row">
            <span>{t(language, 'magnifierHeight')}: {props.magnifierHeight}px</span>
            <input
              className="dock-slider"
              type="range"
              min="60"
              max="700"
              value={props.magnifierHeight}
              onChange={(event) => props.onMagnifierHeight(Number(event.currentTarget.value))}
            />
          </label>
          <label className="dock-slider-row">
            <span>{t(language, 'magnifierCorners')}: {props.magnifierMode === 'rectangle' ? `${props.magnifierCornerRadius}px` : '—'}</span>
            <input
              className="dock-slider"
              type="range"
              min="0"
              max="32"
              value={props.magnifierCornerRadius}
              disabled={props.magnifierMode !== 'rectangle'}
              onChange={(event) => props.onMagnifierCornerRadius(Number(event.currentTarget.value))}
            />
          </label>
        </>
      )}

      {(tool === 'blur' || tool === 'pixelate') && (
        <label className="dock-slider-row dock-slider-row-wide">
          <span>{t(language, 'toolIntensity')}: {props.privacyIntensity}</span>
          <input
            className="dock-slider"
            type="range"
            min="2"
            max="18"
            value={props.privacyIntensity}
            onChange={(event) => props.onPrivacyIntensity(Number(event.currentTarget.value))}
          />
        </label>
      )}

      {tool === 'bubble' && (
        <>
          <div className="dock-segmented">
            {([
              ['speech', t(language, 'bubbleSpeech')],
              ['caption', t(language, 'bubbleCaption')],
              ['thought', t(language, 'bubbleThought')]
            ] as const).map(([id, label]) => (
              <button
                key={id}
                type="button"
                className={props.bubbleStyle === id ? 'dock-pill active' : 'dock-pill'}
                onClick={() => props.onBubbleStyle(id)}
              >
                {label}
              </button>
            ))}
          </div>
          <div className="dock-segmented">
            {([
              ['filled', t(language, 'bgFilled')],
              ['transparent', t(language, 'bgTransparent')],
              ['outline', t(language, 'bgOutline')]
            ] as const).map(([id, label]) => (
              <button
                key={id}
                type="button"
                className={props.bubbleBackground === id ? 'dock-pill active' : 'dock-pill'}
                onClick={() => props.onBubbleBackground(id)}
              >
                {label}
              </button>
            ))}
          </div>
        </>
      )}

      {tool === 'stamp' && (
        <>
          <div className="dock-segmented stamp-chip-row">
            {props.allStampPresets.map((stamp) => (
              <button
                key={`${stamp.tone}:${stamp.label}`}
                type="button"
                className={props.stampLabel === stamp.label ? 'dock-pill active' : 'dock-pill'}
                onClick={() => props.onStampSelect(stamp.tone, stamp.label)}
              >
                {stamp.label}
              </button>
            ))}
          </div>
          <input
            className="stamp-input"
            value={props.stampLabel}
            maxLength={18}
            onChange={(event) => props.onStampLabel(event.currentTarget.value.toUpperCase())}
            placeholder={t(language, 'stampPlaceholder')}
          />
          <label className="dock-slider-row stamp-size-row">
            <span>Tamanho: {props.stampSize}px</span>
            <input
              className="dock-slider"
              type="range"
              min="18"
              max="96"
              value={props.stampSize}
              onChange={(event) => props.onStampSize(Number(event.currentTarget.value))}
            />
          </label>
          <button type="button" className="dock-pill active" onClick={props.onSaveStampPreset}>
            Salvar modelo
          </button>
        </>
      )}
    </div>
  )
}
