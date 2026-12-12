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

// 3. GCP Pro arrow polygon, curved/mind-map/elbow paths & magnetic auto-connectors
const renderer = moduleFrom('src/renderer/annotationRenderer.ts')
const proPoly = renderer.buildGcpProArrowPolygon({ x: 10, y: 10 }, { x: 150, y: 80 }, 5)
assert.equal(proPoly.length, 7, 'GCP Pro arrow must form a 7-vertex tapered polygon')
assert.ok(proPoly.every((p) => Number.isFinite(p.x) && Number.isFinite(p.y)))
const widePoly = renderer.buildWideArrowPolygon({ x: 10, y: 10 }, { x: 150, y: 80 }, 5)
assert.equal(widePoly.length, 7, 'Wide block arrow must form a 7-vertex polygon')
assert.equal(renderer.svgDashArrayForLineStyle('dashed', 4), '12.8 8')

const curvedGeom = renderer.buildCurvedArrowGeometry({ x: 40, y: 40 }, { x: 240, y: 120 }, 'curved', 1, 0.28)
assert.equal(curvedGeom.kind, 'quadratic')
assert.ok(curvedGeom.svgPath.includes(' Q '))

const mindMapGeom = renderer.buildCurvedArrowGeometry({ x: 40, y: 40 }, { x: 280, y: 180 }, 's-curve', 1, 0.28, 'right', 'left')
assert.equal(mindMapGeom.kind, 'cubic')
assert.ok(mindMapGeom.svgPath.includes(' C '))

const elbowGeom = renderer.buildCurvedArrowGeometry({ x: 40, y: 40 }, { x: 280, y: 180 }, 'elbow', 1, 0.28, 'right', 'left')
assert.equal(elbowGeom.kind, 'elbow')
assert.ok(elbowGeom.svgPath.startsWith('M 40.0 40.0'))

const boxA = { id: 'node-a', tool: 'rect', color: '#7b2ff7', size: 4, from: { x: 100, y: 100 }, to: { x: 200, y: 160 } }
const boxB = { id: 'node-b', tool: 'rect', color: '#10b981', size: 4, from: { x: 340, y: 200 }, to: { x: 440, y: 260 } }
const snapped = renderer.findNearestAnchor({ x: 206, y: 132 }, [boxA, boxB], 24)
assert.equal(snapped?.actionId, 'node-a')
assert.equal(snapped?.side, 'right')

const linkedArrow = {
  id: 'edge-1',
  tool: 'arrow',
  arrowStyle: 's-curve',
  color: '#7b2ff7',
  size: 4,
  from: { x: 200, y: 130 },
  to: { x: 340, y: 230 },
  fromAnchor: { actionId: 'node-a', side: 'right' },
  toAnchor: { actionId: 'node-b', side: 'left' }
}
const movedBoxB = { ...boxB, from: { x: 380, y: 240 }, to: { x: 480, y: 300 } }
const synced = renderer.syncConnectedArrows([boxA, movedBoxB, linkedArrow])
assert.equal(synced[2].to.x, 380, 'Connected mind-map arrow X must follow moved shape')
assert.equal(synced[2].to.y, 270, 'Connected mind-map arrow Y must follow moved shape')

// 4. Android APK asset matching in updates.ts
const updates = moduleFrom('src/shared/updates.ts')
const releaseAssets = [
  'GCPShot-0.9.1-Windows-x64.exe',
  'GCPShot-0.9.1-macOS-arm64.dmg',
  'GCPShot-0.9.1-Linux-amd64.deb',
  'GCPShot-0.9.1-Android.apk'
]
assert.equal(updates.matchUpdateAsset(releaseAssets, 'android', 'arm64'), 'GCPShot-0.9.1-Android.apk')

// 5. Direct element hit-testing, handles & resize (v0.9.2)
const manip = moduleFrom('src/renderer/actionManipulation.ts', { './annotationRenderer': renderer })
const hitBox = manip.hitTestActions({ x: 150, y: 130 }, [boxA, boxB, linkedArrow])
assert.equal(hitBox?.id, 'node-a', 'Must hit boxA directly')
const hitArrow = manip.hitTestActions({ x: 270, y: 180 }, [boxA, boxB, linkedArrow])
assert.equal(hitArrow?.id, 'edge-1', 'Must hit curved mind-map arrow along its Bezier curve')
assert.equal(manip.hitTestActions({ x: 12, y: 12 }, [boxA, boxB, linkedArrow]), null, 'Miss outside all elements must return null')

const boxHandles = manip.getActionHandles(boxA)
assert.equal(boxHandles.length, 4, 'Rect must expose 4 corner resize handles')
assert.equal(manip.hitTestElementHandle({ x: 200, y: 160 }, boxA, 14), 'se')
const resizedBoxA = manip.resizeActionByHandle(boxA, 'se', 40, 25, { x: 240, y: 185 })
assert.equal(resizedBoxA.to.x, 240)
assert.equal(resizedBoxA.to.y, 185)

const resizedArrow = manip.resizeActionByHandle(linkedArrow, 'to', 10, 10, { x: 360, y: 245 })
assert.equal(resizedArrow.to.x, 360)
assert.equal(resizedArrow.to.y, 245)

// 6. Full-page scrolling stitcher with sticky header/footer & exact overlap (v0.9.2)
const stitcher = moduleFrom('src/shared/scrollStitch.ts')
function makeSyntheticScrollFrames(width, height, stickyTop, stickyBottom, scrollStep, count) {
  const virtualH = height + scrollStep * (count + 1)
  const page = new Uint8ClampedArray(width * virtualH * 4)
  for (let y = 0; y < virtualH; y++) {
    for (let x = 0; x < width; x++) {
      const i = (y * width + x) * 4
      // Unique non-repeating gradient + stripe pattern per virtual row
      page[i] = (y * 7 + x) % 256
      page[i + 1] = ((y * 13) ^ (x * 3)) % 256
      page[i + 2] = (y * 29 + 40) % 256
      page[i + 3] = 255
    }
  }
  const frames = []
  for (let f = 0; f < count; f++) {
    const buf = new Uint8ClampedArray(width * height * 4)
    const offset = f * scrollStep
    for (let y = 0; y < height; y++) {
      for (let x = 0; x < width; x++) {
        const dst = (y * width + x) * 4
        if (y < stickyTop) {
          buf[dst] = 30; buf[dst + 1] = 34; buf[dst + 2] = 52; buf[dst + 3] = 255
        } else if (y >= height - stickyBottom) {
          buf[dst] = 18; buf[dst + 1] = 20; buf[dst + 2] = 30; buf[dst + 3] = 255
        } else {
          const srcY = offset + (y - stickyTop)
          const src = (srcY * width + x) * 4
          buf[dst] = page[src]; buf[dst + 1] = page[src + 1]; buf[dst + 2] = page[src + 2]; buf[dst + 3] = 255
        }
      }
    }
    frames.push({ width, height, data: buf })
  }
  return frames
}

const synthFrames = makeSyntheticScrollFrames(120, 200, 24, 16, 80, 3)
const bands = stitcher.detectFixedBands(synthFrames[0], synthFrames[1])
assert.equal(bands.fixedTop, 24, 'Must detect exact sticky header height')
assert.equal(bands.fixedBottom, 16, 'Must detect exact sticky footer height')

const overlap = stitcher.findVerticalOverlap(synthFrames[0], synthFrames[1], bands)
assert.equal(overlap.reachedEnd, false)
assert.equal(overlap.deltaY, 80, 'Must recover exact pixel scroll delta')

const endCheck = stitcher.findVerticalOverlap(synthFrames[2], synthFrames[2], bands)
assert.equal(endCheck.reachedEnd, true, 'Identical consecutive frame must signal end of page')

const stitched = stitcher.stitchRgbaFrames([...synthFrames, synthFrames[2]])
assert.equal(stitched.width, 120)
assert.equal(stitched.height, 200 + 80 * 2, 'Stitched height must equal base + 2*step (stopping at duplicate end frame)')

// 7. Pixel-exact seam on a realistic page: text lines, blank gaps, sticky bars, irregular scrolls (v0.9.3)
{
  const W = 320, H = 600, TOP = 70, BOT = 50, CONTENT = H - TOP - BOT
  const offsets = [0, 247, 501, 760, 840]
  const pageH = offsets[offsets.length - 1] + CONTENT
  let seed = 12345
  const rnd = () => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff)
  const page = new Uint8Array(W * pageH * 4).fill(255)
  for (let y = 16; y < pageH - 20; ) {
    if (rnd() < 0.25) { y += 40 + Math.floor(rnd() * 80); continue } // blank gap
    const len = 60 + Math.floor(rnd() * (W - 90))
    for (let ly = 2; ly < 12 && y + ly < pageH; ly++) {
      for (let x = 14; x < len; x++) {
        if (rnd() < 0.55) { const i = ((y + ly) * W + x) * 4; page[i] = page[i + 1] = page[i + 2] = 40 + Math.floor(rnd() * 60) }
      }
    }
    y += 20
  }
  const header = (y, x) => (y > 20 && y < 40 && x > 20 && x < 120 && (x >> 2) % 2 === 0) ? [255, 255, 255] : [91, 60, 196]
  const footer = (y, x) => (x % 64 > 26 && x % 64 < 38) ? [139, 92, 246] : [20, 18, 31]
  const frameAt = (off) => {
    const data = new Uint8Array(W * H * 4)
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
      const i = (y * W + x) * 4
      let c
      if (y < TOP) c = header(y, x)
      else if (y >= H - BOT) c = footer(y, x)
      else { const j = ((off + y - TOP) * W + x) * 4; c = [page[j], page[j + 1], page[j + 2]] }
      data[i] = c[0]; data[i + 1] = c[1]; data[i + 2] = c[2]; data[i + 3] = 255
    }
    return { width: W, height: H, data }
  }
  const frames = offsets.map(frameAt)
  frames.push(frameAt(offsets[offsets.length - 1]))
  const out = stitcher.stitchRgbaFrames(frames)
  const expectedH = TOP + pageH + BOT
  assert.equal(out.height, expectedH, 'Stitched height must be header + whole page + footer')
  const ref = frameAt(0)
  let mismatches = 0
  for (let y = 0; y < expectedH; y++) for (let x = 0; x < W; x++) {
    const i = (y * W + x) * 4
    let e
    if (y < TOP) e = [ref.data[i], ref.data[i + 1], ref.data[i + 2]]
    else if (y >= TOP + pageH) e = footer(y - TOP - pageH + H - BOT, x)
    else { const j = ((y - TOP) * W + x) * 4; e = [page[j], page[j + 1], page[j + 2]] }
    if (out.data[i] !== e[0] || out.data[i + 1] !== e[1] || out.data[i + 2] !== e[2]) mismatches++
  }
  assert.equal(mismatches, 0, 'Stitched page must match the original page pixel by pixel (no repeated or missing rows)')
}

console.log('v0.9.3 themes, offline OCR, curved/mind-map arrows, direct element manipulation, pixel-exact scrolling stitcher and Android APK matching passed.')

