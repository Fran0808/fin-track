import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

function readAndroidVersionName(): string {
  try {
    const gradlePath = resolve(import.meta.dirname, '../android/app/build.gradle.kts')
    const content = readFileSync(gradlePath, 'utf8')
    const match = content.match(/versionName\s*=\s*"([^"]+)"/)
    return match ? match[1].trim() : ''
  } catch {
    return ''
  }
}

if (!process.env.VITE_ANDROID_APK_VERSION) {
  const detectedVersion = readAndroidVersionName()
  if (detectedVersion) {
    process.env.VITE_ANDROID_APK_VERSION = detectedVersion
  }
}

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
  ],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})

