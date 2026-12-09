/**
 * Vista de login (flujo 1 de `07_flujos_principales.md`): email + contraseña
 * contra `POST /api/auth/login`. La sesión es cookie `httpOnly` del backend
 * (C-03 D1) — este formulario no maneja tokens.
 *
 * Errores cubiertos: 401 genérico (RN-33) se muestra en el formulario sin
 * redirigir; 429 (rate limit) y 403 (CSRF) muestran su mensaje; el aviso de
 * cambio de contraseña pendiente (`debe_cambiar_password` / 428) se informa
 * sin navegar (D6 de C-03); el éxito cambia el estado de sesión y el router
 * navega según el rol.
 */
import { mensajeDeError } from '../api-client/errores';
import {
  cambiarPassword,
  cerrarSesion,
  hayCambioPendiente,
  ingresar,
  obtenerEstadoSesion,
} from '../services/sesion';

/** Texto del aviso cuando hay cambio de contraseña pendiente (spec «Primer login»). */
const AVISO_CAMBIO_PENDIENTE = 'Atención: debés cambiar tu contraseña antes de operar.';

function mostrarAviso(zona: HTMLElement, mensaje: string, clase: string): void {
  const parrafo = document.createElement('p');
  parrafo.className = `aviso ${clase}`;
  // Informativo ⇒ `status` (no interrumpe); error ⇒ `alert` (anuncia de inmediato).
  parrafo.setAttribute('role', clase === 'aviso--info' ? 'status' : 'alert');
  parrafo.textContent = mensaje;
  zona.replaceChildren(parrafo);
}

/**
 * Formulario de cambio obligatorio de contraseña (primer ingreso): nueva + repetir.
 * La longitud mínima la valida el servidor (valor configurable, regla 18) y su
 * mensaje se muestra tal cual; acá solo se verifica que ambas coincidan.
 */
function renderizarCambioPassword(contenedor: HTMLElement): void {
  contenedor.innerHTML =
    '<div class="pantalla-login">' +
    '<div class="tarjeta-login">' +
    '<h1 class="tarjeta-login__marca">Turnos Odontológicos</h1>' +
    '<p class="tarjeta-login__hint">Primer ingreso: elegí tu nueva contraseña</p>' +
    '<div data-aviso></div>' +
    '<form class="formulario" data-formulario-cambio>' +
    '<label class="campo">' +
    '<span class="campo__etiqueta">Nueva contraseña</span>' +
    '<input class="campo__control" type="password" name="nueva" ' +
    'autocomplete="new-password" required />' +
    '</label>' +
    '<label class="campo">' +
    '<span class="campo__etiqueta">Repetir contraseña</span>' +
    '<input class="campo__control" type="password" name="repetida" ' +
    'autocomplete="new-password" required />' +
    '</label>' +
    '<button class="btn btn--bloque" type="submit" data-enviar>Guardar contraseña</button>' +
    '<button class="btn btn--bloque btn--contorno" type="button" data-salir>' +
    'Salir</button>' +
    '</form>' +
    '</div>' +
    '</div>';

  const formulario = contenedor.querySelector<HTMLFormElement>('[data-formulario-cambio]');
  const zonaAviso = contenedor.querySelector<HTMLElement>('[data-aviso]');
  const boton = contenedor.querySelector<HTMLButtonElement>('[data-enviar]');
  const salir = contenedor.querySelector<HTMLButtonElement>('[data-salir]');
  if (formulario === null || zonaAviso === null || boton === null || salir === null) {
    return;
  }
  mostrarAviso(zonaAviso, AVISO_CAMBIO_PENDIENTE, 'aviso--info');

  salir.addEventListener('click', () => {
    void (async () => {
      await cerrarSesion();
      // Si ya estaba «sin-sesion» el store no repinta: se vuelve al login a mano.
      renderizarLogin(contenedor);
    })();
  });

  formulario.addEventListener('submit', (evento) => {
    evento.preventDefault();
    const datos = new FormData(formulario);
    const nueva = String(datos.get('nueva') ?? '');
    const repetida = String(datos.get('repetida') ?? '');
    if (nueva !== repetida) {
      mostrarAviso(zonaAviso, 'Las contraseñas no coinciden.', 'aviso--error');
      return;
    }

    boton.disabled = true;
    boton.textContent = 'Guardando…';
    void (async () => {
      try {
        // Con éxito, `refrescar()` deja la sesión confirmada y el router navega.
        await cambiarPassword(nueva);
      } catch (error) {
        const zonaActual = contenedor.querySelector<HTMLElement>('[data-aviso]') ?? zonaAviso;
        mostrarAviso(zonaActual, mensajeDeError(error), 'aviso--error');
        boton.disabled = false;
        boton.textContent = 'Guardar contraseña';
      }
    })();
  });
}

export function renderizarLogin(contenedor: HTMLElement): void {
  // Sesión con cambio de contraseña pendiente: se pide la nueva antes de operar.
  if (hayCambioPendiente()) {
    renderizarCambioPassword(contenedor);
    return;
  }
  contenedor.innerHTML =
    '<div class="pantalla-login">' +
    '<div class="tarjeta-login">' +
    '<h1 class="tarjeta-login__marca">Turnos Odontológicos</h1>' +
    '<p class="tarjeta-login__hint">Acceso del personal del consultorio</p>' +
    '<div data-aviso></div>' +
    '<form class="formulario" data-formulario>' +
    '<label class="campo">' +
    '<span class="campo__etiqueta">Email</span>' +
    '<input class="campo__control" type="email" name="email" autocomplete="username" ' +
    'placeholder="nombre@consultorio.com" required />' +
    '</label>' +
    '<label class="campo">' +
    '<span class="campo__etiqueta">Contraseña</span>' +
    '<input class="campo__control" type="password" name="password" ' +
    'autocomplete="current-password" required />' +
    '</label>' +
    '<button class="btn btn--bloque" type="submit" data-enviar>Ingresar</button>' +
    '</form>' +
    '</div>' +
    '</div>';

  const formulario = contenedor.querySelector<HTMLFormElement>('[data-formulario]');
  const zonaAviso = contenedor.querySelector<HTMLElement>('[data-aviso]');
  const boton = contenedor.querySelector<HTMLButtonElement>('[data-enviar]');
  if (formulario === null || zonaAviso === null || boton === null) {
    return;
  }

  formulario.addEventListener('submit', (evento) => {
    evento.preventDefault();
    zonaAviso.replaceChildren();

    const datos = new FormData(formulario);
    const email = String(datos.get('email') ?? '');
    const password = String(datos.get('password') ?? '');

    boton.disabled = true;
    boton.textContent = 'Ingresando…';

    void (async () => {
      try {
        await ingresar(email, password);
        // La sesión pudo repintarse durante el envío: se vuelve a buscar la
        // zona de aviso vigente antes de escribir en ella.
        const zonaActual = contenedor.querySelector<HTMLElement>('[data-aviso]') ?? zonaAviso;
        if (hayCambioPendiente()) {
          // Login OK pero hay cambio de contraseña pendiente (428 / flag de
          // `me`): se muestra el formulario de cambio — el shell no opera hasta el cambio.
          renderizarCambioPassword(contenedor);
          return;
        }
        if (obtenerEstadoSesion().estado !== 'con-sesion') {
          // Login OK pero `me` no confirmó: se informa sin dejar el botón clavado.
          mostrarAviso(
            zonaActual,
            'No se pudo confirmar la sesión. Intentá nuevamente.',
            'aviso--error',
          );
          boton.disabled = false;
          boton.textContent = 'Ingresar';
        }
        // Con sesión confirmada, el repintado del router lleva a /inicio.
      } catch (error) {
        mostrarAviso(zonaAviso, mensajeDeError(error), 'aviso--error');
        boton.disabled = false;
        boton.textContent = 'Ingresar';
      }
    })();
  });
}
