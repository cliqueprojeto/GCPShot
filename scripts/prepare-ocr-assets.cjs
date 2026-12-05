// Copies embedded OCR language models (por, eng, spa) into build/tessdata for 100% offline recognition.
const { copyFileSync, existsSync, mkdirSync, statSync } = require('node:fs')
const { join, resolve } = require('node:path')

const root = resolve(__dirname, '..')
const outputDir = join(root, 'build', 'tessdata')
mkdirSync(outputDir, { recursive: true })

const languages = ['por', 'eng', 'spa']
for (const lang of languages) {
  const source = join(root, 'node_modules', `@tesseract.js-data`, lang, '4.0.0_best_int', `${lang}.traineddata.gz`)
  if (!existsSync(source)) {
    throw new Error(`Missing embedded OCR model: ${source}. Run npm ci first.`)
  }
  const target = join(outputDir, `${lang}.traineddata.gz`)
  copyFileSync(source, target)
  const kb = Math.round(statSync(target).size / 1024)
  console.log(`OCR asset ready: build/tessdata/${lang}.traineddata.gz (${kb} KB)`)
}
