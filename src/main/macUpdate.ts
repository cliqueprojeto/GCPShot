import { app } from 'electron'
import { execFile, spawn } from 'node:child_process'
import { once } from 'node:events'
import { mkdtemp, rm } from 'node:fs/promises'
import { dirname, join, resolve } from 'node:path'
import { promisify } from 'node:util'

const execute = promisify(execFile)

// The private staging directory and installed app share a filesystem.
// Wait for the old process before moving its bundle. Keep the previous app on launch failure.
const replaceBundle = `
set -eu
n=0
while kill -0 "$1" 2>/dev/null; do
  n=$((n+1))
  [ "$n" -lt 300 ] || exit 1
  sleep 0.2
done
/bin/mv "$2" "$3/previous.app" || exit 1
if /bin/mv "$3/GCPShot.app" "$2"; then
  "$2/Contents/MacOS/GCPShot" --verify-update >"$3/startup" &
  pid=$!
  n=0
  while kill -0 "$pid" 2>/dev/null && [ "$n" -lt 300 ]; do
    if grep -Fqx "GCPShot-ready:$pid:$4" "$3/startup"; then
      /bin/rm -f "$3/startup"
      /bin/rm -rf "$3/previous.app"
      /bin/rmdir "$3"
      exit 0
    fi
    sleep 0.2
    n=$((n+1))
  done
  if kill -0 "$pid" 2>/dev/null; then
    kill -TERM "$pid" || true
    sleep 2
    kill -0 "$pid" 2>/dev/null && exit 1
  fi
  /bin/mv "$2" "$3/failed.app"
fi
/bin/mv "$3/previous.app" "$2"
/usr/bin/open "$2"
`

export async function installMacUpdate(file: string, version: string): Promise<boolean> {
  const current = resolve(dirname(process.execPath), '../..')
  if (!app.isPackaged || !['/Applications/GCPShot.app', join(app.getPath('home'), 'Applications/GCPShot.app')].includes(current)) return false
  const stage = await mkdtemp(join(dirname(current), '.gcpshot-')).catch(() => null)
  if (!stage) return false
  try {
    const mount = await mkdtemp(join(dirname(file), 'volume-'))
    await execute('/usr/bin/hdiutil', ['attach', '-readonly', '-nobrowse', '-noautoopen', '-mountpoint', mount, file])
    const next = join(stage, 'GCPShot.app')
    try {
      await execute('/usr/bin/ditto', [join(mount, 'GCPShot.app'), next])
    } finally {
      await execute('/usr/bin/hdiutil', ['detach', mount])
    }
    await execute('/usr/bin/codesign', ['--verify', '--deep', '--strict', next])
    for (const [key, expected] of Object.entries({ CFBundleIdentifier: 'br.com.gestaoculturalpro.gcpshot', CFBundleShortVersionString: version })) {
      const result = await execute('/usr/libexec/PlistBuddy', ['-c', 'Print :' + key, join(next, 'Contents/Info.plist')])
      if (result.stdout.trim() !== expected) throw new Error('Identidade ou versão do pacote macOS inválida.')
    }
    await execute('/usr/bin/lipo', [join(next, 'Contents/MacOS/GCPShot'), '-verify_arch', process.arch === 'arm64' ? 'arm64' : 'x86_64'])
    const child = spawn('/bin/sh', ['-c', replaceBundle, 'gcpshot-update', String(process.pid), current, stage, version], { detached: true, stdio: 'ignore', cwd: '/' })
    await once(child, 'spawn')
    child.unref()
    return true
  } catch (error) {
    await rm(stage, { recursive: true, force: true })
    throw error
  }
}
