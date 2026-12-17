import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    // Backend CORS (WebConfig.java) allows http://localhost:5173 and http://localhost:3000.
    // Fail loudly instead of silently hopping to 5174 where API requests would be blocked.
    port: 5173,
    strictPort: true,
  },
});
