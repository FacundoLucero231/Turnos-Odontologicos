# Proposal

## Why

DD-07 / RN-31 exigen una auditoría **append-only desde el MVP** (exenta de deuda técnica, Ley 25.326): hoy la tabla `auditoria_log` existe pero **nadie tiene revocado UPDATE/DELETE** — el rol de la aplicación (`odonto_app`, creado por `POSTGRES_USER` como *superuser*) puede alterar o borrar el log — y la única escritura del sistema es un INSERT disperso en `AuditoriaAuthRepository` (C-03), sin servicio compartido para que C-10/C-15 auditen transiciones de `Turno` y accesos a `FichaClinica`. **C-04 audit-log-append-only** cierra el dominio de auditoría y es GATE 4: desbloquea C-05, C-06, C-15, C-18 y C-21.

## What Changes

- **Append-only efectivo en PostgreSQL**: migración Flyway nueva que revoca `UPDATE`/`DELETE` sobre `auditoria_log` a nivel de base de datos para la sesión de la aplicación, manteniendo `INSERT` (y `SELECT` para las consultas de trazabilidad de C-18). Como el rol que corre la app es *superuser* hoy (los privilegios de superuser no se pueden revocar), la migración también debe dejar al rol de aplicación **sin superuser** y transferir la propiedad de la tabla a un rol sin login — mecanismo exacto y orden de sentencias, en `design.md`.
- **`AuditService` compartido** en `infrastructure/persistence`: registro único `register(actor_tipo, accion, recurso, recurso_id, detalle)` con actor `USUARIO | PACIENTE_TOKEN | SISTEMA` y `usuario_id` nullable (NULL para sistema o paciente por token), detalle JSONB antes/después resumido (KB `08_arquitectura_propuesta.md` §Idempotencia y auditoría append-only).
- **Helpers de auditoría de dominio** listos para consumir desde C-10/C-15: transiciones de turno (`TURNO_ESTADO`) y accesos a ficha clínica (`FICHA_LEE`, `FICHA_EDITA`) (RN-31, flujo 5).
- **Refactor de C-03**: `AuditoriaAuthRepository` deja de insertar directo y pasa sus eventos (`LOGIN`, `LOGIN_FALLIDO`, `CAMBIO_PASSWORD`, `ACCESO_DENEGADO`) por el `AuditService`; sin cambio de comportamiento observable.
- **Tests**: `UPDATE` y `DELETE` sobre `auditoria_log` fallan (SQLState `42501`) desde la sesión de la aplicación; `INSERT` sigue funcionando; registro con `usuario_id` NULL para `SISTEMA`/`PACIENTE_TOKEN`.
- No hay breaking changes: ninguna superficie de API cambia; solo se endurece la BD y se unifica la escritura de auditoría.

## Capabilities

### New Capabilities

- `audit-log`: traza de auditoría append-only — revocación de `UPDATE`/`DELETE` a nivel de PostgreSQL sobre `auditoria_log`, contrato del `AuditService` compartido (actor `USUARIO | PACIENTE_TOKEN | SISTEMA`, `usuario_id` nullable) y helpers de auditoría de transiciones/accesos para los dominios agenda y clínica.

### Modified Capabilities

- `auth-rbac`: el requisito «Auditoría de accesos de login» dice que `LOGIN`/`LOGIN_FALLIDO` se registran «mediante INSERT directo (el servicio compartido y los privilegios append-only llegan en C-04)»; tras este change el registro se hace **mediante el `AuditService` compartido** con los privilegios append-only ya vigentes (el comportamiento — fila `LOGIN` con `usuario_id` y `LOGIN_FALLIDO` con `usuario_id` NULL sin contraseña — no cambia).

## Impact

- **Código**: nueva clase `AuditService` (+ enum/tipos de actor y constantes de acción) en `backend/src/main/java/com/globalodontologia/infrastructure/persistence/`; refactor de `AuditoriaAuthRepository` para delegar en él; tests nuevos de integración (`AppendOnlyAuditoriaIntegrationTest` o equivalente) con `DatabaseTestSupport` contra PostgreSQL 16 real.
- **Migración**: archivo nuevo en `backend/src/main/resources/db/migration/` (V003) con la revocación de privilegios; toca también `V001__schema.sql` solo como comentario si hiciera falta (nunca alterar un checksum ya aplicado — spec `core-data-model`).
- **BD / roles**: posible creación de rol sin login y `ALTER ROLE … NOSUPERUSER` del rol de aplicación; verificación de que el health check, Flyway y los tests siguen operativos (sin nueva variable de entorno — `DB_USER` sigue siendo el mismo).
- **APIs**: ninguna (0 endpoints nuevos o modificados).
- **Dependencias Gradle / externas**: ninguna; sin servicios externos.
- **Cumplimiento**: DD-07 (append-only para nadie, incluido admin), RN-31, RN-29/DD-06 (trazabilidad desde el MVP), RN-37 (el log es fuente para los derechos del titular).
- **Roadmap**: GATE 4 (junto con C-07) — desbloquea C-05 pacientes-api, C-06 agenda-config, C-15 ficha-clinica-api, C-18 auditoria-consulta y C-21 caja-movimientos-api. Governance **CRITICO**; depende de C-02 y C-03.
