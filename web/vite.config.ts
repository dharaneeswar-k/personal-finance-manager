import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react(), VitePWA({
    strategies: 'injectManifest',
    srcDir: 'src',
    filename: 'sw.js',
    injectRegister: false,
    useCredentials: true, // a tunnel such as ngrok gives the manifest only to a browser that sends its cookie
    injectManifest: { globPatterns: ['**/*.{js,css,html,woff2,svg}', 'icon-192.png'] },
    manifest: {
      name: 'Money', short_name: 'Money', description: 'My money, day by day', lang: 'en-IN', start_url: '/', display: 'standalone',
      background_color: '#ECEBFA', theme_color: '#ECEBFA',
      icons: [
        { src: '/icon-192.png', sizes: '192x192', type: 'image/png' },
        { src: '/icon-512.png', sizes: '512x512', type: 'image/png' },
        { src: '/icon-mask-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
      ],
    },
  })],
  server: {
    port: 5173,
    strictPort: true,
    fs: { allow: ['..'] },
    proxy: Object.fromEntries(['/api', '/webauthn', '/login/webauthn'].map((path) => [path, process.env.API_URL ?? 'http://localhost:8081'])),
  },
  test: { include: ['src/**/*.test.ts'] },
});
