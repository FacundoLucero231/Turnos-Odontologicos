/**
 * Tipos TypeScript compartidos por todas las vistas (regla 15: sin `any`).
 *
 * Fuente de verdad: `knowledge-base/04_modelo_de_datos.md` (enums de dominio)
 * y `openspec/specs/auth-rbac/spec.md` (identidad del usuario autenticado).
 * Los cambios de UI (C-08…C-22) importan de acá en lugar de re-declarar.
 */

/** Roles del personal autenticado (DD-02: sin recepcionista; el paciente no tiene sesión). */
export type Rol = 'ADMIN' | 'ASISTENTE';

/** Máquina de estados del Turno (KB §Turno, RN-08). */
export type EstadoTurno = 'RESERVADO' | 'CONFIRMADO' | 'ATENDIDO' | 'AUSENTE' | 'CANCELADO';

/** Origen de creación del Turno (KB §Turno). */
export type OrigenTurno = 'ADMIN' | 'PUBLICO' | 'LISTA_ESPERA';

/** Valores válidos para parsear respuestas de la API sin `any`. */
export const ESTADOS_TURNO: readonly EstadoTurno[] = [
  'RESERVADO',
  'CONFIRMADO',
  'ATENDIDO',
  'AUSENTE',
  'CANCELADO',
];
export const ORIGENES_TURNO: readonly OrigenTurno[] = ['ADMIN', 'PUBLICO', 'LISTA_ESPERA'];

/** Tipos de MovimientoCaja (KB §MovimientoCaja, RN-25). */
export type TipoMovimientoCaja = 'SENA' | 'COBRO' | 'REEMBOLSO' | 'AJUSTE';

/** Métodos de pago aceptados en caja (KB §MovimientoCaja). */
export type MetodoPago = 'EFECTIVO' | 'TRANSFERENCIA' | 'TARJETA' | 'MERCADO_PAGO';

/** Estados del Presupuesto (KB §Presupuesto). */
export type EstadoPresupuesto = 'BORRADOR' | 'ENVIADO' | 'APROBADO' | 'RECHAZADO' | 'CANCELADO';

/** Identidad devuelta por `GET /api/auth/me` (spec auth-rbac «Usuario actual»). */
export interface UsuarioActual {
  readonly id: number;
  readonly email: string;
  readonly rol: Rol;
  readonly debe_cambiar_password: boolean;
}

/** Respuesta de `POST /api/auth/login` (spec auth-rbac «Login del personal»). */
export interface RespuestaLogin {
  readonly rol: Rol;
  readonly debe_cambiar_password: boolean;
}

/**
 * `ProblemDetail` (RFC 9457) tal como lo devuelve el backend con su
 * `codigo` de dominio (D7 de C-03: `NO_AUTENTICADO`, `CREDENCIALES_INVALIDAS`,
 * `LIMITE_INTENTOS`, `CAMBIO_PASSWORD_PENDIENTE`, …).
 */
export interface ProblemaHttp {
  readonly type?: string;
  readonly title?: string;
  readonly status?: number;
  readonly detail?: string;
  readonly instance?: string;
  readonly codigo?: string;
}

/** Valores de rol que el backend puede devolver (para parsear sin `any`). */
export const ROLES: readonly Rol[] = ['ADMIN', 'ASISTENTE'];

/** Narrowing de rol a partir de un string desconocido (p. ej. de la API). */
export function esRol(valor: unknown): valor is Rol {
  return typeof valor === 'string' && (ROLES as readonly string[]).includes(valor);
}
