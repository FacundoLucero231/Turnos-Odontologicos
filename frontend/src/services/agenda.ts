/**
 * Fuente de datos de la agenda (staff): interfaz + implementación REAL sobre la
 * API de C-10 `agenda-turnos-api` + selección de la fuente activa.
 *
 * La vista (`views/agenda.ts`) solo conoce `FuenteAgenda`; no decide jamás si
 * dos turnos se pisan (regla dura 12 / RN-01): eso lo emite la fuente — el
 * servidor real, o la demo que lo emula en memoria.
 */
import { enviar, enviarIdempotente, obtener } from '../api-client/cliente-api';
import {
  ACCION_CREAR_TURNO,
  type Bloqueo,
  type HuecoDisponibilidad,
  type PacienteResumen,
  type Prestacion,
  type Profesional,
  type RespuestaTurno,
  type SolicitudCrearBloqueo,
  type SolicitudCrearTurno,
  type SolicitudReprogramar,
  type SolicitudNuevoPaciente,
  type TurnoLista,
} from '../shared/tipos-agenda';
import {
  bloqueoDeApi,
  bloqueosDeApi,
  huecosDeApi,
  profesionalesDeApi,
  turnoDeApi,
  turnosDeApi,
} from '../shared/adaptadores-agenda';
import { crearFuenteAgendaDemo } from './agenda-demo';
import { MODO_DEMO } from './modo-demo';
import { buscarPacientes, crearPaciente, obtenerPaciente, resumenDeDetalle } from './pacientes';

/** Contrato que consume la vista de agenda. */
export interface FuenteAgenda {
  /** `true` si los datos son de ejemplo (la vista muestra el aviso de demo). */
  readonly esDemo: boolean;
  /** Profesionales activos (`GET /api/turnos/profesionales`). */
  obtenerProfesionales(): Promise<readonly Profesional[]>;
  /** Prestaciones activas con su duración (`GET /api/turnos/prestaciones`). */
  obtenerPrestaciones(): Promise<readonly Prestacion[]>;
  /** Turnos del día (`GET /api/turnos?fecha=&profesional_id=&vista=diaria`). */
  obtenerTurnos(fecha: string, profesionalId: number): Promise<readonly TurnoLista[]>;
  /** Huecos libres del día (`GET /api/turnos/disponibilidad`), calculados por el servidor. */
  obtenerDisponibilidad(
    fecha: string,
    profesionalId: number,
    prestacionId: number,
  ): Promise<readonly HuecoDisponibilidad[]>;
  /**
   * Búsqueda de pacientes (`GET /api/pacientes?buscar=`, C-05). Cada búsqueda
   * queda auditada: la vista exige `MIN_CARACTERES_BUSQUEDA` y hace debounce.
   */
  buscarPacientes(texto: string): Promise<readonly PacienteResumen[]>;
  /** Detalle resumido de un paciente (`GET /api/pacientes/{id}`). */
  obtenerPaciente(id: number): Promise<PacienteResumen>;
  /**
   * Alta idempotente de paciente (`POST /api/pacientes`, C-05): 201 o 200
   * (`duplicado`). Lanza `ErrorApi` con 400 `DATOS_INVALIDOS` (`campos`),
   * 409 `DNI_DUPLICADO` (`paciente_id`, `paciente_activo`) o 403.
   */
  crearPaciente(solicitud: SolicitudNuevoPaciente): Promise<PacienteResumen>;
  /**
   * Alta idempotente (`POST /api/turnos`): reintentar tras un fallo reusa la
   * misma `clave_externa`. Lanza `ErrorApi` con 409 `TURNO_SOLAPADO` & co.
   */
  crearTurno(solicitud: SolicitudCrearTurno): Promise<RespuestaTurno>;
  /**
   * Turnos de los 7 días desde `desde` (`GET /api/turnos?vista=semanal`), de
   * todos los estados, ordenados por inicio.
   */
  obtenerTurnosSemana(desde: string, profesionalId: number): Promise<readonly TurnoLista[]>;
  /**
   * Reprogramación atómica e idempotente (`POST /api/turnos/{id}/reprogramar`):
   * cancela el original y crea uno nuevo con `turno_original_id`. 201 o 200
   * (`duplicado`). Lanza `ErrorApi` con 409 `TURNO_NO_REPROGRAMABLE` /
   * `TURNO_SOLAPADO` / `FUERA_DE_HORARIO` / `TURNO_EN_BLOQUEO`.
   */
  reprogramarTurno(id: number, solicitud: SolicitudReprogramar): Promise<RespuestaTurno>;
  /** Bloqueos del día (`GET /api/bloqueos`): SOLO ADMIN (el servidor responde 403 al asistente). */
  obtenerBloqueos(fecha: string, profesionalId: number): Promise<readonly Bloqueo[]>;
  /** Alta de bloqueo (`POST /api/bloqueos`): SOLO ADMIN; 400 `DATOS_INVALIDOS` (`campos`), 403, 404. */
  crearBloqueo(solicitud: SolicitudCrearBloqueo): Promise<Bloqueo>;
}

/** Mínimo de caracteres para buscar pacientes (definido en el servicio compartido de C-08). */
export { MIN_CARACTERES_BUSQUEDA } from './pacientes';
/** Resultados por búsqueda: lista corta para elegir; si no aparece, se afina el texto. */
const TAMANO_BUSQUEDA = 10;

function consulta(parametros: Record<string, string | number>): string {
  const busqueda = new URLSearchParams();
  for (const [clave, valor] of Object.entries(parametros)) {
    busqueda.set(clave, String(valor));
  }
  return busqueda.toString();
}

/**
 * Fuente REAL: wrapper delgado sobre `cliente-api` (sesión por cookie, CSRF,
 * ProblemDetail). Endpoints de C-10 (agenda) y C-05 (pacientes).
 */
export const fuenteAgendaReal: FuenteAgenda = {
  esDemo: false,
  obtenerProfesionales: async () =>
    profesionalesDeApi(await obtener<unknown>('/api/turnos/profesionales')),
  obtenerPrestaciones: () => obtener<readonly Prestacion[]>('/api/turnos/prestaciones'),
  obtenerTurnos: async (fecha, profesionalId) =>
    turnosDeApi(
      await obtener<unknown>(
        `/api/turnos?${consulta({ fecha, profesional_id: profesionalId, vista: 'diaria' })}`,
      ),
    ),
  obtenerDisponibilidad: async (fecha, profesionalId, prestacionId) =>
    huecosDeApi(
      await obtener<unknown>(
        `/api/turnos/disponibilidad?${consulta({
          fecha,
          profesional_id: profesionalId,
          prestacion_id: prestacionId,
        })}`,
      ),
    ),
  // Pacientes: servicio compartido con la sección de pacientes (C-08), mismos endpoints.
  buscarPacientes: async (texto) =>
    (await buscarPacientes({ texto, pagina: 0, tamano: TAMANO_BUSQUEDA })).contenido,
  obtenerPaciente: async (id) => resumenDeDetalle(await obtenerPaciente(id)),
  crearPaciente: async (solicitud) => resumenDeDetalle(await crearPaciente(solicitud)),
  crearTurno: async (solicitud) => {
    const bruto = await enviarIdempotente<unknown>('/api/turnos', ACCION_CREAR_TURNO, {
      ...solicitud,
    });
    const duplicado =
      typeof bruto === 'object' &&
      bruto !== null &&
      (bruto as Record<string, unknown>).duplicado === true;
    return { ...turnoDeApi(bruto), duplicado };
  },
  obtenerTurnosSemana: async (desde, profesionalId) =>
    turnosDeApi(
      await obtener<unknown>(
        `/api/turnos?${consulta({ fecha: desde, profesional_id: profesionalId, vista: 'semanal' })}`,
      ),
    ),
  reprogramarTurno: async (id, solicitud) => {
    // Una clave por (turno, nuevo horario): un reintento del mismo pedido no duplica (RN-13).
    const accion = `turno-reprogramar:${String(id)}:${solicitud.fecha_hora_inicio}`;
    const bruto = await enviarIdempotente<unknown>(
      `/api/turnos/${String(id)}/reprogramar`,
      accion,
      { ...solicitud },
    );
    const duplicado =
      typeof bruto === 'object' &&
      bruto !== null &&
      (bruto as Record<string, unknown>).duplicado === true;
    return { ...turnoDeApi(bruto), duplicado };
  },
  obtenerBloqueos: async (fecha, profesionalId) =>
    bloqueosDeApi(
      await obtener<unknown>(`/api/bloqueos?${consulta({ fecha, profesional_id: profesionalId })}`),
    ),
  crearBloqueo: async (solicitud) =>
    bloqueoDeApi(await enviar<unknown>('POST', '/api/bloqueos', { ...solicitud })),
};

/** Fuente activa: demo solo con `MODO_DEMO`; real en cualquier otro caso. */
export const fuenteAgenda: FuenteAgenda = MODO_DEMO ? crearFuenteAgendaDemo() : fuenteAgendaReal;
