import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';
import pkg from './package.json' with { type: 'json' };

export default defineConfig({
  plugins: [react(), tailwindcss()],
  define: { 'import.meta.env.VITE_APP_VERSION': JSON.stringify(pkg.version) },
  server: { fs: { allow: ['.', '../docs/api'] }, proxy: { '/api': 'http://localhost:8080' } },
  build: {
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            {
              name: 'vendor-react',
              test: /node_modules[\\/](react|react-dom|scheduler|react-router|@tanstack[\\/]react-query|openapi-fetch)[\\/]/,
              tags: ['$initial'],
              priority: 30,
            },
            {
              name: 'vendor-i18n',
              test: /node_modules[\\/](i18next|react-i18next|dayjs)[\\/]/,
              tags: ['$initial'],
              priority: 25,
            },
            {
              name: 'vendor-antd-rc',
              test: /node_modules[\\/](@rc-component|@ant-design)[\\/]/,
              tags: ['$initial'],
              priority: 22,
            },
            {
              name: 'vendor-antd',
              test: /node_modules[\\/]antd[\\/]/,
              tags: ['$initial'],
              priority: 20,
            },
            {
              name: 'vendor-tiptap',
              test: /node_modules[\\/](@tiptap|prosemirror-|orderedmap|rope-sequence|w3c-keyname|linkifyjs)[\\/]/,
              priority: 15,
            },
            {
              name: 'vendor-echarts',
              test: /node_modules[\\/](echarts|zrender)[\\/]/,
              priority: 15,
            },
          ],
        },
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./vitest.setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'], // e2e/ belongs to Playwright
    css: { include: [/tailwind\.css/] },
    testTimeout: 15_000,
    hookTimeout: 15_000,
    maxWorkers: 2,
  },
});
