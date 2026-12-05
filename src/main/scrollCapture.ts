import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { nativeImage } from 'electron'
import { findVerticalOverlap, stitchRgbaFrames, type RgbaFrame } from '../shared/scrollStitch'

const execFileAsync = promisify(execFile)

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/**
 * Dispatches one smooth vertical scroll step on the active window of the user's OS
 * (Chrome, Firefox, Edge, PDF readers, long feeds, etc.).
 * Returns true if an OS input driver handled the scroll event.
 */
export async function dispatchOsScrollDown(platform: NodeJS.Platform = process.platform): Promise<boolean> {
  if (platform === 'linux') {
    // 1. X11 / XWayland via xdotool (wheel down 6 notches or Page_Down)
    try {
      await execFileAsync('xdotool', ['click', '--repeat', '6', '--delay', '25', '5'], { timeout: 1500 })
      return true
    } catch {
      // Try Page_Down fallback on xdotool
      try {
        await execFileAsync('xdotool', ['key', '--clearmodifiers', 'Page_Down'], { timeout: 1500 })
        return true
      } catch {
        // Fallback to Wayland tools if installed
      }
    }
    // 2. Wayland via ydotool (wheel -6)
    try {
      await execFileAsync('ydotool', ['mousemove', '--wheel', '--', '0', '-6'], { timeout: 1500 })
      return true
    } catch {
      // ignore
    }
    // 3. Wayland via wtype Page_Down
    try {
      await execFileAsync('wtype', ['-k', 'Page_Down'], { timeout: 1500 })
      return true
    } catch {
      return false
    }
  }

  if (platform === 'win32') {
    const psScript = [
      "Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public class GcpScroll { [DllImport(\"user32.dll\")] public static extern void mouse_event(int f, int x, int y, int d, int i); }'",
      'for ($i = 0; $i -lt 5; $i++) { [GcpScroll]::mouse_event(0x0800, 0, 0, -120, 0); Start-Sleep -Milliseconds 35 }'
    ].join('; ')
    try {
      await execFileAsync('powershell.exe', ['-NoProfile', '-NonInteractive', '-WindowStyle', 'Hidden', '-Command', psScript], {
        timeout: 2600
      })
      return true
    } catch {
      try {
        await execFileAsync(
          'powershell.exe',
          ['-NoProfile', '-NonInteractive', '-WindowStyle', 'Hidden', '-Command', "Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.SendKeys]::SendWait('{PGDN}')"],
          { timeout: 2200 }
        )
        return true
      } catch {
        return false
      }
    }
  }

  if (platform === 'darwin') {
    try {
      await execFileAsync('osascript', ['-e', 'tell application "System Events" to key code 121'], { timeout: 1800 })
      return true
    } catch {
      return false
    }
  }

  return false
}

export type ScrollingCaptureOutcome = {
  ok: boolean
  image?: Electron.NativeImage
  framesCaptured: number
  autoScrolled: boolean
  error?: string
}

/**
 * Captures consecutive viewport frames while scrolling down until the page ends
 * (automatically detected by pixel overlap correlation) and stitches them into one seamless PNG.
 */
export async function runScrollingCapture(options: {
  captureFrame: () => Promise<Electron.NativeImage | null>
  maxFrames?: number
  settleMs?: number
  onProgress?: (frameIndex: number, maxFrames: number) => void
  shouldCancel?: () => boolean
}): Promise<ScrollingCaptureOutcome> {
  const maxFrames = options.maxFrames ?? 14
  const settleMs = options.settleMs ?? 520
  const frames: RgbaFrame[] = []
  let autoScrolled = false

  for (let i = 0; i < maxFrames; i++) {
    if (options.shouldCancel?.()) break
    options.onProgress?.(i + 1, maxFrames)

    const img = await options.captureFrame()
    if (!img || img.isEmpty()) {
      if (i === 0) {
        return { ok: false, framesCaptured: 0, autoScrolled, error: 'Não foi possível capturar a tela inicial.' }
      }
      break
    }

    const { width, height } = img.getSize()
    const bmp = img.toBitmap()
    const currentFrame: RgbaFrame = {
      width,
      height,
      data: new Uint8Array(bmp.buffer, bmp.byteOffset, bmp.byteLength)
    }

    if (frames.length > 0) {
      const prev = frames[frames.length - 1]!
      const match = findVerticalOverlap(prev, currentFrame)
      if (match.reachedEnd || match.deltaY <= 4) {
        // Reached the bottom of the page cleanly!
        break
      }
    }

    frames.push(currentFrame)

    if (i < maxFrames - 1) {
      const scrolled = await dispatchOsScrollDown()
      if (scrolled) autoScrolled = true
      if (!scrolled) {
        // Stop cleanly if the OS blocked synthetic scrolling — we still return the clean capture
        break
      }
      await sleep(settleMs)
    }
  }

  if (frames.length === 0) {
    return { ok: false, framesCaptured: 0, autoScrolled, error: 'Nenhum quadro capturado.' }
  }

  const stitched = stitchRgbaFrames(frames)
  const finalBuffer = Buffer.from(stitched.data.buffer, stitched.data.byteOffset, stitched.data.byteLength)
  const stitchedImage = nativeImage.createFromBitmap(finalBuffer, {
    width: stitched.width,
    height: stitched.height
  })

  return {
    ok: true,
    image: stitchedImage,
    framesCaptured: frames.length,
    autoScrolled
  }
}
