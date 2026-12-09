/// <reference types="vite/client" />

interface ImportMetaEnv {
  /**
   * Base del backend para el cliente API (design D2): vacío/ausente = mismo
   * origen — el caso de producción, donde Spring Boot sirve `frontend/dist`.
   * En desarrollo el proxy de Vite enruta `/api` al backend (`APP_PORT`).
   */
  readonly VITE_API_BASE_URL?: string;
  /**
   * `'1'` activa la demo visual de la agenda (datos de ejemplo en memoria y
   * sesión ficticia). Solo la inyecta `vite --mode demo` (`npm run dev:demo`,
   * ver `vite.config.ts`); en cualquier otro modo está ausente.
   */
  readonly VITE_AGENDA_DEMO?: string;
}
