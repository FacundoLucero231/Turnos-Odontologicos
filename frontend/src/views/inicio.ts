/**
 * Panel de inicio del shell: resumen por rol con accesos a las secciones
 * habilitadas en la matriz RBAC (las denegadas no se listan acá — ya aparecen
 * como «sin permiso» en la navegación lateral).
 */
import { obtenerEstadoSesion } from '../services/sesion';
import { SECCIONES, puedeAcceder } from '../shared/navegacion';

export function renderizarInicio(contenedor: HTMLElement): void {
  const estado = obtenerEstadoSesion();
  const usuario = estado.estado === 'con-sesion' ? estado.usuario : null;

  contenedor.innerHTML =
    '<section class="panel">' +
    '<h1 class="panel__titulo">Panel</h1>' +
    '<p class="panel__subtitulo" data-saludo></p>' +
    '<div class="tarjetas" data-tarjetas></div>' +
    '</section>';

  const saludo = contenedor.querySelector<HTMLElement>('[data-saludo]');
  if (saludo !== null && usuario !== null) {
    saludo.textContent = `Sesión iniciada como ${usuario.email} (${usuario.rol}).`;
  }

  const zonaTarjetas = contenedor.querySelector<HTMLElement>('[data-tarjetas]');
  if (zonaTarjetas === null) {
    return;
  }

  const seccionesAccesibles = SECCIONES.filter(
    (seccion) => seccion.id !== 'inicio' && usuario !== null && puedeAcceder(seccion, usuario.rol),
  );

  zonaTarjetas.innerHTML = seccionesAccesibles
    .map(
      (seccion) =>
        `<a class="tarjeta" href="#${seccion.ruta}">` +
        `<h2 class="tarjeta__titulo">${seccion.etiqueta}</h2>` +
        '<p class="tarjeta__detalle">Abrir sección</p>' +
        '</a>',
    )
    .join('');

  if (seccionesAccesibles.length === 0) {
    zonaTarjetas.innerHTML = '<p class="panel__subtitulo">Sin secciones disponibles.</p>';
  }
}
