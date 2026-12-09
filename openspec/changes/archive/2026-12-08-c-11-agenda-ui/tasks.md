# Tasks

> Actualización 2026-12-08: el change se implementó contra la **API real de C-10** (ya existe), sin el adaptador mock previsto en el plan original. Las tareas de mock (1.2–1.4) y de selección de fuente (1.5) quedan **reemplazadas**; la fuente es `services/agenda.ts` (`FuenteAgenda`: real sobre `cliente-api`, más una fuente demo en `agenda-demo.ts` solo con `npm run dev:demo`). Evidencia de código en `frontend/src/` (rutas abajo).

## 1. Contrato y adaptador de datos

- [x] 1.1 Tipos del contrato (`shared/tipos-agenda.ts`: Turno, Hueco, Prestación, Paciente, Profesional, Bloqueo, solicitudes) e interfaz `FuenteAgenda` con JSDoc (`services/agenda.ts`) + adaptadores tolerantes sin `any` (`shared/adaptadores-agenda.ts`). tsc estricto en verde.
- [x] 1.2 ~~Fixtures mock~~ — **reemplazada**: se usa la API real de C-10; la demo en memoria (`services/agenda-demo.ts`) cubre el modo visual.
- [x] 1.3 Lecturas reales: profesionales, prestaciones, turnos (diaria y semanal), disponibilidad, bloqueos, pacientes (servicio compartido de C-08).
- [x] 1.4 Escrituras reales: `crearTurno` (idempotente, `sobreturno`), cambio de estado (`services/turnos-estado.ts`), `reprogramarTurno` (idempotente), `crearBloqueo`. El anti-solapamiento vive solo en el servidor (regla 12).
- [x] 1.5 ~~Fábrica por `VITE_AGENDA_FUENTE`~~ — **reemplazada**: `fuenteAgenda` = demo solo con `MODO_DEMO`, real en cualquier otro caso.

## 2. Vista de agenda diaria y semanal (US-001)

- [x] 2.1 Vista diaria como línea de tiempo (`views/agenda.ts`): turnos con color y etiqueta por estado, huecos libres, bloqueos con motivo (ADMIN). Adaptación: lista cronológica en lugar de grilla posicionada por hora.
- [x] 2.2 Vista semanal (`Día | Semana`, lunes–domingo, días apilados, clic en el día abre la vista diaria), filtro por profesional y navegación por día/semana. Datos vía `fuente.obtenerTurnosSemana` (`GET /api/turnos?vista=semanal`).
- [x] 2.3 `#/agenda` ya registra la vista real en `main.ts` (roles ADMIN y ASISTENTE).
- [x] 2.4 Estilos mobile-first en `shared/agenda.css`; verificado en navegador (viewport angosto) sin scroll horizontal.

## 3. Alta de turno (US-002)

- [x] 3.1 Diálogo «Dar turno» con búsqueda de paciente (C-08) y alta rápida, prestación con duración y profesional; no se envía sin paciente.
- [x] 3.2 Envío idempotente con `enviarIdempotente`/`clave_externa`, botón deshabilitado durante el envío y reintento ante corte de red con la misma clave (RN-13).
- [x] 3.3 409 `TURNO_SOLAPADO` muestra el turno en conflicto; éxito refresca la agenda; `duplicado = true` informa «ya creado». Sin lógica de solapamiento en `views/`.

## 4. Bloqueos, estados, reprogramación y sobreturno (US-003, US-004, US-005)

- [x] 4.1 «Bloquear horario» (`views/agenda-bloqueo.ts`, `POST /api/bloqueos`), visible solo para ADMIN; muestra 400 por campo/403/404; el bloqueo se pinta en la línea del día (`GET /api/bloqueos`, solo ADMIN).
- [x] 4.2 «Gestionar turno» (`views/agenda-acciones.ts`): Confirmar / Asistió / Ausente / Cancelar (con confirmación) vía `PATCH /api/turnos/{id}/estado`; 409/404 cierran el diálogo y refrescan. Verificado en navegador 2026-12-08.
- [x] 4.3 Reprogramar (`POST /api/turnos/{id}/reprogramar`): aviso de trazabilidad, nueva fecha + huecos del servidor, clave idempotente por (turno, horario), mensajes de 409 `TURNO_SOLAPADO`/`FUERA_DE_HORARIO`/`TURNO_EN_BLOQUEO`/`TURNO_NO_REPROGRAMABLE`; el original queda CANCELADO y el nuevo con etiqueta «Reprogramado». Verificado en navegador como asistente (turno de prueba 10/12 09:00 → 10:00).
- [x] 4.4 «Dar sobreturno» solo ADMIN (hora manual, `sobreturno: true`), etiqueta «Sobreturno» en el turno; el 403 se explica como «solo el administrador». **Pendiente de clic con ADMIN** (ver 5.5).

## 5. Verificación y cierre (reglas 14/16)

- [x] 5.1 `tsc --noEmit` 0 errores y ESLint 0 errores (2026-12-08). `vite build` no se corrió (solo bajo pedido).
- [x] 5.2 ESLint y `prettier --check` en verde.
- [x] 5.3 Sin `any`/`console.log` en `src/`; sin lógica de solapamiento en `views/` (el filtro de huecos ya pasados de hoy es solo presentación); `package.json` sin `dependencies`.
- [x] 5.4 `openspec validate --strict c-11-agenda-ui`: válido.
- [x] 5.5 Walkthrough en navegador: **hecho como ASISTENTE** (agenda diaria/semanal, alta, reprogramación, estados, controles ADMIN ocultos) y **como ADMIN por la responsable (2026-12-08)**: bloqueo creado y visible como «Bloqueado» (el hueco deja de ofrecerse) y sobreturno dado sobre el horario bloqueado (comportamiento esperado por RN-04 / design D8 de C-10: saltea horario/bloqueo, nunca el anti-solapamiento).
- [x] 5.6 Registrar evidencia en `CHANGES.md`: entrada actualizada y marcada `[x]` tras cerrar 5.5 con ADMIN (2026-12-08).

## 6. Integración con C-10 y C-08

- [x] 6.1 Adaptador REST sobre `cliente-api` (hecho; es la fuente por defecto). Verificado contra la API real como ASISTENTE: alta, estado, reprogramación, semanal.
- [x] 6.2 Selección de paciente: búsqueda + alta rápida sobre `services/pacientes.ts` de C-08 (D3 de C-08: cubre `paciente-selector`).

## Workflow follow-up

- Archivar el change (`openspec archive`) cuando la revisión del proyecto lo autorice, y verificar que el delta de `agenda-ui` quedó sincronizado en `openspec/specs/`.

## Nota — Demo visual (2026-12-08)

Demo visual (2026-12-08): vista de agenda con fuente demo (`npm run dev:demo`), pendiente conectar a C-10 real. Archivos: `frontend/src/views/agenda.ts`, `frontend/src/shared/agenda.css`, `frontend/src/services/agenda.ts` (interfaz `FuenteAgenda` + fuente real sobre C-10), `frontend/src/services/agenda-demo.ts`, `frontend/src/services/modo-demo.ts`, `frontend/src/shared/tipos-agenda.ts`, `frontend/src/shared/fechas.ts`; modificados `frontend/src/main.ts`, `frontend/src/services/sesion.ts`, `frontend/src/vite-env.d.ts`, `frontend/vite.config.ts`, `frontend/package.json`. Ninguna tarea de arriba se marca como hecha.
