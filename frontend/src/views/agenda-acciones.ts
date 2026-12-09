/**
 * Diálogo «Gestionar turno» de la agenda: confirmar, marcar asistió/ausente,
 * cancelar (con confirmación explícita) y reprogramar un turno existente
 * (C-11 sobre `PATCH /api/turnos/{id}/estado` y `POST /api/turnos/{id}/reprogramar`
 * de C-10). La vista no decide si un horario está libre: lo informa el servidor.
 */
import { ErrorApi, mensajeDeError } from '../api-client/errores';
import type { FuenteAgenda } from '../services/agenda';
import { conflictoDeError } from '../shared/adaptadores-agenda';
import {
  DESTINOS_POR_ESTADO,
  cambiarEstadoTurno,
  type EstadoDestino,
} from '../services/turnos-estado';
import { etiquetaFecha, hoyEnConsultorio, horaDeIso, instanteDeIso } from '../shared/fechas';
import type { ConflictoTurno, HuecoDisponibilidad, TurnoLista } from '../shared/tipos-agenda';

const ETIQUETA_ACCION: Readonly<Record<EstadoDestino, string>> = {
  CONFIRMADO: 'Confirmar',
  ATENDIDO: 'Asistió',
  AUSENTE: 'Ausente',
  CANCELADO: 'Cancelar turno',
};

const MENSAJE_EXITO: Readonly<Record<EstadoDestino, string>> = {
  CONFIRMADO: 'Turno confirmado',
  ATENDIDO: 'Turno marcado como atendido',
  AUSENTE: 'Turno marcado como ausente',
  CANCELADO: 'Turno cancelado: el horario volvió a quedar libre',
};

/** Texto del turno en conflicto del 409 `TURNO_SOLAPADO` («09:00–09:30 h · Paciente · Prestación»). */
export function describirConflicto(conflicto: ConflictoTurno): string {
  const partes: string[] = [];
  if (conflicto.fecha_hora_inicio !== null) {
    const fin = conflicto.fecha_hora_fin !== null ? `–${horaDeIso(conflicto.fecha_hora_fin)}` : '';
    partes.push(`${horaDeIso(conflicto.fecha_hora_inicio)}${fin} h`);
  }
  if (conflicto.paciente !== null) {
    partes.push(conflicto.paciente);
  }
  if (conflicto.prestacion !== null) {
    partes.push(conflicto.prestacion);
  }
  return partes.join(' · ');
}

/** Mensaje de los 409/404/403 de la reprogramación (decide el servidor, no la vista). */
function mensajeReprogramacion(error: unknown): string {
  if (error instanceof ErrorApi) {
    switch (error.codigo) {
      case 'TURNO_SOLAPADO': {
        const conflicto = conflictoDeError(error);
        const detalle = conflicto === null ? '' : describirConflicto(conflicto);
        return (
          'Ese horario ya fue ocupado' +
          (detalle === '' ? '.' : ` por otro turno: ${detalle}.`) +
          ' Elegí otro horario libre.'
        );
      }
      case 'FUERA_DE_HORARIO':
        return 'Ese horario está fuera del horario de atención del profesional.';
      case 'TURNO_EN_BLOQUEO':
        return 'Ese horario cae dentro de un bloqueo de agenda.';
      case 'TURNO_NO_REPROGRAMABLE':
        return 'Este turno ya no se puede reprogramar (cambió de estado). Se actualizó la agenda.';
      default:
        break;
    }
    if (error.status === 403) {
      return 'Tu rol no tiene permiso para reprogramar turnos.';
    }
    if (error.status === 404) {
      return 'El turno, el profesional o la prestación ya no existe. Se actualizó la agenda.';
    }
  }
  if (error instanceof TypeError) {
    return 'Se cortó la conexión. Volvé a confirmar: el sistema reintenta con la misma clave y no duplica el turno.';
  }
  return mensajeDeError(error);
}

export interface DialogoAcciones {
  readonly elemento: HTMLDialogElement;
  abrir(turno: TurnoLista): void;
}

function mensajeAccion(error: unknown): string {
  if (error instanceof ErrorApi) {
    if (error.status === 409) {
      return 'El turno cambió mientras tanto y esa acción ya no corresponde. Se actualizó la agenda.';
    }
    if (error.status === 404) {
      return 'El turno ya no existe. Se actualizó la agenda.';
    }
    if (error.status === 403) {
      return 'Tu rol no tiene permiso para cambiar el estado del turno.';
    }
  }
  return mensajeDeError(error);
}

export function crearDialogoAcciones(
  fuente: FuenteAgenda,
  alCambiar: (mensaje: string, fechaAMostrar?: string) => void,
  alFallar: (mensaje: string) => void,
): DialogoAcciones {
  const dialogo = document.createElement('dialog');
  dialogo.className = 'agenda__dialogo';
  dialogo.setAttribute('aria-labelledby', 'agenda-acciones-titulo');

  const titulo = document.createElement('h2');
  titulo.className = 'panel__titulo';
  titulo.id = 'agenda-acciones-titulo';
  titulo.textContent = 'Gestionar turno';

  const resumen = document.createElement('p');
  resumen.className = 'panel__subtitulo';

  const botones = document.createElement('div');
  botones.className = 'agenda__acciones agenda__acciones--estado';

  const confirmacion = document.createElement('div');
  confirmacion.className = 'agenda__confirmar-cancelacion';
  confirmacion.hidden = true;

  const error = document.createElement('p');
  error.className = 'aviso aviso--error';
  error.setAttribute('role', 'alert');
  error.hidden = true;

  const cerrar = document.createElement('button');
  cerrar.type = 'button';
  cerrar.className = 'btn btn--contorno';
  cerrar.textContent = 'Cerrar';
  cerrar.addEventListener('click', () => dialogo.close());

  const reprogramacion = document.createElement('div');
  reprogramacion.className = 'agenda__reprogramar';
  reprogramacion.hidden = true;

  dialogo.append(titulo, resumen, botones, confirmacion, reprogramacion, error, cerrar);

  let enviando = false;

  function boton(texto: string, clase: string, alHacerClic: () => void): HTMLButtonElement {
    const nuevo = document.createElement('button');
    nuevo.type = 'button';
    nuevo.className = clase;
    nuevo.textContent = texto;
    nuevo.addEventListener('click', alHacerClic);
    return nuevo;
  }

  function bloquear(bloqueado: boolean): void {
    enviando = bloqueado;
    for (const control of dialogo.querySelectorAll('button')) {
      control.disabled = bloqueado;
    }
  }

  async function aplicar(turno: TurnoLista, destino: EstadoDestino): Promise<void> {
    if (enviando) {
      return;
    }
    bloquear(true);
    error.hidden = true;
    try {
      await cambiarEstadoTurno(turno.id, destino);
      dialogo.close();
      alCambiar(
        `${MENSAJE_EXITO[destino]} (${turno.paciente.apellido}, ${turno.paciente.nombre} · ` +
          `${horaDeIso(turno.fecha_hora_inicio)} h).`,
      );
    } catch (fallo) {
      const texto = mensajeAccion(fallo);
      if (fallo instanceof ErrorApi && (fallo.status === 409 || fallo.status === 404)) {
        dialogo.close();
        alFallar(texto);
      } else {
        error.textContent = texto;
        error.hidden = false;
      }
    } finally {
      bloquear(false);
    }
  }

  function pedirConfirmacionCancelar(turno: TurnoLista): void {
    confirmacion.replaceChildren();
    const pregunta = document.createElement('p');
    pregunta.textContent = '¿Seguro que querés cancelar este turno? No se puede deshacer.';
    const si = boton('Sí, cancelar turno', 'btn btn--peligro-agenda', () => {
      void aplicar(turno, 'CANCELADO');
    });
    const no = boton('No', 'btn btn--contorno', () => {
      confirmacion.hidden = true;
      botones.hidden = false;
    });
    const fila = document.createElement('div');
    fila.className = 'agenda__acciones';
    fila.append(si, no);
    confirmacion.append(pregunta, fila);
    botones.hidden = true;
    confirmacion.hidden = false;
  }

  function abrirReprogramacion(turno: TurnoLista): void {
    const aviso = document.createElement('p');
    aviso.className = 'aviso aviso--info';
    aviso.textContent =
      'Reprogramar cancela el turno original y crea uno nuevo vinculado a él. ' +
      `Mismo paciente y prestación (${turno.prestacion.nombre}, ${String(turno.prestacion.duracion_min)} min).`;

    const etiqueta = document.createElement('label');
    etiqueta.className = 'campo__etiqueta';
    etiqueta.htmlFor = 'agenda-reprogramar-fecha';
    etiqueta.textContent = 'Nueva fecha';
    const fecha = document.createElement('input');
    fecha.type = 'date';
    fecha.id = 'agenda-reprogramar-fecha';
    fecha.className = 'campo__control';
    fecha.min = hoyEnConsultorio();
    fecha.value = turno.fecha_hora_inicio.slice(0, 10);

    const estadoHuecos = document.createElement('p');
    estadoHuecos.className = 'panel__subtitulo';
    estadoHuecos.setAttribute('role', 'status');
    const huecos = document.createElement('div');
    huecos.className = 'agenda__huecos-reprogramar';

    const confirmar = boton('Confirmar reprogramación', 'btn', () => {
      void reprogramar();
    });
    confirmar.disabled = true;
    const volver = boton('Volver', 'btn btn--contorno', () => {
      reprogramacion.hidden = true;
      reprogramacion.replaceChildren();
      error.hidden = true;
      botones.hidden = false;
    });
    const fila = document.createElement('div');
    fila.className = 'agenda__acciones';
    fila.append(confirmar, volver);
    reprogramacion.replaceChildren(aviso, etiqueta, fecha, estadoHuecos, huecos, fila);

    let elegido: HuecoDisponibilidad | null = null;
    let cargaHuecos = 0;

    async function cargarHuecos(): Promise<void> {
      cargaHuecos += 1;
      const mia = cargaHuecos;
      elegido = null;
      confirmar.disabled = true;
      huecos.replaceChildren();
      error.hidden = true;
      if (fecha.value === '') {
        estadoHuecos.textContent = 'Elegí una fecha.';
        return;
      }
      estadoHuecos.textContent = 'Buscando horarios libres…';
      try {
        const todos = await fuente.obtenerDisponibilidad(
          fecha.value,
          turno.profesional_id,
          turno.prestacion.id,
        );
        if (mia !== cargaHuecos) {
          return;
        }
        const ahora = Date.now();
        const libres = todos.filter((h) => instanteDeIso(h.fecha_hora_inicio) > ahora);
        estadoHuecos.textContent =
          libres.length === 0
            ? `No hay horarios libres el ${etiquetaFecha(fecha.value)}.`
            : `Horarios libres el ${etiquetaFecha(fecha.value)}: elegí uno.`;
        huecos.replaceChildren(
          ...libres.map((hueco) => {
            const opcion = boton(
              `${horaDeIso(hueco.fecha_hora_inicio)}–${horaDeIso(hueco.fecha_hora_fin)}`,
              'btn btn--contorno agenda__hueco-opcion',
              () => {
                elegido = hueco;
                confirmar.disabled = false;
                for (const otra of huecos.querySelectorAll('button')) {
                  otra.setAttribute('aria-pressed', String(otra === opcion));
                }
              },
            );
            opcion.setAttribute('aria-pressed', 'false');
            return opcion;
          }),
        );
      } catch (fallo) {
        if (mia === cargaHuecos) {
          estadoHuecos.textContent = '';
          error.textContent = mensajeDeError(fallo);
          error.hidden = false;
        }
      }
    }

    async function reprogramar(): Promise<void> {
      if (enviando || elegido === null) {
        return;
      }
      const hueco = elegido;
      bloquear(true);
      error.hidden = true;
      try {
        const nuevo = await fuente.reprogramarTurno(turno.id, {
          fecha_hora_inicio: hueco.fecha_hora_inicio,
        });
        dialogo.close();
        const donde = `${etiquetaFecha(nuevo.fecha_hora_inicio.slice(0, 10))}, ${horaDeIso(nuevo.fecha_hora_inicio)} h`;
        alCambiar(
          nuevo.duplicado === true
            ? `El turno ya estaba reprogramado para ${donde}: no se duplicó.`
            : `Turno reprogramado para ${donde}. El original quedó cancelado y el nuevo está vinculado a él.`,
          nuevo.fecha_hora_inicio.slice(0, 10),
        );
      } catch (fallo) {
        const texto = mensajeReprogramacion(fallo);
        if (
          fallo instanceof ErrorApi &&
          (fallo.codigo === 'TURNO_NO_REPROGRAMABLE' || fallo.status === 404)
        ) {
          dialogo.close();
          alFallar(texto);
        } else {
          error.textContent = texto;
          error.hidden = false;
          if (fallo instanceof ErrorApi && fallo.status === 409) {
            void cargarHuecos();
          }
        }
      } finally {
        bloquear(false);
        confirmar.disabled = elegido === null;
      }
    }

    fecha.addEventListener('change', () => void cargarHuecos());
    botones.hidden = true;
    reprogramacion.hidden = false;
    void cargarHuecos();
  }

  return {
    elemento: dialogo,
    abrir(turno: TurnoLista): void {
      reprogramacion.hidden = true;
      reprogramacion.replaceChildren();
      resumen.textContent =
        `${turno.paciente.apellido}, ${turno.paciente.nombre} · ${turno.prestacion.nombre} · ` +
        `${horaDeIso(turno.fecha_hora_inicio)}–${horaDeIso(turno.fecha_hora_fin)}`;
      error.hidden = true;
      confirmacion.hidden = true;
      botones.hidden = false;
      const reprogramable = turno.estado === 'RESERVADO' || turno.estado === 'CONFIRMADO';
      botones.replaceChildren(
        ...(reprogramable
          ? [boton('Reprogramar', 'btn btn--contorno', () => abrirReprogramacion(turno))]
          : []),
        ...DESTINOS_POR_ESTADO[turno.estado].map((destino) =>
          destino === 'CANCELADO'
            ? boton(ETIQUETA_ACCION[destino], 'btn btn--peligro-agenda', () =>
                pedirConfirmacionCancelar(turno),
              )
            : boton(ETIQUETA_ACCION[destino], 'btn', () => {
                void aplicar(turno, destino);
              }),
        ),
      );
      bloquear(false);
      dialogo.showModal();
    },
  };
}
