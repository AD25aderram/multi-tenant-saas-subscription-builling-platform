import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The build goes straight into Spring Boot's static folder, so the app and the API
// share one origin (the auth cookies are SameSite=Strict and there is no CORS setup).
export default defineConfig({
  plugins: [react()],
  build: { outDir: '../src/main/resources/static', emptyOutDir: true },
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080', '/payment/': 'http://localhost:8080' },
  },
});
