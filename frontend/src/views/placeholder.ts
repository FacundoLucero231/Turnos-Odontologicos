/**
 * Vista placeholder para las secciones que los cambios siguientes entregarán
 * (design D9): el router ya tiene la ruta registrada y el change real solo
 * reemplaza el renderer en `main.ts`.
 */
export function crearPlaceholder(
  titulo: string,
  change: string,
): (contenedor: HTMLElement) => void {
  return (contenedor) => {
    contenedor.innerHTML =
      '<section class="panel">' +
      `<h1 class="panel__titulo">${titulo}</h1>` +
      '<p class="panel__subtitulo">Esta sección está en construcción.</p>' +
      `<p>La pantalla completa llega con <strong>${change}</strong>.</p>` +
      '<p><a href="#/inicio">Volver al panel</a></p>' +
      '</section>';
  };
}
