/**
 * Tipos de la API de pacientes (C-05, JSON `snake_case`) que usa la sección de
 * pacientes (C-08). `PacienteResumen` vive en `tipos-agenda.ts` (lo comparte la agenda).
 */
import type { PacienteResumen, PaginaPacientes } from './tipos-agenda';

export type { PacienteResumen, PaginaPacientes };

/** Detalle de `GET/PUT /api/pacientes/{id}` (el backend omite los nulos; acá se normalizan a `null`). */
export interface PacienteDetalle {
  readonly id: number;
  readonly nombre: string;
  readonly apellido: string;
  readonly dni: string | null;
  readonly telefono: string | null;
  readonly email: string | null;
  /** `YYYY-MM-DD`. */
  readonly fecha_nacimiento: string | null;
  readonly obra_social: string | null;
  readonly nro_afiliado: string | null;
  readonly consentimiento_datos: boolean;
  /** Instante ISO en que se otorgó o retiró el consentimiento. */
  readonly consentimiento_fecha: string | null;
  readonly consentimiento_version: number | null;
  readonly activo: boolean;
  readonly dado_de_baja_en: string | null;
  readonly creado_en: string | null;
  readonly actualizado_en: string | null;
  /** Solo en el alta: `true` si fue un reintento con la misma `clave_externa` (200). */
  readonly duplicado: boolean;
}

/** Cuerpo de alta (`POST`) y rectificación (`PUT`); los opcionales vacíos no se envían. */
export interface DatosPaciente {
  readonly nombre: string;
  readonly apellido: string;
  readonly dni?: string;
  readonly telefono?: string;
  readonly email?: string;
  readonly fecha_nacimiento?: string;
  readonly obra_social?: string;
  readonly nro_afiliado?: string;
  readonly consentimiento_datos: boolean;
}

/** Texto vigente del consentimiento Ley 25.326 (`GET /api/pacientes/consentimiento-vigente`). */
export interface ConsentimientoVigente {
  readonly version: number;
  readonly texto: string;
}

/** Opciones del listado/búsqueda. */
export interface OpcionesBusqueda {
  readonly texto?: string;
  readonly pagina?: number;
  /** Sin valor: tamaño por defecto del servidor (configurable, regla dura 18). */
  readonly tamano?: number;
  readonly incluirInactivos?: boolean;
}
