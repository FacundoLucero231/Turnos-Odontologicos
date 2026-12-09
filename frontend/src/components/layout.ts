/**
 * Layout del shell autenticado (design D9/D8): cabecera con usuario + logout,
 * navegación por rol con denegación visual y zona de contenido para la vista.
 *
 * La denegación es SOLO UX (matriz de `03_actores_y_roles.md`): la autoridad
 * real de acceso sigue siendo el servidor (RN-30).
 */
import type { DefinicionVista } from '../services/router';
import { cerrarSesion, hayCambioPendiente } from '../services/sesion';
import { SECCIONES, puedeAcceder } from '../shared/navegacion';
import type { Rol, UsuarioActual } from '../shared/tipos';

function rolEtiqueta(rol: Rol): string {
  return rol === 'ADMIN' ? 'Administrador' : 'Asistente';
}

function plantillaShell(usuario: UsuarioActual): string {
  const hashActual = location.hash;
  const nav = SECCIONES.map((seccion) => {
    const href = `#${seccion.ruta}`;
    const activo = hashActual === href ? ' nav-item--activo' : '';
    if (puedeAcceder(seccion, usuario.rol)) {
      return `<a class="nav-item${activo}" href="${href}">${seccion.etiqueta}</a>`;
    }
    return (
      `<a class="nav-item nav-item--sin-permiso" href="${href}" ` +
      `aria-disabled="true" data-sin-permiso="true">` +
      `<span>${seccion.etiqueta}</span><span class="nav-item__marca">sin permiso</span></a>`
    );
  }).join('');

  const avisoCambio = hayCambioPendiente()
    ? '<p class="aviso aviso--info" role="status">' +
      'Atención: debés cambiar tu contraseña antes de operar.</p>'
    : '';

  return (
    '<div class="shell">' +
    '<header class="shell__cabecera">' +
    '<span class="shell__marca">Turnos Odontológicos</span>' +
    '<button type="button" class="btn shell__menu" data-menu aria-expanded="false" ' +
    'aria-controls="nav-principal">Menú</button>' +
    '<div class="shell__sesion">' +
    '<span class="shell__usuario" data-usuario></span>' +
    '<button type="button" class="btn btn--secundario" data-logout>Cerrar sesión</button>' +
    '</div>' +
    '</header>' +
    '<nav id="nav-principal" class="shell__nav" aria-label="Secciones del sistema">' +
    nav +
    '</nav>' +
    '<main class="shell__contenido">' +
    avisoCambio +
    '<div data-zona-aviso></div>' +
    '<div data-vista></div>' +
    '</main>' +
    '</div>'
  );
}

/**
 * Pinta el shell completo y delega el contenido a la vista actual.
 * Se re-renderiza ante cada cambio de sesión/ruta (sin estado propio persistido
 * salvo el menú móvil, que se cierra al navegar — comportamiento esperado).
 */
export function renderizarShell(
  raiz: HTMLElement,
  vista: DefinicionVista,
  usuario: UsuarioActual,
): void {
  raiz.innerHTML = plantillaShell(usuario);

  const shell = raiz.querySelector<HTMLElement>('.shell');
  const menu = raiz.querySelector<HTMLButtonElement>('[data-menu]');
  const logout = raiz.querySelector<HTMLButtonElement>('[data-logout]');
  const zonaAviso = raiz.querySelector<HTMLElement>('[data-zona-aviso]');
  const contenido = raiz.querySelector<HTMLElement>('[data-vista]');
  const etiquetaUsuario = raiz.querySelector<HTMLElement>('[data-usuario]');

  if (etiquetaUsuario !== null) {
    etiquetaUsuario.textContent = `${usuario.email} · ${rolEtiqueta(usuario.rol)}`;
  }

  if (menu !== null && shell !== null) {
    menu.addEventListener('click', () => {
      const abierto = shell.classList.toggle('shell--menu-abierto');
      menu.setAttribute('aria-expanded', abierto ? 'true' : 'false');
    });
  }

  if (logout !== null) {
    logout.addEventListener('click', () => {
      void cerrarSesion();
    });
  }

  // Secciones fuera de la matriz del rol: denegación visual (no navegan).
  const enlacesDenegados = raiz.querySelectorAll<HTMLAnchorElement>('a[data-sin-permiso]');
  for (const enlace of enlacesDenegados) {
    enlace.addEventListener('click', (evento) => {
      evento.preventDefault();
      if (zonaAviso !== null) {
        zonaAviso.innerHTML =
          '<p class="aviso aviso--info" role="alert">' +
          'Sección sin permiso: no está disponible para tu rol según la matriz ' +
          'de permisos del consultorio.</p>';
      }
    });
  }

  if (contenido !== null) {
    vista.render(contenido);
  }
}
