import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  // Only BACKEND_* is read from the root .env, so no secret can reach this config.
  const env = loadEnv(mode, '..', 'BACKEND_')
  const backend = env.BACKEND_URL ?? 'http://127.0.0.1:8080'

  return {
    plugins: [react()],
    server: {
      // The browser calls the same origin; Vite forwards to Spring Boot, so no CORS setup is needed.
      proxy: {
        '/api': backend,
        '/actuator/health': backend,
      },
    },
  }
})
