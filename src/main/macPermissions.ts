import { BrowserWindow, dialog, shell, systemPreferences } from 'electron'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { requestScreenAccess } from './macCapture'

let panel: BrowserWindow | undefined
let automationConfirmed = false
const labels = {
  screen: ['Gravação de tela', 'Capturas, OCR, Live Color e vídeo'],
  accessibility: ['Acessibilidade', 'Rolar páginas durante a captura'],
  automation: ['Automação', 'Enviar comandos de rolagem a Eventos do Sistema'],
  microphone: ['Microfone', 'Incluir a sua voz na gravação'],
  camera: ['Câmera', 'Mostrar a webcam no vídeo']
} as const
type Permission = keyof typeof labels

function granted(key: Permission): boolean {
  if (key === 'accessibility') return systemPreferences.isTrustedAccessibilityClient(false)
  if (key === 'automation') return automationConfirmed
  return systemPreferences.getMediaAccessStatus(key) === 'granted'
}

async function request(key: Permission): Promise<void> {
  if (key === 'screen') { await requestScreenAccess(); return }
  if (key === 'automation') {
    try {
      // Request Apple Events consent without typing, scrolling or taking a screenshot.
      await promisify(execFile)('/usr/bin/osascript', ['-e', 'tell application "System Events" to get version'], { timeout: 60000 })
      automationConfirmed = true
      return
    } catch { /* A previous refusal requires opening the relevant pane. */ }
  } else if (key !== 'accessibility' && systemPreferences.getMediaAccessStatus(key) === 'not-determined') {
    await systemPreferences.askForMediaAccess(key)
    return
  }
  const pane = { accessibility: 'Accessibility', automation: 'Automation', microphone: 'Microphone', camera: 'Camera' }[key]
  await shell.openExternal('x-apple.systempreferences:com.apple.preference.security?Privacy_' + pane)
}

export function showMacPermissions(): void {
  if (panel && !panel.isDestroyed()) { panel.show(); panel.focus(); return }
  const view = new BrowserWindow({
    title: 'Permissões do GCPShot', width: 600, height: 580, resizable: false,
    webPreferences: { sandbox: true, nodeIntegration: false, contextIsolation: true }
  })
  panel = view
  let busy = false
  const keys = Object.keys(labels) as Permission[]
  const refresh = () => {
    if (view.isDestroyed() || busy) return
    const rows = keys.map(key => {
      const ok = granted(key)
      const caption = ok ? '✓ Permitido' : key === 'automation' ? 'Verificar' : 'Autorizar'
      return `<section><div><strong>${labels[key][0]}</strong><br>${labels[key][1]}</div>
        <a class="${ok ? 'ok' : ''}" href="https://permissions.invalid/${key}" target="_blank">${caption}</a></section>`
    }).join('')
    const html = `<!doctype html><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
    <style>body{font:14px/1.45 system-ui;margin:24px;color:#262143;background:#faf9ff}h2{margin:0}
    section,footer{display:flex;align-items:center;justify-content:space-between;padding:11px 0;border-top:1px solid #e3dff1}
    a{background:#5934c4;border-radius:9px;color:white;padding:8px 13px;text-decoration:none}a.ok{color:#106350;background:#ddf6ec}
    footer{font-size:13px;gap:20px}</style><h2>Permissões do GCPShot</h2>
    <p>Autorize a tela para capturar. As demais permissões são opcionais. Se os Ajustes abrirem, ative o GCPShot e volte aqui.</p>
    ${rows}<footer>Se o macOS pedir, encerre e abra o app novamente. Para voltar, use Permissões do macOS na barra de menus.
    <a href="https://permissions.invalid/finish" target="_blank">Concluir</a></footer>`
    void view.loadURL('data:text/html;charset=utf-8,' + encodeURIComponent(html))
  }
  view.webContents.on('will-navigate', event => event.preventDefault())
  view.webContents.setWindowOpenHandler(({ url }) => {
    const key = keys.find(item => url === 'https://permissions.invalid/' + item)
    if (url === 'https://permissions.invalid/finish') setImmediate(() => view.close())
    if (key && !busy && !granted(key)) {
      busy = true
      void request(key).catch(() => dialog.showErrorBox('Permissões', 'Abra Privacidade e Segurança nos Ajustes do Sistema e ative o GCPShot em ' + labels[key][0] + '.'))
        .finally(() => { busy = false; refresh() })
    }
    return { action: 'deny' }
  })
  view.on('focus', refresh)
  view.once('closed', () => { panel = undefined })
  refresh()
}
