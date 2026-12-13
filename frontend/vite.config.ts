/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In dev, proxy API calls to the Spring Boot backend so everything is same-origin
// (matches production, where Spring Boot serves the built SPA).
// `npm run dev:mock` (mode "mock") answers /api from in-memory mock data instead: see src/mocks/.
export default defineConfig(async ({ mode }) => {
  const mock = mode === 'mock' ? (await import('./src/mocks/plugin.ts')).mockApi() : null
  return {
    plugins: [react(), ...(mock ? [mock] : [])],
    server: {
      proxy: mock
        ? undefined
        : {
            '/api': 'http://localhost:8080',
            '/actuator': 'http://localhost:8080',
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
