import { defineConfig } from 'vite';

export default defineConfig(({ mode }) => ({
  // Demo visual de la agenda (`npm run dev:demo` = `vite --mode demo`): inyecta
  // `VITE_AGENDA_DEMO = '1'` SOLO en el modo `demo`; `dev` y `build` no la tienen.
  define: mode === 'demo' ? { 'import.meta.env.VITE_AGENDA_DEMO': JSON.stringify('1') } : undefined,
  server: {
    proxy: {
      // Design D2: en desarrollo el navegador ve un solo origen — la cookie de
      // sesión y el token CSRF viajan sin CORS. El destino es el backend local
      // (`APP_PORT` de .env, por defecto 8080 según .env.example).
      '/api': {
        target: `http://localhost:${process.env.APP_PORT ?? '8080'}`,
        changeOrigin: true,
      },
    },
  },
}));
