/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In dev, proxy API calls to the Spring Boot backend so everything is same-origin
// (matches production, where Spring Boot serves the built SPA).
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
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
})
