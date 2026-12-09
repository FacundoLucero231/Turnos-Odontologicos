/**
 * Estado de sesión del shell (design D7) — sin framework: store mínimo observable.
 *
 * La sesión REAL vive en la cookie `httpOnly` del backend (C-03 D1); acá solo
 * se cachea la identidad devuelta por `GET /api/auth/me` para pintar el shell.
 */
import { enviar, obtener } from '../api-client/cliente-api';
import { ErrorApi } from '../api-client/errores';
import type { RespuestaLogin, UsuarioActual } from '../shared/tipos';
import { MODO_DEMO, USUARIO_DEMO } from './modo-demo';

/** Estado discriminado de sesión: el `usuario` solo existe con sesión válida. */
export type EstadoSesion =
  | { readonly estado: 'cargando' }
  | { readonly estado: 'sin-sesion' }
  | { readonly estado: 'con-sesion'; readonly usuario: UsuarioActual };

let estado: EstadoSesion = { estado: 'cargando' };
let avisoCambioPendiente = false;

const observadores = new Set<() => void>();

function notificar(): void {
  for (const observador of observadores) {
    observador();
  }
}

function cambiar(nuevo: EstadoSesion): void {
  estado = nuevo;
  notificar();
}

/** Suscribe un repintado a los cambios de sesión; devuelve la función de baja. */
export function suscribirSesion(observador: () => void): () => void {
  observadores.add(observador);
  return () => {
    observadores.delete(observador);
  };
}

/** Estado actual (para el router en cada pintada). */
export function obtenerEstadoSesion(): EstadoSesion {
  return estado;
}

/** ¿Hay un aviso de cambio de contraseña pendiente (flag de `me` o 428 en caliente)? */
export function hayCambioPendiente(): boolean {
  return (
    avisoCambioPendiente || (estado.estado === 'con-sesion' && estado.usuario.debe_cambiar_password)
  );
}

/** Marca el aviso de cambio pendiente (callback del 428) y repinta. */
export function marcarCambioPendiente(): void {
  if (!avisoCambioPendiente) {
    avisoCambioPendiente = true;
    notificar();
  }
}

/** Limpia el estado local ante un 401 (callback único del cliente API). */
export function restablecerSesion(): void {
  avisoCambioPendiente = false;
  if (estado.estado !== 'sin-sesion') {
    cambiar({ estado: 'sin-sesion' });
  }
}

/** Sondeo de arranque: restaura la sesión desde la cookie con `GET /api/auth/me`. */
export async function iniciarSesion(): Promise<void> {
  // MODO DEMO (solo `npm run dev:demo`): sesión ficticia ADMIN, sin tocar el backend.
  // En el modo normal `MODO_DEMO` es `false` y este bloque nunca corre.
  if (MODO_DEMO) {
    cambiar({ estado: 'con-sesion', usuario: USUARIO_DEMO });
    return;
  }
  await refrescar();
}

async function refrescar(): Promise<void> {
  try {
    const usuario = await obtener<UsuarioActual>('/api/auth/me', { excluirEn401: true });
    avisoCambioPendiente = usuario.debe_cambiar_password;
    cambiar({ estado: 'con-sesion', usuario });
  } catch (error) {
    if (error instanceof ErrorApi && error.status === 428) {
      // 428 `CAMBIO_PASSWORD_PENDIENTE` (D6 de C-03): la sesión del servidor
      // sigue viva pero `me` queda tras la barrera. Se CONSERVA el aviso (no
      // se limpia, al contrario que en el 401) y no se navega — la vista de
      // login informa que la contraseña debe cambiarse antes de operar
      // (spec «Sin redirección ante 403 ni 428»).
      avisoCambioPendiente = true;
      if (estado.estado !== 'sin-sesion') {
        // Sin identidad posible (la barrera bloquea `me`): no hay estado
        // `con-sesion` que guardar — se pinta el login con el aviso.
        cambiar({ estado: 'sin-sesion' });
      }
      return;
    }
    // 401 (sin sesión) o backend inaccesible: se arranca como sin sesión —
    // el login mostrará el error real cuando el usuario intente entrar.
    restablecerSesion();
  }
}

/**
 * Login del personal (flujo 1): `POST /api/auth/login` (el 401 de credenciales
 * no redirige — va al formulario) y luego `GET /api/auth/me` para la identidad.
 * Lanza `ErrorApi` para que la vista muestre el motivo (RN-33 / 429 / 403 CSRF).
 */
export async function ingresar(email: string, password: string): Promise<void> {
  const respuesta = await enviar<RespuestaLogin>(
    'POST',
    '/api/auth/login',
    { email, password },
    {
      excluirEn401: true,
    },
  );
  if (respuesta.debe_cambiar_password) {
    // El login ya respondió el flag (spec «Primer login con cambio
    // obligatorio»): se marca el aviso SIN repintar para no re-renderizar el
    // formulario a mitad del envío — la vista de login lo pinta al terminar.
    avisoCambioPendiente = true;
  }
  await refrescar();
}

/**
 * Cambio obligatorio de contraseña (spec auth-rbac «Cambio obligatorio», D6 de C-03):
 * `POST /api/auth/change-password` con la sesión vigente. El servidor valida el
 * mínimo de seguridad (400 con el motivo) y libera la barrera 428; acá se limpia
 * el aviso y se refresca la identidad para que el router navegue según el rol.
 */
export async function cambiarPassword(passwordNueva: string): Promise<void> {
  await enviar<RespuestaLogin>('POST', '/api/auth/change-password', { password: passwordNueva });
  avisoCambioPendiente = false;
  await refrescar();
}

/** Logout: `POST /api/auth/logout` (siempre limpia el estado local). */
export async function cerrarSesion(): Promise<void> {
  // MODO DEMO: no hay sesión real que cerrar; se conserva la sesión ficticia.
  if (MODO_DEMO) {
    return;
  }
  try {
    await enviar<void>('POST', '/api/auth/logout', undefined, { excluirEn401: true });
  } catch {
    /* sin sesión o red caída: el estado local se limp igual */
  }
  restablecerSesion();
}
