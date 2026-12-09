/**
 * Agenda del día (staff): ver turnos y huecos libres, elegir un hueco y dar un
 * turno (primer corte de C-11 agenda-ui, US-001/US-002).
 *
 * La vista solo consume `FuenteAgenda` (`services/agenda.ts`): jamás decide si
 * dos turnos se pisan (regla dura 12 / RN-01) — muestra lo que la fuente
 * informa, incluido el 409 `TURNO_SOLAPADO`. Sin frameworks: DOM + `<dialog>`.
 */
import '../shared/agenda.css';

import { ErrorApi, mensajeDeError } from '../api-client/errores';
import { MIN_CARACTERES_BUSQUEDA, fuenteAgenda, type FuenteAgenda } from '../services/agenda';
import { MODO_DEMO } from '../services/modo-demo';
import { obtenerEstadoSesion } from '../services/sesion';
import { DESTINOS_POR_ESTADO } from '../services/turnos-estado';
import { conflictoDeError } from '../shared/adaptadores-agenda';
import { crearDialogoAcciones, describirConflicto } from './agenda-acciones';
import { crearDialogoBloqueo } from './agenda-bloqueo';
import {
  diaDeSemana,
  etiquetaFecha,
  hoyEnConsultorio,
  horaDeIso,
  instanteDeIso,
  isoDesdeMinutos,
  sumarDias,
} from '../shared/fechas';
import type { EstadoTurno } from '../shared/tipos';
import type {
  Bloqueo,
  HuecoDisponibilidad,
  PacienteResumen,
  Prestacion,
  Profesional,
  TurnoLista,
} from '../shared/tipos-agenda';

/** Espera tras la última tecla antes de buscar (C-05: cada búsqueda se audita). */
const RETARDO_BUSQUEDA_MS = 300;

const ETIQUETA_ESTADO: Readonly<Record<EstadoTurno, string>> = {
  RESERVADO: 'Reservado',
  CONFIRMADO: 'Confirmado',
  ATENDIDO: 'Atendido',
  AUSENTE: 'Ausente',
  CANCELADO: 'Cancelado',
};

/** Elemento DOM con clase y texto (el texto va por `textContent`: sin inyección de HTML). */
function crear<K extends keyof HTMLElementTagNameMap>(
  etiqueta: K,
  clase?: string,
  texto?: string,
): HTMLElementTagNameMap[K] {
  const elemento = document.createElement(etiqueta);
  if (clase !== undefined) {
    elemento.className = clase;
  }
  if (texto !== undefined) {
    elemento.textContent = texto;
  }
  return elemento;
}

function campo(etiqueta: string, control: HTMLElement, id: string): HTMLElement {
  const contenedor = crear('div', 'campo');
  const label = crear('label', 'campo__etiqueta', etiqueta);
  label.htmlFor = id;
  control.id = id;
  contenedor.append(label, control);
  return contenedor;
}

function nombrePaciente(paciente: { nombre: string; apellido: string }): string {
  return `${paciente.nombre} ${paciente.apellido}`;
}

/** Mensaje de error de la agenda; el 403 se explica en términos de rol. */
function mensajeAgenda(error: unknown): string {
  if (error instanceof ErrorApi && error.status === 403) {
    return 'Tu rol no tiene permiso para esta parte de la agenda. Consultá con el administrador.';
  }
  return mensajeDeError(error);
}

/** Estado de la pantalla (una instancia por render de la vista). */
interface EstadoAgenda {
  fecha: string;
  vista: 'dia' | 'semana';
  /** Bloqueos del día (solo se piden para ADMIN: el servidor le niega el listado al asistente). */
  bloqueos: readonly Bloqueo[];
  turnosSemana: readonly TurnoLista[];
  profesionales: readonly Profesional[];
  prestaciones: readonly Prestacion[];
  profesionalId: number | null;
  prestacionId: number | null;
  turnos: readonly TurnoLista[];
  huecos: readonly HuecoDisponibilidad[];
  /** Contador para descartar respuestas de cargas viejas. */
  cargaActual: number;
}

export function renderizarAgenda(contenedor: HTMLElement): void {
  montarAgenda(contenedor, fuenteAgenda);
}

/** Lunes de la semana de `fecha` (la vista semanal arranca el lunes). */
function lunesDe(fecha: string): string {
  return sumarDias(fecha, -((diaDeSemana(fecha) + 6) % 7));
}

/** Minutos desde medianoche de una hora `HH:MM`. */
function minutosDeHora(hora: string): number {
  const [hh = '0', mm = '0'] = hora.split(':');
  return Number(hh) * 60 + Number(mm);
}

/** ¿La sesión es de un ADMIN real? (los controles solo-ADMIN; el servidor igual lo exige). */
function esAdministrador(fuente: FuenteAgenda): boolean {
  if (fuente.esDemo) {
    return false;
  }
  const sesion = obtenerEstadoSesion();
  return sesion.estado === 'con-sesion' && sesion.usuario.rol === 'ADMIN';
}

function montarAgenda(contenedor: HTMLElement, fuente: FuenteAgenda): void {
  const esAdmin = esAdministrador(fuente);
  const estado: EstadoAgenda = {
    fecha: hoyEnConsultorio(),
    vista: 'dia',
    bloqueos: [],
    turnosSemana: [],
    profesionales: [],
    prestaciones: [],
    profesionalId: null,
    prestacionId: null,
    turnos: [],
    huecos: [],
    cargaActual: 0,
  };

  // --- Estructura fija ------------------------------------------------------
  const seccion = crear('section', 'panel agenda');
  seccion.append(crear('h1', 'panel__titulo', 'Agenda'));

  if (fuente.esDemo) {
    const banner = crear(
      'p',
      'aviso aviso--info agenda__demo',
      'Modo demo — datos de ejemplo, no se guarda nada.',
    );
    banner.setAttribute('role', 'note');
    seccion.append(banner);
    seccion.append(
      crear(
        'p',
        'panel__subtitulo',
        'Para ver los errores: dar turno a «Sofía Conflicto» (otro usuario toma el cupo, error 409) ' +
          'o a «Martín Red» (se corta la red; reintentá y no se duplica el turno).',
      ),
    );
  }

  const controles = crear('form', 'agenda__controles');
  controles.addEventListener('submit', (evento) => evento.preventDefault());

  const entradaFecha = crear('input', 'campo__control');
  entradaFecha.type = 'date';
  entradaFecha.value = estado.fecha;
  entradaFecha.required = true;

  const selectorProfesional = crear('select', 'campo__control');
  const selectorPrestacion = crear('select', 'campo__control');

  const botonAnterior = crear('button', 'btn btn--contorno', '‹ Día anterior');
  botonAnterior.type = 'button';
  const botonHoy = crear('button', 'btn btn--contorno', 'Hoy');
  botonHoy.type = 'button';
  const botonSiguiente = crear('button', 'btn btn--contorno', 'Día siguiente ›');
  botonSiguiente.type = 'button';
  const botonVistaDia = crear('button', 'btn btn--contorno', 'Día');
  botonVistaDia.type = 'button';
  const botonVistaSemana = crear('button', 'btn btn--contorno', 'Semana');
  botonVistaSemana.type = 'button';
  const navegacionFecha = crear('div', 'agenda__navegacion');
  navegacionFecha.append(botonAnterior, botonHoy, botonSiguiente, botonVistaDia, botonVistaSemana);
  const botonBloquear = crear('button', 'btn btn--contorno', 'Bloquear horario');
  botonBloquear.type = 'button';
  const botonSobreturno = crear('button', 'btn btn--contorno', 'Dar sobreturno');
  botonSobreturno.type = 'button';
  if (esAdmin) {
    navegacionFecha.append(botonBloquear, botonSobreturno);
  }

  controles.append(
    campo('Fecha', entradaFecha, 'agenda-fecha'),
    campo('Profesional', selectorProfesional, 'agenda-profesional'),
    campo('Prestación', selectorPrestacion, 'agenda-prestacion'),
    navegacionFecha,
  );

  const titulo = crear('h2', 'agenda__dia');
  const estadoPantalla = crear('p', 'agenda__estado');
  estadoPantalla.setAttribute('role', 'status');
  estadoPantalla.setAttribute('aria-live', 'polite');
  const resultado = crear('div', 'agenda__resultado');
  resultado.setAttribute('aria-live', 'polite');
  const lista = crear('ol', 'agenda__linea');
  lista.setAttribute('aria-label', 'Turnos y horarios libres del día');

  seccion.append(controles, titulo, resultado, estadoPantalla, lista);
  contenedor.replaceChildren(seccion);

  // --- Diálogo de alta ------------------------------------------------------
  const dialogo = crearDialogoAlta(
    fuente,
    estado,
    (turnoCreado, duplicado) => {
      resultado.replaceChildren(
        avisoResultado(
          duplicado
            ? `El turno de ${nombrePaciente(turnoCreado.paciente)} ya estaba creado: ` +
                'se reintentó la operación y no se duplicó.'
            : `${turnoCreado.sobreturno ? 'Sobreturno creado' : 'Turno creado'}: ${nombrePaciente(turnoCreado.paciente)}, ` +
                `${turnoCreado.prestacion.nombre}, ${horaDeIso(turnoCreado.fecha_hora_inicio)} h.`,
          'exito',
        ),
      );
      void cargarDia();
    },
    () => {
      // 409: el cupo ya no está libre — se vuelve a pedir la agenda a la fuente.
      void cargarDia();
    },
  );
  seccion.append(dialogo.elemento);

  // --- Diálogo «Gestionar turno» (cambio de estado, C-10 PATCH) --------------
  const dialogoBloqueo = crearDialogoBloqueo(fuente, (bloqueo) => {
    resultado.replaceChildren(
      avisoResultado(
        `Horario bloqueado: ${bloqueo.hora_inicio}–${bloqueo.hora_fin} h` +
          `${bloqueo.motivo !== null ? ` (${bloqueo.motivo})` : ''}.`,
        'exito',
      ),
    );
    if (bloqueo.fecha !== estado.fecha) {
      cambiarFecha(bloqueo.fecha);
      resultado.replaceChildren(
        avisoResultado(
          `Horario bloqueado el ${etiquetaFecha(bloqueo.fecha)}: ${bloqueo.hora_inicio}–${bloqueo.hora_fin} h.`,
          'exito',
        ),
      );
    } else {
      void cargarDia();
    }
  });
  seccion.append(dialogoBloqueo.elemento);

  const acciones = crearDialogoAcciones(
    fuente,
    (mensaje, fechaAMostrar) => {
      if (fechaAMostrar !== undefined && fechaAMostrar !== estado.fecha) {
        cambiarFecha(fechaAMostrar);
      } else {
        void cargarDia();
      }
      resultado.replaceChildren(avisoResultado(mensaje, 'exito'));
    },
    (mensaje) => {
      resultado.replaceChildren(avisoResultado(mensaje, 'error'));
      void cargarDia();
    },
  );
  seccion.append(acciones.elemento);

  // --- Datos ----------------------------------------------------------------
  /** Error de carga: mensaje (401 lo maneja el cliente; 403 por rol) + «Reintentar». */
  function mostrarErrorCarga(error: unknown, reintentar: () => void): void {
    estadoPantalla.textContent = '';
    lista.replaceChildren();
    const aviso = avisoResultado(mensajeAgenda(error), 'error');
    if (!(error instanceof ErrorApi && error.status === 403)) {
      const boton = crear('button', 'btn btn--contorno', 'Reintentar');
      boton.type = 'button';
      boton.addEventListener('click', () => {
        resultado.replaceChildren();
        reintentar();
      });
      aviso.append(' ', boton);
    }
    resultado.replaceChildren(aviso);
  }

  function pintarLinea(): void {
    titulo.textContent = etiquetaFecha(estado.fecha);
    const prestacion = estado.prestaciones.find((p) => p.id === estado.prestacionId);

    // El servidor calcula los huecos del día completo: los que ya pasaron hoy no se ofrecen.
    const ahora = Date.now();
    const huecosVigentes = estado.huecos.filter((h) => instanteDeIso(h.fecha_hora_inicio) > ahora);

    const entradas: { inicio: number; nodo: HTMLElement }[] = [];
    for (const bloqueo of estado.bloqueos) {
      entradas.push({
        inicio: instanteDeIso(isoDesdeMinutos(bloqueo.fecha, minutosDeHora(bloqueo.hora_inicio))),
        nodo: filaBloqueo(bloqueo),
      });
    }
    for (const turno of estado.turnos) {
      entradas.push({
        inicio: instanteDeIso(turno.fecha_hora_inicio),
        nodo: filaTurno(turno, MODO_DEMO ? null : () => acciones.abrir(turno)),
      });
    }
    for (const hueco of huecosVigentes) {
      entradas.push({
        inicio: instanteDeIso(hueco.fecha_hora_inicio),
        nodo: filaHueco(hueco, prestacion, () => {
          if (prestacion !== undefined && estado.profesionalId !== null) {
            dialogo.abrir(hueco, prestacion, estado.profesionalId);
          }
        }),
      });
    }
    entradas.sort((a, b) => a.inicio - b.inicio);
    lista.replaceChildren(...entradas.map((entrada) => entrada.nodo));

    if (entradas.length === 0) {
      estadoPantalla.textContent = 'El profesional no atiende este día (sin turnos ni horarios).';
    } else if (huecosVigentes.length === 0) {
      estadoPantalla.textContent = 'No quedan horarios libres para esta prestación.';
    } else {
      estadoPantalla.textContent = `${huecosVigentes.length} horarios libres para ${prestacion?.nombre ?? 'la prestación'}.`;
    }
  }

  function pintarSemana(): void {
    const lunes = lunesDe(estado.fecha);
    titulo.textContent = `Semana del ${etiquetaFecha(lunes)} al ${etiquetaFecha(sumarDias(lunes, 6))}`;
    const dias: HTMLElement[] = [];
    let total = 0;
    for (let n = 0; n < 7; n += 1) {
      const dia = sumarDias(lunes, n);
      const delDia = estado.turnosSemana.filter((t) => t.fecha_hora_inicio.slice(0, 10) === dia);
      total += delDia.length;
      const bloque = crear('li', 'agenda__semana-dia');
      const cabecera = crear('button', 'agenda__semana-titulo', etiquetaFecha(dia));
      cabecera.type = 'button';
      cabecera.setAttribute('aria-label', `Ver el día ${etiquetaFecha(dia)}`);
      cabecera.addEventListener('click', () => {
        estado.vista = 'dia';
        cambiarFecha(dia);
      });
      const turnosDia = crear('ol', 'agenda__linea');
      if (delDia.length === 0) {
        turnosDia.append(crear('li', 'agenda__semana-vacio', 'Sin turnos'));
      }
      for (const turno of delDia) {
        turnosDia.append(filaTurno(turno, MODO_DEMO ? null : () => acciones.abrir(turno)));
      }
      bloque.append(cabecera, turnosDia);
      dias.push(bloque);
    }
    lista.replaceChildren(...dias);
    estadoPantalla.textContent =
      total === 0 ? 'No hay turnos esta semana.' : `${total} turnos esta semana.`;
  }

  function pintarBotonesVista(): void {
    botonVistaDia.setAttribute('aria-pressed', String(estado.vista === 'dia'));
    botonVistaSemana.setAttribute('aria-pressed', String(estado.vista === 'semana'));
    selectorPrestacion.disabled = estado.vista === 'semana' || estado.prestaciones.length === 0;
    botonAnterior.textContent = estado.vista === 'semana' ? '‹ Semana anterior' : '‹ Día anterior';
    botonSiguiente.textContent =
      estado.vista === 'semana' ? 'Semana siguiente ›' : 'Día siguiente ›';
  }

  async function cargarDia(): Promise<void> {
    if (estado.profesionalId === null || estado.prestacionId === null) {
      return;
    }
    pintarBotonesVista();
    estado.cargaActual += 1;
    const miCarga = estado.cargaActual;
    lista.setAttribute('aria-busy', 'true');
    estadoPantalla.textContent = 'Cargando agenda…';
    try {
      if (estado.vista === 'semana') {
        const semana = await fuente.obtenerTurnosSemana(
          lunesDe(estado.fecha),
          estado.profesionalId,
        );
        if (miCarga !== estado.cargaActual) {
          return;
        }
        estado.turnosSemana = semana;
        pintarSemana();
        return;
      }
      const bloqueosDelDia = esAdmin
        ? fuente.obtenerBloqueos(estado.fecha, estado.profesionalId).catch(() => [])
        : Promise.resolve<readonly Bloqueo[]>([]);
      const [turnos, huecos, bloqueos] = await Promise.all([
        fuente.obtenerTurnos(estado.fecha, estado.profesionalId),
        fuente.obtenerDisponibilidad(estado.fecha, estado.profesionalId, estado.prestacionId),
        bloqueosDelDia,
      ]);
      if (miCarga !== estado.cargaActual) {
        return;
      }
      estado.turnos = turnos;
      estado.huecos = huecos;
      estado.bloqueos = bloqueos;
      pintarLinea();
    } catch (error) {
      if (miCarga !== estado.cargaActual) {
        return;
      }
      estadoPantalla.textContent = '';
      mostrarErrorCarga(error, () => void cargarDia());
    } finally {
      if (miCarga === estado.cargaActual) {
        lista.removeAttribute('aria-busy');
      }
    }
  }

  function cambiarFecha(nueva: string): void {
    if (nueva === '') {
      return;
    }
    estado.fecha = nueva;
    entradaFecha.value = nueva;
    resultado.replaceChildren();
    void cargarDia();
  }

  entradaFecha.addEventListener('change', () => cambiarFecha(entradaFecha.value));
  const paso = (): number => (estado.vista === 'semana' ? 7 : 1);
  botonAnterior.addEventListener('click', () => cambiarFecha(sumarDias(estado.fecha, -paso())));
  botonSiguiente.addEventListener('click', () => cambiarFecha(sumarDias(estado.fecha, paso())));
  function cambiarVista(vista: 'dia' | 'semana'): void {
    if (estado.vista === vista) {
      return;
    }
    estado.vista = vista;
    resultado.replaceChildren();
    void cargarDia();
  }
  botonVistaDia.addEventListener('click', () => cambiarVista('dia'));
  botonVistaSemana.addEventListener('click', () => cambiarVista('semana'));
  botonBloquear.addEventListener('click', () => {
    const profesional = estado.profesionales.find((p) => p.id === estado.profesionalId);
    if (profesional !== undefined) {
      dialogoBloqueo.abrir(profesional, estado.fecha);
    }
  });
  botonSobreturno.addEventListener('click', () => {
    const prestacion = estado.prestaciones.find((p) => p.id === estado.prestacionId);
    if (prestacion !== undefined && estado.profesionalId !== null) {
      dialogo.abrirSobreturno(prestacion, estado.profesionalId);
    }
  });
  botonHoy.addEventListener('click', () => cambiarFecha(hoyEnConsultorio()));
  pintarBotonesVista();
  selectorProfesional.addEventListener('change', () => {
    estado.profesionalId = Number(selectorProfesional.value);
    void cargarDia();
  });
  selectorPrestacion.addEventListener('change', () => {
    estado.prestacionId = Number(selectorPrestacion.value);
    void cargarDia();
  });

  async function iniciar(): Promise<void> {
    estadoPantalla.textContent = 'Cargando agenda…';
    selectorProfesional.disabled = true;
    selectorPrestacion.disabled = true;
    try {
      const [profesionales, prestaciones] = await Promise.all([
        fuente.obtenerProfesionales(),
        fuente.obtenerPrestaciones(),
      ]);
      estado.profesionales = profesionales;
      estado.prestaciones = prestaciones;
      estado.profesionalId = profesionales[0]?.id ?? null;
      estado.prestacionId = prestaciones[0]?.id ?? null;
      selectorProfesional.replaceChildren(
        ...profesionales.map((p) => new Option(p.nombre, String(p.id))),
      );
      selectorPrestacion.replaceChildren(
        ...prestaciones.map((p) => new Option(`${p.nombre} (${p.duracion_min} min)`, String(p.id))),
      );
      if (profesionales.length === 0 || prestaciones.length === 0) {
        estadoPantalla.textContent =
          profesionales.length === 0
            ? 'No hay profesionales activos cargados en el sistema.'
            : 'No hay prestaciones activas cargadas en el sistema.';
        return;
      }
      selectorProfesional.disabled = false;
      selectorPrestacion.disabled = false;
      await cargarDia();
    } catch (error) {
      estadoPantalla.textContent = '';
      mostrarErrorCarga(error, () => void iniciar());
    }
  }

  void iniciar();
}

function avisoResultado(texto: string, tipo: 'exito' | 'error'): HTMLElement {
  const aviso = crear('p', `aviso aviso--${tipo}`, texto);
  aviso.setAttribute('role', tipo === 'error' ? 'alert' : 'status');
  return aviso;
}

function filaTurno(turno: TurnoLista, alGestionar: (() => void) | null): HTMLElement {
  const fila = crear('li', 'agenda__fila');
  fila.append(
    crear('span', 'agenda__hora', `${horaDeIso(turno.fecha_hora_inicio)}`),
    (() => {
      const tarjeta = crear('div', `agenda__turno agenda__turno--${turno.estado.toLowerCase()}`);
      tarjeta.append(
        crear('strong', 'agenda__turno-paciente', nombrePaciente(turno.paciente)),
        crear(
          'span',
          'agenda__turno-detalle',
          `${turno.prestacion.nombre} · ${horaDeIso(turno.fecha_hora_inicio)}–${horaDeIso(turno.fecha_hora_fin)}`,
        ),
        crear('span', 'agenda__etiqueta', ETIQUETA_ESTADO[turno.estado]),
      );
      if (turno.sobreturno) {
        tarjeta.append(
          crear('span', 'agenda__etiqueta agenda__etiqueta--sobreturno', 'Sobreturno'),
        );
      }
      if (turno.turno_original_id !== null && turno.turno_original_id !== undefined) {
        tarjeta.append(crear('span', 'agenda__etiqueta', 'Reprogramado'));
      }
      if (alGestionar !== null && DESTINOS_POR_ESTADO[turno.estado].length > 0) {
        const gestionar = crear(
          'button',
          'btn btn--contorno agenda__turno-gestionar',
          'Gestionar turno',
        );
        gestionar.type = 'button';
        gestionar.setAttribute(
          'aria-label',
          `Gestionar turno de ${nombrePaciente(turno.paciente)} a las ${horaDeIso(turno.fecha_hora_inicio)}`,
        );
        gestionar.addEventListener('click', alGestionar);
        tarjeta.append(gestionar);
      }
      return tarjeta;
    })(),
  );
  return fila;
}

function filaBloqueo(bloqueo: Bloqueo): HTMLElement {
  const fila = crear('li', 'agenda__fila');
  const tarjeta = crear('div', 'agenda__bloqueo');
  tarjeta.append(
    crear('strong', undefined, `Bloqueado ${bloqueo.hora_inicio}–${bloqueo.hora_fin}`),
    crear('span', 'agenda__turno-detalle', bloqueo.motivo ?? 'Sin motivo'),
  );
  fila.append(crear('span', 'agenda__hora', bloqueo.hora_inicio), tarjeta);
  return fila;
}

function filaHueco(
  hueco: HuecoDisponibilidad,
  prestacion: Prestacion | undefined,
  alElegir: () => void,
): HTMLElement {
  const fila = crear('li', 'agenda__fila');
  const horario = `${horaDeIso(hueco.fecha_hora_inicio)}–${horaDeIso(hueco.fecha_hora_fin)}`;
  const boton = crear('button', 'agenda__hueco');
  boton.type = 'button';
  boton.setAttribute(
    'aria-label',
    `Horario libre ${horario}${prestacion !== undefined ? `, ${prestacion.nombre}` : ''}. Dar turno`,
  );
  boton.append(
    crear('span', 'agenda__hueco-horario', horario),
    crear('span', 'agenda__hueco-accion', 'Libre · Dar turno'),
  );
  boton.addEventListener('click', alElegir);
  fila.append(crear('span', 'agenda__hora', horaDeIso(hueco.fecha_hora_inicio)), boton);
  return fila;
}

/** Campos del mini-formulario de alta de paciente (claves = `campos` de DATOS_INVALIDOS). */
type CampoPaciente = 'nombre' | 'apellido' | 'dni' | 'contacto' | 'email';

/** Texto de DNI para mostrar: el DNI es opcional en C-05. */
function textoDni(paciente: { dni: string }): string {
  return paciente.dni === '' ? 'sin DNI' : `DNI ${paciente.dni}`;
}

/** Datos precargados al abrir el alta desde una búsqueda sin resultados (mejor esfuerzo). */
function precargaDeBusqueda(texto: string): { nombre: string; apellido: string; dni: string } {
  const limpio = texto.trim();
  if (/^[\d.\s]+$/.test(limpio)) {
    return { nombre: '', apellido: '', dni: limpio.replace(/\D/g, '') };
  }
  if (limpio.includes(',')) {
    const [apellido = '', ...resto] = limpio.split(',');
    return { nombre: resto.join(' ').trim(), apellido: apellido.trim(), dni: '' };
  }
  const palabras = limpio.split(/\s+/).filter((palabra) => palabra !== '');
  if (palabras.length <= 1) {
    return { nombre: '', apellido: limpio, dni: '' };
  }
  const [nombre = '', ...apellido] = palabras;
  return { nombre, apellido: apellido.join(' '), dni: '' };
}

/** `campos` del 400 DATOS_INVALIDOS → claves conocidas del formulario. */
function camposInvalidos(fallo: ErrorApi): CampoPaciente[] {
  const bruto = fallo.extra.campos;
  const conocidos: readonly string[] = ['nombre', 'apellido', 'dni', 'contacto', 'email'];
  return Array.isArray(bruto)
    ? bruto.filter((c): c is CampoPaciente => typeof c === 'string' && conocidos.includes(c))
    : [];
}

/** Mini-formulario inline de alta de paciente (dentro del diálogo de turno). */
interface FormularioPaciente {
  readonly elemento: HTMLElement;
  abrir(precarga?: { nombre: string; apellido: string; dni: string }): void;
  cerrar(): void;
}

function crearFormularioPaciente(
  fuente: FuenteAgenda,
  alCrear: (paciente: PacienteResumen) => void,
): FormularioPaciente {
  // No es un <form>: ya vive dentro del formulario del diálogo (no se anidan).
  const raiz = crear('fieldset', 'agenda__nuevo');
  raiz.hidden = true;
  raiz.append(crear('legend', 'agenda__nuevo-titulo', 'Nuevo paciente'));

  const entrada = (tipo: string): HTMLInputElement => {
    const input = crear('input', 'campo__control');
    input.type = tipo;
    input.autocomplete = 'off';
    return input;
  };
  const nombre = entrada('text');
  const apellido = entrada('text');
  const dni = entrada('text');
  dni.inputMode = 'numeric';
  const telefono = entrada('tel');
  const email = entrada('email');
  const consentimiento = entrada('checkbox');

  const errores: Record<CampoPaciente, HTMLElement> = {
    nombre: crear('p', 'campo__error'),
    apellido: crear('p', 'campo__error'),
    dni: crear('p', 'campo__error'),
    contacto: crear('p', 'campo__error'),
    email: crear('p', 'campo__error'),
  };
  for (const aviso of Object.values(errores)) {
    aviso.hidden = true;
    aviso.setAttribute('role', 'alert');
  }
  const controlDe: Record<CampoPaciente, HTMLInputElement> = {
    nombre,
    apellido,
    dni,
    contacto: telefono,
    email,
  };

  const conError = (etiqueta: string, control: HTMLElement, id: string, aviso: HTMLElement) => {
    const contenedor = campo(etiqueta, control, id);
    contenedor.append(aviso);
    return contenedor;
  };

  const etiquetaConsent = crear('label', 'agenda__consentimiento');
  etiquetaConsent.append(
    consentimiento,
    ' El paciente dio su consentimiento para el tratamiento de sus datos (Ley 25.326).',
  );

  const mensaje = crear('p', 'aviso aviso--error');
  mensaje.setAttribute('role', 'alert');
  mensaje.hidden = true;
  const botonUsar = crear('button', 'btn btn--contorno', 'Usar ese paciente');
  botonUsar.type = 'button';
  botonUsar.hidden = true;

  const botonGuardar = crear('button', 'btn', 'Guardar paciente');
  botonGuardar.type = 'button';
  const botonCerrar = crear('button', 'btn btn--contorno', 'Cancelar');
  botonCerrar.type = 'button';
  const acciones = crear('div', 'agenda__acciones');
  acciones.append(botonGuardar, botonCerrar);

  raiz.append(
    conError('Nombre *', nombre, 'agenda-nuevo-nombre', errores.nombre),
    conError('Apellido *', apellido, 'agenda-nuevo-apellido', errores.apellido),
    conError('DNI (opcional, 7 u 8 dígitos)', dni, 'agenda-nuevo-dni', errores.dni),
    conError(
      'Teléfono (teléfono o email obligatorio)',
      telefono,
      'agenda-nuevo-telefono',
      errores.contacto,
    ),
    conError('Email', email, 'agenda-nuevo-email', errores.email),
    etiquetaConsent,
    mensaje,
    botonUsar,
    acciones,
  );

  let guardando = false;

  function limpiarErrores(): void {
    for (const clave of Object.keys(errores) as CampoPaciente[]) {
      errores[clave].hidden = true;
      errores[clave].textContent = '';
      controlDe[clave].removeAttribute('aria-invalid');
    }
    mensaje.hidden = true;
    mensaje.textContent = '';
    botonUsar.hidden = true;
  }

  function marcar(clave: CampoPaciente, texto: string): void {
    errores[clave].hidden = false;
    errores[clave].textContent = texto;
    controlDe[clave].setAttribute('aria-invalid', 'true');
  }

  function mostrarMensaje(texto: string): void {
    mensaje.hidden = false;
    mensaje.textContent = texto;
  }

  /** Validación de cara al usuario (el servidor revalida: C-05 es la autoridad). */
  function validar(): boolean {
    limpiarErrores();
    let valido = true;
    if (nombre.value.trim() === '') {
      marcar('nombre', 'Ingresá el nombre.');
      valido = false;
    }
    if (apellido.value.trim() === '') {
      marcar('apellido', 'Ingresá el apellido.');
      valido = false;
    }
    const digitos = dni.value.replace(/\D/g, '');
    if (digitos !== '' && (digitos.length < 7 || digitos.length > 8)) {
      marcar('dni', 'El DNI debe tener 7 u 8 dígitos.');
      valido = false;
    }
    if (telefono.value.trim() === '' && email.value.trim() === '') {
      marcar('contacto', 'Ingresá un teléfono o un email de contacto.');
      valido = false;
    }
    return valido;
  }

  function aplicarFallo(fallo: unknown): void {
    if (fallo instanceof ErrorApi && fallo.status === 400 && fallo.codigo === 'DATOS_INVALIDOS') {
      const textos: Record<CampoPaciente, string> = {
        nombre: 'Revisá el nombre.',
        apellido: 'Revisá el apellido.',
        dni: 'El DNI debe tener 7 u 8 dígitos.',
        contacto: 'Ingresá un teléfono o un email de contacto.',
        email: 'El email no tiene un formato válido.',
      };
      const campos = camposInvalidos(fallo);
      for (const clave of campos) {
        marcar(clave, textos[clave]);
      }
      if (campos.length === 0) {
        mostrarMensaje(mensajeAgenda(fallo));
      }
      return;
    }
    if (fallo instanceof ErrorApi && fallo.status === 409 && fallo.codigo === 'DNI_DUPLICADO') {
      marcar('dni', 'Ya existe un paciente con ese DNI.');
      const id = fallo.extra.paciente_id;
      if (fallo.extra.paciente_activo === true && typeof id === 'number') {
        mostrarMensaje('Ya existe un paciente con ese DNI.');
        botonUsar.hidden = false;
        botonUsar.onclick = () => {
          botonUsar.disabled = true;
          void (async () => {
            try {
              alCrear(await fuente.obtenerPaciente(id));
            } catch (falloLectura) {
              mostrarMensaje(mensajeAgenda(falloLectura));
            } finally {
              botonUsar.disabled = false;
            }
          })();
        };
      } else {
        mostrarMensaje(
          'Ya existe un paciente con ese DNI, pero está dado de baja. ' +
            'Un administrador debe reactivarlo.',
        );
      }
      return;
    }
    if (fallo instanceof ErrorApi && fallo.status === 403) {
      mostrarMensaje('Tu rol no tiene permiso para crear pacientes.');
      return;
    }
    if (fallo instanceof TypeError) {
      mostrarMensaje(
        'Se cortó la conexión. Volvé a guardar: el sistema reintenta con la misma clave y no duplica al paciente.',
      );
      return;
    }
    mostrarMensaje(mensajeAgenda(fallo));
  }

  async function guardar(): Promise<void> {
    if (guardando || !validar()) {
      return;
    }
    guardando = true;
    botonGuardar.disabled = true;
    botonGuardar.textContent = 'Guardando…';
    try {
      const digitos = dni.value.replace(/\D/g, '');
      const creado = await fuente.crearPaciente({
        nombre: nombre.value.trim(),
        apellido: apellido.value.trim(),
        ...(digitos !== '' ? { dni: digitos } : {}),
        ...(telefono.value.trim() !== '' ? { telefono: telefono.value.trim() } : {}),
        ...(email.value.trim() !== '' ? { email: email.value.trim() } : {}),
        consentimiento_datos: consentimiento.checked,
      });
      alCrear(creado);
    } catch (fallo) {
      aplicarFallo(fallo);
    } finally {
      guardando = false;
      botonGuardar.disabled = false;
      botonGuardar.textContent = 'Guardar paciente';
    }
  }

  botonGuardar.addEventListener('click', () => void guardar());
  botonCerrar.addEventListener('click', () => cerrar());
  raiz.addEventListener('keydown', (evento) => {
    if (evento.key === 'Enter' && evento.target instanceof HTMLInputElement) {
      evento.preventDefault(); // no enviar el formulario del turno
      if (evento.target.type !== 'checkbox') {
        void guardar();
      }
    }
  });

  function cerrar(): void {
    raiz.hidden = true;
    limpiarErrores();
  }

  return {
    elemento: raiz,
    abrir(precarga) {
      limpiarErrores();
      nombre.value = precarga?.nombre ?? '';
      apellido.value = precarga?.apellido ?? '';
      dni.value = precarga?.dni ?? '';
      telefono.value = '';
      email.value = '';
      consentimiento.checked = false;
      raiz.hidden = false;
      (nombre.value === '' ? nombre : apellido.value === '' ? apellido : telefono).focus();
    },
    cerrar,
  };
}

/** Control del diálogo de alta (abrir con un hueco elegido). */
interface DialogoAlta {
  readonly elemento: HTMLDialogElement;
  abrir(hueco: HuecoDisponibilidad, prestacion: Prestacion, profesionalId: number): void;
  /** Sobreturno (solo ADMIN): horario libre elegido a mano, fuera de horario o sobre un bloqueo. */
  abrirSobreturno(prestacion: Prestacion, profesionalId: number): void;
}

function crearDialogoAlta(
  fuente: FuenteAgenda,
  estado: EstadoAgenda,
  alCrear: (turno: TurnoLista, duplicado: boolean) => void,
  alConflicto: () => void,
): DialogoAlta {
  const dialogo = crear('dialog', 'agenda__dialogo');
  dialogo.setAttribute('aria-labelledby', 'agenda-dialogo-titulo');

  const formulario = crear('form', 'formulario');
  formulario.noValidate = true;
  const titulo = crear('h2', 'panel__titulo', 'Dar turno');
  titulo.id = 'agenda-dialogo-titulo';
  const resumen = crear('p', 'panel__subtitulo');

  const buscador = crear('input', 'campo__control');
  buscador.type = 'search';
  buscador.autocomplete = 'off';
  buscador.placeholder = 'Nombre, apellido o DNI';
  const resultados = crear('ul', 'agenda__pacientes');
  resultados.setAttribute('aria-label', 'Pacientes encontrados');
  const botonNuevo = crear('button', 'btn btn--contorno', '+ Añadir paciente nuevo');
  botonNuevo.type = 'button';
  botonNuevo.setAttribute('aria-expanded', 'false');
  const nuevo = crearFormularioPaciente(fuente, (creado) => {
    elegirPaciente(creado);
    nuevo.cerrar();
    botonNuevo.setAttribute('aria-expanded', 'false');
    resultados.replaceChildren();
  });
  const seleccionado = crear('p', 'agenda__seleccion');
  seleccionado.setAttribute('aria-live', 'polite');

  const horaSobreturno = crear('input', 'campo__control');
  horaSobreturno.type = 'time';
  const campoHora = campo('Hora del sobreturno', horaSobreturno, 'agenda-sobreturno-hora');
  campoHora.hidden = true;

  const error = crear('p', 'aviso aviso--error');
  error.setAttribute('role', 'alert');
  error.hidden = true;

  const botonConfirmar = crear('button', 'btn', 'Confirmar turno');
  botonConfirmar.type = 'submit';
  botonConfirmar.disabled = true;
  const botonCancelar = crear('button', 'btn btn--contorno', 'Cancelar');
  botonCancelar.type = 'button';
  const acciones = crear('div', 'agenda__acciones');
  acciones.append(botonConfirmar, botonCancelar);

  formulario.append(
    titulo,
    resumen,
    campo('Buscar paciente', buscador, 'agenda-paciente-buscar'),
    campoHora,
    resultados,
    botonNuevo,
    nuevo.elemento,
    seleccionado,
    error,
    acciones,
  );
  dialogo.append(formulario);

  let hueco: HuecoDisponibilidad | null = null;
  let prestacion: Prestacion | null = null;
  let profesionalId = 0;
  let paciente: PacienteResumen | null = null;
  let esSobreturno = false;
  let enviando = false;
  let busquedaActual = 0;
  let temporizador: ReturnType<typeof setTimeout> | undefined;

  function actualizarBoton(): void {
    botonConfirmar.disabled = paciente === null || enviando;
  }

  function mostrarError(texto: string | null): void {
    error.hidden = texto === null;
    error.textContent = texto ?? '';
  }

  function elegirPaciente(elegido: PacienteResumen): void {
    paciente = elegido;
    seleccionado.textContent = `Paciente elegido: ${nombrePaciente(elegido)} (${textoDni(elegido)})`;
    mostrarError(null);
    actualizarBoton();
  }

  function mensajeBusqueda(texto: string): void {
    resultados.replaceChildren(crear('li', 'agenda__pacientes-vacio', texto));
  }

  function abrirNuevo(precarga?: { nombre: string; apellido: string; dni: string }): void {
    nuevo.abrir(precarga);
    botonNuevo.setAttribute('aria-expanded', 'true');
  }

  function sinCoincidencias(texto: string): HTMLElement {
    const item = crear('li', 'agenda__pacientes-vacio', 'Sin coincidencias. ');
    const boton = crear('button', 'btn btn--contorno', 'Crear paciente nuevo');
    boton.type = 'button';
    boton.addEventListener('click', () => abrirNuevo(precargaDeBusqueda(texto)));
    item.append(boton);
    return item;
  }

  botonNuevo.addEventListener('click', () => abrirNuevo());

  async function buscar(): Promise<void> {
    busquedaActual += 1;
    const mia = busquedaActual;
    const texto = buscador.value.trim();
    if (texto.length < MIN_CARACTERES_BUSQUEDA) {
      mensajeBusqueda(`Escribí al menos ${MIN_CARACTERES_BUSQUEDA} letras o el DNI para buscar.`);
      return;
    }
    mensajeBusqueda('Buscando…');
    resultados.setAttribute('aria-busy', 'true');
    try {
      const encontrados = await fuente.buscarPacientes(texto);
      if (mia !== busquedaActual) {
        return;
      }
      resultados.replaceChildren(
        ...(encontrados.length === 0
          ? [sinCoincidencias(texto)]
          : encontrados.map((p) => {
              const item = crear('li');
              const boton = crear(
                'button',
                'agenda__paciente',
                `${nombrePaciente(p)} · ${textoDni(p)}`,
              );
              boton.type = 'button';
              boton.addEventListener('click', () => elegirPaciente(p));
              item.append(boton);
              return item;
            })),
      );
    } catch (errorBusqueda) {
      if (mia === busquedaActual) {
        resultados.replaceChildren();
        mostrarError(mensajeAgenda(errorBusqueda));
      }
    } finally {
      if (mia === busquedaActual) {
        resultados.removeAttribute('aria-busy');
      }
    }
  }

  buscador.addEventListener('input', () => {
    clearTimeout(temporizador);
    busquedaActual += 1; // invalida cualquier respuesta en vuelo del texto anterior
    temporizador = setTimeout(() => void buscar(), RETARDO_BUSQUEDA_MS);
  });

  botonCancelar.addEventListener('click', () => dialogo.close());

  formulario.addEventListener('submit', (evento) => {
    evento.preventDefault();
    if (enviando || paciente === null || prestacion === null || (!esSobreturno && hueco === null)) {
      return;
    }
    if (esSobreturno && horaSobreturno.value === '') {
      mostrarError('Elegí la hora del sobreturno.');
      return;
    }
    enviando = true;
    actualizarBoton();
    botonConfirmar.textContent = 'Guardando…';
    mostrarError(null);
    const elegido = paciente;
    void (async () => {
      try {
        const turno = await fuente.crearTurno({
          paciente_id: elegido.id,
          profesional_id: profesionalId,
          prestacion_id: prestacion?.id ?? 0,
          fecha_hora_inicio: esSobreturno
            ? isoDesdeMinutos(estado.fecha, minutosDeHora(horaSobreturno.value))
            : (hueco?.fecha_hora_inicio ?? ''),
          ...(esSobreturno ? { sobreturno: true } : {}),
        });
        dialogo.close();
        alCrear(turno, turno.duplicado === true);
      } catch (fallo) {
        mostrarError(textoDeFallo(fallo, esSobreturno));
        if (fallo instanceof ErrorApi && fallo.status === 409) {
          deshabilitarTrasConflicto();
          alConflicto();
        }
      } finally {
        enviando = false;
        botonConfirmar.textContent = 'Confirmar turno';
        actualizarBoton();
      }
    })();
  });

  function reiniciar(): void {
    paciente = null;
    buscador.value = '';
    seleccionado.textContent = '';
    nuevo.cerrar();
    botonNuevo.setAttribute('aria-expanded', 'false');
    mostrarError(null);
    actualizarBoton();
    clearTimeout(temporizador);
    void buscar();
  }

  /** Tras un 409 el alta no puede reintentarse sobre el mismo hueco: se deshabilita. */
  function deshabilitarTrasConflicto(): void {
    paciente = null;
    seleccionado.textContent = '';
    actualizarBoton();
  }

  return {
    elemento: dialogo,
    abrirSobreturno(prestacionElegida, profesional) {
      esSobreturno = true;
      hueco = null;
      prestacion = prestacionElegida;
      profesionalId = profesional;
      campoHora.hidden = false;
      horaSobreturno.value = '';
      titulo.textContent = 'Dar sobreturno';
      reiniciar();
      resumen.textContent =
        `${etiquetaFecha(estado.fecha)} · ${prestacionElegida.nombre} ` +
        `(${prestacionElegida.duracion_min} min). El sobreturno puede quedar fuera del horario de ` +
        'atención o sobre un bloqueo, pero nunca encima de otro turno. Hora de Buenos Aires.';
      dialogo.showModal();
      buscador.focus();
    },
    abrir(huecoElegido, prestacionElegida, profesional) {
      esSobreturno = false;
      campoHora.hidden = true;
      titulo.textContent = 'Dar turno';
      hueco = huecoElegido;
      prestacion = prestacionElegida;
      profesionalId = profesional;
      reiniciar();
      resumen.textContent =
        `${etiquetaFecha(estado.fecha)}, ${horaDeIso(huecoElegido.fecha_hora_inicio)}–` +
        `${horaDeIso(huecoElegido.fecha_hora_fin)} · ${prestacionElegida.nombre} ` +
        `(${prestacionElegida.duracion_min} min) · hora de Buenos Aires`;
      dialogo.showModal();
      buscador.focus();
    },
  };
}

function textoDeFallo(fallo: unknown, sobreturno: boolean): string {
  if (fallo instanceof ErrorApi && fallo.codigo === 'TURNO_SOLAPADO') {
    const conflicto = conflictoDeError(fallo);
    const detalle = conflicto === null ? '' : describirConflicto(conflicto);
    return (
      'Ese horario ya fue ocupado' +
      (detalle === '' ? '.' : ` por otro turno: ${detalle}.`) +
      ' Elegí otro horario libre.'
    );
  }
  if (fallo instanceof ErrorApi && fallo.status === 403) {
    return sobreturno
      ? 'Solo el administrador puede dar sobreturnos.'
      : 'Tu rol no tiene permiso para dar turnos.';
  }
  if (fallo instanceof ErrorApi && fallo.status === 404) {
    return 'El paciente, la prestación o el profesional ya no existe. Actualizá la agenda e intentá de nuevo.';
  }
  if (fallo instanceof TypeError) {
    return 'Se cortó la conexión. Volvé a confirmar: el sistema reintenta con la misma clave y no duplica el turno.';
  }
  return mensajeDeError(fallo);
}
