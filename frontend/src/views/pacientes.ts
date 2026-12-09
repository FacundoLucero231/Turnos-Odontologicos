/**
 * Sección «Pacientes» del personal (C-08 pacientes-ui): listado y búsqueda,
 * alta idempotente, detalle con consentimiento visible (RN-23), edición y
 * baja/reactivación solo para ADMIN.
 *
 * La autoridad es la API de C-05: acá solo se valida para orientar al usuario
 * y se traducen los errores (`ErrorApi`) a mensajes claros. Cada búsqueda y
 * cada lectura de detalle se auditan en el servidor ⇒ mínimo de caracteres,
 * debounce y sin recargas innecesarias (design, decisiones 1–2).
 */
import '../shared/pacientes.css';

import { ErrorApi, mensajeDeError } from '../api-client/errores';
import { MODO_DEMO } from '../services/modo-demo';
import {
  MIN_CARACTERES_BUSQUEDA,
  RETARDO_BUSQUEDA_MS,
  actualizarPaciente,
  buscarPacientes,
  crearPaciente,
  darDeBajaPaciente,
  obtenerConsentimientoVigente,
  obtenerPaciente,
  reactivarPaciente,
} from '../services/pacientes';
import { obtenerEstadoSesion } from '../services/sesion';
import { campo, crear, crearBoton } from '../shared/dom';
import { ZONA_CONSULTORIO, hoyEnConsultorio } from '../shared/fechas';
import type {
  ConsentimientoVigente,
  DatosPaciente,
  PacienteDetalle,
  PacienteResumen,
} from '../shared/tipos-pacientes';

/** Campos del formulario que el servidor puede informar en `campos` (400 DATOS_INVALIDOS). */
type CampoFormulario = 'nombre' | 'apellido' | 'dni' | 'contacto' | 'email' | 'fecha_nacimiento';

const CAMPOS_FORMULARIO: readonly CampoFormulario[] = [
  'nombre',
  'apellido',
  'dni',
  'contacto',
  'email',
  'fecha_nacimiento',
];

const TEXTO_CAMPO_INVALIDO: Readonly<Record<CampoFormulario, string>> = {
  nombre: 'Ingresá el nombre.',
  apellido: 'Ingresá el apellido.',
  dni: 'El DNI debe tener 7 u 8 dígitos.',
  contacto: 'Ingresá un teléfono o un email de contacto.',
  email: 'El email no tiene un formato válido.',
  fecha_nacimiento: 'La fecha de nacimiento no puede ser futura.',
};

const FORMATO_INSTANTE = new Intl.DateTimeFormat('es-AR', {
  dateStyle: 'short',
  timeStyle: 'short',
  timeZone: ZONA_CONSULTORIO,
});

function nombreCompleto(p: { nombre: string; apellido: string }): string {
  return `${p.apellido}, ${p.nombre}`;
}

/** `YYYY-MM-DD` → `DD/MM/YYYY` (sin pasar por `Date`: evita corrimientos de zona). */
function fechaLegible(iso: string): string {
  const [anio, mes, dia] = iso.split('-');
  return anio !== undefined && mes !== undefined && dia !== undefined
    ? `${dia}/${mes}/${anio}`
    : iso;
}

function instanteLegible(iso: string): string {
  const fecha = new Date(iso);
  return Number.isNaN(fecha.getTime()) ? iso : FORMATO_INSTANTE.format(fecha);
}

/** Mensaje de error de la sección: 403/404 en términos del usuario. */
function mensajePacientes(error: unknown): string {
  if (error instanceof ErrorApi && error.status === 403) {
    return 'Tu rol no tiene permiso para esta acción. Consultá con un administrador.';
  }
  if (error instanceof ErrorApi && error.status === 404) {
    return 'El paciente no existe o ya no está disponible. Actualizá la lista.';
  }
  return mensajeDeError(error);
}

function esAdmin(): boolean {
  const sesion = obtenerEstadoSesion();
  return sesion.estado === 'con-sesion' && sesion.usuario.rol === 'ADMIN';
}

/** Aviso reutilizable (éxito o error) con `role` accesible. */
interface Aviso {
  readonly elemento: HTMLElement;
  exito(texto: string): void;
  error(texto: string): void;
  ocultar(): void;
}

function crearAviso(): Aviso {
  const elemento = crear('p', 'aviso');
  elemento.hidden = true;
  const mostrar = (clase: string, rol: string, texto: string): void => {
    elemento.className = `aviso ${clase}`;
    elemento.setAttribute('role', rol);
    elemento.textContent = texto;
    elemento.hidden = false;
  };
  return {
    elemento,
    exito: (texto) => mostrar('aviso--exito', 'status', texto),
    error: (texto) => mostrar('aviso--error', 'alert', texto),
    ocultar: () => {
      elemento.hidden = true;
      elemento.textContent = '';
    },
  };
}

export function renderizarPacientes(contenedor: HTMLElement): void {
  const seccion = crear('section', 'panel pacientes');
  const cabecera = crear('div', 'pacientes__cabecera');
  const botonAnadir = crearBoton('btn', '+ Añadir paciente');
  cabecera.append(crear('h1', 'panel__titulo', 'Pacientes'), botonAnadir);
  seccion.append(cabecera);
  contenedor.replaceChildren(seccion);

  // MODO DEMO: sin sesión real, una llamada daría 401 y cerraría la demo (decisión 8).
  if (MODO_DEMO) {
    botonAnadir.hidden = true;
    seccion.append(
      crear(
        'p',
        'aviso aviso--info',
        'La gestión de pacientes no está disponible en modo demo: requiere el backend real.',
      ),
    );
    return;
  }

  montarPacientes(seccion, botonAnadir);
}

function montarPacientes(seccion: HTMLElement, botonAnadir: HTMLButtonElement): void {
  const admin = esAdmin();
  const avisoGeneral = crearAviso();

  // --- Listado -------------------------------------------------------------
  const zonaLista = crear('div', 'pacientes__lista');
  const buscador = crear('input', 'campo__control');
  buscador.type = 'search';
  buscador.autocomplete = 'off';
  buscador.placeholder = 'Apellido, nombre o DNI';
  const pista = crear('p', 'pacientes__pista');
  pista.setAttribute('aria-live', 'polite');
  const incluirBaja = crear('input');
  incluirBaja.type = 'checkbox';
  const etiquetaBaja = crear('label', 'pacientes__check');
  etiquetaBaja.append(incluirBaja, ' Incluir dados de baja');
  const lista = crear('ul', 'pacientes__resultados');
  lista.setAttribute('aria-label', 'Pacientes');
  const errorLista = crearAviso();
  const paginacion = crear('div', 'pacientes__paginacion');
  const botonAnterior = crearBoton('btn btn--contorno', 'Anterior');
  const textoPagina = crear('span', 'pacientes__pagina');
  const botonSiguiente = crearBoton('btn btn--contorno', 'Siguiente');
  paginacion.append(botonAnterior, textoPagina, botonSiguiente);
  zonaLista.append(
    campo('Buscar paciente', buscador, 'pacientes-buscar'),
    pista,
    etiquetaBaja,
    errorLista.elemento,
    lista,
    paginacion,
  );

  // --- Panel (detalle o formulario) ---------------------------------------
  const panel = crear('div', 'pacientes__panel');
  panel.hidden = true;

  const cuerpo = crear('div', 'pacientes__cuerpo');
  cuerpo.append(zonaLista, panel);
  seccion.append(avisoGeneral.elemento, cuerpo);

  const estado = {
    texto: '',
    pagina: 0,
    totalPaginas: 1,
    carga: 0,
    seleccionado: null as number | null,
    temporizador: undefined as number | undefined,
  };

  // --- Carga del listado ---------------------------------------------------
  async function cargarLista(): Promise<void> {
    const carga = ++estado.carga;
    errorLista.ocultar();
    lista.setAttribute('aria-busy', 'true');
    try {
      const pagina = await buscarPacientes({
        texto: estado.texto,
        pagina: estado.pagina,
        incluirInactivos: incluirBaja.checked,
      });
      if (carga !== estado.carga) {
        return; // llegó una respuesta vieja: se descarta
      }
      const tamano = pagina.tamano > 0 ? pagina.tamano : Math.max(pagina.contenido.length, 1);
      estado.totalPaginas = Math.max(1, Math.ceil(pagina.total / tamano));
      pintarLista(pagina.contenido, pagina.total);
    } catch (error) {
      if (carga === estado.carga) {
        lista.replaceChildren();
        paginacion.hidden = true;
        errorLista.error(mensajePacientes(error));
      }
    } finally {
      if (carga === estado.carga) {
        lista.removeAttribute('aria-busy');
      }
    }
  }

  function pintarLista(pacientes: readonly PacienteResumen[], total: number): void {
    if (pacientes.length === 0) {
      const vacio = crear(
        'li',
        'pacientes__vacio',
        estado.texto === '' ? 'Todavía no hay pacientes cargados. ' : 'Sin coincidencias. ',
      );
      const boton = crearBoton('btn btn--contorno', '+ Añadir paciente');
      boton.addEventListener('click', () => abrirFormulario(null));
      vacio.append(boton);
      lista.replaceChildren(vacio);
    } else {
      lista.replaceChildren(...pacientes.map(itemPaciente));
    }
    paginacion.hidden = estado.totalPaginas <= 1;
    textoPagina.textContent = `Página ${estado.pagina + 1} de ${estado.totalPaginas}`;
    botonAnterior.disabled = estado.pagina === 0;
    botonSiguiente.disabled = estado.pagina + 1 >= estado.totalPaginas;
    if (estado.texto !== '') {
      pista.textContent = `${total} ${total === 1 ? 'paciente encontrado' : 'pacientes encontrados'}.`;
    } else {
      pista.textContent = '';
    }
  }

  function itemPaciente(p: PacienteResumen): HTMLLIElement {
    const item = crear('li');
    const boton = crearBoton('pacientes__item', '');
    boton.dataset.id = String(p.id);
    if (p.id === estado.seleccionado) {
      boton.classList.add('pacientes__item--activo');
      boton.setAttribute('aria-current', 'true');
    }
    const nombre = crear('strong', 'pacientes__nombre', nombreCompleto(p));
    const contacto = [p.dni === '' ? 'sin DNI' : `DNI ${p.dni}`, p.telefono, p.email]
      .filter((v): v is string => typeof v === 'string' && v !== '')
      .join(' · ');
    boton.append(nombre, crear('span', 'pacientes__meta', contacto));
    if (p.activo === false) {
      boton.classList.add('pacientes__item--baja');
      boton.append(crear('span', 'pacientes__etiqueta', 'Dado de baja'));
    }
    boton.addEventListener('click', () => void abrirDetalle(p.id));
    item.append(boton);
    return item;
  }

  function programarBusqueda(): void {
    window.clearTimeout(estado.temporizador);
    const texto = buscador.value.trim();
    if (texto.length > 0 && texto.length < MIN_CARACTERES_BUSQUEDA) {
      estado.carga++; // invalida respuestas en vuelo
      pista.textContent = `Escribí al menos ${MIN_CARACTERES_BUSQUEDA} caracteres para buscar.`;
      return;
    }
    if (texto === estado.texto) {
      return;
    }
    estado.temporizador = window.setTimeout(() => {
      if (!seccion.isConnected) {
        return;
      }
      estado.texto = texto;
      estado.pagina = 0;
      void cargarLista();
    }, RETARDO_BUSQUEDA_MS);
  }

  buscador.addEventListener('input', programarBusqueda);
  incluirBaja.addEventListener('change', () => {
    estado.pagina = 0;
    void cargarLista();
  });
  botonAnterior.addEventListener('click', () => {
    if (estado.pagina > 0) {
      estado.pagina--;
      void cargarLista();
    }
  });
  botonSiguiente.addEventListener('click', () => {
    if (estado.pagina + 1 < estado.totalPaginas) {
      estado.pagina++;
      void cargarLista();
    }
  });
  botonAnadir.addEventListener('click', () => abrirFormulario(null));

  // --- Panel: utilidades ---------------------------------------------------
  function mostrarPanel(...hijos: HTMLElement[]): void {
    panel.replaceChildren(...hijos);
    panel.hidden = false;
    panel.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
  }

  function cerrarPanel(): void {
    panel.hidden = true;
    panel.replaceChildren();
    marcarSeleccion(null);
  }

  /** Resalta el paciente abierto sin volver a consultar la API (cada búsqueda se audita). */
  function marcarSeleccion(id: number | null): void {
    estado.seleccionado = id;
    for (const boton of lista.querySelectorAll<HTMLButtonElement>('.pacientes__item')) {
      boton.classList.remove('pacientes__item--activo');
      boton.removeAttribute('aria-current');
    }
    if (id === null) {
      return;
    }
    const boton = lista.querySelector<HTMLButtonElement>(`.pacientes__item[data-id="${id}"]`);
    boton?.classList.add('pacientes__item--activo');
    boton?.setAttribute('aria-current', 'true');
  }

  // --- Detalle -------------------------------------------------------------
  async function abrirDetalle(id: number, aviso?: string): Promise<void> {
    avisoGeneral.ocultar();
    const cargando = crear('p', 'cargando', 'Cargando paciente…');
    mostrarPanel(cargando);
    try {
      pintarDetalle(await obtenerPaciente(id), aviso);
    } catch (error) {
      const fallo = crearAviso();
      fallo.error(mensajePacientes(error));
      const cerrar = crearBoton('btn btn--contorno', 'Cerrar');
      cerrar.addEventListener('click', cerrarPanel);
      mostrarPanel(fallo.elemento, cerrar);
    }
  }

  function pintarDetalle(p: PacienteDetalle, aviso?: string): void {
    marcarSeleccion(p.id);
    const titulo = crear('h2', 'pacientes__titulo', `${p.nombre} ${p.apellido}`);
    const avisoDetalle = crearAviso();
    if (aviso !== undefined) {
      avisoDetalle.exito(aviso);
    }
    const nodos: HTMLElement[] = [titulo, avisoDetalle.elemento];
    if (!p.activo) {
      const baja = crear(
        'p',
        'aviso aviso--info',
        p.dado_de_baja_en === null
          ? 'Paciente dado de baja.'
          : `Paciente dado de baja el ${instanteLegible(p.dado_de_baja_en)}.`,
      );
      nodos.push(baja);
    }

    const datos = crear('dl', 'pacientes__datos');
    const fila = (etiqueta: string, valor: string | null): void => {
      datos.append(crear('dt', undefined, etiqueta), crear('dd', undefined, valor ?? '—'));
    };
    fila('DNI', p.dni);
    fila('Teléfono', p.telefono);
    fila('Email', p.email);
    fila(
      'Fecha de nacimiento',
      p.fecha_nacimiento === null ? null : fechaLegible(p.fecha_nacimiento),
    );
    fila('Obra social', p.obra_social);
    fila('Nº de afiliado', p.nro_afiliado);
    nodos.push(datos);

    // Consentimiento visible (RN-23).
    const consentimiento = crear(
      'div',
      p.consentimiento_datos
        ? 'pacientes__consentimiento pacientes__consentimiento--si'
        : 'pacientes__consentimiento pacientes__consentimiento--no',
    );
    consentimiento.append(
      crear('strong', undefined, 'Consentimiento de datos (Ley 25.326): '),
      crear('span', undefined, textoConsentimiento(p)),
    );
    nodos.push(consentimiento);

    const acciones = crear('div', 'pacientes__acciones');
    const editar = crearBoton('btn', 'Editar');
    editar.addEventListener('click', () => abrirFormulario(p));
    const cerrar = crearBoton('btn btn--contorno', 'Cerrar');
    cerrar.addEventListener('click', cerrarPanel);
    acciones.append(editar);
    if (admin) {
      acciones.append(p.activo ? botonBaja(p, avisoDetalle) : botonReactivar(p, avisoDetalle));
    }
    acciones.append(cerrar);
    nodos.push(acciones);
    mostrarPanel(...nodos);
  }

  function textoConsentimiento(p: PacienteDetalle): string {
    if (p.consentimiento_datos) {
      const partes = ['Otorgado'];
      if (p.consentimiento_fecha !== null) {
        partes.push(`el ${instanteLegible(p.consentimiento_fecha)}`);
      }
      if (p.consentimiento_version !== null) {
        partes.push(`(versión ${p.consentimiento_version})`);
      }
      return `${partes.join(' ')}.`;
    }
    return p.consentimiento_fecha === null
      ? 'No otorgado.'
      : `No otorgado (retirado el ${instanteLegible(p.consentimiento_fecha)}).`;
  }

  /** Baja con confirmación inline (decisión 5): primero «Dar de baja», luego «Confirmar baja». */
  function botonBaja(p: PacienteDetalle, aviso: Aviso): HTMLElement {
    const grupo = crear('div', 'pacientes__confirmacion');
    const dar = crearBoton('btn btn--contorno', 'Dar de baja');
    const pregunta = crear(
      'span',
      'pacientes__pregunta',
      '¿Dar de baja al paciente? No se borra: queda inactivo y se puede reactivar.',
    );
    const confirmar = crearBoton('btn btn--peligro', 'Confirmar baja');
    const cancelar = crearBoton('btn btn--contorno', 'Cancelar');
    const mostrarConfirmacion = (visible: boolean): void => {
      dar.hidden = visible;
      pregunta.hidden = !visible;
      confirmar.hidden = !visible;
      cancelar.hidden = !visible;
    };
    mostrarConfirmacion(false);
    dar.addEventListener('click', () => {
      mostrarConfirmacion(true);
      confirmar.focus();
    });
    cancelar.addEventListener('click', () => mostrarConfirmacion(false));
    confirmar.addEventListener('click', () => {
      confirmar.disabled = true;
      void (async () => {
        try {
          await darDeBajaPaciente(p.id);
          void cargarLista();
          await abrirDetalle(p.id, 'Paciente dado de baja.');
        } catch (error) {
          aviso.error(mensajePacientes(error));
          confirmar.disabled = false;
        }
      })();
    });
    grupo.append(dar, pregunta, confirmar, cancelar);
    return grupo;
  }

  function botonReactivar(p: PacienteDetalle, aviso: Aviso): HTMLElement {
    const boton = crearBoton('btn', 'Reactivar');
    boton.addEventListener('click', () => {
      boton.disabled = true;
      void (async () => {
        try {
          const reactivado = await reactivarPaciente(p.id);
          void cargarLista();
          pintarDetalle(reactivado, 'Paciente reactivado.');
        } catch (error) {
          aviso.error(mensajePacientes(error));
          boton.disabled = false;
        }
      })();
    });
    return boton;
  }

  // --- Formulario de alta / edición ---------------------------------------
  let consentimientoVigente: Promise<ConsentimientoVigente | ErrorApi | null> | null = null;

  /** Texto vigente del consentimiento, pedido una vez por montaje de la vista. */
  function cargarConsentimiento(): Promise<ConsentimientoVigente | ErrorApi | null> {
    consentimientoVigente ??= obtenerConsentimientoVigente().catch((error: unknown) =>
      error instanceof ErrorApi ? error : null,
    );
    return consentimientoVigente;
  }

  function abrirFormulario(existente: PacienteDetalle | null): void {
    avisoGeneral.ocultar();
    marcarSeleccion(existente?.id ?? null);
    const formulario = crear('form', 'formulario pacientes__formulario');
    formulario.noValidate = true;
    formulario.append(
      crear(
        'h2',
        'pacientes__titulo',
        existente === null ? 'Nuevo paciente' : `Editar: ${existente.nombre} ${existente.apellido}`,
      ),
    );

    const entrada = (tipo: string, valor: string | null): HTMLInputElement => {
      const input = crear('input', 'campo__control');
      input.type = tipo;
      input.value = valor ?? '';
      input.autocomplete = 'off';
      return input;
    };
    const nombre = entrada('text', existente?.nombre ?? null);
    const apellido = entrada('text', existente?.apellido ?? null);
    const dni = entrada('text', existente?.dni ?? null);
    dni.inputMode = 'numeric';
    const telefono = entrada('tel', existente?.telefono ?? null);
    const email = entrada('email', existente?.email ?? null);
    const nacimiento = entrada('date', existente?.fecha_nacimiento ?? null);
    nacimiento.max = hoyEnConsultorio();
    const obraSocial = entrada('text', existente?.obra_social ?? null);
    const afiliado = entrada('text', existente?.nro_afiliado ?? null);

    const errores = {} as Record<CampoFormulario, HTMLElement>;
    for (const clave of CAMPOS_FORMULARIO) {
      const aviso = crear('p', 'campo__error');
      aviso.hidden = true;
      aviso.setAttribute('role', 'alert');
      errores[clave] = aviso;
    }
    const controlDe: Readonly<Record<CampoFormulario, HTMLInputElement>> = {
      nombre,
      apellido,
      dni,
      contacto: telefono,
      email,
      fecha_nacimiento: nacimiento,
    };
    const conError = (
      etiqueta: string,
      control: HTMLInputElement,
      id: string,
      clave?: CampoFormulario,
    ): HTMLElement => {
      const contenedor = campo(etiqueta, control, id);
      if (clave !== undefined) {
        control.setAttribute('aria-describedby', `${id}-error`);
        errores[clave].id = `${id}-error`;
        contenedor.append(errores[clave]);
      }
      return contenedor;
    };

    // Consentimiento (RN-23): casilla + texto vigente desplegable (decisión 6).
    const consentimiento = crear('input');
    consentimiento.type = 'checkbox';
    consentimiento.checked = existente?.consentimiento_datos ?? false;
    const etiquetaConsent = crear('label', 'pacientes__check');
    etiquetaConsent.append(
      consentimiento,
      ' El paciente dio su consentimiento para el tratamiento de sus datos (Ley 25.326).',
    );
    const textoLegal = crear('details', 'pacientes__legal');
    const resumenLegal = crear('summary', undefined, 'Ver texto del consentimiento');
    const cuerpoLegal = crear('p', 'pacientes__legal-texto', 'Cargando texto vigente…');
    textoLegal.append(resumenLegal, cuerpoLegal);
    const avisoRetiro = crear(
      'p',
      'aviso aviso--info',
      'Al guardar, el consentimiento quedará retirado y se registrará la fecha.',
    );
    avisoRetiro.hidden = true;
    const grupoConsent = crear('fieldset', 'pacientes__grupo');
    grupoConsent.append(
      crear('legend', 'campo__etiqueta', 'Consentimiento de datos'),
      etiquetaConsent,
      textoLegal,
      avisoRetiro,
    );
    consentimiento.addEventListener('change', () => {
      avisoRetiro.hidden = !(existente?.consentimiento_datos === true && !consentimiento.checked);
    });
    void cargarConsentimiento().then((vigente) => {
      if (vigente !== null && !(vigente instanceof ErrorApi)) {
        resumenLegal.textContent = `Ver texto del consentimiento (versión ${vigente.version})`;
        cuerpoLegal.textContent = vigente.texto;
        return;
      }
      if (vigente instanceof ErrorApi && vigente.codigo === 'CONSENTIMIENTO_NO_CONFIGURADO') {
        cuerpoLegal.textContent =
          'No hay un texto de consentimiento vigente configurado: por ahora no se puede registrar el consentimiento. Podés guardar el paciente igual.';
        textoLegal.open = true;
        if (!consentimiento.checked) {
          consentimiento.disabled = true;
        }
        return;
      }
      cuerpoLegal.textContent = 'No se pudo cargar el texto del consentimiento.';
    });

    const mensaje = crearAviso();
    const accionExtra = crearBoton('btn btn--contorno', '');
    accionExtra.hidden = true;

    const guardar = crear(
      'button',
      'btn',
      existente === null ? 'Guardar paciente' : 'Guardar cambios',
    );
    guardar.type = 'submit';
    const cancelar = crearBoton('btn btn--contorno', 'Cancelar');
    cancelar.addEventListener('click', () => {
      if (existente === null) {
        cerrarPanel();
      } else {
        pintarDetalle(existente);
      }
    });
    const acciones = crear('div', 'pacientes__acciones');
    acciones.append(guardar, cancelar);

    const opcionales = crear('fieldset', 'pacientes__grupo');
    opcionales.append(
      crear('legend', 'campo__etiqueta', 'Datos adicionales (opcionales)'),
      conError('Fecha de nacimiento', nacimiento, 'paciente-nacimiento', 'fecha_nacimiento'),
      conError('Obra social', obraSocial, 'paciente-obra-social'),
      conError('Nº de afiliado', afiliado, 'paciente-afiliado'),
    );

    formulario.append(
      crear('p', 'pacientes__nota', '* obligatorio. Teléfono o email: al menos uno.'),
      conError('Nombre *', nombre, 'paciente-nombre', 'nombre'),
      conError('Apellido *', apellido, 'paciente-apellido', 'apellido'),
      conError('DNI (opcional, 7 u 8 dígitos)', dni, 'paciente-dni', 'dni'),
      conError('Teléfono', telefono, 'paciente-telefono', 'contacto'),
      conError('Email', email, 'paciente-email', 'email'),
      opcionales,
      grupoConsent,
      mensaje.elemento,
      accionExtra,
      acciones,
    );

    function limpiarErrores(): void {
      for (const clave of CAMPOS_FORMULARIO) {
        errores[clave].hidden = true;
        errores[clave].textContent = '';
        controlDe[clave].removeAttribute('aria-invalid');
      }
      mensaje.ocultar();
      accionExtra.hidden = true;
      accionExtra.onclick = null;
    }

    function marcar(clave: CampoFormulario, texto: string): void {
      errores[clave].hidden = false;
      errores[clave].textContent = texto;
      controlDe[clave].setAttribute('aria-invalid', 'true');
      if (clave === 'contacto') {
        email.setAttribute('aria-invalid', 'true');
      }
    }

    /** Validación orientativa (el servidor revalida: C-05 es la autoridad). */
    function validar(): boolean {
      limpiarErrores();
      const fallas: CampoFormulario[] = [];
      if (nombre.value.trim() === '') fallas.push('nombre');
      if (apellido.value.trim() === '') fallas.push('apellido');
      const digitos = dni.value.replace(/[\s.-]/g, '');
      if (digitos !== '' && !/^\d{7,8}$/.test(digitos)) fallas.push('dni');
      if (telefono.value.trim() === '' && email.value.trim() === '') fallas.push('contacto');
      const correo = email.value.trim();
      if (correo !== '' && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(correo)) fallas.push('email');
      if (nacimiento.value !== '' && nacimiento.value > hoyEnConsultorio()) {
        fallas.push('fecha_nacimiento');
      }
      for (const clave of fallas) {
        marcar(clave, TEXTO_CAMPO_INVALIDO[clave]);
      }
      const primera = fallas[0];
      if (primera !== undefined) {
        controlDe[primera].focus();
      }
      return fallas.length === 0;
    }

    /** Todos los campos editables (el PUT es reemplazo completo; los vacíos no se envían). */
    function datos(): DatosPaciente {
      const opcional = (clave: string, valor: string): Record<string, string> =>
        valor.trim() === '' ? {} : { [clave]: valor.trim() };
      return {
        nombre: nombre.value.trim(),
        apellido: apellido.value.trim(),
        ...opcional('dni', dni.value.replace(/[\s.-]/g, '')),
        ...opcional('telefono', telefono.value),
        ...opcional('email', email.value),
        ...opcional('fecha_nacimiento', nacimiento.value),
        ...opcional('obra_social', obraSocial.value),
        ...opcional('nro_afiliado', afiliado.value),
        consentimiento_datos: consentimiento.checked,
      };
    }

    function ofrecer(texto: string, accion: () => Promise<void>): void {
      accionExtra.textContent = texto;
      accionExtra.hidden = false;
      accionExtra.onclick = () => {
        accionExtra.disabled = true;
        void accion().finally(() => {
          accionExtra.disabled = false;
        });
      };
    }

    function aplicarFallo(fallo: unknown): void {
      if (fallo instanceof ErrorApi && fallo.status === 400 && fallo.codigo === 'DATOS_INVALIDOS') {
        const bruto = fallo.extra.campos;
        const campos = Array.isArray(bruto)
          ? bruto.filter(
              (c): c is CampoFormulario =>
                typeof c === 'string' && (CAMPOS_FORMULARIO as readonly string[]).includes(c),
            )
          : [];
        for (const clave of campos) {
          marcar(clave, TEXTO_CAMPO_INVALIDO[clave]);
        }
        mensaje.error(
          campos.length === 0 ? mensajePacientes(fallo) : 'Revisá los campos marcados.',
        );
        return;
      }
      if (fallo instanceof ErrorApi && fallo.status === 409 && fallo.codigo === 'DNI_DUPLICADO') {
        marcar('dni', 'Ya existe otro paciente con ese DNI.');
        const id = fallo.extra.paciente_id;
        if (typeof id !== 'number') {
          mensaje.error('Ya existe otro paciente con ese DNI.');
          return;
        }
        if (fallo.extra.paciente_activo === true) {
          mensaje.error('Ya existe otro paciente con ese DNI.');
          ofrecer('Ver ese paciente', () => abrirDetalle(id));
        } else if (admin) {
          mensaje.error(
            'Ese DNI pertenece a un paciente dado de baja. Reactivalo en lugar de crear uno nuevo.',
          );
          ofrecer('Reactivar ese paciente', async () => {
            try {
              const reactivado = await reactivarPaciente(id);
              void cargarLista();
              pintarDetalle(reactivado, 'Paciente reactivado.');
            } catch (error) {
              mensaje.error(mensajePacientes(error));
            }
          });
        } else {
          mensaje.error(
            'Ese DNI pertenece a un paciente dado de baja. Pedile a un administrador que lo reactive.',
          );
        }
        return;
      }
      if (
        fallo instanceof ErrorApi &&
        fallo.status === 409 &&
        fallo.codigo === 'CONSENTIMIENTO_NO_CONFIGURADO'
      ) {
        mensaje.error(
          'No hay un texto de consentimiento vigente configurado. Desmarcá el consentimiento para guardar, y pedile al administrador que cargue el texto.',
        );
        return;
      }
      if (fallo instanceof TypeError && existente === null) {
        mensaje.error(
          'Se cortó la conexión. Volvé a guardar: el sistema reintenta con la misma clave y no duplica al paciente.',
        );
        return;
      }
      mensaje.error(mensajePacientes(fallo));
    }

    let guardando = false;
    formulario.addEventListener('submit', (evento) => {
      evento.preventDefault();
      if (guardando || !validar()) {
        return;
      }
      guardando = true;
      guardar.disabled = true;
      const textoBoton = guardar.textContent;
      guardar.textContent = 'Guardando…';
      void (async () => {
        try {
          if (existente === null) {
            const creado = await crearPaciente(datos());
            pintarDetalle(
              creado,
              creado.duplicado
                ? 'Ese paciente ya estaba registrado con este envío: se muestra el existente.'
                : 'Paciente creado.',
            );
          } else {
            pintarDetalle(await actualizarPaciente(existente.id, datos()), 'Cambios guardados.');
          }
          void cargarLista();
        } catch (fallo) {
          aplicarFallo(fallo);
        } finally {
          guardando = false;
          guardar.disabled = false;
          guardar.textContent = textoBoton;
        }
      })();
    });

    mostrarPanel(formulario);
    nombre.focus({ preventScroll: true });
  }

  void cargarLista();
}
