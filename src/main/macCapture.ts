import { app, desktopCapturer, dialog, nativeImage, shell, systemPreferences } from 'electron'
import { execFile } from 'node:child_process'
import { mkdtemp, rm } from 'node:fs/promises'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { hasVisiblePixels } from '../shared/displayCapture'

let pending: Promise<boolean> | undefined
export function allowScreen(): Promise<boolean> {
  if (systemPreferences.getMediaAccessStatus('screen') === 'granted') return Promise.resolve(true)
  return pending ??= requestScreen().finally(() => { pending = undefined })
}

async function requestScreen(): Promise<boolean> {
  const { response } = await dialog.showMessageBox({
    message: 'Permitir que o GCPShot capture a tela?',
    detail: 'Ative o GCPShot em Gravação de Tela e Áudio do Sistema. Se o macOS pedir, encerre e abra o app novamente.',
    buttons: ['Autorizar captura', 'Agora não'], cancelId: 1
  })
  return response === 0 && requestScreenAccess()
}

export async function requestScreenAccess(): Promise<boolean> {
  if (systemPreferences.getMediaAccessStatus('screen') === 'not-determined') {
    await desktopCapturer.getSources({ types: ['screen'], thumbnailSize: { width: 1, height: 1 } }).catch(() => [])
  }
  if (systemPreferences.getMediaAccessStatus('screen') === 'granted') return true
  await shell.openExternal('x-apple.systempreferences:com.apple.preference.security?Privacy_ScreenCapture').catch(() => {})
  return false
}

export async function macFrame(display: Electron.Display, image?: Electron.NativeImage) {
  if (image && !image.isEmpty() && hasVisiblePixels(image.toBitmap())) return image
  const dir = await mkdtemp(join(app.getPath('temp'), 'gcpshot-'))
  try {
    const file = join(dir, 'frame.png')
    const { x, y, width, height } = display.bounds
    await promisify(execFile)('/usr/sbin/screencapture', ['-x', '-R' + [x, y, width, height].join(','), file], { timeout: 5000 })
    const frame = nativeImage.createFromPath(file)
    if (!frame.isEmpty() && hasVisiblePixels(frame.toBitmap())) return frame
    return null
  } finally {
    await rm(dir, { recursive: true, force: true })
  }
}
