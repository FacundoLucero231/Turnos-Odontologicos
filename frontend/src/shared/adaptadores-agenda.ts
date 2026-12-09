/**
 * Adaptadores tolerantes entre el JSON de la API de agenda (tipo `unknown`) y
 * los tipos de `tipos-agenda.ts`. Sin `any`: cada lectura se valida.
 *
 * Aceptan la forma anidada (`paciente: {…}`, `prestacion: {…}`) y la plana
 * (`paciente_nombre`, `prestacion_nombre`, `duracion_min`), para no depender de
 * un detalle de serialización que el contrato puede resolver de cualquier lado.
 */
import { ErrorApi } from '../api-client/errores';
import { ESTADOS_TURNO, ORIGENES_TURNO } from './tipos';
import type { EstadoTurno, OrigenTurno } from './tipos';
import type {
  Bloqueo,
  ConflictoTurno,
  HuecoDisponibilidad,
  Profesional,
  TurnoLista,
} from './tipos-agenda';

type Registro = Readonly<Record<string, unknown>>;

function esRegistro(valor: unknown): valor is Registro {
  return typeof valor === 'object' && valor !== null && !Array.isArray(valor);
}

function texto(valor: unknown): string | null {
  return typeof valor === 'string' && valor !== '' ? valor : null;
}

function numero(valor: unknown): number | null {
  return typeof valor === 'number' && Number.isFinite(valor) ? valor : null;
}

/** Lista desde un array o desde una página `{ contenido: [...] }`. */
function lista(datos: unknown): readonly unknown[] {
  if (Array.isArray(datos)) {
    return datos;
  }
  if (esRegistro(datos) && Array.isArray(datos.contenido)) {
    return datos.contenido;
  }
  return [];
}

function respuestaInvalida(): ErrorApi {
  return new ErrorApi(0, 'La respuesta del servidor no tiene el formato esperado.');
}

export function profesionalesDeApi(datos: unknown): readonly Profesional[] {
  return lista(datos).map((item) => {
    const id = esRegistro(item) ? numero(item.id) : null;
    const nombre = esRegistro(item) ? texto(item.nombre) : null;
    if (!esRegistro(item) || id === null || nombre === null) {
      throw respuestaInvalida();
    }
    return {
      id,
      nombre,
      especialidad: texto(item.especialidad),
      matricula: texto(item.matricula),
    };
  });
}

function estadoDe(valor: unknown): EstadoTurno | null {
  return ESTADOS_TURNO.find((e) => e === valor) ?? null;
}

function origenDe(valor: unknown): OrigenTurno | null {
  return ORIGENES_TURNO.find((o) => o === valor) ?? null;
}

/** Turno de la API (anidado o plano) → `TurnoLista`; lanza `ErrorApi` si no tiene forma de turno. */
export function turnoDeApi(dato: unknown): TurnoLista {
  if (!esRegistro(dato)) {
    throw respuestaInvalida();
  }
  const paciente = esRegistro(dato.paciente) ? dato.paciente : null;
  const prestacion = esRegistro(dato.prestacion) ? dato.prestacion : null;

  const id = numero(dato.id);
  const inicio = texto(dato.fecha_hora_inicio);
  const fin = texto(dato.fecha_hora_fin);
  const estado = estadoDe(dato.estado);
  const pacienteId = numero(paciente?.id) ?? numero(dato.paciente_id);
  const prestacionId = numero(prestacion?.id) ?? numero(dato.prestacion_id);
  const profesionalId = numero(dato.profesional_id);
  if (
    id === null ||
    inicio === null ||
    fin === null ||
    estado === null ||
    pacienteId === null ||
    prestacionId === null ||
    profesionalId === null
  ) {
    throw respuestaInvalida();
  }
  const turno: TurnoLista = {
    id,
    profesional_id: profesionalId,
    paciente: {
      id: pacienteId,
      nombre: texto(paciente?.nombre) ?? texto(dato.paciente_nombre) ?? '',
      apellido: texto(paciente?.apellido) ?? texto(dato.paciente_apellido) ?? '',
    },
    prestacion: {
      id: prestacionId,
      nombre: texto(prestacion?.nombre) ?? texto(dato.prestacion_nombre) ?? 'Prestación',
      duracion_min: numero(prestacion?.duracion_min) ?? numero(dato.duracion_min) ?? 0,
    },
    estado,
    origen: origenDe(dato.origen) ?? 'ADMIN',
    fecha_hora_inicio: inicio,
    fecha_hora_fin: fin,
    sobreturno: dato.sobreturno === true,
    turno_original_id: numero(dato.turno_original_id),
  };
  return turno;
}

export function turnosDeApi(datos: unknown): readonly TurnoLista[] {
  return lista(datos).map(turnoDeApi);
}

/** Nombre legible desde un string o un objeto `{nombre, apellido}`. */
function nombreDe(valor: unknown): string | null {
  const directo = texto(valor);
  if (directo !== null) {
    return directo;
  }
  if (esRegistro(valor)) {
    const completo = [texto(valor.nombre), texto(valor.apellido)]
      .filter((parte): parte is string => parte !== null)
      .join(' ');
    return completo === '' ? null : completo;
  }
  return null;
}

/**
 * Turno en conflicto del 409 `TURNO_SOLAPADO` (propiedad extra `conflicto` del
 * ProblemDetail). `null` si el error no es ese 409 o no trae el payload.
 */
export function conflictoDeError(error: unknown): ConflictoTurno | null {
  if (!(error instanceof ErrorApi) || error.codigo !== 'TURNO_SOLAPADO') {
    return null;
  }
  const bruto = error.extra.conflicto;
  if (!esRegistro(bruto)) {
    return null;
  }
  const paciente =
    nombreDe(bruto.paciente) ??
    ([texto(bruto.paciente_nombre), texto(bruto.paciente_apellido)]
      .filter((parte): parte is string => parte !== null)
      .join(' ') ||
      null);
  return {
    fecha_hora_inicio: texto(bruto.fecha_hora_inicio),
    fecha_hora_fin: texto(bruto.fecha_hora_fin),
    paciente,
    prestacion: nombreDe(bruto.prestacion) ?? texto(bruto.prestacion_nombre),
  };
}

/** `GET /api/turnos/disponibilidad` → `{ …, huecos: [{ inicio, fin }] }` → huecos de la vista. */
export function huecosDeApi(datos: unknown): readonly HuecoDisponibilidad[] {
  if (!esRegistro(datos) || !Array.isArray(datos.huecos)) {
    throw respuestaInvalida();
  }
  return datos.huecos.map((hueco: unknown) => {
    const inicio = esRegistro(hueco) ? texto(hueco.inicio) : null;
    const fin = esRegistro(hueco) ? texto(hueco.fin) : null;
    if (inicio === null || fin === null) {
      throw respuestaInvalida();
    }
    return { fecha_hora_inicio: inicio, fecha_hora_fin: fin };
  });
}

/** `GET /api/bloqueos` → lista de bloqueos (horas `HH:MM`). */
export function bloqueosDeApi(datos: unknown): readonly Bloqueo[] {
  return lista(datos).map((item) => {
    const id = esRegistro(item) ? numero(item.id) : null;
    const profesional = esRegistro(item) ? numero(item.profesional_id) : null;
    const fecha = esRegistro(item) ? texto(item.fecha) : null;
    const inicio = esRegistro(item) ? texto(item.hora_inicio) : null;
    const fin = esRegistro(item) ? texto(item.hora_fin) : null;
    if (
      !esRegistro(item) ||
      id === null ||
      profesional === null ||
      fecha === null ||
      inicio === null ||
      fin === null
    ) {
      throw respuestaInvalida();
    }
    return {
      id,
      profesional_id: profesional,
      fecha,
      hora_inicio: inicio.slice(0, 5),
      hora_fin: fin.slice(0, 5),
      motivo: texto(item.motivo),
    };
  });
}

/** Alta de bloqueo (`201 Bloqueo`) → `Bloqueo`. */
export function bloqueoDeApi(dato: unknown): Bloqueo {
  const [bloqueo] = bloqueosDeApi([dato]);
  if (bloqueo === undefined) {
    throw respuestaInvalida();
  }
  return bloqueo;
}
