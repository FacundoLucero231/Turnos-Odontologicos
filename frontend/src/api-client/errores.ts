/**
 * Errores HTTP tipados del cliente API (design D4).
 *
 * El backend responde `ProblemDetail` (RFC 9457) con un `codigo` de dominio
 * (D7 de C-03); las vistas deciden por `status`/`codigo`, nunca por el mensaje.
 */
import type { ProblemaHttp } from '../shared/tipos';

/** Error de API controlado: status HTTP, `codigo` de dominio y mensaje en español. */
export class ErrorApi extends Error {
  /** Status HTTP (0 = fallo de red antes de llegar al servidor). */
  readonly status: number;
  /** `codigo` de dominio del ProblemDetail, si la respuesta lo traía. */
  readonly codigo: string | null;
  /**
   * Propiedades extra del ProblemDetail (todo lo que no es un campo estándar ni
   * `codigo`), p. ej. `conflicto` del 409 `TURNO_SOLAPADO`. Valores sin tipar:
   * quien los consume los valida.
   */
  readonly extra: Readonly<Record<string, unknown>>;

  constructor(
    status: number,
    mensaje: string,
    codigo: string | null = null,
    extra: Readonly<Record<string, unknown>> = {},
  ) {
    super(mensaje);
    this.name = 'ErrorApi';
    this.status = status;
    this.codigo = codigo;
    this.extra = extra;
  }
}

const CAMPOS_ESTANDAR: readonly string[] = [
  'type',
  'title',
  'status',
  'detail',
  'instance',
  'codigo',
];

/** Extrae las propiedades no estándar de un ProblemDetail (p. ej. `conflicto`). */
export function extrasDeProblema(problema: ProblemaHttp): Readonly<Record<string, unknown>> {
  const extras: Record<string, unknown> = {};
  for (const [clave, valor] of Object.entries(problema)) {
    if (!CAMPOS_ESTANDAR.includes(clave)) {
      extras[clave] = valor;
    }
  }
  return extras;
}

/** ¿El valor desconocido tiene forma de ProblemDetail? (guard sin `any`). */
export function esProblemaHttp(valor: unknown): valor is ProblemaHttp {
  if (typeof valor !== 'object' || valor === null) {
    return false;
  }
  const candidato = valor as Record<string, unknown>;
  const camposOk = ['title', 'detail', 'type', 'instance', 'codigo'].every(
    (campo) => candidato[campo] === undefined || typeof candidato[campo] === 'string',
  );
  const statusOk = candidato.status === undefined || typeof candidato.status === 'number';
  return camposOk && statusOk;
}

/** Mensajes por defecto cuando el backend no envía `detail` (español, sin mostrar internals). */
export function mensajePorDefecto(status: number): string {
  switch (status) {
    case 400:
      return 'La solicitud contiene datos inválidos.';
    case 401:
      return 'Sesión inválida o expirada. Iniciá sesión nuevamente.';
    case 403:
      return 'No tenés permiso para realizar esta acción.';
    case 404:
      return 'No se encontró el recurso solicitado.';
    case 409:
      return 'La operación entra en conflicto con un registro existente.';
    case 428:
      return 'Debés cambiar tu contraseña antes de continuar.';
    case 429:
      return 'Demasiados intentos. Esperá un momento y volvé a intentar.';
    case 500:
      return 'Error interno del servidor. Probá de nuevo en unos minutos.';
    default:
      return 'No se pudo completar la operación. Probá de nuevo.';
  }
}

/**
 * Mensaje mostrable para cualquier error capturado en una vista:
 * los `ErrorApi` llevan su `detail`/default; el resto se traduce a un
 * mensaje genérico sin exponer el error crudo (regla: sin errores no controlados).
 */
export function mensajeDeError(error: unknown): string {
  if (error instanceof ErrorApi) {
    return error.message;
  }
  if (error instanceof TypeError) {
    return 'No se pudo conectar con el servidor. Verificá tu conexión e intentá de nuevo.';
  }
  return 'Ocurrió un error inesperado. Probá de nuevo.';
}
