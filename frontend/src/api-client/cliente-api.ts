/**
 * Cliente API del frontend (design D2–D6) — wrapper tipado de `fetch`.
 *
 * Contrato (spec `frontend-shell`):
 * - sesión por cookie `httpOnly` del backend: `credentials: 'include'`, sin tokens manuales;
 * - 401 en una petición autenticada ⇒ callback único que lleva a `/login` (login/`me` excluidos);
 * - errores `ProblemDetail` (RFC 9457) tipados en `ErrorApi` con su `codigo` de dominio;
 * - 403 y 428 NUNCA redirigen ni limpian la sesión (solo se exponen por código);
 * - escrituras con `clave_externa` idempotente y cabecera CSRF (contrato D2 de C-03).
 */
import type { ProblemaHttp } from '../shared/tipos';
import { ErrorApi, esProblemaHttp, extrasDeProblema, mensajePorDefecto } from './errores';
import { liberarClave, obtenerClave } from './idempotencia';

/** Base del backend: vacío = mismo origen (producción: estáticos en Spring Boot) — design D2. */
const BASE_API: string = import.meta.env.VITE_API_BASE_URL ?? '';

/** Cookie donde el backend (con `CookieCsrfTokenRepository`) publica el token CSRF — D6. */
const NOMBRE_COOKIE_CSRF = 'XSRF-TOKEN';

/** Métodos HTTP soportados. */
export type MetodoHttp = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

/** Opciones de una petición del cliente. */
export interface OpcionesPeticion {
  /**
   * `true` cuando el 401 es información y no expiración (login y `me` de
   * arranque): en ese caso NO se dispara la redirección a `/login` (evita bucles).
   */
  readonly excluirEn401?: boolean;
}

type ManejadorEvento = () => void;

/** Redirección a `/login` + limpieza de sesión (wired por `main.ts`). */
let manejador401: ManejadorEvento = () => {
  location.hash = '#/login';
};

/** Aviso de cambio de contraseña pendiente (428, D6 de C-03). */
let manejador428: ManejadorEvento = () => {};

/** Registra el manejador único del 401. */
export function alRecibir401(manejador: ManejadorEvento): void {
  manejador401 = manejador;
}

/** Registra el manejador del 428 `CAMBIO_PASSWORD_PENDIENTE`. */
export function alRecibir428(manejador: ManejadorEvento): void {
  manejador428 = manejador;
}

/** Lee un valor del `document.cookie` (el token CSRF no es httpOnly). */
function leerCookie(nombre: string): string | null {
  const prefijo = `${nombre}=`;
  for (const parte of document.cookie.split('; ')) {
    if (parte.startsWith(prefijo)) {
      return decodeURIComponent(parte.slice(prefijo.length));
    }
  }
  return null;
}

/** Agrega las dos cabeceras CSRF conocidas: `X-XSRF-TOKEN` (cookie repo) y `X-CSRF-TOKEN` (session repo). */
function anadirCabecerasCsrf(encabezados: Record<string, string>, token: string): void {
  encabezados['X-XSRF-TOKEN'] = token;
  encabezados['X-CSRF-TOKEN'] = token;
}

/**
 * Asegura el token CSRF antes de la primera escritura (design D6): si el cookie
 * `XSRF-TOKEN` no existe, pide `GET /api/auth/me` — la vía que declara el D2 de
 * C-03 para que el servidor lo renderice. Solo se intenta una vez por carga.
 */
let csrfIntentado = false;

async function asegurarTokenCsrf(): Promise<void> {
  if (leerCookie(NOMBRE_COOKIE_CSRF) !== null || csrfIntentado) {
    return;
  }
  csrfIntentado = true;
  try {
    await pedir('GET', '/api/auth/me', undefined, { excluirEn401: true });
  } catch {
    /* sin sesión aún: el 401/403 de ese sondeo es esperado e ignorado */
  }
}

function completarRuta(ruta: string): string {
  const base = BASE_API.endsWith('/') ? BASE_API.slice(0, -1) : BASE_API;
  return `${base}${ruta.startsWith('/') ? ruta : `/${ruta}`}`;
}

/** `fetch` que propaga `TypeError` (red caída) tal cual y convierte el resto en `ErrorApi`. */
async function lanzarFetch(
  ruta: string,
  metodo: MetodoHttp,
  cuerpo: unknown,
  encabezados: Record<string, string>,
): Promise<Response> {
  try {
    const init: RequestInit = {
      method: metodo,
      credentials: 'include',
      headers: encabezados,
    };
    if (cuerpo !== undefined) {
      init.body = JSON.stringify(cuerpo);
    }
    return await fetch(completarRuta(ruta), init);
  } catch (error) {
    if (error instanceof TypeError) {
      throw error;
    }
    throw new ErrorApi(0, 'No se pudo conectar con el servidor.');
  }
}

/** Extrae el `ProblemDetail` de una respuesta fallida (null si no lo hay). */
async function leerProblema(respuesta: Response): Promise<ProblemaHttp | null> {
  try {
    const texto = await respuesta.text();
    if (texto === '') {
      return null;
    }
    const datos: unknown = JSON.parse(texto);
    return esProblemaHttp(datos) ? datos : null;
  } catch {
    return null;
  }
}

/** Convierte una respuesta 2xx en `T`; vacío ⇒ `undefined` (p. ej. logout). */
async function leerExito<T>(respuesta: Response): Promise<T> {
  const texto = await respuesta.text();
  if (texto === '') {
    return undefined as unknown as T;
  }
  try {
    return JSON.parse(texto) as T;
  } catch {
    throw new ErrorApi(respuesta.status, 'Respuesta inesperada del servidor.');
  }
}

/** Núcleo del cliente: fetch + CSRF + ProblemDetail + callbacks 401/428. */
async function pedir<T>(
  metodo: MetodoHttp,
  ruta: string,
  cuerpo: unknown,
  opciones: OpcionesPeticion,
): Promise<T> {
  const esEscritura = metodo !== 'GET';
  if (esEscritura) {
    await asegurarTokenCsrf();
  }

  const encabezados: Record<string, string> = {};
  if (cuerpo !== undefined) {
    encabezados['Content-Type'] = 'application/json';
  }
  const tokenInicial = esEscritura ? leerCookie(NOMBRE_COOKIE_CSRF) : null;
  if (tokenInicial !== null) {
    anadirCabecerasCsrf(encabezados, tokenInicial);
  }

  let respuesta = await lanzarFetch(ruta, metodo, cuerpo, encabezados);

  // Bootstrap CSRF (D6): si esta escritura fue rechazada sin token y el backend
  // aprovechó la respuesta para publicar el cookie, se reintenta UNA vez con él.
  if (respuesta.status === 403 && esEscritura && tokenInicial === null) {
    const tokenNuevo = leerCookie(NOMBRE_COOKIE_CSRF);
    if (tokenNuevo !== null) {
      anadirCabecerasCsrf(encabezados, tokenNuevo);
      respuesta = await lanzarFetch(ruta, metodo, cuerpo, encabezados);
    }
  }

  if (respuesta.ok) {
    return await leerExito<T>(respuesta);
  }

  const problema = await leerProblema(respuesta);
  const error = new ErrorApi(
    respuesta.status,
    problema?.detail ?? mensajePorDefecto(respuesta.status),
    problema?.codigo ?? null,
    problema === null ? {} : extrasDeProblema(problema),
  );

  if (respuesta.status === 401 && opciones.excluirEn401 !== true) {
    manejador401();
  }
  if (respuesta.status === 428) {
    manejador428();
  }
  throw error;
}

/** `GET` tipado contra la API. */
export async function obtener<T>(ruta: string, opciones: OpcionesPeticion = {}): Promise<T> {
  return await pedir<T>('GET', ruta, undefined, opciones);
}

/** Petición tipada con cuerpo JSON opcional (login, logout, escrituras sin idempotencia). */
export async function enviar<T>(
  metodo: MetodoHttp,
  ruta: string,
  cuerpo?: unknown,
  opciones: OpcionesPeticion = {},
): Promise<T> {
  return await pedir<T>(metodo, ruta, cuerpo, opciones);
}

/**
 * Escritura idempotente (design D5): inyecta `clave_externa` (UUID de la acción,
 * reutilizado en reintentos) en el body y reintenta UNA sola vez ante fallo de
 * red con esa misma clave. La clave se libera tras 2xx o rechazo 4xx; se mantiene
 * ante 5xx/red para que el siguiente reintento apunte al mismo registro (RN-13).
 */
export async function enviarIdempotente<T>(
  ruta: string,
  accion: string,
  cuerpo: Record<string, unknown> = {},
): Promise<T> {
  const clave = obtenerClave(accion);
  const cuerpoConClave: Record<string, unknown> = { ...cuerpo, clave_externa: clave };

  const intentar = async (): Promise<T> => {
    return await pedir<T>('POST', ruta, cuerpoConClave, {});
  };

  try {
    const resultado = await intentar();
    liberarClave(accion);
    return resultado;
  } catch (error) {
    let ultimoError: unknown = error;
    if (error instanceof TypeError) {
      try {
        const resultado = await intentar();
        liberarClave(accion);
        return resultado;
      } catch (errorReintento) {
        ultimoError = errorReintento;
      }
    }
    if (ultimoError instanceof ErrorApi && ultimoError.status < 500) {
      liberarClave(accion);
    }
    throw ultimoError;
  }
}
