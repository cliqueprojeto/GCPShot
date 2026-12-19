const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
function moduleFrom(path) {
  const source = ts.transpileModule(fs.readFileSync(path, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const context = { exports: {} }; vm.runInNewContext(source, context); return context.exports
}
const shortcuts = moduleFrom('src/shared/shortcuts.ts')
assert.equal(shortcuts.canonicalShortcut('control + shift + c'), 'Ctrl+Shift+C')
assert.equal(shortcuts.shortcutIdentity('Shift+Control+C', 'linux'), shortcuts.shortcutIdentity('Ctrl+Shift+C', 'linux'))
assert.equal(shortcuts.shortcutIdentity('Super+Alt+C', 'darwin'), shortcuts.shortcutIdentity('Command+Alt+C', 'darwin'))
for (const platform of ['linux', 'darwin', 'win32']) {
  const all = new Set()
  for (const key of shortcuts.globalShortcutKeys) {
    for (const value of shortcuts.shortcutCandidates(platform, key)) { assert.ok(shortcuts.validGlobalShortcut(value)); assert.ok(!all.has(value)); all.add(value) }
  }
}
for (const bad of ['C', '', 'Ctrl+Shift', 'Ctrl+Ctrl+C', 'Ctrl+NONSENSE']) assert.equal(shortcuts.validGlobalShortcut(bad), false, bad)
const measure = moduleFrom('src/shared/measurement.ts')
assert.equal(measure.measureCm({ x: 0, y: 0 }, { x: 300, y: 400 }, 100), 5)
assert.equal(measure.measureLabel({ x: 0, y: 0 }, { x: 96, y: 0 }), '2,54 cm')
assert.equal(measure.measureCm({ x: -100, y: 20 }, { x: 0, y: 20 }, 20), 5)
assert.equal(measure.measureCm({ x: 1, y: 1 }, { x: 1, y: 1 }), 0)
assert.throws(() => measure.measureCm({ x: 0, y: 0 }, { x: 1, y: 1 }, 0))
assert.equal(measure.validMeasureScale(Infinity), false)
assert.ok(Math.abs(measure.measureAngle({ x: 10, y: 0 }, { x: 0, y: 0 })) < .0001)
const keyboard = moduleFrom('src/renderer/captureUtils.ts')
assert.equal(keyboard.eventMatchesShortcut({ key: 'ç', code: 'KeyC', ctrlKey: false, shiftKey: true, altKey: true, metaKey: true }, 'Command+Alt+Shift+C'), true)
assert.equal(keyboard.eventMatchesShortcut({ key: 'Enter', code: 'Enter', ctrlKey: true, shiftKey: false, altKey: false, metaKey: false }, 'Ctrl+Return'), true)
assert.equal(keyboard.eventMatchesShortcut({ key: 'c', code: 'KeyC', ctrlKey: false, shiftKey: false, altKey: false, metaKey: false }, 'Command+C'), false)
console.log('Platform shortcut suggestions, normalization, validation and calibrated cm geometry passed.')

const display = moduleFrom('src/shared/displayCapture.ts')
const screens = [{ display_id: '93' }, { display_id: '42' }]
assert.equal(display.sourceForDisplay(screens, 42, 2), screens[1])
assert.equal(display.sourceForDisplay(screens, 99, 2), undefined)
assert.equal(display.sourceForDisplay([{ display_id: '' }], 99, 2), undefined)
assert.equal(display.sourceForDisplay([{ display_id: '' }], 99, 1).display_id, '')
assert.equal(display.hasVisiblePixels(Uint8Array.of(0,0,0,255,255,255,255,0)), false)
assert.equal(display.hasVisiblePixels(Uint8Array.of(0,0,0,255,0,1,0,255)), true)
for (const [platform, primary] of [['darwin','Command'], ['win32','Ctrl']]) {
  const order = ['captureShortcut','fullscreenShortcut','scrollCaptureShortcut','studioShortcut','liveColorShortcut']
  order.forEach((key,i) => assert.equal(shortcuts.shortcutCandidates(platform,key)[0], primary+'+'+(i+1)))
  const old = Object.fromEntries(shortcuts.globalShortcutKeys.map((key,i) => [key,'Ctrl+Shift+'+(i+1)]))
  const profile = {...old,copyShortcut:'Ctrl+C',saveShortcut:'Ctrl+S',printShortcut:'Ctrl+P',undoShortcut:'Ctrl+Z',redoShortcut:'Ctrl+Y',ocrShortcut:'Ctrl+Shift+O',whatsappShortcut:'Ctrl+Shift+W'}
  const changed = shortcuts.platformShortcuts(profile,platform)
  order.forEach((key,i) => assert.equal(changed[key],primary+'+'+(i+1)))
  assert.equal(changed.copyShortcut,primary+'+C')
  assert.equal(shortcuts.platformShortcuts({...profile,captureShortcut:'Alt+F9'},platform).captureShortcut,'Alt+F9')
  assert.equal(shortcuts.platformShortcuts({...profile,liveColorShortcut:primary+'+C'},platform).liveColorShortcut,primary+'+5')
  for(const k of ['C','V','X'])assert.ok(shortcuts.clipboardReserved(primary+'+'+k,platform))
  for(const k of ['C','V'])assert.ok(keyboard.eventMatchesShortcut({key:k.toLowerCase(),code:'Key'+k,metaKey:platform==='darwin',ctrlKey:platform==='win32',altKey:false,shiftKey:false},primary+'+'+k))
}
console.log('Display matching, blank frames and macOS shortcut defaults passed.')
