# Tasks — C-26 profesionales

## 1. Esquema (V006)

- [ ] 1.1 RED/GREEN: test de esquema `ProfesionalesSchemaIntegrationTest` (usuario_id nullable, `nombre` y `clave_externa` presentes, índice único `uq_profesional_clave_externa`, backfill de nombre, sin `tenant_id`) + `V006__profesionales.sql` — verificar con `gradle-locked test --tests '*ProfesionalesSchema*'`.

## 2. API de profesionales (backend)

- [ ] 2.1 RED/GREEN/TRIANGULATE: alta idempotente (`POST /api/profesionales`: 201, reintento 200 mismo id, 400 sin nombre, 400 sin clave, auditoría `CONFIG_ALTA`) — `ProfesionalApiIntegrationTest`.
- [ ] 2.2 RED/GREEN/TRIANGULATE: edición, baja y reactivación por `PUT` (200, `CONFIG_EDITA` con antes/después, 404 inexistente, fila nunca borrada) — mismo test.
- [ ] 2.3 RED/GREEN: listado con filtro `activo` y detalle — mismo test.
- [ ] 2.4 RED/GREEN: RBAC — ASISTENTE 403 `ACCESO_DENEGADO` en GET/POST/PUT sin cambios, sin sesión 401 (`ProfesionalRbacIntegrationTest`); prefijo en `AutorizacionRbacFilter`.
- [ ] 2.5 RED/GREEN: la agenda lista profesionales activos sin usuario con su nombre propio y excluye los dados de baja (`TurnoRepository.profesionalesActivos` con `LEFT JOIN` + `COALESCE`).
- [ ] 2.6 REFACTOR + `spotlessApply`/`spotlessCheck` verdes; suite completa `test` verde (fallos ajenos reportados aparte).

## 3. Frontend «Profesionales»

- [ ] 3.1 `services/profesionales.ts` (listar, crear idempotente, editar, horarios listar/crear/editar) tipado sin `any` — verificar con `npx tsc --noEmit`.
- [ ] 3.2 `views/profesionales.ts` + `shared/profesionales.css`: listado activos/inactivos, «+ Añadir médico», edición, baja/reactivar con confirmación y editor semanal (D8) — verificar con `npx tsc --noEmit`.
- [ ] 3.3 Registrar la sección en `shared/navegacion.ts` (solo ADMIN) y `main.ts` — verificar con `npx tsc --noEmit`, `npx eslint .`, `npx prettier --check .`.

## 4. Documentación

- [ ] 4.1 Entrada C-26 en `CHANGES.md` y nota del desvío en `knowledge-base/04_modelo_de_datos.md §Profesional`; `openspec validate --strict c-26-profesionales` verde.

## Workflow follow-up

- Coordinador: rebuild del jar, reinicio del backend (V006) y verificación manual como ADMIN en `/profesionales`.
- `/opsx:archive c-26-profesionales` cuando la responsable lo valide.
