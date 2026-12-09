/**
 * Acceso a la API de pacientes (C-05) compartido por la sección de pacientes
 * (C-08) y la fuente real de la agenda (C-11). Wrapper delgado sobre
 * `cliente-api`: sesión por cookie, CSRF, ProblemDetail → `ErrorApi`.
 *
 * Cada búsqueda y cada lectura de detalle quedan auditadas en el servidor
 * (`PACIENTE_BUSCA` / `PACIENTE_LEE`): las vistas limitan la frecuencia.
 */
import { enviar, enviarIdempotente, obtener } from '../api-client/cliente-api';
import { ACCION_CREAR_PACIENTE, type PacienteResumen } from '../shared/tipos-agenda';
import type {
  ConsentimientoVigente,
  DatosPaciente,
  OpcionesBusqueda,
  PacienteDetalle,
  PaginaPacientes,
} from '../shared/tipos-pacientes';

/** Mínimo de caracteres para buscar pacientes (C-05 decisión 7: cada búsqueda se audita). */
export const MIN_CARACTERES_BUSQUEDA = 2;

/** Espera tras la última tecla antes de buscar (C-05 D10: debounce). */
export const RETARDO_BUSQUEDA_MS = 300;

const RUTA = '/api/pacientes';

function comoRegistro(bruto: unknown): Record<string, unknown> {
  return typeof bruto === 'object' && bruto !== null ? (bruto as Record<string, unknown>) : {};
}

function texto(valor: unknown): string {
  return typeof valor === 'string' ? valor : '';
}

function textoONulo(valor: unknown): string | null {
  return typeof valor === 'string' && valor !== '' ? valor : null;
}

function numero(valor: unknown): number {
  return typeof valor === 'number' ? valor : 0;
}

/** Resumen de paciente a partir de la respuesta cruda de C-05 (DNI opcional → ''). */
export function pacienteResumenDeApi(bruto: unknown): PacienteResumen {
  const dato = comoRegistro(bruto);
  return {
    id: numero(dato.id),
    nombre: texto(dato.nombre),
    apellido: texto(dato.apellido),
    dni: texto(dato.dni),
    telefono: textoONulo(dato.telefono),
    email: textoONulo(dato.email),
    activo: dato.activo !== false,
  };
}

/** Detalle de paciente a partir de la respuesta cruda (el backend omite los nulos). */
export function pacienteDetalleDeApi(bruto: unknown): PacienteDetalle {
  const dato = comoRegistro(bruto);
  return {
    id: numero(dato.id),
    nombre: texto(dato.nombre),
    apellido: texto(dato.apellido),
    dni: textoONulo(dato.dni),
    telefono: textoONulo(dato.telefono),
    email: textoONulo(dato.email),
    fecha_nacimiento: textoONulo(dato.fecha_nacimiento),
    obra_social: textoONulo(dato.obra_social),
    nro_afiliado: textoONulo(dato.nro_afiliado),
    consentimiento_datos: dato.consentimiento_datos === true,
    consentimiento_fecha: textoONulo(dato.consentimiento_fecha),
    consentimiento_version:
      typeof dato.consentimiento_version === 'number' ? dato.consentimiento_version : null,
    activo: dato.activo !== false,
    dado_de_baja_en: textoONulo(dato.dado_de_baja_en),
    creado_en: textoONulo(dato.creado_en),
    actualizado_en: textoONulo(dato.actualizado_en),
    duplicado: dato.duplicado === true,
  };
}

/** Resumen a partir de un detalle (para consumidores que solo necesitan el resumen). */
export function resumenDeDetalle(detalle: PacienteDetalle): PacienteResumen {
  return {
    id: detalle.id,
    nombre: detalle.nombre,
    apellido: detalle.apellido,
    dni: detalle.dni ?? '',
    telefono: detalle.telefono,
    email: detalle.email,
    activo: detalle.activo,
  };
}

/** `GET /api/pacientes?buscar=&pagina=&tamano=&incluirInactivos=` (auditado). */
export async function buscarPacientes(opciones: OpcionesBusqueda = {}): Promise<PaginaPacientes> {
  const parametros = new URLSearchParams();
  const termino = opciones.texto?.trim() ?? '';
  if (termino !== '') {
    parametros.set('buscar', termino);
  }
  parametros.set('pagina', String(opciones.pagina ?? 0));
  if (opciones.tamano !== undefined) {
    parametros.set('tamano', String(opciones.tamano));
  }
  if (opciones.incluirInactivos === true) {
    parametros.set('incluirInactivos', 'true');
  }
  const bruto = comoRegistro(await obtener<unknown>(`${RUTA}?${parametros.toString()}`));
  const contenido = Array.isArray(bruto.contenido) ? bruto.contenido : [];
  return {
    contenido: contenido.map(pacienteResumenDeApi),
    pagina: numero(bruto.pagina),
    tamano: numero(bruto.tamano),
    total: numero(bruto.total),
  };
}

/** `GET /api/pacientes/{id}` (auditado `PACIENTE_LEE`). */
export async function obtenerPaciente(id: number): Promise<PacienteDetalle> {
  return pacienteDetalleDeApi(await obtener<unknown>(`${RUTA}/${id}`));
}

/**
 * Alta idempotente (`POST /api/pacientes`): 201 nuevo o 200 `duplicado`.
 * Lanza `ErrorApi` 400 `DATOS_INVALIDOS` (`campos`), 409 `DNI_DUPLICADO`
 * (`paciente_id`, `paciente_activo`), 409 `CONSENTIMIENTO_NO_CONFIGURADO` o 403.
 */
export async function crearPaciente(datos: DatosPaciente): Promise<PacienteDetalle> {
  return pacienteDetalleDeApi(
    await enviarIdempotente<unknown>(RUTA, ACCION_CREAR_PACIENTE, { ...datos }),
  );
}

/** Rectificación (`PUT /api/pacientes/{id}`): reemplaza TODOS los campos editables. */
export async function actualizarPaciente(
  id: number,
  datos: DatosPaciente,
): Promise<PacienteDetalle> {
  return pacienteDetalleDeApi(await enviar<unknown>('PUT', `${RUTA}/${id}`, { ...datos }));
}

/** Baja lógica (`DELETE /api/pacientes/{id}`, solo ADMIN; 204 idempotente). */
export async function darDeBajaPaciente(id: number): Promise<void> {
  await enviar<undefined>('DELETE', `${RUTA}/${id}`);
}

/** Reactivación (`POST /api/pacientes/{id}/reactivar`, solo ADMIN). */
export async function reactivarPaciente(id: number): Promise<PacienteDetalle> {
  return pacienteDetalleDeApi(await enviar<unknown>('POST', `${RUTA}/${id}/reactivar`));
}

/** Texto vigente del consentimiento (409 `CONSENTIMIENTO_NO_CONFIGURADO` si no hay). */
export async function obtenerConsentimientoVigente(): Promise<ConsentimientoVigente> {
  const dato = comoRegistro(await obtener<unknown>(`${RUTA}/consentimiento-vigente`));
  return { version: numero(dato.version), texto: texto(dato.texto) };
}
