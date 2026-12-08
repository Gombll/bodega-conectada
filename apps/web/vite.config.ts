/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// El proxy evita CORS en desarrollo: el navegador solo habla con :5173.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/mock': 'http://localhost:8082',
    },
  },
  preview: {
    port: 4173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/mock': 'http://localhost:8082',
    },
  },
  test: {
    include: ['src/**/*.test.ts'],
  },
})
