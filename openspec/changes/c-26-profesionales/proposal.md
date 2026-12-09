# Proposal — C-26 profesionales

## Why

Hoy el consultorio no tiene forma de dar de alta, editar ni dar de baja a los médicos: la tabla `profesional` solo se puebla por seed (V002) o por SQL a mano, y cada profesional exige un `usuario` con email y contraseña aunque los profesionales **no inician sesión**. El responsable (Facundo) lo pidió el 2026-12-08 para poder operar la agenda multi-profesional; es un change **agregado fuera del roadmap original** (C-25 está retirado, C-26 es el próximo número libre).

## What Changes

- Migración **V006**: `profesional` gana `nombre` (texto) y `clave_externa` (idempotencia del alta, índice único); `usuario_id` pasa a **nullable** (el `UNIQUE` existente sigue rigiendo para los no nulos). Backfill de `nombre` desde `usuario.nombre`/`email`. Sin `tenant_id` (single-tenant, PQ-08).
- API REST nueva `/api/profesionales` (**solo ADMIN**, recurso `CONFIGURACION` de la matriz RBAC): listar (filtro `activo`), detalle, alta idempotente con `clave_externa`, edición y baja/reactivación lógica vía `activo` (nunca DELETE físico). Toda escritura auditada (`CONFIG_ALTA` / `CONFIG_EDITA` sobre `recurso = profesional`, append-only).
- La lista de profesionales de la agenda (`GET /api/turnos/...` → profesionales activos) pasa a mostrar `COALESCE(profesional.nombre, usuario.nombre, usuario.email)` con `LEFT JOIN`, de modo que los profesionales sin usuario aparecen en la agenda.
- Frontend: nueva sección **«Profesionales»** (solo ADMIN) con listado activos/inactivos, «+ Añadir médico», edición, baja/reactivación y editor de horario semanal que **reutiliza `/api/horarios` (C-06)**.

## Capabilities

### New Capabilities
- `profesionales`: administración de profesionales (alta idempotente, edición, baja/reactivación lógica, auditoría, RBAC solo ADMIN) y su modelo de datos sin cuenta de usuario obligatoria.
- `profesionales-ui`: pantalla «Profesionales» del shell para el ADMIN (listado, alta, edición, baja/reactivación y horarios semanales).

### Modified Capabilities
<!-- Ninguna a nivel requisito: la agenda sigue listando «profesionales activos»; solo cambia de dónde sale el nombre (detalle de implementación documentado en design.md). -->

## Impact

- **BD**: `backend/src/main/resources/db/migration/V006__profesionales.sql` (aditiva; V001–V005 intactas).
- **Backend**: `api/ProfesionalController` + request/response, `application/ProfesionalService`, `domain/Profesional`, `infrastructure/persistence/ProfesionalRepository`, `AuditService` (nuevo recurso `profesional`), `AutorizacionRbacFilter` (prefijo `/api/profesionales` → CONFIGURACION), `TurnoRepository.profesionalesActivos`.
- **Frontend**: `views/profesionales.ts`, `services/profesionales.ts`, `shared/profesionales.css`, `shared/navegacion.ts`, `main.ts`.
- **Governance**: MEDIO (lógica de negocio + RBAC/auditoría reutilizados, sin tocar auth).
- **Dependencias**: C-06 (horarios), C-10 (agenda/profesionales activos), C-07 (shell).
