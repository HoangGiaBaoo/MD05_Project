import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Máy dev: /api đi qua gateway giống hệt trên server (nginx.conf), nên không cần bật CORS ở đâu cả.
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true, proxy: { '/api': 'http://localhost:8080' } },
});
