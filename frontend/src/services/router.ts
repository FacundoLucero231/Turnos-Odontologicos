/**
 * Router por hash del shell (design D1).
 *
 * `#/ruta` → vista registrada con `registrarVista`; guards centralizados:
 * - sesión: toda vista privada sin sesión redirige a `/login` (spec «Sesión restaurada»);
 * - rol: una sección fuera de la matriz RBAC se pinta como «sin permiso» (UX — RN-30 vive en el servidor);
 * - `cargando`: pantalla de espera mientras `GET /api/auth/me` responde.
 *
 * `main.ts` registra las vistas (login, inicio y los placeholders de C-08…C-22).
 */
import { renderizarShell } from '../components/layout';
import type { Rol } from '../shared/tipos';
import { obtenerEstadoSesion } from './sesion';

/** Definición de una vista del shell. */
export interface DefinicionVista {
  /** Título para el documento/navegación. */
  readonly titulo: string;
  /** Renderiza el contenido dentro del contenedor dado. */
  readonly render: (contenedor: HTMLElement) => void;
  /** Vistas accesibles sin sesión (solo `/login`). */
  readonly publica?: boolean;
  /** Roles con acceso según la matriz RBAC (ausente = cualquier sesión autenticada). */
  readonly roles?: readonly Rol[];
}

const registro = new Map<string, DefinicionVista>();

/** Vista mostrada cuando el rol está fuera de la matriz de la sección. */
const VISTA_DENEGADA: DefinicionVista = {
  titulo: 'Sin permiso',
  roles: [],
  render: (contenedor) => {
    contenedor.innerHTML =
      '<section class="panel">' +
      '<h1 class="panel__titulo">Sin permiso</h1>' +
      '<p>Esta sección no está disponible para tu rol según la matriz de permisos del consultorio.</p>' +
      '<p><a href="#/inicio">Volver al panel</a></p>' +
      '</section>';
  },
};

/** Registra la vista de una ruta (una línea por change que entregue la pantalla). */
export function registrarVista(ruta: string, vista: DefinicionVista): void {
  registro.set(ruta, vista);
}

/** Navega a una ruta hash; si ya está ahí, repinta (para llamadas programáticas). */
export function navegarA(ruta: string): void {
  const destino = ruta.startsWith('#') ? ruta : `#${ruta}`;
  if (location.hash === destino) {
    pintar();
    return;
  }
  location.hash = destino;
}

function rutaActual(): string {
  const hash = location.hash;
  if (hash.startsWith('#/')) {
    return hash.slice(1);
  }
  return '/inicio';
}

/** Pinta la ruta actual contra el estado de sesión (suscripción de `main.ts`). */
function pintar(): void {
  const raiz = document.getElementById('app');
  if (raiz === null) {
    return;
  }

  const estado = obtenerEstadoSesion();
  if (estado.estado === 'cargando') {
    raiz.innerHTML = '<p class="cargando" role="status">Cargando…</p>';
    return;
  }

  const ruta = rutaActual();
  const vista = registro.get(ruta);
  if (vista === undefined) {
    navegarA('/inicio');
    return;
  }

  if (vista.publica === true) {
    if (estado.estado === 'con-sesion' && ruta === '/login') {
      navegarA('/inicio');
      return;
    }
    vista.render(raiz);
    return;
  }

  if (estado.estado !== 'con-sesion') {
    if (ruta !== '/login') {
      navegarA('/login');
    }
    return;
  }

  const usuario = estado.usuario;
  if (vista.roles !== undefined && !vista.roles.includes(usuario.rol)) {
    renderizarShell(raiz, VISTA_DENEGADA, usuario);
    return;
  }
  renderizarShell(raiz, vista, usuario);
}

/** Arranca el router: escucha cambios de hash y pinta la ruta inicial. */
export function iniciarRouter(): void {
  window.addEventListener('hashchange', pintar);
  pintar();
}

/** Repintado ante cambios de sesión (exportado para la suscripción de `main.ts`). */
export { pintar };
