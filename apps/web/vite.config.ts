import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';
import { VitePWA } from 'vite-plugin-pwa';

const backend = process.env.BACKEND_URL ?? 'http://localhost:38417';
// x.yy.zzz from CI (scripts/version.mjs), "dev" for local builds.
const version = process.env.APP_VERSION || 'dev';

export default defineConfig({
  define: { __APP_VERSION__: JSON.stringify(version) },
  plugins: [
    react(),
    VitePWA({
      strategies: 'injectManifest',
      srcDir: 'src',
      filename: 'sw.ts',
      registerType: 'autoUpdate',
      injectRegister: false,
      injectManifest: {
        globPatterns: ['**/*.{js,css,html,svg,png,webmanifest}', '**/*-latin-*.woff2', '**/*-latin-ext-*.woff2'],
        // The cache name carries the version, so every deploy starts a fresh cache.
        buildPlugins: { vite: [{ name: 'brot-version', transform: (code) => code.replaceAll('__VERSION__', version) }] },
      },
      manifest: {
        id: '/',
        name: 'Brot-Timer',
        short_name: 'Brot',
        description: 'Brotrezepte in einen Zeitplan übersetzen – ohne Handgriffe in der Nacht',
        lang: 'de',
        start_url: '/',
        scope: '/',
        display: 'standalone',
        orientation: 'portrait',
        background_color: '#FBF8F3',
        theme_color: '#2B2118',
        icons: [
          { src: '/icon-192.png', sizes: '192x192', type: 'image/png' },
          { src: '/icon-512.png', sizes: '512x512', type: 'image/png' },
          { src: '/icon-maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
      },
      devOptions: { enabled: false },
    }),
  ],
  server: {
    proxy: { '/api': backend, '/auth': backend, '/avatars': backend, '/healthz': backend },
  },
});
