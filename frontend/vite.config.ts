import react from '@vitejs/plugin-react';
import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv } from 'vite';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  return {
    plugins: [react()],
    build: {
      rolldownOptions: {
        input: {
          foundation: fileURLToPath(new URL('./index.html', import.meta.url)),
          ...(mode === 'container' ? {} : {
            coursePreview: fileURLToPath(new URL('./course-preview.html', import.meta.url)),
          }),
        },
      },
    },
    server: {
      proxy: {
        '/api/v1': {
          target: env.VITE_BACKEND_URL || 'http://127.0.0.1:8080',
          changeOrigin: false,
        },
        '/api/health': {
          target: env.VITE_BACKEND_URL || 'http://127.0.0.1:8080',
          changeOrigin: false,
          rewrite: (path) => path.replace(/^\/api/, ''),
        },
      },
    },
  };
});
