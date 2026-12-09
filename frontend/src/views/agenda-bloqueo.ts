/**
 * Diálogo «Bloquear horario» de la agenda (US-003, SOLO ADMIN): crea un
 * bloqueo de un profesional en una fecha y rango horario
 * (`POST /api/bloqueos`, C-10). La vista oculta el control al asistente, pero
 * quien decide es el servidor (403 `ACCESO_DENEGADO`).
 */
import { ErrorApi, mensajeDeError } from '../api-client/errores';
import type { FuenteAgenda } from '../services/agenda';
import { campo, crear, crearBoton } from '../shared/dom';
import { etiquetaFecha } from '../shared/fechas';
import type { Bloqueo, Profesional } from '../shared/tipos-agenda';

export interface DialogoBloqueo {
  readonly elemento: HTMLDialogElement;
  abrir(profesional: Profesional, fecha: string): void;
}

type CampoBloqueo = 'fecha' | 'hora_inicio' | 'hora_fin' | 'motivo';

const TEXTO_CAMPO: Readonly<Record<CampoBloqueo, string>> = {
  fecha: 'Revisá la fecha.',
  hora_inicio: 'Revisá la hora de inicio.',
  hora_fin: 'La hora de fin debe ser posterior a la de inicio.',
  motivo: 'Revisá el motivo.',
};

function mensajeBloqueo(fallo: unknown): string {
  if (fallo instanceof ErrorApi) {
    if (fallo.status === 403) {
      return 'Solo el administrador puede bloquear horarios de la agenda.';
    }
    if (fallo.status === 404) {
      return 'El profesional ya no existe. Actualizá la agenda e intentá de nuevo.';
    }
  }
  return mensajeDeError(fallo);
}

/** `campos` del 400 `DATOS_INVALIDOS` → claves conocidas del formulario. */
function camposInvalidos(fallo: ErrorApi): CampoBloqueo[] {
  const bruto = fallo.extra.campos;
  return Array.isArray(bruto)
    ? bruto.filter((c): c is CampoBloqueo => typeof c === 'string' && Object.hasOwn(TEXTO_CAMPO, c))
    : [];
}

export function crearDialogoBloqueo(
  fuente: FuenteAgenda,
  alCrear: (bloqueo: Bloqueo) => void,
): DialogoBloqueo {
  const dialogo = crear('dialog', 'agenda__dialogo');
  dialogo.setAttribute('aria-labelledby', 'agenda-bloqueo-titulo');
  const formulario = crear('form', 'formulario');
  formulario.noValidate = true;
  const titulo = crear('h2', 'panel__titulo', 'Bloquear horario');
  titulo.id = 'agenda-bloqueo-titulo';
  const resumen = crear('p', 'panel__subtitulo');

  const fecha = crear('input', 'campo__control');
  fecha.type = 'date';
  const inicio = crear('input', 'campo__control');
  inicio.type = 'time';
  const fin = crear('input', 'campo__control');
  fin.type = 'time';
  const motivo = crear('input', 'campo__control');
  motivo.type = 'text';
  motivo.maxLength = 200;
  motivo.placeholder = 'Ej.: capacitación, feriado, trámite';
  motivo.autocomplete = 'off';

  const controlDe: Record<CampoBloqueo, HTMLInputElement> = {
    fecha,
    hora_inicio: inicio,
    hora_fin: fin,
    motivo,
  };
  const errores: Record<CampoBloqueo, HTMLElement> = {
    fecha: crear('p', 'campo__error'),
    hora_inicio: crear('p', 'campo__error'),
    hora_fin: crear('p', 'campo__error'),
    motivo: crear('p', 'campo__error'),
  };
  const conError = (etiqueta: string, clave: CampoBloqueo, id: string): HTMLElement => {
    errores[clave].hidden = true;
    errores[clave].setAttribute('role', 'alert');
    const contenedor = campo(etiqueta, controlDe[clave], id);
    contenedor.append(errores[clave]);
    return contenedor;
  };

  const error = crear('p', 'aviso aviso--error');
  error.setAttribute('role', 'alert');
  error.hidden = true;

  const guardar = crear('button', 'btn', 'Bloquear horario');
  guardar.type = 'submit';
  const cancelar = crearBoton('btn btn--contorno', 'Cancelar');
  const acciones = crear('div', 'agenda__acciones');
  acciones.append(guardar, cancelar);

  formulario.append(
    titulo,
    resumen,
    conError('Fecha', 'fecha', 'agenda-bloqueo-fecha'),
    conError('Desde', 'hora_inicio', 'agenda-bloqueo-inicio'),
    conError('Hasta', 'hora_fin', 'agenda-bloqueo-fin'),
    conError('Motivo', 'motivo', 'agenda-bloqueo-motivo'),
    error,
    acciones,
  );
  dialogo.append(formulario);

  let profesionalId = 0;
  let enviando = false;

  function limpiar(): void {
    error.hidden = true;
    for (const clave of Object.keys(errores) as CampoBloqueo[]) {
      errores[clave].hidden = true;
      errores[clave].textContent = '';
      controlDe[clave].removeAttribute('aria-invalid');
    }
  }

  function marcar(clave: CampoBloqueo, texto: string): void {
    errores[clave].hidden = false;
    errores[clave].textContent = texto;
    controlDe[clave].setAttribute('aria-invalid', 'true');
  }

  /** Validación de formato para el usuario; el servidor revalida el rango (400). */
  function validar(): boolean {
    limpiar();
    let valido = true;
    if (fecha.value === '') {
      marcar('fecha', 'Elegí la fecha.');
      valido = false;
    }
    if (inicio.value === '') {
      marcar('hora_inicio', 'Elegí la hora de inicio.');
      valido = false;
    }
    if (fin.value === '') {
      marcar('hora_fin', 'Elegí la hora de fin.');
      valido = false;
    } else if (inicio.value !== '' && fin.value <= inicio.value) {
      marcar('hora_fin', TEXTO_CAMPO.hora_fin);
      valido = false;
    }
    if (motivo.value.trim() === '') {
      marcar('motivo', 'Indicá el motivo del bloqueo.');
      valido = false;
    }
    return valido;
  }

  cancelar.addEventListener('click', () => dialogo.close());

  formulario.addEventListener('submit', (evento) => {
    evento.preventDefault();
    if (enviando || !validar()) {
      return;
    }
    enviando = true;
    guardar.disabled = true;
    guardar.textContent = 'Guardando…';
    void (async () => {
      try {
        const creado = await fuente.crearBloqueo({
          profesional_id: profesionalId,
          fecha: fecha.value,
          hora_inicio: inicio.value,
          hora_fin: fin.value,
          motivo: motivo.value.trim(),
        });
        dialogo.close();
        alCrear(creado);
      } catch (fallo) {
        if (fallo instanceof ErrorApi && fallo.status === 400) {
          const campos = camposInvalidos(fallo);
          for (const clave of campos) {
            marcar(clave, TEXTO_CAMPO[clave]);
          }
          if (campos.length === 0) {
            error.textContent = mensajeBloqueo(fallo);
            error.hidden = false;
          }
        } else {
          error.textContent = mensajeBloqueo(fallo);
          error.hidden = false;
        }
      } finally {
        enviando = false;
        guardar.disabled = false;
        guardar.textContent = 'Bloquear horario';
      }
    })();
  });

  return {
    elemento: dialogo,
    abrir(profesional, fechaInicial) {
      profesionalId = profesional.id;
      resumen.textContent =
        `${profesional.nombre} · ${etiquetaFecha(fechaInicial)}. ` +
        'El bloqueo quita esas horas de los horarios libres; no cancela turnos ya dados.';
      fecha.value = fechaInicial;
      inicio.value = '';
      fin.value = '';
      motivo.value = '';
      limpiar();
      dialogo.showModal();
      inicio.focus();
    },
  };
}
