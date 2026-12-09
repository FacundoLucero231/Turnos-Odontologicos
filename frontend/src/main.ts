/**
 * Punto de entrada del shell (C-07 frontend-shell).
 *
 * Orden de arranque: estilos → registro de vistas → callbacks del cliente API
 * (401 ⇒ sesión caída, 428 ⇒ cambio de contraseña pendiente) → suscripción de
 * repintado → router → sondeo de sesión (`GET /api/auth/me`).
 */
import './shared/estilos.css';

import { alRecibir401, alRecibir428 } from './api-client/cliente-api';
import { iniciarRouter, pintar, registrarVista } from './services/router';
import {
  iniciarSesion,
  marcarCambioPendiente,
  restablecerSesion,
  suscribirSesion,
} from './services/sesion';
import { SECCIONES } from './shared/navegacion';
import { renderizarAgenda } from './views/agenda';
import { renderizarInicio } from './views/inicio';
import { renderizarLogin } from './views/login';
import { renderizarPacientes } from './views/pacientes';
import { crearPlaceholder } from './views/placeholder';

/** Renderer de cada sección: vistas reales donde existen, placeholder en el resto. */
function renderPorSeccion(
  id: string,
  etiqueta: string,
  change: string,
): (contenedor: HTMLElement) => void {
  if (id === 'inicio') {
    return renderizarInicio;
  }
  if (id === 'agenda') {
    return renderizarAgenda;
  }
  if (id === 'pacientes') {
    return renderizarPacientes;
  }
  return crearPlaceholder(etiqueta, change);
}

// Vistas: login (pública) + una por sección de la navegación por rol.
registrarVista('/login', {
  titulo: 'Iniciar sesión',
  publica: true,
  render: renderizarLogin,
});

for (const seccion of SECCIONES) {
  const render = renderPorSeccion(seccion.id, seccion.etiqueta, seccion.change);
  registrarVista(seccion.ruta, { titulo: seccion.etiqueta, roles: seccion.roles, render });
}

// Eventos del cliente API → estado de sesión (repintado vía suscripción).
alRecibir401(restablecerSesion);
alRecibir428(marcarCambioPendiente);
suscribirSesion(pintar);

iniciarRouter();
void iniciarSesion();
