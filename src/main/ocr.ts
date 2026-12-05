import { app } from 'electron'
import { existsSync } from 'node:fs'
import { join } from 'node:path'
import { createWorker, type Worker } from 'tesseract.js'
import { cleanOcrText, resolveOcrLanguagePack, type OcrRequest, type OcrResult } from '../shared/ocr'

let activeWorker: Worker | null = null
let activeLang = ''
let ocrQueue: Promise<unknown> = Promise.resolve()

function tessdataDirectory(): string {
  const candidates = [
    join(process.resourcesPath, 'tessdata'),
    join(__dirname, '../../build/tessdata'),
    join(app.getAppPath(), 'build/tessdata'),
    join(process.cwd(), 'build/tessdata')
  ]
  const found = candidates.find((candidate) => existsSync(join(candidate, 'por.traineddata.gz')))
  if (!found) {
    throw new Error('Modelos de OCR embutidos não encontrados. Reinstale o aplicativo ou execute npm run build.')
  }
  return found
}

async function getWorker(langPack: string): Promise<Worker> {
  if (activeWorker && activeLang === langPack) {
    return activeWorker
  }
  if (activeWorker) {
    await activeWorker.terminate().catch(() => {})
    activeWorker = null
    activeLang = ''
  }
  const langPath = tessdataDirectory()
  const worker = await createWorker(langPack, 1, {
    langPath,
    gzip: true,
    cacheMethod: 'none',
    errorHandler: () => {}
  })
  activeWorker = worker
  activeLang = langPack
  return worker
}

function resolveMainUiLanguage(uiLanguage: OcrRequest['uiLanguage']): OcrRequest['uiLanguage'] {
  if (uiLanguage !== 'auto') return uiLanguage
  const locale = (app.getLocale() || 'pt-BR').toLowerCase()
  if (locale.startsWith('es')) return 'es'
  if (locale.startsWith('en')) return 'en'
  return 'pt-BR'
}

export function recognizeImageText(request: OcrRequest): Promise<OcrResult> {
  const job = ocrQueue.then(async (): Promise<OcrResult> => {
    const started = Date.now()
    const langPack = resolveOcrLanguagePack(resolveMainUiLanguage(request.uiLanguage), request.languageOverride)
    try {
      const base64 = request.imageDataUrl.replace(/^data:image\/[a-zA-Z0-9.+-]+;base64,/, '')
      if (!base64) {
        return { ok: false, text: '', confidence: 0, language: langPack, durationMs: 0, error: 'Imagem inválida para OCR.' }
      }
      const buffer = Buffer.from(base64, 'base64')
      const worker = await getWorker(langPack)
      const { data } = await worker.recognize(buffer)
      const text = cleanOcrText(data.text || '')
      return {
        ok: true,
        text,
        confidence: Math.round(data.confidence || 0),
        language: langPack,
        durationMs: Date.now() - started
      }
    } catch (error) {
      return {
        ok: false,
        text: '',
        confidence: 0,
        language: langPack,
        durationMs: Date.now() - started,
        error: error instanceof Error ? error.message : 'Não foi possível extrair texto da imagem.'
      }
    }
  })
  ocrQueue = job.catch(() => {})
  return job
}

export type OcrWordBox = {
  text: string
  x0: number
  y0: number
  x1: number
  y1: number
}

export function recognizeWordsForPdf(
  pngBuffer: Buffer,
  uiLanguage: OcrRequest['uiLanguage']
): Promise<OcrWordBox[]> {
  const job = ocrQueue.then(async (): Promise<OcrWordBox[]> => {
    try {
      const langPack = resolveOcrLanguagePack(resolveMainUiLanguage(uiLanguage))
      const worker = await getWorker(langPack)
      const { data } = await worker.recognize(pngBuffer, {}, { blocks: true })
      const words: OcrWordBox[] = []
      const blocks = (data as { blocks?: Array<{ paragraphs?: Array<{ lines?: Array<{ words?: Array<{ text?: string; bbox?: { x0: number; y0: number; x1: number; y1: number } }> }> }> }> }).blocks ?? []
      for (const block of blocks) {
        for (const paragraph of block.paragraphs ?? []) {
          for (const line of paragraph.lines ?? []) {
            for (const word of line.words ?? []) {
              const value = (word.text || '').trim()
              if (!value || !word.bbox) continue
              words.push({
                text: value,
                x0: word.bbox.x0,
                y0: word.bbox.y0,
                x1: word.bbox.x1,
                y1: word.bbox.y1
              })
            }
          }
        }
      }
      return words
    } catch {
      return []
    }
  })
  ocrQueue = job.catch(() => {})
  return job
}

export async function disposeOcrWorker(): Promise<void> {
  if (!activeWorker) return
  const worker = activeWorker
  activeWorker = null
  activeLang = ''
  await worker.terminate().catch(() => {})
}
