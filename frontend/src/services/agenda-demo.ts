/**
 * Fuente DEMO de la agenda — SOLO DEMO VISUAL (`npm run dev:demo`).
 *
 * Emula en memoria lo que hará el servidor de C-10: horario del profesional,
 * disponibilidad, alta idempotente por `clave_externa` y 409 `TURNO_SOLAPADO`.
 * Nada se guarda: el estado vive en este módulo y se pierde al recargar.
 *
 * Aquí SÍ hay lógica de solapamiento porque este archivo juega el rol del
 * servidor (regla dura 12 / RN-01); la vista nunca la replica.
 *
 * Pacientes de ejemplo con comportamiento especial para mostrar los errores:
 * - «Conflicto»: otro usuario toma el cupo justo antes → 409 `TURNO_SOLAPADO`.
 * - «Red»: la primera confirmación «se pierde» (error de red) y el reintento
 *   reutiliza la `clave_externa` → 200 `duplicado = true`, sin turno doble.
 */
import { ErrorApi } from '../api-client/errores';
import { liberarClave, obtenerClave } from '../api-client/idempotencia';
import type { EstadoTurno } from '../shared/tipos';
import {
  diaDeSemana,
  hoyEnConsultorio,
  instanteDeIso,
  isoDesdeMinutos,
  sumarDias,
  sumarMinutosIso,
} from '../shared/fechas';
import {
  ACCION_CREAR_PACIENTE,
  ACCION_CREAR_TURNO,
  type HuecoDisponibilidad,
  type PacienteResumen,
  type Prestacion,
  type Profesional,
  type RespuestaTurno,
  type SolicitudCrearTurno,
  type SolicitudNuevoPaciente,
  type TurnoLista,
} from '../shared/tipos-agenda';
import type { FuenteAgenda } from './agenda';

const PROFESIONALES: readonly Profesional[] = [{ id: 1, nombre: 'Dra. Laura Benítez' }];

/** Mismo catálogo que la seed V002 (duraciones/precios típicos, PQ-07). */
const PRESTACIONES: readonly Prestacion[] = [
  { id: 1, nombre: 'Control', duracion_min: 30, precio: 15000, requiere_presupuesto: false },
  { id: 2, nombre: 'Limpieza', duracion_min: 45, precio: 25000, requiere_presupuesto: false },
  { id: 3, nombre: 'Obturación', duracion_min: 40, precio: 30000, requiere_presupuesto: false },
  { id: 4, nombre: 'Extracción', duracion_min: 60, precio: 35000, requiere_presupuesto: false },
  { id: 5, nombre: 'Endodoncia', duracion_min: 90, precio: 60000, requiere_presupuesto: false },
  {
    id: 6,
    nombre: 'Ortodoncia (control)',
    duracion_min: 30,
    precio: 20000,
    requiere_presupuesto: true,
  },
];

const ID_PACIENTE_CONFLICTO = 7;
const ID_PACIENTE_RED = 8;

const PACIENTES: PacienteResumen[] = [
  { id: 1, nombre: 'María', apellido: 'Fernández', dni: '28456123', telefono: '11 5555-0101' },
  { id: 2, nombre: 'Carlos', apellido: 'Gómez', dni: '30211987', telefono: '11 5555-0102' },
  { id: 3, nombre: 'Lucía', apellido: 'Rodríguez', dni: '35678234', telefono: '11 5555-0103' },
  { id: 4, nombre: 'Jorge', apellido: 'Martínez', dni: '22987345', telefono: '11 5555-0104' },
  { id: 5, nombre: 'Ana', apellido: 'López', dni: '40123456', telefono: '11 5555-0105' },
  { id: 6, nombre: 'Pablo', apellido: 'Sosa', dni: '33445566', telefono: '11 5555-0106' },
  {
    id: ID_PACIENTE_CONFLICTO,
    nombre: 'Sofía',
    apellido: 'Conflicto (demo: simula error 409)',
    dni: '99000007',
    telefono: '11 5555-0107',
  },
  {
    id: ID_PACIENTE_RED,
    nombre: 'Martín',
    apellido: 'Red (demo: simula corte de red)',
    dni: '99000008',
    telefono: '11 5555-0108',
  },
];

/** Horario de atención por día de semana (seed V002): L-V 09:00-18:00, sábado 09:00-13:00. */
function horarioDelDia(fecha: string): { readonly inicio: number; readonly fin: number } | null {
  const dia = diaDeSemana(fecha);
  if (dia >= 1 && dia <= 5) {
    return { inicio: 9 * 60, fin: 18 * 60 };
  }
  if (dia === 6) {
    return { inicio: 9 * 60, fin: 13 * 60 };
  }
  return null;
}

interface PlantillaTurno {
  readonly inicio: number;
  readonly prestacionId: number;
  readonly pacienteId: number;
  readonly estado: EstadoTurno;
}

/** Tres jornadas tipo que rotan por fecha (sin solapamientos entre sí). */
const JORNADAS: readonly (readonly PlantillaTurno[])[] = [
  [
    { inicio: 9 * 60, prestacionId: 1, pacienteId: 1, estado: 'CONFIRMADO' },
    { inicio: 10 * 60, prestacionId: 2, pacienteId: 2, estado: 'RESERVADO' },
    { inicio: 11 * 60 + 30, prestacionId: 5, pacienteId: 3, estado: 'CONFIRMADO' },
    { inicio: 15 * 60, prestacionId: 3, pacienteId: 4, estado: 'RESERVADO' },
    { inicio: 16 * 60 + 30, prestacionId: 1, pacienteId: 5, estado: 'CANCELADO' },
  ],
  [
    { inicio: 9 * 60 + 30, prestacionId: 4, pacienteId: 6, estado: 'RESERVADO' },
    { inicio: 11 * 60, prestacionId: 1, pacienteId: 1, estado: 'CONFIRMADO' },
    { inicio: 14 * 60, prestacionId: 2, pacienteId: 3, estado: 'CONFIRMADO' },
    { inicio: 16 * 60, prestacionId: 6, pacienteId: 2, estado: 'RESERVADO' },
  ],
  [
    { inicio: 10 * 60, prestacionId: 3, pacienteId: 5, estado: 'CONFIRMADO' },
    { inicio: 12 * 60, prestacionId: 1, pacienteId: 4, estado: 'RESERVADO' },
    { inicio: 13 * 60 + 30, prestacionId: 5, pacienteId: 6, estado: 'CONFIRMADO' },
    { inicio: 17 * 60, prestacionId: 1, pacienteId: 3, estado: 'RESERVADO' },
  ],
];

const turnos: TurnoLista[] = [];
const fechasSembradas = new Set<string>();
const turnosPorClave = new Map<string, TurnoLista>();
const reintentoRedPendiente = new Set<string>();
let proximoId = 1000;

function buscarPrestacion(id: number): Prestacion | undefined {
  return PRESTACIONES.find((p) => p.id === id);
}

function buscarPaciente(id: number): PacienteResumen | undefined {
  return PACIENTES.find((p) => p.id === id);
}

function armarTurno(
  fecha: string,
  inicioMin: number,
  prestacion: Prestacion,
  paciente: PacienteResumen,
  estado: EstadoTurno,
): TurnoLista {
  const inicio = isoDesdeMinutos(fecha, inicioMin);
  proximoId += 1;
  return {
    id: proximoId,
    profesional_id: PROFESIONALES[0]?.id ?? 1,
    paciente: { id: paciente.id, nombre: paciente.nombre, apellido: paciente.apellido },
    prestacion: {
      id: prestacion.id,
      nombre: prestacion.nombre,
      duracion_min: prestacion.duracion_min,
    },
    estado,
    origen: 'ADMIN',
    fecha_hora_inicio: inicio,
    fecha_hora_fin: sumarMinutosIso(inicio, prestacion.duracion_min),
    sobreturno: false,
  };
}

/** Siembra (una vez por fecha) los turnos de ejemplo del día, de forma determinista. */
function sembrarFecha(fecha: string): void {
  if (fechasSembradas.has(fecha)) {
    return;
  }
  fechasSembradas.add(fecha);
  const horario = horarioDelDia(fecha);
  if (horario === null) {
    return;
  }
  const dias = Math.floor(Date.parse(`${fecha}T00:00:00Z`) / 86_400_000);
  const jornada = JORNADAS[dias % JORNADAS.length] ?? [];
  const esPasado = fecha < hoyEnConsultorio();
  for (const plantilla of jornada) {
    const prestacion = buscarPrestacion(plantilla.prestacionId);
    const paciente = buscarPaciente(plantilla.pacienteId);
    if (prestacion === undefined || paciente === undefined) {
      continue;
    }
    if (plantilla.inicio + prestacion.duracion_min > horario.fin) {
      continue;
    }
    const estado: EstadoTurno =
      esPasado && plantilla.estado !== 'CANCELADO' ? 'ATENDIDO' : plantilla.estado;
    turnos.push(armarTurno(fecha, plantilla.inicio, prestacion, paciente, estado));
  }
}

function esActivo(turno: TurnoLista): boolean {
  return turno.estado === 'RESERVADO' || turno.estado === 'CONFIRMADO';
}

/** Semidominio `[inicio, fin)`: los contiguos NO se solapan (RN-01). */
function seSolapan(inicioA: number, finA: number, inicioB: number, finB: number): boolean {
  return inicioA < finB && inicioB < finA;
}

function turnosDelDia(fecha: string, profesionalId: number): TurnoLista[] {
  sembrarFecha(fecha);
  return turnos
    .filter((t) => t.profesional_id === profesionalId && t.fecha_hora_inicio.startsWith(fecha))
    .sort((a, b) => instanteDeIso(a.fecha_hora_inicio) - instanteDeIso(b.fecha_hora_inicio));
}

function minutosDelDia(fecha: string, iso: string): number {
  return Math.round((instanteDeIso(iso) - instanteDeIso(isoDesdeMinutos(fecha, 0))) / 60_000);
}

/** Huecos libres en minutos: horario − turnos activos, subdividido por duración. */
function calcularHuecos(
  fecha: string,
  profesionalId: number,
  duracionMin: number,
): HuecoDisponibilidad[] {
  const horario = horarioDelDia(fecha);
  if (horario === null) {
    return [];
  }
  const ocupados = turnosDelDia(fecha, profesionalId)
    .filter(esActivo)
    .map((t) => ({
      inicio: minutosDelDia(fecha, t.fecha_hora_inicio),
      fin: minutosDelDia(fecha, t.fecha_hora_fin),
    }));

  const libres: { inicio: number; fin: number }[] = [];
  let cursor = horario.inicio;
  for (const ocupado of ocupados) {
    if (ocupado.inicio > cursor) {
      libres.push({ inicio: cursor, fin: Math.min(ocupado.inicio, horario.fin) });
    }
    cursor = Math.max(cursor, ocupado.fin);
  }
  if (cursor < horario.fin) {
    libres.push({ inicio: cursor, fin: horario.fin });
  }

  const huecos: HuecoDisponibilidad[] = [];
  for (const libre of libres) {
    for (let inicio = libre.inicio; inicio + duracionMin <= libre.fin; inicio += duracionMin) {
      huecos.push({
        fecha_hora_inicio: isoDesdeMinutos(fecha, inicio),
        fecha_hora_fin: isoDesdeMinutos(fecha, inicio + duracionMin),
      });
    }
  }
  return huecos;
}

function pausa(): Promise<void> {
  const ms = 250 + Math.random() * 250;
  return new Promise((resolver) => {
    setTimeout(resolver, ms);
  });
}

function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

const pacientesPorClave = new Map<string, PacienteResumen>();
let proximoIdPaciente = 500;

/** Emula `POST /api/pacientes` (C-05): validación, DNI único e idempotencia por clave. */
function crearPacienteEnMemoria(solicitud: SolicitudNuevoPaciente, clave: string): PacienteResumen {
  const existente = pacientesPorClave.get(clave);
  if (existente !== undefined) {
    return existente;
  }
  const dni = (solicitud.dni ?? '').replace(/\D/g, '');
  const invalidos: string[] = [];
  if (solicitud.nombre.trim() === '') invalidos.push('nombre');
  if (solicitud.apellido.trim() === '') invalidos.push('apellido');
  if ((solicitud.telefono ?? '').trim() === '' && (solicitud.email ?? '').trim() === '') {
    invalidos.push('contacto');
  }
  if (dni !== '' && (dni.length < 7 || dni.length > 8)) invalidos.push('dni');
  if (invalidos.length > 0) {
    throw new ErrorApi(400, 'Datos inválidos.', 'DATOS_INVALIDOS', { campos: invalidos });
  }
  const mismoDni = dni === '' ? undefined : PACIENTES.find((p) => p.dni === dni);
  if (mismoDni !== undefined) {
    throw new ErrorApi(409, 'Ya existe un paciente con ese DNI.', 'DNI_DUPLICADO', {
      paciente_id: mismoDni.id,
      paciente_activo: true,
    });
  }
  proximoIdPaciente += 1;
  const nuevo: PacienteResumen = {
    id: proximoIdPaciente,
    nombre: solicitud.nombre.trim(),
    apellido: solicitud.apellido.trim(),
    dni,
    telefono: (solicitud.telefono ?? '').trim() || null,
    email: (solicitud.email ?? '').trim() || null,
    activo: true,
  };
  PACIENTES.push(nuevo);
  pacientesPorClave.set(clave, nuevo);
  return nuevo;
}

function crearTurnoEnMemoria(solicitud: SolicitudCrearTurno, clave: string): RespuestaTurno {
  const paciente = buscarPaciente(solicitud.paciente_id);
  const prestacion = buscarPrestacion(solicitud.prestacion_id);
  if (paciente === undefined || prestacion === undefined) {
    throw new ErrorApi(404, 'Paciente o prestación inexistente.', 'NO_ENCONTRADO');
  }
  const fecha = solicitud.fecha_hora_inicio.slice(0, 10);
  const inicioMin = minutosDelDia(fecha, solicitud.fecha_hora_inicio);

  // Simula que otra persona tomó el cupo justo antes (para mostrar el 409).
  if (paciente.id === ID_PACIENTE_CONFLICTO) {
    const rival = buscarPaciente(1);
    if (rival !== undefined) {
      turnosDelDia(fecha, solicitud.profesional_id);
      turnos.push(armarTurno(fecha, inicioMin, prestacion, rival, 'RESERVADO'));
    }
  }

  const horario = horarioDelDia(fecha);
  if (
    horario === null ||
    inicioMin < horario.inicio ||
    inicioMin + prestacion.duracion_min > horario.fin
  ) {
    throw new ErrorApi(
      409,
      'El horario está fuera de la atención del profesional.',
      'FUERA_DE_HORARIO',
    );
  }

  const finMin = inicioMin + prestacion.duracion_min;
  const conflicto = turnosDelDia(fecha, solicitud.profesional_id)
    .filter(esActivo)
    .find((t) =>
      seSolapan(
        inicioMin,
        finMin,
        minutosDelDia(fecha, t.fecha_hora_inicio),
        minutosDelDia(fecha, t.fecha_hora_fin),
      ),
    );
  if (conflicto !== undefined) {
    throw new ErrorApi(
      409,
      'El horario se superpone con otro turno del profesional.',
      'TURNO_SOLAPADO',
      {
        conflicto: {
          id: conflicto.id,
          fecha_hora_inicio: conflicto.fecha_hora_inicio,
          fecha_hora_fin: conflicto.fecha_hora_fin,
          paciente: { nombre: conflicto.paciente.nombre, apellido: conflicto.paciente.apellido },
          prestacion: { nombre: conflicto.prestacion.nombre },
        },
      },
    );
  }

  const nuevo = armarTurno(fecha, inicioMin, prestacion, paciente, 'RESERVADO');
  turnos.push(nuevo);
  turnosPorClave.set(clave, nuevo);
  return nuevo;
}

/** Crea la fuente demo (estado propio en memoria; un único uso desde `agenda.ts`). */
export function crearFuenteAgendaDemo(): FuenteAgenda {
  return {
    esDemo: true,
    async obtenerProfesionales() {
      await pausa();
      return PROFESIONALES;
    },
    async obtenerPrestaciones() {
      await pausa();
      return PRESTACIONES;
    },
    async obtenerTurnos(fecha, profesionalId) {
      await pausa();
      return turnosDelDia(fecha, profesionalId).map((t) => ({ ...t }));
    },
    async obtenerDisponibilidad(fecha, profesionalId, prestacionId) {
      await pausa();
      const prestacion = buscarPrestacion(prestacionId);
      if (prestacion === undefined) {
        throw new ErrorApi(404, 'Prestación inexistente.', 'NO_ENCONTRADO');
      }
      return calcularHuecos(fecha, profesionalId, prestacion.duracion_min);
    },
    async buscarPacientes(texto) {
      await pausa();
      const buscado = normalizar(texto.trim());
      if (buscado === '') {
        return PACIENTES;
      }
      return PACIENTES.filter((p) =>
        normalizar(`${p.nombre} ${p.apellido} ${p.dni}`).includes(buscado),
      );
    },
    async obtenerPaciente(id) {
      await pausa();
      const paciente = buscarPaciente(id);
      if (paciente === undefined) {
        throw new ErrorApi(404, 'Paciente inexistente.', 'PACIENTE_NO_ENCONTRADO');
      }
      return paciente;
    },
    async crearPaciente(solicitud) {
      await pausa();
      const clave = obtenerClave(ACCION_CREAR_PACIENTE);
      try {
        const creado = crearPacienteEnMemoria(solicitud, clave);
        liberarClave(ACCION_CREAR_PACIENTE);
        return creado;
      } catch (error) {
        if (error instanceof ErrorApi) {
          liberarClave(ACCION_CREAR_PACIENTE);
        }
        throw error;
      }
    },
    async obtenerTurnosSemana(desde, profesionalId) {
      await pausa();
      const dias = [0, 1, 2, 3, 4, 5, 6].map((n) => sumarDias(desde, n));
      return dias.flatMap((dia) => turnosDelDia(dia, profesionalId).map((t) => ({ ...t })));
    },
    async reprogramarTurno() {
      throw new ErrorApi(501, 'Reprogramar no está disponible en el modo demo.', 'NO_DISPONIBLE');
    },
    async obtenerBloqueos() {
      await pausa();
      return [];
    },
    async crearBloqueo() {
      throw new ErrorApi(501, 'Bloquear no está disponible en el modo demo.', 'NO_DISPONIBLE');
    },
    async crearTurno(solicitud) {
      await pausa();
      // Misma semántica que `enviarIdempotente`: una clave por operación,
      // reutilizada mientras el resultado sea incierto (red), liberada en 2xx/4xx.
      const clave = obtenerClave(ACCION_CREAR_TURNO);
      const existente = turnosPorClave.get(clave);
      if (existente !== undefined) {
        liberarClave(ACCION_CREAR_TURNO);
        return { ...existente, duplicado: true };
      }
      try {
        const creado = crearTurnoEnMemoria(solicitud, clave);
        if (solicitud.paciente_id === ID_PACIENTE_RED && !reintentoRedPendiente.has(clave)) {
          // El servidor creó el turno pero la respuesta se «perdió»: la clave queda pendiente.
          reintentoRedPendiente.add(clave);
          throw new TypeError('Simulación de corte de red (demo).');
        }
        liberarClave(ACCION_CREAR_TURNO);
        return { ...creado };
      } catch (error) {
        if (error instanceof ErrorApi) {
          liberarClave(ACCION_CREAR_TURNO);
        }
        throw error;
      }
    },
  };
}
