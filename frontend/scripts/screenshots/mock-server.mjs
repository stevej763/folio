/**
 * Starts `vite --mode mock` on a free port for the screenshot script, and makes sure it stops again:
 * after a normal run, when the script throws, and on Ctrl-C or SIGTERM.
 */
import { spawn } from 'node:child_process'
import { createServer } from 'node:net'
import { resolve } from 'node:path'

const READY_TIMEOUT_MS = 60_000

/** Asks the OS for a free port on 127.0.0.1. */
function freePort() {
  return new Promise((resolvePort, reject) => {
    const server = createServer()
    server.unref()
    server.on('error', reject)
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address()
      server.close(() => resolvePort(port))
    })
  })
}

/**
 * Starts the mock app and resolves to { url, stop } once it answers. `stop()` is safe to call more
 * than once. Vite's output is kept and printed only if it fails to start. `env` is added to Vite's.
 */
export async function startMockServer(frontendDir, env = {}) {
  const port = await freePort()
  const url = `http://127.0.0.1:${port}`
  const vite = resolve(frontendDir, 'node_modules/.bin/vite')
  // Its own process group (detached), so stop() can end Vite and anything it started in one go.
  const child = spawn(vite, ['--mode', 'mock', '--host', '127.0.0.1', '--port', String(port), '--strictPort'], {
    cwd: frontendDir,
    detached: true,
    stdio: ['ignore', 'pipe', 'pipe'],
    env: { ...process.env, ...env, BROWSER: 'none', FORCE_COLOR: '0' },
  })
  let output = ''
  child.stdout.on('data', (d) => (output += d))
  child.stderr.on('data', (d) => (output += d))
  let exited = false
  const exitedEarly = new Promise((resolveExit) =>
    child.on('exit', (code, signal) => {
      exited = true
      resolveExit(code ?? signal)
    }),
  )

  const stop = () => {
    process.off('exit', stop)
    process.off('SIGINT', onSignal)
    process.off('SIGTERM', onSignal)
    if (exited) return
    try {
      process.kill(-child.pid, 'SIGTERM')
    } catch {
      // Already gone.
    }
  }
  const onSignal = (signal) => {
    stop()
    process.exit(signal === 'SIGINT' ? 130 : 143)
  }
  // 'exit' covers process.exit() and uncaught errors; the signals cover Ctrl-C and kill.
  process.on('exit', stop)
  process.on('SIGINT', onSignal)
  process.on('SIGTERM', onSignal)

  const deadline = Date.now() + READY_TIMEOUT_MS
  while (true) {
    const ready = await Promise.race([
      fetch(url).then(
        (r) => r.ok,
        () => false,
      ),
      exitedEarly.then(() => 'exited'),
    ])
    if (ready === true) break
    if (ready === 'exited' || Date.now() > deadline) {
      stop()
      const why = ready === 'exited' ? 'exited before it was ready' : `wasn't ready after ${READY_TIMEOUT_MS / 1000}s`
      throw new Error(`The mock app (vite --mode mock) ${why}. Its output:\n${output.trim()}`)
    }
    await new Promise((r) => setTimeout(r, 200))
  }

  // Wait for the process group to end, so nothing is left on the port when the script exits.
  const stopAndWait = async () => {
    const gone = exited ? Promise.resolve() : exitedEarly
    stop()
    await Promise.race([gone, new Promise((r) => setTimeout(r, 5000))])
  }
  return { url, stop: stopAndWait }
}
