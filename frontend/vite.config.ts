/// <reference types="vitest/config" />
import { existsSync, readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

/**
 * Ports for this checkout. scripts/new-worktree.sh writes BACKEND_PORT and FRONTEND_PORT to .env.ports in
 * the repo root so two worktrees can run side by side; the backend reads the same file. Environment
 * variables win over the file. Without either, it's 8080 and 5173 as always.
 */
function ports() {
  const file = fileURLToPath(new URL('../.env.ports', import.meta.url))
  const values: Record<string, string> = {}
  if (existsSync(file)) {
    for (const line of readFileSync(file, 'utf8').split('\n')) {
      const match = /^\s*([A-Z_]+)\s*=\s*(\d+)\s*$/.exec(line)
      if (match) values[match[1]] = match[2]
    }
  }
  const pick = (name: string) => process.env[name] || values[name]
  const backend = pick('BACKEND_PORT')
  const frontend = pick('FRONTEND_PORT')
  return {
    backend: backend ? Number(backend) : 8080,
    frontend: frontend ? Number(frontend) : 5173,
    // A port chosen for this worktree must be the one it gets, not the next free one.
    strict: Boolean(frontend),
  }
}

// In dev, proxy API calls to the Spring Boot backend so everything is same-origin
// (matches production, where Spring Boot serves the built SPA).
// `npm run dev:mock` (mode "mock") answers /api from in-memory mock data instead: see src/mocks/.
export default defineConfig(async ({ mode }) => {
  const mock = mode === 'mock' ? (await import('./src/mocks/plugin.ts')).mockApi() : null
  const { backend, frontend, strict } = ports()
  const api = `http://localhost:${backend}`
  return {
    plugins: [react(), ...(mock ? [mock] : [])],
    server: {
      port: frontend,
      strictPort: strict,
      proxy: mock
        ? undefined
        : {
            '/api': api,
            '/actuator': api,
          },
    },
    test: {
      environment: 'jsdom',
      setupFiles: ['./src/test/setup.ts'],
      // Browser smoke tests are run by Playwright (npm run e2e), not Vitest.
      exclude: ['e2e/**', 'node_modules/**'],
    },
  }
})
