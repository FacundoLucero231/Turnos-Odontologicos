/**
 * Navegación del shell autenticada por rol (design D8).
 *
 * Derivada de la matriz RBAC de `knowledge-base/03_actores_y_roles.md`:
 * la autoridad real de acceso vive en el servidor (RN-30); esto es solo UX —
 * la capa cliente muestra como «sin permiso» lo que la matriz no incluye.
 */
import type { Rol } from './tipos';

/** Sección de navegación: una entrada por pantalla del shell. */
export interface SeccionNavegacion {
  /** Identificador estable (también clave del registry de vistas). */
  readonly id: string;
  /** Ruta hash sin `#` (p. ej. `/agenda`). */
  readonly ruta: string;
  readonly etiqueta: string;
  /** Roles con acceso según la matriz RBAC. */
  readonly roles: readonly Rol[];
  /** Change del roadmap que entrega la vista. */
  readonly change: string;
  /**
   * ¿La pantalla ya está construida? Las que no, no se muestran (ni menú, ni
   * panel, ni ruta) hasta que su change esté hecho: al terminarlo, poner `true`.
   */
  readonly disponible: boolean;
}

/** Todas las secciones planificadas, en el orden en que aparecen en la navegación. */
export const SECCIONES_PLANIFICADAS: readonly SeccionNavegacion[] = [
  {
    id: 'inicio',
    ruta: '/inicio',
    etiqueta: 'Panel',
    roles: ['ADMIN', 'ASISTENTE'],
    change: '—',
    disponible: true,
  },
  {
    id: 'agenda',
    ruta: '/agenda',
    etiqueta: 'Agenda',
    roles: ['ADMIN', 'ASISTENTE'],
    change: 'C-11 agenda-ui',
    disponible: true,
  },
  {
    id: 'pacientes',
    ruta: '/pacientes',
    etiqueta: 'Pacientes',
    roles: ['ADMIN', 'ASISTENTE'],
    change: 'C-08 pacientes-ui',
    disponible: true,
  },
  {
    id: 'fichas',
    ruta: '/fichas',
    etiqueta: 'Fichas clínicas',
    roles: ['ADMIN', 'ASISTENTE'],
    change: 'C-17 clinica-ui',
    disponible: false,
  },
  {
    id: 'presupuestos',
    ruta: '/presupuestos',
    etiqueta: 'Presupuestos',
    roles: ['ADMIN', 'ASISTENTE'],
    change: 'C-23 presupuestos',
    disponible: false,
  },
  {
    id: 'caja',
    ruta: '/caja',
    etiqueta: 'Caja',
    roles: ['ADMIN'],
    change: 'C-22 caja-ui',
    disponible: false,
  },
  {
    id: 'usuarios',
    ruta: '/usuarios',
    etiqueta: 'Usuarios',
    roles: ['ADMIN'],
    change: 'C-09 usuarios-admin',
    disponible: false,
  },
  {
    id: 'auditoria',
    ruta: '/auditoria',
    etiqueta: 'Auditoría',
    roles: ['ADMIN'],
    change: 'C-18 auditoria-consulta',
    disponible: false,
  },
  {
    id: 'configuracion',
    ruta: '/configuracion',
    etiqueta: 'Configuración',
    roles: ['ADMIN'],
    change: 'C-06 agenda-config',
    disponible: false,
  },
];

/** Secciones visibles: solo las pantallas ya construidas. */
export const SECCIONES: readonly SeccionNavegacion[] = SECCIONES_PLANIFICADAS.filter(
  (seccion) => seccion.disponible,
);

/** ¿La sección está dentro de la matriz del rol? (UX únicamente — RN-30 vive en el servidor). */
export function puedeAcceder(seccion: SeccionNavegacion, rol: Rol): boolean {
  return seccion.roles.includes(rol);
}

/** Sección por id, para el registro de vistas en `main.ts`. */
export function seccionPorId(id: string): SeccionNavegacion | undefined {
  return SECCIONES.find((seccion) => seccion.id === id);
}
