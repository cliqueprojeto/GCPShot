const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')

function moduleFrom(filePath, extraRequires = {}) {
  const source = ts.transpileModule(fs.readFileSync(filePath, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const context = {
    exports: {},
    require: (id) => (id in extraRequires ? extraRequires[id] : require(id))
  }
  vm.runInNewContext(source, context)
  return context.exports
}

// 1. Themes catalog (4 dark + 4 light, valid resolution)
const themes = moduleFrom('src/shared/themes.ts')
assert.equal(themes.APP_THEMES.length, 8, 'Expected 8 curated themes (4 dark + 4 light)')
assert.equal(themes.APP_THEMES.filter((t) => t.mode === 'dark').length, 4)
assert.equal(themes.APP_THEMES.filter((t) => t.mode === 'light').length, 4)
assert.equal(themes.isValidThemeId('obsidian-violet'), true)
assert.equal(themes.isValidThemeId('alabaster-violet'), true)
assert.equal(themes.isValidThemeId('non-existent'), false)
assert.equal(themes.getThemeById('non-existent').id, themes.DEFAULT_THEME_ID)
for (const theme of themes.APP_THEMES) {
  assert.match(theme.windowBg, /^#[0-9a-fA-F]{6}$/, `Invalid windowBg for ${theme.id}`)
  assert.equal(theme.swatches.length, 4, `Expected 4 swatches for ${theme.id}`)
}

// 2. OCR language pack resolution prioritizing interface language
const i18n = moduleFrom('src/shared/i18n.ts')
const ocr = moduleFrom('src/shared/ocr.ts', { './i18n': i18n })
assert.equal(ocr.resolveOcrLanguagePack('pt-BR', 'auto'), 'por+eng')
assert.equal(ocr.resolveOcrLanguagePack('en', 'auto'), 'eng')
assert.equal(ocr.resolveOcrLanguagePack('es', 'auto'), 'spa+eng')
assert.equal(ocr.resolveOcrLanguagePack('en', 'por+eng'), 'por+eng')
assert.equal(ocr.resolveOcrLanguagePack('pt-BR', 'spa+eng'), 'spa+eng')
assert.equal(ocr.cleanOcrText('  Olá   mundo \r\n\r\n\r\n GCPShot  '), 'Olá   mundo\n\n GCPShot')
assert.equal(ocr.cleanOcrText('Linha 1\nLinha 2\n\nParágrafo 2', true), 'Linha 1 Linha 2\n\nParágrafo 2')

// 3. Snagit-style arrow polygon geometry
const renderer = moduleFrom('src/renderer/annotationRenderer.ts')
const snagitPoly = renderer.buildSnagitArrowPolygon({ x: 10, y: 10 }, { x: 150, y: 80 }, 5)
assert.equal(snagitPoly.length, 7, 'Snagit arrow must form a 7-vertex tapered polygon')
assert.ok(snagitPoly.every((p) => Number.isFinite(p.x) && Number.isFinite(p.y)))
const widePoly = renderer.buildWideArrowPolygon({ x: 10, y: 10 }, { x: 150, y: 80 }, 5)
assert.equal(widePoly.length, 7, 'Wide block arrow must form a 7-vertex polygon')
assert.equal(renderer.svgDashArrayForLineStyle('dashed', 4), '12.8 8')

// 4. Android APK asset matching in updates.ts
const updates = moduleFrom('src/shared/updates.ts')
const releaseAssets = [
  'GCPShot-0.9.0-Windows-x64.exe',
  'GCPShot-0.9.0-macOS-arm64.dmg',
  'GCPShot-0.9.0-Linux-amd64.deb',
  'GCPShot-0.9.0-Android.apk'
]
assert.equal(updates.matchUpdateAsset(releaseAssets, 'android', 'arm64'), 'GCPShot-0.9.0-Android.apk')

console.log('v0.9.0 themes, offline OCR language resolution, Snagit arrow geometry and Android APK update matching passed.')
