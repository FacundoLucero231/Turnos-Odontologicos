/**
 * Utilidades de fecha para la agenda, siempre en la zona del consultorio
 * `America/Argentina/Buenos_Aires` (RN-06). Argentina no usa horario de verano:
 * el offset es fijo `-03:00`, por lo que armar ISO con ese offset es exacto.
 */

/** Zona horaria del consultorio (RN-06). */
export const ZONA_CONSULTORIO = 'America/Argentina/Buenos_Aires';

const OFFSET_CONSULTORIO = '-03:00';

const formatoHora = new Intl.DateTimeFormat('es-AR', {
  timeZone: ZONA_CONSULTORIO,
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

const formatoFechaLarga = new Intl.DateTimeFormat('es-AR', {
  timeZone: 'UTC',
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
});

const formatoHoy = new Intl.DateTimeFormat('en-CA', {
  timeZone: ZONA_CONSULTORIO,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

/** Fecha de hoy `YYYY-MM-DD` en la zona del consultorio. */
export function hoyEnConsultorio(): string {
  return formatoHoy.format(new Date());
}

function aMedianocheUtc(fecha: string): Date {
  return new Date(`${fecha}T00:00:00Z`);
}

/** Suma (o resta) días a una fecha `YYYY-MM-DD`. */
export function sumarDias(fecha: string, dias: number): string {
  const base = aMedianocheUtc(fecha);
  base.setUTCDate(base.getUTCDate() + dias);
  return base.toISOString().slice(0, 10);
}

/** Día de la semana de una fecha local (0 = domingo … 6 = sábado). */
export function diaDeSemana(fecha: string): number {
  return aMedianocheUtc(fecha).getUTCDay();
}

/** Etiqueta legible en español: «miércoles, 9 de diciembre de 2026». */
export function etiquetaFecha(fecha: string): string {
  return formatoFechaLarga.format(aMedianocheUtc(fecha));
}

function dosDigitos(n: number): string {
  return String(n).padStart(2, '0');
}

/** ISO-8601 con offset del consultorio para `fecha` + minutos desde medianoche. */
export function isoDesdeMinutos(fecha: string, minutos: number): string {
  const hh = dosDigitos(Math.floor(minutos / 60));
  const mm = dosDigitos(minutos % 60);
  return `${fecha}T${hh}:${mm}:00${OFFSET_CONSULTORIO}`;
}

/** Hora `HH:mm` (zona del consultorio) de un instante ISO-8601. */
export function horaDeIso(iso: string): string {
  return formatoHora.format(new Date(iso));
}

/** Milisegundos epoch de un instante ISO-8601. */
export function instanteDeIso(iso: string): number {
  return new Date(iso).getTime();
}

/** Suma minutos a un ISO-8601 y devuelve otro ISO con el offset del consultorio. */
export function sumarMinutosIso(iso: string, minutos: number): string {
  const nuevo = new Date(new Date(iso).getTime() + minutos * 60_000);
  const fecha = formatoHoy.format(nuevo);
  const [hh = '00', mm = '00'] = formatoHora.format(nuevo).split(':');
  return `${fecha}T${hh}:${mm}:00${OFFSET_CONSULTORIO}`;
}
