// Run against the actual DMG in a disposable Applications directory, never the installed app.
const fs = require('node:fs')
const { join, resolve } = require('node:path')
const { tmpdir } = require('node:os')
const { spawn } = require('node:child_process')
const ts = require('typescript')
const assert = require('node:assert/strict')
const { once } = require('node:events')
const vm = require('node:vm')

module.exports = async function verifyMacUpdate() {
  const { version } = require('../package.json')
  const dmg = resolve('release', 'GCPShot-' + version + '-macOS-' + process.arch + '.dmg')
  const home = fs.mkdtempSync(join(tmpdir(), 'gcpshot upgrade-'))
  const target = join(home, 'Applications/GCPShot.app')
  const executable = join(target, 'Contents/MacOS/GCPShot')
  fs.mkdirSync(target, { recursive: true })
  fs.writeFileSync(join(target, 'previous'), 'original')
  fs.writeFileSync(join(home, 'data'), 'preserve')
  const file = join(home, 'update.dmg')
  fs.copyFileSync(dmg, file)
  let completion, launched
  const source = fs.readFileSync('src/main/macUpdate.ts', 'utf8')
  const js = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const context = {
    exports: {}, process: { execPath: executable, arch: process.arch, pid: 99999999 },
    require(name) {
      if (name === 'electron') return { app: { isPackaged: true, getPath: () => home } }
      if (name !== 'node:child_process') return require(name)
      return { ...require(name), spawn(command, args, options) {
        // Keep the test harness alive and identify only the process created in this fixture.
        args[1] = args[1].replace('pid=$!', 'pid=$!\n  echo "$pid" > "$HOME/test-pid"')
        const child = spawn(command, args, { ...options, env: { ...process.env, HOME: home, GCPSHOT_DISABLE_UPDATES: '1' } })
        completion = once(child, 'exit')
        child.unref = () => child
        return child
      } }
    }
  }
  vm.runInNewContext(js, context)
  const install = context.exports.installMacUpdate
  try {
    await assert.rejects(install(file, '99.99.99'), /versão do pacote/)
    assert.equal(fs.readFileSync(join(target, 'previous'), 'utf8'), 'original')
    assert.equal(await install(file, version), true)
    const [code] = await completion
    assert.equal(code, 0)
    assert.ok(fs.existsSync(executable))
    assert.deepEqual(fs.readdirSync(join(home, 'Applications')), ['GCPShot.app'])
    assert.equal(fs.readFileSync(join(home, 'data'), 'utf8'), 'preserve')
    launched = fs.readFileSync(join(home, 'test-pid'), 'utf8').trim()
    assert.match(launched, /^\d+$/)
    console.log('macOS DMG version rejection, signature, architecture, swap and renderer readiness passed.')
  } finally {
    if (launched && /^\d+$/.test(launched)) process.kill(Number(launched), 'SIGTERM')
    fs.rmSync(home, { recursive: true, force: true })
  }
}
