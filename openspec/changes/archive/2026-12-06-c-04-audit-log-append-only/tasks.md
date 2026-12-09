# Tasks

## 1. Append-only en PostgreSQL (migración V003)

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V003__audit_log_append_only.sql` con el orden de design D1: `odonto_owner NOLOGIN` → `ALTER TABLE auditoria_log OWNER TO odonto_owner` → `REVOKE ALL … FROM PUBLIC` → `GRANT INSERT, SELECT` al rol de la sesión → `ALTER ROLE CURRENT_USER NOSUPERUSER` (último) + `odonto_admin` break-glass con placeholder de `DB_PASSWORD`; verificación: `gradlew bootRun` aplica V003 sin error (`Migrated to version 003`) y `GET /api/health` responde 200 con la base dev existente.
  - Evidencia (2026-12-06): `bootRun` → `Successfully validated 3 migrations` + `Current version of schema "public": 003` + `GET /api/health` → `200 {"status":"ok"}`; `flyway_schema_history` muestra `003 | audit log append only | success=t`. (Desviación registrada en design D1: PG16 rehúsa demover al bootstrap → rename + recreación, y `flyway_schema_history` queda fuera del loop de propiedad por auto-bloqueo + paso 5b de terminación de sesiones.)
- [x] 1.2 Parametrizar los placeholders de Flyway en `backend/src/main/resources/application.yml` (`spring.flyway.placeholders.*` desde `DB_USER`/`DB_PASSWORD` ya existentes); verificación: `grep` de `application.yml` confirma que no hay valores por defecto de secrets (spec `deployment`, escenario «Secrets sin valores por defecto») y el arranque aplica V003 usando el `.env` real.
  - Evidencia (2026-12-06): `grep` → `db_user: ${DB_USER}` / `db_password: ${DB_PASSWORD}` sin defaults; V003 aplicado con el `.env` real (90/90 tests + `bootRun`).
- [x] 1.3 Crear `AppendOnlyAuditoriaIntegrationTest` con `DatabaseTestSupport`: `UPDATE` sobre una fila → SQLState `42501` y fila intacta; `DELETE` → `42501` y fila intacta; `INSERT` válido persiste; `SELECT` por `(usuario_id, fecha)` y por `(recurso, recurso_id)` devuelve lo insertado; verificación: `gradlew test --tests '*AppendOnlyAuditoriaIntegrationTest'` en verde contra PostgreSQL 16 real.
  - Evidencia (2026-12-06): clase 4/4 en verde dentro de la suite completa (`updateSobreAuditoriaLogEsRechazadoCon42501`, `deleteSobreAuditoriaLogEsRechazadoCon42501`, `insertValidoPersisteYSeConsultaPorUsuarioYFecha`, `insertValidoSeConsultaPorRecursoYRecursoId`); suite total 90/90.

## 2. AuditService compartido

- [x] 2.1 Implementar `AuditService` en `infrastructure/persistence` con `registrar(actor, accion, recurso, recursoId, detalle)`, enum `ActorTipo {USUARIO, PACIENTE_TOKEN, SISTEMA}`, constantes de acción/recurso (`LOGIN`, `LOGIN_FALLIDO`, `CAMBIO_PASSWORD`, `ACCESO_DENEGADO`, `TURNO_ESTADO`, `FICHA_LEE`, `FICHA_EDITA`), `actor_tipo` como literal/`?::text`, `detalle` `?::jsonb` y rama explícita de `usuario_id = NULL`; verificación: test que registra con `USUARIO` (conserva `usuario_id`), `SISTEMA` y `PACIENTE_TOKEN` (`usuario_id` NULL, `fecha` de la base) en verde.
  - Evidencia (2026-12-06, TDD): RED → `compileTestJava` falla con 26 errores (`AuditService` no existe) → GREEN → `AuditServiceIntegrationTest` 8/8 en verde (incluye `registraConUsuarioConservaUsuarioId`, `registraConSistemaSinUsuarioId`, `registraConPacienteTokenSinUsuarioId` y `noExponeOperacionesDeModificacion`).
- [x] 2.2 Agregar los helpers de dominio `auditarTransicionTurno(...)` (recurso `turno`, `accion = TURNO_ESTADO`, detalle `{antes, despues}`) y `auditarFicha(...)` (`FICHA_LEE`/`FICHA_EDITA` sobre `ficha_clinica`); verificación: test que audita una transición `RESERVADO → CONFIRMADO` y una lectura/edición de ficha y aserta `recurso`, `recurso_id` y `detalle` en verde (contrato de spec `audit-log`).
  - Evidencia (2026-12-06): `auditarTransicionTurnoRegistraEstadoAnteriorYNuevo` (detalle `{antes=RESERVADO, despues=CONFIRMADO}`), `auditarFichaRegistraLectura`, `auditarFichaRegistraEdicion` y `auditarFichaRechazaAccionInvalida` en verde.

## 3. Refactor de C-03 sobre el servicio

- [x] 3.1 Hacer que `AuditoriaAuthRepository` delegue en `AuditService` (mantiene su API pública `registrarEvento`/`registrarAccesoDenegado` y las constantes `ACCION_*`; elimina el INSERT directo y el serializador duplicado) y actualizar su javadoc (ya no «llega en C-04»); verificación: `gradlew test --tests '*AuthAuditIntegrationTest' --tests '*AutorizacionRbacIntegrationTest' --tests '*AuthPasswordChangeIntegrationTest'` en verde sin cambios en los aserciones.
  - Evidencia (2026-12-06): refactor aplicado (CONSTANTES `ACCION_*` = alias de `AuditService`, `insertar(...)` delega en `AuditService.registrar` con `ActorTipo.USUARIO`, sin `JdbcTemplate`/`ObjectMapper` propios); safety net sin cambios en aserciones → `AuthAuditIntegrationTest` 3/3 + `AutorizacionRbacIntegrationTest` 7/7 + `AuthPasswordChangeIntegrationTest` 4/4 en verde.

## 4. Verificación integral y cierre

- [x] 4.1 Correr la suite completa contra PostgreSQL 16 (`gradlew test`); verificación: `BUILD SUCCESSFUL` sin tests fallidos ni pendientes (regregión de C-01/C-02/C-03 incluida).
  - Evidencia (2026-12-06): `gradlew test --rerun` → **BUILD SUCCESSFUL in 5m 8s**; reporte `build/test-results/test`: **25 clases, 98 tests, 0 failures, 0 errors, 0 skipped** (incluye `AppendOnlyAuditoriaIntegrationTest` 4/4, `AuditServiceIntegrationTest` 8/8, `AuthAuditIntegrationTest` 3/3, `AutorizacionRbacIntegrationTest` 7/7, `AuthPasswordChangeIntegrationTest` 4/4 + toda la regresión de C-01/C-02/C-03).
  - *Nota de entorno*: el primer intento del día falló 90/90 con `'url' must start with "jdbc"` — el daemon Gradle nuevo había arrancado sin `DB_URL` (los secrets llegan solo por env y **sin defaults**, spec `deployment`) y `docker compose` no estaba levantado. Corregido: `docker compose --env-file .env -f docker/docker-compose.yml up -d` (Postgres healthy) + `Get-Content ..\.env` cargado en la sesión antes de `gradlew --stop` y `gradlew test --rerun`.
- [x] 4.2 Aplicar formato/lint (regla 16): `gradlew spotlessApply` y `gradlew spotlessCheck`; verificación: `spotlessCheck` limpio.
  - Evidencia (2026-12-06): `gradlew spotlessApply spotlessCheck` → **BUILD SUCCESSFUL in 35s** (`spotlessJava` + `spotlessJavaApply` ejecutados, `spotlessJavaCheck` limpio, 0 violaciones).
- [x] 4.3 Registrar evidencia en `CHANGES.md` (sección `[C-04] audit-log-append-only`: marcar `[x]` con la evidencia de tests); verificación: el checkbox de C-04 aparece como completado con su evidencia.
  - Evidencia (2026-12-06): `CHANGES.md` → `[C-04] audit-log-append-only` figura `[x]` completado (2026-12-06) con 9/9 tareas, validación OpenSpec estricta y 98 tests en verde.

## Workflow follow-up

- Archivar el change (`openspec archive`) cuando la revisión del proyecto lo autorice, y verificar que los deltas de `audit-log` y `auth-rbac` quedaron sincronizados en `openspec/specs/`.
