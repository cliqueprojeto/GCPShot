import type { AppLanguage } from './i18n'
import { resolveLanguage } from './i18n'

export type OcrLanguagePreference = 'auto' | 'por+eng' | 'por' | 'eng' | 'spa+eng' | 'spa'

export type OcrRequest = {
  imageDataUrl: string
  uiLanguage: AppLanguage
  languageOverride?: OcrLanguagePreference
}

export type OcrResult = {
  ok: boolean
  text: string
  confidence: number
  language: string
  durationMs: number
  error?: string
}

export const OCR_LANGUAGE_OPTIONS: ReadonlyArray<{ id: OcrLanguagePreference; label: string }> = [
  { id: 'auto', label: 'Idioma da interface (auto)' },
  { id: 'por+eng', label: 'Português + Inglês' },
  { id: 'por', label: 'Português' },
  { id: 'eng', label: 'English' },
  { id: 'spa+eng', label: 'Español + English' },
  { id: 'spa', label: 'Español' }
]

/**
 * Resolves the embedded Tesseract language pack string prioritizing the active UI language.
 * Primary language comes first so accents and dictionary weights match the user's interface.
 */
export function resolveOcrLanguagePack(uiLanguage: AppLanguage, override?: OcrLanguagePreference): string {
  if (override && override !== 'auto') {
    return override
  }
  const resolved = resolveLanguage(uiLanguage)
  if (resolved === 'en') return 'eng'
  if (resolved === 'es') return 'spa+eng'
  return 'por+eng'
}

export function cleanOcrText(raw: string, joinLines = false): string {
  const normalized = raw.replace(/\r\n/g, '\n').replace(/[ \t]+\n/g, '\n').replace(/\n{3,}/g, '\n\n').trim()
  if (!joinLines) return normalized
  return normalized
    .split(/\n{2,}/)
    .map((paragraph) => paragraph.replace(/\n+/g, ' ').replace(/\s{2,}/g, ' ').trim())
    .filter(Boolean)
    .join('\n\n')
}
