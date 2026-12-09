# Design

## Context

Motivación: ver `proposal.md`. Requisitos: `specs/pacientes-ui/spec.md`.

- Frontend vanilla TS + Vite (DD-01), `tsconfig` estricto, `any` prohibido, sin runner de tests de frontend (verificación: `tsc --noEmit`, ESLint, Prettier y prueba manual en navegador).
- Piezas existentes: `api-client/cliente-api.ts` (`obtener`, `enviar`, `enviarIdempotente` con `clave_externa`, CSRF, `ErrorApi` con `codigo` y `extra`), router por hash con guard de rol, `navegacion.ts` con flag `disponible`, `sesion.ts` con el rol del usuario.
- C-11 (agenda, en curso) ya tiene su propio buscador + alta rápida de paciente dentro del diálogo de turno, acoplado a `FuenteAgenda` (incluye la fuente demo).
- API de C-05 (archivada, decisiones 1–11 y D12/D13): JSON `snake_case`; `GET /api/pacientes` paginado (`contenido`, `pagina`, `tamano`, `total`; `buscar`, `pagina`, `tamano`, `incluirInactivos`) con cada consulta auditada `PACIENTE_BUSCA`; `GET /{id}` auditado `PACIENTE_LEE`; `PUT` reemplaza todos los campos editables; `DELETE` baja lógica (204); `POST /{id}/reactivar` (200); `GET /consentimiento-vigente` (`version`, `texto`; 409 si no hay).

## Goals / Non-Goals

**Goals:** pantalla completa de pacientes para el personal; reutilizar el cliente API y extraer el acceso a pacientes a un servicio compartido.

**Non-Goals:** datos clínicos (C-17); registro formal de derechos del titular/exportación (C-19); catálogo de obras sociales (C-24, aquí texto libre); cambios en backend; reemplazar el selector de la agenda.

## Decisions

### D1 — Una sola vista con tres paneles (listado, detalle, formulario)

`views/pacientes.ts` monta el listado y, en el mismo contenedor, alterna entre detalle y formulario (alta/edición). Sin sub-rutas `#/pacientes/{id}`: el router resuelve rutas exactas y un deep link a un paciente dispararía una lectura auditada al recargar. **Alternativa**: sub-rutas con parámetro — requiere extender el router (C-07) sin necesidad en el MVP.

### D2 — Servicio compartido `services/pacientes.ts`

Funciones puras sobre `cliente-api`: `buscarPacientes`, `obtenerPaciente` (detalle), `crearPaciente` (idempotente), `actualizarPaciente`, `darDeBajaPaciente`, `reactivarPaciente`, `obtenerConsentimientoVigente`, más el adaptador `pacienteResumenDeApi`. `fuenteAgendaReal` delega en ellas con los mismos endpoints y parámetros (búsqueda de 10 resultados, misma acción de idempotencia) — el comportamiento de la agenda no cambia. Tipos del detalle en `shared/tipos-pacientes.ts`; `PacienteResumen` sigue en `tipos-agenda.ts`.

### D3 — El formulario completo no reemplaza al alta rápida de la agenda

El alta rápida de C-11 vive dentro del `<form>` del diálogo de turno, depende de `FuenteAgenda` (y de la fuente demo) y solo pide los datos mínimos (US-002). Extraerla a un `components/paciente-selector` cambiaría la agenda mientras C-11 está en curso; se deja como está y el `paciente-selector` que lista `CHANGES.md` se considera cubierto por el selector de C-11. La vista de pacientes tiene su formulario completo (todos los campos + edición).

## Decisiones (2026-12-08)

Governance BAJO; tomadas con la opción conservadora coherente con la KB y C-05:

1. **Listado inicial**: al abrir la sección se pide la primera página (tamaño por defecto del servidor, 20) de activos — una consulta auditada por apertura, aceptable; no se repite al volver del detalle si no cambió nada.
2. **Búsqueda**: mínimo 2 caracteres y debounce de 300 ms (C-05 D10); vaciar el buscador vuelve al listado completo. Respuestas viejas se descartan con un contador de carga.
3. **Paginación**: anterior/siguiente con «Página N de M»; sin selector de tamaño (configurable en el servidor, regla dura 18).
4. **«Incluir dados de baja»**: visible para ADMIN y ASISTENTE (ambos tienen lectura según la matriz); los inactivos se marcan «Dado de baja».
5. **Baja/reactivación**: botones solo para ADMIN (UX; el servidor responde 403 a ASISTENTE de todos modos). La baja pide confirmación inline (segundo botón «Confirmar baja»), sin `window.confirm`.
6. **Consentimiento**: casilla en alta y edición; el texto vigente se muestra en un `<details>` desplegable cargado de `GET /api/pacientes/consentimiento-vigente`; si responde 409 se avisa «texto no configurado» y se deshabilita la casilla (otorgarlo daría 409) sin bloquear el alta. Retirar un consentimiento ya otorgado se permite (la API lo soporta) con un aviso de lo que implica.
7. **DNI duplicado**: activo ⇒ «Ver ese paciente»; inactivo ⇒ ADMIN ve «Reactivar ese paciente», ASISTENTE ve «pedile a un administrador que lo reactive».
8. **Modo demo** (`npm run dev:demo`): la sección muestra un aviso y no llama a la API (la demo no tiene sesión real; un 401 cerraría la sesión demo).
9. **Presentación**: lista de tarjetas/filas (mobile-first, sin tabla con scroll horizontal); botones `btn` (primario) y `btn btn--contorno` sobre superficies claras. Datos siempre por `textContent` (sin inyección de HTML).
10. **Fecha de nacimiento**: `<input type="date">` (ISO `YYYY-MM-DD`, lo que acepta la API); fechas de consentimiento formateadas en `America/Argentina/Buenos_Aires`.

## Risks / Trade-offs

- [Volumen de auditoría por listado/búsqueda] → mínimo de caracteres, debounce y sin recarga innecesaria del listado.
- [El formulario completo y el alta rápida de la agenda divergen] → ambos usan el mismo servicio y las mismas claves de `campos`; unificarlos queda para cuando C-11 cierre.
- [Sin tests automatizados de frontend] → verificación con `tsc`/ESLint/Prettier y recorrido manual contra el backend real (deuda aceptada DD-08; no toca DD-06/DD-07).
- [PUT de reemplazo completo] → el formulario de edición siempre envía todos los campos precargados del detalle, así un campo no mostrado no se borra.

## Migration Plan

Solo frontend: se despliega con el build estático. Rollback: volver `disponible: false` en `navegacion.ts`.
