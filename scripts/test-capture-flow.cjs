const assert = require('node:assert/strict')
const primary = process.platform === 'darwin' ? 'Meta' : 'Control'
const sharp = require('sharp')

module.exports = async function testCapture(app, page) {
  const displays = await app.evaluate(({ screen }) => screen.getAllDisplays().map((display) => ({ id: display.id, bounds: display.bounds, scale: display.scaleFactor })))
  if (process.platform === 'darwin') {
    const active = await app.evaluate(({ screen }) => screen.getDisplayNearestPoint(screen.getCursorScreenPoint()).id)
    const display = displays.find(item => item.id === active)
    assert.ok(display)
    displays.splice(0, displays.length, display)
  }
  const sources = []
  for (const display of displays) {
    const width = Math.round(display.bounds.width * display.scale), height = Math.round(display.bounds.height * display.scale)
    const band = await sharp({ create: { width, height: Math.round(40 * display.scale), channels: 4, background: '#28D8AC' } }).png().toBuffer()
    const png = await sharp({ create: { width, height, channels: 4, background: '#5F42EB' } }).composite([{ input: band, left: 0, top: height - Math.round(40 * display.scale) }]).png().toBuffer()
    sources.push({ id: `screen:${display.id}:0`, display_id: String(display.id), dataUrl: 'data:image/png;base64,' + png.toString('base64') })
  }
  // A synthetic screen lets this verify capture composition on macOS without bypassing its privacy permissions.
  await app.evaluate(({ desktopCapturer, nativeImage, systemPreferences }, sources) => {
    if (process.platform === 'darwin') systemPreferences.getMediaAccessStatus = () => 'granted'
    desktopCapturer.getSources = async () => sources.map((source) => ({ ...source, name: 'Test screen', thumbnail: nativeImage.createFromDataURL(source.dataUrl) })).reverse()
  }, sources)
  await page.evaluate(() => window.gcpshot.updateSettings({ language: 'pt-BR', keepSelectionAfterAction: true, autoCopyAfterCapture: false }))
  for (const autoCopy of [true, false]) {
    const created = app.waitForEvent('window', { timeout: 15000 })
    await page.evaluate((quick) => window.gcpshot.beginCapture('region', quick), autoCopy)
    const overlay = await created
    await overlay.waitForLoadState('domcontentloaded')
    await overlay.waitForFunction(() => document.querySelector('.capture-overlay'))
    await overlay.waitForFunction(() => document.querySelector('.screen-backdrop')?.naturalWidth > 0)
    await overlay.screenshot({ path: 'release/capture-geometry.png' })
    const display = displays[autoCopy ? 0 : displays.length - 1]
    const x = display.bounds.x - Math.min(...displays.map((d) => d.bounds.x)) + 100
    const y = display.bounds.y - Math.min(...displays.map((d) => d.bounds.y)) + (autoCopy ? display.bounds.height - 30 : 100)
    const surface = overlay.locator('.capture-overlay')
    await surface.dispatchEvent('mousedown', { clientX: x, clientY: y, button: 0, buttons: 1 })
    await surface.dispatchEvent('mousemove', { clientX: x + 160, clientY: y + (autoCopy ? 20 : 120), buttons: 1 })
    const closed = overlay.waitForEvent('close')
    await surface.dispatchEvent('mouseup', { clientX: x + 160, clientY: y + (autoCopy ? 20 : 120), button: 0 }).catch(() => {})
    if (!autoCopy) {
      await surface.dispatchEvent('mousedown', { clientX: x + 40, clientY: y + 40, button: 0, buttons: 1 })
      await surface.dispatchEvent('mousemove', { clientX: x + 100, clientY: y + 80, buttons: 1 })
      await surface.dispatchEvent('mouseup', { clientX: x + 100, clientY: y + 80, button: 0 })
      await overlay.keyboard.press(primary + '+c').catch(() => {})
    }
    await closed
    assert.equal(await app.evaluate(({ clipboard }) => clipboard.readImage().isEmpty()), false)
    const copied = await app.evaluate(({ clipboard }) => clipboard.readImage().toPNG().toString('base64'))
    const meta = await sharp(Buffer.from(copied, 'base64')).metadata()
    assert.equal(meta.width, Math.round(160 * display.scale))
    assert.equal(meta.height, Math.round((autoCopy ? 20 : 120) * display.scale))
    const pixel = await sharp(Buffer.from(copied, 'base64')).removeAlpha().raw().toBuffer()
    assert.deepEqual([...pixel.subarray(0, 3)], autoCopy ? [40, 216, 172] : [95, 66, 235])
    assert.equal(await (await app.browserWindow(page)).evaluate((window) => window.isVisible()), false)
    const captures = await page.evaluate(() => window.gcpshot.getStoredCaptures())
    assert.ok(captures.length > 0)
    assert.ok(captures[0].dataUrl.startsWith('data:image/png;base64,'))
    let toast
    for (let i = 0; i < 50; i++) {
      toast = app.windows().find((window) => window.url().includes('color-toast.html'))
      if (toast) break
      await page.waitForTimeout(50)
    }
    assert.ok(toast)
    await toast.getByRole('button', { name: 'Abrir Estudio de imagem', exact: true }).click()
    await page.locator('.photo-image-frame img').waitFor({ state: 'visible' })
    assert.equal(await (await app.browserWindow(page)).evaluate((window) => window.isVisible()), true)
    assert.ok(await page.locator('.workspace-sidebar').isVisible())
  }
  console.log('Quick Print Screen + annotated capture: clipboard, forced overlay close, disk archive and notification-to-Studio passed.')
}
