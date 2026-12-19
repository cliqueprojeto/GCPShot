import { useEffect, useState } from 'react'
import { Check, CheckCircle2, Copy, RefreshCw, ScanText, Sparkles, WrapText, X } from 'lucide-react'
import type { AppLanguage } from '../shared/i18n'
import { cleanOcrText, OCR_LANGUAGE_OPTIONS, resolveOcrLanguagePack, type OcrLanguagePreference, type OcrResult } from '../shared/ocr'

type OcrModalProps = {
  imageDataUrl: string
  uiLanguage: AppLanguage
  inCaptureOverlay?: boolean
  autoCopy?: boolean
  initialResult?: OcrResult | null
  onClose: () => void
  onCopied?: (text: string) => void
}

/** Preprocesses small/low-contrast screenshots on an offscreen canvas for crisper embedded OCR. */
export async function preprocessImageForOcr(dataUrl: string): Promise<string> {
  try {
    const img = new Image()
    img.src = dataUrl
    await img.decode()
    const minDim = Math.min(img.naturalWidth, img.naturalHeight)
    const scale = minDim < 220 ? 2.5 : minDim < 500 ? 1.8 : 1.25
    const w = Math.min(3200, Math.round(img.naturalWidth * scale))
    const h = Math.min(3200, Math.round(img.naturalHeight * scale))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, w)
    canvas.height = Math.max(1, h)
    const ctx = canvas.getContext('2d')
    if (!ctx) return dataUrl
    ctx.fillStyle = '#ffffff'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    ctx.imageSmoothingEnabled = true
    ctx.imageSmoothingQuality = 'high'
    ctx.filter = 'contrast(1.18)'
    ctx.drawImage(img, 0, 0, canvas.width, canvas.height)
    return canvas.toDataURL('image/png')
  } catch {
    return dataUrl
  }
}

export function OcrModal({
  imageDataUrl,
  uiLanguage,
  inCaptureOverlay = false,
  autoCopy = true,
  initialResult = null,
  onClose,
  onCopied
}: OcrModalProps): JSX.Element {
  const [langPref, setLangPref] = useState<OcrLanguagePreference>('auto')
  const [loading, setLoading] = useState(!initialResult)
  const [result, setResult] = useState<OcrResult | null>(initialResult)
  const [rawText, setRawText] = useState(initialResult?.text ?? '')
  const [text, setText] = useState(initialResult?.text ? cleanOcrText(initialResult.text, false) : '')
  const [joinLines, setJoinLines] = useState(false)
  const [copied, setCopied] = useState(Boolean(autoCopy && initialResult?.ok && initialResult.text.trim()))
  const [autoCopied, setAutoCopied] = useState(Boolean(autoCopy && initialResult?.ok && initialResult.text.trim()))

  const resolvedPack = resolveOcrLanguagePack(uiLanguage, langPref)

  async function runRecognition(pref: OcrLanguagePreference): Promise<void> {
    setLoading(true)
    setCopied(false)
    setAutoCopied(false)
    try {
      const prepared = await preprocessImageForOcr(imageDataUrl)
      const ocr = await window.gcpshot.recognizeOcr({
        imageDataUrl: prepared,
        uiLanguage,
        languageOverride: pref
      })
      setResult(ocr)
      setRawText(ocr.text)
      const cleaned = cleanOcrText(ocr.text, joinLines)
      setText(cleaned)
      if (autoCopy && ocr.ok && cleaned.trim()) {
        await window.gcpshot.copyOcrText(cleaned, false).catch(() => {})
        setCopied(true)
        setAutoCopied(true)
        onCopied?.(cleaned)
      }
    } catch (error) {
      setResult({
        ok: false,
        text: '',
        confidence: 0,
        language: resolvedPack,
        durationMs: 0,
        error: error instanceof Error ? error.message : 'Falha no OCR.'
      })
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (initialResult && langPref === 'auto') {
      return
    }
    void runRecognition(langPref)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [imageDataUrl, langPref])

  function toggleJoinLines(): void {
    const next = !joinLines
    setJoinLines(next)
    if (rawText) {
      const formatted = cleanOcrText(rawText, next)
      setText(formatted)
      if (autoCopy && formatted.trim()) {
        void window.gcpshot.copyOcrText(formatted, false).catch(() => {})
        setCopied(true)
      }
    }
  }

  async function copyText(closeAfter: boolean): Promise<void> {
    if (!text.trim()) return
    await window.gcpshot.copyOcrText(text, closeAfter && inCaptureOverlay)
    setCopied(true)
    onCopied?.(text)
    if (!closeAfter) {
      window.setTimeout(() => setCopied(false), 2000)
    } else if (!inCaptureOverlay) {
      onClose()
    }
  }

  const wordCount = text.trim() ? text.trim().split(/\s+/).length : 0

  return (
    <div
      className="gcp-modal-backdrop ocr-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="ocr-modal-title"
      onMouseDown={(event) => {
        event.stopPropagation()
        if (event.target === event.currentTarget) onClose()
      }}
      onKeyDown={(event) => {
        event.stopPropagation()
        if (event.key === 'Escape') onClose()
      }}
    >
      <div className="gcp-modal ocr-modal" onMouseDown={(event) => event.stopPropagation()}>
        <header className="gcp-modal-header">
          <div className="gcp-modal-title-group">
            <span className="gcp-modal-icon accent">
              <ScanText size={19} />
            </span>
            <div>
              <p className="gcp-modal-eyebrow">OCR EMBUTIDO · 100% OFFLINE</p>
              <h3 id="ocr-modal-title">Texto extraído da captura</h3>
            </div>
          </div>
          <button type="button" className="gcp-icon-close" onClick={onClose} aria-label="Fechar OCR">
            <X size={18} />
          </button>
        </header>

        {!loading && autoCopied && (
          <div className="ocr-autocopied-banner" role="status">
            <CheckCircle2 size={16} />
            <span>Texto copiado automaticamente para a área de transferência — pronto para colar com {/Mac/.test(navigator.platform) ? 'Command+V' : 'Ctrl+V'}!</span>
          </div>
        )}

        <div className="ocr-toolbar">
          <label className="ocr-lang-picker">
            <span>Idioma</span>
            <select
              aria-label="Idioma do OCR"
              value={langPref}
              disabled={loading}
              onChange={(event) => setLangPref(event.currentTarget.value as OcrLanguagePreference)}
            >
              {OCR_LANGUAGE_OPTIONS.map((option) => (
                <option key={option.id} value={option.id}>
                  {option.label}
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            className={joinLines ? 'gcp-chip active' : 'gcp-chip'}
            disabled={loading || !rawText}
            onClick={toggleJoinLines}
            title="Unir quebras de linha em parágrafos contínuos"
          >
            <WrapText size={15} /> Unir linhas
          </button>
          <button
            type="button"
            className="gcp-chip"
            disabled={loading}
            onClick={() => void runRecognition(langPref)}
            title="Reprocessar reconhecimento"
          >
            <RefreshCw size={15} className={loading ? 'spin' : ''} /> Reprocessar
          </button>
        </div>

        <div className="ocr-body">
          <div className="ocr-preview-strip">
            <img src={imageDataUrl} alt="Área analisada pelo OCR" />
            <div className="ocr-meta-pills">
              <span className="ocr-pill">Modelo: {result?.language || resolvedPack}</span>
              {!loading && result?.ok && (
                <>
                  <span className="ocr-pill">Confiança: {result.confidence}%</span>
                  <span className="ocr-pill">{wordCount} palavras · {text.length} caracteres</span>
                  <span className="ocr-pill">{(result.durationMs / 1000).toFixed(1)}s</span>
                </>
              )}
            </div>
          </div>

          {loading ? (
            <div className="ocr-loading-state">
              <Sparkles size={24} className="ocr-pulse" />
              <strong>Escaneando texto automaticamente…</strong>
              <span>Processamento local embutido priorizando {resolvedPack}. Nenhum dado sai do computador.</span>
            </div>
          ) : result && !result.ok ? (
            <div className="ocr-error-state" role="alert">
              <strong>Não foi possível reconhecer o texto</strong>
              <span>{result.error}</span>
            </div>
          ) : (
            <textarea
              className="ocr-textarea"
              aria-label="Texto extraído"
              value={text}
              onChange={(event) => setText(event.currentTarget.value)}
              placeholder="Nenhum texto legível foi encontrado nesta seleção."
              rows={8}
            />
          )}
        </div>

        <footer className="gcp-modal-footer">
          <button type="button" className="gcp-btn secondary" onClick={onClose}>
            Fechar
          </button>
          <div className="gcp-modal-footer-right">
            <button
              type="button"
              className="gcp-btn secondary"
              disabled={loading || !text.trim()}
              onClick={() => void copyText(false)}
            >
              {copied ? <Check size={16} /> : <Copy size={16} />}
              {copied ? 'Copiado!' : 'Copiar texto'}
            </button>
            {inCaptureOverlay && (
              <button
                type="button"
                className="gcp-btn primary"
                disabled={loading || !text.trim()}
                onClick={() => void copyText(true)}
              >
                <Copy size={16} /> Concluir e colar
              </button>
            )}
          </div>
        </footer>
      </div>
    </div>
  )
}
