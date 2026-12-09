/**
 * Tipos del contrato de agenda de C-10 `agenda-turnos-api` (nombres de campo en
 * `snake_case`, tal como los emite la API REST).
 *
 * Fuente: `openspec/changes/c-10-agenda-turnos-api/` (spec `agenda-turnos` y
 * design D1/D9). El spec fija los nombres de campo y los códigos de error; la
 * forma anidada de `paciente`/`prestacion` dentro de `TurnoLista` es la
 * lectura más directa de «cada turno incluye paciente, prestación, estado,
 * origen, fecha_hora_inicio/fin y sobreturno» y se re-verifica contra la API
 * real cuando C-10 exista.
 */
import type { EstadoTurno, OrigenTurno } from './tipos';

/** Prestación del catálogo (`GET /api/turnos/prestaciones`, solo activas). */
export interface Prestacion {
  readonly id: number;
  readonly nombre: string;
  /** Duración en minutos: define `fecha_hora_fin` del turno (RN-02). */
  readonly duracion_min: number;
  readonly precio: number;
  readonly requiere_presupuesto: boolean;
}

/** Profesional que atiende (referencia mínima para el selector). */
export interface Profesional {
  readonly id: number;
  readonly nombre: string;
  readonly especialidad?: string | null;
  readonly matricula?: string | null;
}

/** Fila de `GET /api/pacientes` (C-05, `PacienteResumen` del backend). */
export interface PacienteResumen {
  readonly id: number;
  readonly nombre: string;
  readonly apellido: string;
  readonly dni: string;
  readonly telefono: string | null;
  readonly email?: string | null;
  readonly activo?: boolean;
}

/** Página de `GET /api/pacientes` (`pagina` cuenta desde 0). */
export interface PaginaPacientes {
  readonly contenido: readonly PacienteResumen[];
  readonly pagina: number;
  readonly tamano: number;
  readonly total: number;
}

/** Turno en conflicto del 409 `TURNO_SOLAPADO` (campos opcionales: según lo que informe la API). */
export interface ConflictoTurno {
  readonly fecha_hora_inicio: string | null;
  readonly fecha_hora_fin: string | null;
  readonly paciente: string | null;
  readonly prestacion: string | null;
}

/** Referencia al paciente dentro de un turno listado. */
export interface PacienteDeTurno {
  readonly id: number;
  readonly nombre: string;
  readonly apellido: string;
}

/** Referencia a la prestación dentro de un turno listado. */
export interface PrestacionDeTurno {
  readonly id: number;
  readonly nombre: string;
  readonly duracion_min: number;
}

/** Turno tal como lo devuelve `GET /api/turnos` y el alta (`POST /api/turnos`). */
export interface TurnoLista {
  readonly id: number;
  readonly profesional_id: number;
  readonly paciente: PacienteDeTurno;
  readonly prestacion: PrestacionDeTurno;
  readonly estado: EstadoTurno;
  readonly origen: OrigenTurno;
  /** ISO-8601 con offset de la zona del consultorio (p. ej. `-03:00`). */
  readonly fecha_hora_inicio: string;
  readonly fecha_hora_fin: string;
  readonly sobreturno: boolean;
  /** Presente en reprogramaciones (RN-11). */
  readonly turno_original_id?: number | null;
}

/** Respuesta del alta: el turno + `duplicado = true` si reusó una `clave_externa` (RN-13). */
export interface RespuestaTurno extends TurnoLista {
  readonly duplicado?: boolean;
}

/** Hueco libre de `GET /api/turnos/disponibilidad` (semidominio `[inicio, fin)`). */
export interface HuecoDisponibilidad {
  readonly fecha_hora_inicio: string;
  readonly fecha_hora_fin: string;
}

/** Cuerpo del alta (la `clave_externa` la inyecta `enviarIdempotente`). */
export interface SolicitudCrearTurno {
  readonly paciente_id: number;
  readonly profesional_id: number;
  readonly prestacion_id: number;
  readonly fecha_hora_inicio: string;
  readonly sobreturno?: boolean;
}

/** Bloqueo de agenda (`GET /api/bloqueos`, solo ADMIN): horas `HH:MM` locales del consultorio. */
export interface Bloqueo {
  readonly id: number;
  readonly profesional_id: number;
  /** `YYYY-MM-DD`. */
  readonly fecha: string;
  readonly hora_inicio: string;
  readonly hora_fin: string;
  readonly motivo: string | null;
}

/** Cuerpo de `POST /api/bloqueos` (solo ADMIN; horas `HH:MM`). */
export interface SolicitudCrearBloqueo {
  readonly profesional_id: number;
  readonly fecha: string;
  readonly hora_inicio: string;
  readonly hora_fin: string;
  readonly motivo: string;
}

/** Cuerpo de `POST /api/turnos/{id}/reprogramar` (la `clave_externa` la inyecta `enviarIdempotente`). */
export interface SolicitudReprogramar {
  readonly fecha_hora_inicio: string;
  readonly profesional_id?: number;
  readonly prestacion_id?: number;
}

/** Códigos de dominio de los 409 del alta (design D1 de C-10). */
export type CodigoConflictoTurno =
  'TURNO_SOLAPADO' | 'FUERA_DE_HORARIO' | 'TURNO_EN_BLOQUEO' | 'PRESTACION_INACTIVA';

/** Acción de idempotencia del alta de turno (clave `clave_externa` por operación, RN-13). */
export const ACCION_CREAR_TURNO = 'turno-crear';

/** Acción de idempotencia del alta de paciente (`clave_externa` por operación, RN-13). */
export const ACCION_CREAR_PACIENTE = 'paciente-crear';

/** Cuerpo del alta de paciente (C-05); los opcionales vacíos no se envían. */
export interface SolicitudNuevoPaciente {
  readonly nombre: string;
  readonly apellido: string;
  readonly dni?: string;
  readonly telefono?: string;
  readonly email?: string;
  readonly consentimiento_datos: boolean;
}
