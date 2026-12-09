/**
 * Modo demo VISUAL (solo desarrollo): `npm run dev:demo`.
 *
 * Se activa únicamente cuando `vite.config.ts` inyecta `VITE_AGENDA_DEMO = '1'`
 * (modo `demo` de Vite). En el modo normal (`dev`/`build`) la constante es
 * `false` y nada de lo demo participa: la sesión sigue siendo la del backend.
 *
 * Es el ÚNICO lugar donde se decide el modo; `sesion.ts` y `agenda.ts` lo leen
 * de acá. Para quitar la demo basta borrar este archivo, `agenda-demo.ts` y los
 * dos puntos de uso marcados con «MODO DEMO».
 */
import type { UsuarioActual } from '../shared/tipos';

/** `true` solo con `vite --mode demo`; nunca en el modo normal. */
export const MODO_DEMO: boolean = import.meta.env.VITE_AGENDA_DEMO === '1';

/** Identidad ficticia (ADMIN) que reemplaza al login ÚNICAMENTE en modo demo. */
export const USUARIO_DEMO: UsuarioActual = {
  id: 0,
  email: 'demo@consultorio.example',
  rol: 'ADMIN',
  debe_cambiar_password: false,
};
