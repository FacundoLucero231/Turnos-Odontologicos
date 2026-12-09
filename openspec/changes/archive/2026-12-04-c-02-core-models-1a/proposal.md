# Proposal

## Why

C-01 dejó el monolito scaffoldeado con Flyway inicializado pero **sin una sola migración**: no existe esquema, ni seed, ni constraints que garanticen las reglas de negocio de la Fase 1a (idempotencia RN-13, anti-solapamiento RN-01, máquina de estados RN-08, auditoría RN-31). **C-02 core-models-1a** es el GATE 2 del camino crítico: sin las 12 tablas y su seed, C-03 (auth), C-04 (auditoría) y toda la Fase 1a no pueden implementarse. PQ-08 quedó resuelta (2026-12-04, DD-09: single-tenant puro, sin `tenant_id`), por lo que el change está desbloqueado.

## What Changes

- **Migración `V001` (Flyway)**: crea las 12 tablas de la Fase 1a — `usuario`, `paciente`, `profesional`, `horario_profesional`, `bloqueo_agenda`, `prestacion`, `turno`, `recordatorio`, `auditoria_log`, `ficha_clinica`, `odontograma_estado`, `evolucion` — con PK, FKs según el ERD de `04_modelo_de_datos.md`, índices y enums; **sin ningún campo `tenant_id`** (DD-09 / PQ-08 resuelta).
- **Constraints de integridad**: UQ `usuario.email`; UQ `turno.clave_externa` (idempotencia RN-13); UQ `turno.token_autogestion`; índice único anti-solapamiento `(profesional_id, fecha_hora_inicio)`; CHECK/enum de estados de turno `RESERVADO | CONFIRMADO | ATENDIDO | AUSENTE | CANCELADO` (RN-08).
- **`auditoria_log`**: índices `(recurso, recurso_id)`, `(fecha)`, `(usuario_id, fecha)`; la revocación de UPDATE/DELETE es de C-04 (fuera de alcance aquí, documentado).
- **Seed idempotente** (re-ejecutable sin duplicar): usuario ADMIN provisorio con cambio obligatorio en primer login, enum de roles ADMIN/ASISTENTE, 6 prestaciones base con duraciones, horarios por defecto (L-V 09:00-18:00, S 09:00-13:00), parámetros de agenda configurables (anticipación, ventana de cancelación, gracia, cierre de caja, recordatorio 24h/3h) y texto de consentimiento Ley 25.326 versionado.
- **Tests**: restricciones UNIQUE aplican en BD; seed re-ejecutable sin duplicados; máquina de estados representada en CHECK/enum; migración aplica limpia desde cero.
- No hay breaking changes: el esquema es nuevo (no existen tablas ni datos previos).

## Capabilities

### New Capabilities

- `core-data-model`: esquema persistente de la Fase 1a — las 12 tablas con sus tipos, PK/FK e índices, single-tenant (sin `tenant_id`) y consistencia con el ERD de la KB; contrato que consumen todos los changes posteriores.
- `agenda-data-integrity`: integridad del dominio agenda/turnos en la base de datos — idempotencia de creación (`clave_externa` UQ, RN-13), token de autogestión único (RN-32), prevención de solapamiento por profesional (índice único, soporte de RN-01) y máquina de estados del turno representada como enum/CHECK (RN-08).
- `initial-seed-data`: seed idempotente y datos de arranque del consultorio — usuario ADMIN provisorio, roles, prestaciones base, horarios por defecto, parámetros de agenda configurables (PQ-07) y texto de consentimiento Ley 25.326 versionado (RN-23), re-ejecutable sin duplicar filas.

### Modified Capabilities

- Ninguna — `openspec list --specs` solo muestra `health-check` y `deployment` (C-01), cuyos requisitos no cambian con este change.

## Impact

- **Código**: nueva migración `backend/src/main/resources/db/migration/V001__...sql` (+ scripts de seed si se separan); primera carga real de Flyway; sin cambios en controladores ni frontend.
- **APIs**: ninguna superficie nueva (la API REST arranca en C-03); el cambio solo afecta persistencia.
- **Dependencias**: PostgreSQL 16 ya operativo (C-01), Flyway ya en classpath; no se agregan dependencias nuevas.
- **Sistemas**: ninguno externo; la BD es el único sistema tocado.
- **Cumplimiento**: DD-06/DD-07 — el diseño de `auditoria_log` y la idempotencia de turnos se materializan desde el MVP; DD-09 (sin `tenant_id`) se respeta en toda la migración.
- **Roadmap**: desbloquea `C-03 auth-rbac` (GATE 2); governance CRITICO, depende de C-01.
