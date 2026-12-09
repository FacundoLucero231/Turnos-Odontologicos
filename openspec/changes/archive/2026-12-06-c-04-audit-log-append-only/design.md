# Design

## Context

- `auditoria_log` existe desde C-02 (`V001__schema.sql`) con sus 3 índices; el propio `V001` deja anotado que «la revocación de UPDATE/DELETE llega en C-04».
- Única escritura actual: `AuditoriaAuthRepository` (C-03), un INSERT aislado en un método privado `insertar(...)` con los eventos `LOGIN`, `LOGIN_FALLIDO`, `CAMBIO_PASSWORD`, `ACCESO_DENEGADO` y una rama explícita para `usuario_id = NULL` (evita la inferencia de `Types.NULL` en pgjdbc).
- El rol que usa la aplicación es el de `DB_USER` (`odonto_app`, ver `.env.example`), creado por `POSTGRES_USER` en `docker/docker-compose.yml` → **es superuser**, y es además **propietario** de `auditoria_log` (la creó). Consecuencias que condicionan todo el diseño: (a) un superuser ignora cualquier `REVOKE`, y (b) el propietario de una tabla no puede ser despojado de sus privilegios por `REVOKE` (los tiene implícitos). Un `REVOKE` «puro» sobre la tabla, por lo tanto, **no haría fallar** el UPDATE desde la sesión de la aplicación.
- Flyway corre con el mismo `DataSource` que la aplicación (una sola sesión `DB_USER`); ya aplicaron `V001` y `V002`, así que el cambio va en `V003` y **nunca** debe tocarse el checksum de una migración ya aplicada (spec `core-data-model`).
- Tests: integración contra PostgreSQL 16 real con `DatabaseTestSupport` (`@Transactional` + savepoint para violaciones esperadas); las violaciones `42501` no abortan la transacción, así que el patrón de savepoint sigue sirviendo.
- Motivación y alcance: ver `proposal.md` (Why / What Changes). Requisitos: specs `audit-log` (nueva) y `auth-rbac` (delta).

## Goals / Non-Goals

**Goals:**

- Que `UPDATE` y `DELETE` sobre `auditoria_log` fallen con SQLState `42501` **desde la sesión real de la aplicación** (no solo en teoría), manteniendo `INSERT` y `SELECT` operativos.
- Un único punto de escritura de auditoría (`AuditService`) reutilizable por auth (C-03 refactorizado), agenda (C-10) y clínica (C-15), con el contrato de `actor_tipo` y `usuario_id` nullable de la KB.
- Que la migración sea **idempotente y apta para la base dev existente** (el volumen `pgdata` ya está inicializado: los init-scripts de Docker no vuelven a correr).
- Cero cambios de API y cero cambios en el contrato de variables de entorno (spec `deployment`).

**Non-Goals:**

- La consulta de auditoría del admin (`GET` de trazabilidad, C-18) — aquí solo se garantiza que `SELECT` funciona.
- Auditar en sí los accesos a ficha clínica ni transiciones de turno en producción de esos eventos (C-10/C-15 consumen los helpers; este change solo los entrega listos y probados).
- Retención/purga del log, cifrado en reposo del log (SU-07) y exportación de auditoría (C-19).
- Cambiar `docker/docker-compose.yml`, `.env.example` o la lista de variables de entorno de la spec `deployment`.

## Decisions

### D1 — Append-only efectivo: la migración V003 quita superuser al rol de aplicación y transfiere la propiedad de la tabla

**Elegido:** `V003__audit_log_append_only.sql`, en este orden (todo en una transacción, que es el comportamiento por defecto de Flyway):

1. `CREATE ROLE odonto_owner NOLOGIN` y `CREATE ROLE odonto_admin LOGIN SUPERUSER PASSWORD '${db_password}'` (ambos con manejo de `duplicate_object` para que re-ejecutar sobre una base ya parcheada no falle; la contraseña llega por placeholder — los placeholders de Flyway **no** se reemplazan dentro de cadenas dollar-quoted, por eso solo aparecen en sentencias superiores).
2. `ALTER TABLE auditoria_log OWNER TO odonto_owner` — hecho **mientras el rol de la sesión todavía es superuser**, porque sin propiedad no se pueden revocar los privilegios implícitos del dueño; seguido de `REVOKE ALL ON auditoria_log FROM PUBLIC`.
3. Recrear el rol de la aplicación **sin superuser** («Desviación de D1» abajo) y transferirle la propiedad del resto de las tablas de `public`. **Excepción: `flyway_schema_history` queda fuera del loop** — un `ALTER TABLE … OWNER` exige `AccessExclusiveLock` y la propia conexión de Flyway mantiene `AccessShareLock` sobre esa tabla (más el advisory lock de migración) durante toda la migración, lo que la auto-bloquearía para siempre (diagnosticado con `pg_locks` + thread dump; un `GRANT` sobre la misma tabla sí es compatible con `AccessShareLock`, verificado con `lock_timeout=3s`). La tabla queda propiedad de la bootstrap `NOLOGIN` y el rol de la aplicación recibe `GRANT SELECT, INSERT, UPDATE, DELETE` explícito (Flyway necesita leer/escribir su historial).
4. `ALTER ROLE <rol> WITH LOGIN NOSUPERUSER PASSWORD '${db_password}'` + `GRANT USAGE, CREATE ON SCHEMA public` + `GRANT INSERT, SELECT ON auditoria_log` al rol de `DB_USER`.
5. **Terminar las sesiones pre-migración** (`pg_sleep` para que Hikari termine de llenar el pool + `pg_terminate_backend` sobre los demás `client backend` de la base, excepto la propia sesión y quien tenga el advisory lock de Flyway): esas conexiones siguen autenticadas como la bootstrap renombrada, que todavía es SUPERUSER (ver Desviación), e ignorarían el `REVOKE`. Corre con sesión `odonto_admin` y el rol viejo ya renombrado, así que toda conexión abierta a partir de ahí nace como la rol nueva SIN superuser.
6. `SET SESSION AUTHORIZATION <DB_USER>` **como última sentencia** — sin esto la conexión terminaría como `odonto_admin` (superuser) y el `REVOKE` no tendría efecto, porque un superuser ignora los privilegios de objeto.

**Desviación de D1 (paso 4 original: `ALTER ROLE CURRENT_USER NOSUPERUSER`):** PostgreSQL 16.16 rehúsa quitar `SUPERUSER` al usuario bootstrap de initdb (`OID 10` = `POSTGRES_USER`) — «The bootstrap user must have the SUPERUSER attribute» — y el chequeo sigue aplicando aunque el rol se renombre. Por eso V003 renombra el bootstrap a `<DB_USER>_bootstrap` (`NOLOGIN`, inalcanzable por login) y crea un rol nuevo SIN superuser con el mismo nombre. El resultado es equivalente al de D1: la sesión real de la aplicación no es superuser; `odonto_admin` queda como break-glass («Red de seguridad»). Consecuencia: la bootstrap conserva `SUPERUSER` pero es `NOLOGIN`, solo alcanzable desde `odonto_admin` — sin escalada; de ahí la necesidad del paso 5.

**Por qué sobre las alternativas:**

- *`REVOKE UPDATE, DELETE` solo* → inútil: el rol es superuser y es dueño de la tabla (ver Context). Fallaría silenciosamente en dev (el UPDATE «funcionaría») y el test lo detectaría recién al correr.
- *Trigger `BEFORE UPDATE OR DELETE … RAISE EXCEPTION`* → funciona incluso contra superuser, pero **no satisface DD-07**, que exige el privilegio revocado a nivel de base de datos, y enmascararía el `42501` real. Se descarta (podría sumarse después como defensa en profundidad, sin reemplazar el `REVOKE`).
- *Init-script de Docker que crea un usuario no-superuser* → los init-scripts solo corren en la **primera** inicialización del volumen; la base dev ya existe y no los ejecutaría, dejando el requisito sin efecto donde más se prueba.
- *Dos usuarios (DDL superuser + DML restringido) con `spring.flyway.user`* → arquitectura más limpia, pero exige grants sobre todo el esquema + `ALTER DEFAULT PRIVILEGES`, una variable de entorno nueva (rompe la spec `deployment`) y no aporta al alcance de C-04. Descartado por velocidad (regla 11 / DD-08).

**Red de seguridad (misma migración):** `CREATE ROLE odonto_admin LOGIN SUPERUSER PASSWORD …` usando el placeholder de Flyway `spring.flyway.placeholders` con la variable existente `DB_PASSWORD` (ningún valor en el repo). Sin ella, al quitar superuser al único rol con ese atributo **no quedaría ningún superuser en el clúster** y restaurarlo exigiría modo single-user del contenedor. `odonto_admin` es cuenta de DBA (break-glass), no de la aplicación: DD-07/RN-31 restringen el privilegio **de la aplicación**, y un DBA con acceso al volumen siempre puede alterar los datos — limitación aceptada y documentada.

### D2 — `AuditService` compartido en `infrastructure/persistence`

**Elegido:** clase `AuditService` (Spring `@Service`) con un único método de escritura `registrar(actor, accion, recurso, recursoId, detalle)` (el `register(...)` del scope en `CHANGES.md` es pseudocódigo; se nombraba en español para mantener la convención del codebase — `registrarEvento`, `registrarAccesoDenegado`, regla 15), más:

- enum `ActorTipo { USUARIO, PACIENTE_TOKEN, SISTEMA }` → se persiste como **literal SQL / `?::text`** (la columna es `TEXT`; no se binda un enum de Java — gotcha pgjdbc conocido en el proyecto).
- `usuario_id` con la misma rama explícita `NULL`/`?` que ya usa `AuditoriaAuthRepository` (evita la inferencia de `Types.NULL`).
- `detalle` serializado con el `ObjectMapper` de Spring y casteado `?::jsonb` (patrón de C-03); `fecha` la pone la base (`DEFAULT now()`).
- Constantes de acción/recurso compartidas: `TURNO_ESTADO`, `FICHA_LEE`, `FICHA_EDITA`, `ACCESO_DENEGADO`, `LOGIN`, `LOGIN_FALLIDO`, `CAMBIO_PASSWORD` + `recurso` (`turno`, `ficha_clinica`, `AUTH`).
- **Sin** métodos de UPDATE/DELETE: la API del servicio es a propósito de solo-escritura (lo verifica un escenario del spec).

**Alternativas descartadas:** seguir insertando en cada repositorio (mata la consistencia y duplica el cast `jsonb`); un `JPA Listener`/interceptor de entidades (la auditoría debe cubrir también accesos que no pasan por entidades y el proyecto usa JDBC, no JPA).

**Transactionalidad:** INSERT síncrono en la transacción de la operación de negocio. Ventaja: el registro se committea junto con el cambio (o se revierte con él). Limitación conocida en «Risks».

### D3 — Helpers de dominio en el propio `AuditService`

**Elegido:** dos métodos de conveniencia sobre `registrar(...)`:

- `auditarTransicionTurno(turnoId, estadoAnterior, estadoNuevo, usuarioId)` → `accion = TURNO_ESTADO`, `recurso = turno`, `recurso_id = turnoId`, detalle JSONB con `{antes, despues}`.
- `auditarFicha(accion, fichaId, usuarioId, ip)` con `accion ∈ {FICHA_LEE, FICHA_EDITA}` → `recurso = ficha_clinica`.

**Por qué:** el scope de C-04 pide el helper «listo para consumir desde C-10/C-15»; si cada consumidor armara el `detalle` a mano, se divergirían los formatos y la C-18 (consulta) tendría que interpretar N dialectos. Los helpers garantizan un único shape. *Alternativa:* solo constantes de acción y dejar el `detalle` a cada consumidor — más flexible pero con formato sin contrato; descartado.

### D4 — Refactor de C-03 sin cambio de comportamiento

`AuditoriaAuthRepository` conserva su API pública (`registrarEvento`, `registrarAccesoDenegado` y las constantes `ACCION_*`), pero su `insertar(...)` privado pasa a delegar en `AuditService.registrar(...)` con `ActorTipo.USUARIO`; el serializador de detalle se elimina si queda duplicado. De este modo **ningún llamador ni test de C-03 cambia**: solo se reemplaza el mecanismo (spec delta `auth-rbac`).

### D5 — Tests

Nueva clase de integración (p. ej. `AppendOnlyAuditoriaIntegrationTest`) con `DatabaseTestSupport` sobre la sesión real de la aplicación:

1. `UPDATE` sobre una fila existente → `esperarViolacion(..., "42501", …)` y la fila queda intacta.
2. `DELETE` → `esperarViolacion(..., "42501", …)` y la fila queda intacta.
3. `INSERT` válido → persiste; `SELECT` por `(usuario_id, fecha)` y por `(recurso, recurso_id)` devuelve lo insertado.
4. `AuditService.registrar` con `SISTEMA` y con `PACIENTE_TOKEN` → fila con `usuario_id` NULL; con `USUARIO` → conserva el id.
5. Helpers `TURNO_ESTADO` y `FICHA_LEE`/`FICHA_EDITA` → filas con `recurso`, `recurso_id` y `detalle` `{antes, despues}` esperados.
6. Regresión: los tests existentes de auditoría de auth (`AuthAuditIntegrationTest`, `AutorizacionRbacIntegrationTest`, `AuthPasswordChangeIntegrationTest`) siguen verdes tras el refactor.

Nota: la revocación es permanente (no transaccional), mientras que los fixtures de test se revierten por transacción — ninguna interferencia; el intento de `UPDATE` bajo savepoint se restaura limpio (`42501` no aborta la transacción).

## Risks / Trade-offs

- [Perder superuser bloquea futuras migraciones que lo exigen (`CREATE ROLE`, `CREATE EXTENSION` no trusted, `ALTER SYSTEM`)] → D1 deja `odonto_admin` (break-glass) documentado; además, las extensiones que C-10 pueda necesitar (p. ej. `pgcrypto` para `token_autogestion`) se crean **trusted** o con `odonto_admin`. Revisar este punto en cada migración nueva que pida superuser.
- [Si V003 falla a mitad, Flyway aborta el arranque (spec `core-data-model`: falla si la migración no aplica)] → el script es corto, ordenado y sin dependencias externas; rollback manual = correr el `REVOKE` inverso conectando como `odonto_admin` (`DB_PASSWORD` ya en `.env`) y, si hiciera falta, `ALTER ROLE odonto_app SUPERUSER`.
- [`odonto_admin` (DBA) sí puede alterar el log] → inherentemente aceptado: DD-07/RN-31 restringen a **la aplicación** («la aplicación solo tiene privilegio de INSERT», KB 08); el acceso de DBA al volumen es equivalente a leer el archivo de datos.
- [Auditoría en la misma transacción: un rollback de la operación de negocio borra también su registro de auditoría] → aceptado para MVP (velocidad, DD-08); los eventos que deben sobrevivir por sí solos (login fallido, acceso denegado) ya se registran en su propio contexto. Un outbox asíncrono queda fuera (Non-Goals).
- [El service queda como único punto de fallo de escritura: si `registrar(...)` lanza, puede romper la operación de negocio] → decisión deliberada (mejor fallar a no auditar, coherente con «auditar es el default»); el INSERT es simple y sin dependencias externas. Si en C-15/C-18 se vuelve costoso, revisar.
- [Cambiar `DB_USER`/permisos en una base con datos reales] → la migración es idempotente y reversible vía `odonto_admin`; el alcance actual es dev sin cliente piloto (fase cero).

## Migration Plan

1. Crear `backend/src/main/resources/db/migration/V003__audit_log_append_only.sql` con las sentencias de D1 en el orden indicado.
2. `spring.flyway.placeholders.db_password` (y el placeholder correspondiente al rol si se prefiere parametrizarlo) en `application.yml`, tomando `DB_PASSWORD`/`DB_USER` de las variables ya existentes.
3. Arranque local (`docker compose … up -d` + `gradlew bootRun`): Flyway aplica V003 y el health check sigue en 200 (spec `deployment`).
4. Tests de integración nuevos + regresión de C-03.
5. **Rollback:** `V004` inverso no es automático (requiere superuser) → procedimiento manual documentado arriba con `odonto_admin`; en la base dev sin datos, también es válido recrear el volumen y re-correr Flyway.

## Open Questions

Ninguna que cambie los specs, el enfoque o el desglose de tareas. (El nombre exacto de `V003` y de las constantes se confirma al implementar; no altera el contrato.)
