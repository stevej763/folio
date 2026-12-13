import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const here = path.dirname(fileURLToPath(import.meta.url))
const repoRoot = path.resolve(here, '../..')
const composeFile = path.join(repoRoot, 'compose.e2e.yaml')

export const E2E_PORT = process.env.E2E_PORT ?? '8093'
export const BASE_URL = `http://localhost:${E2E_PORT}`
/** Must match compose.e2e.yaml. */
export const E2E_USERNAME = 'e2e-user'
export const E2E_DEFAULT_PASSWORD = 'e2e-first-login'
export const E2E_PASSWORD = 'e2e-permanent-password-1'

export function compose(args: string[], input?: string): string {
  return execFileSync('docker', ['compose', '-f', composeFile, ...args], {
    cwd: repoRoot,
    input,
    encoding: 'utf8',
    stdio: input === undefined ? ['ignore', 'pipe', 'inherit'] : ['pipe', 'pipe', 'inherit'],
    env: { ...process.env, E2E_PORT },
  })
}

/** Loads the known data and resets the account to first start (see seed.sql). */
export function seed(): void {
  const sql = readFileSync(path.join(here, 'seed.sql'), 'utf8')
  compose(['exec', '-T', 'postgres', 'psql', '-v', 'ON_ERROR_STOP=1', '-q', '-U', 'newstracker', '-d', 'newstracker'], sql)
}
