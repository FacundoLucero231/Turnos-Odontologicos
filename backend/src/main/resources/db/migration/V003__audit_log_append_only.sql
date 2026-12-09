-- ---------------------------------------------------------------------------
-- C-04 audit-log-append-only — UPDATE/DELETE revocados a nivel de PostgreSQL
-- para la sesión de la aplicación (DD-07 / RN-31: auditoría append-only; el
-- privilegio está revocado para NADIE, incluido el admin de negocio).
--
-- Orden crítico (design.md D1) — todo corre en una transacción (Flyway corre
-- cada migración en una transacción y PostgreSQL soporta DDL transaccional):
--
--   1. odonto_owner (NOLOGIN): dueño de auditoria_log (sin sesión ni acceso).
--   2. odonto_admin (break-glass, LOGIN SUPERUSER) ANTES de apartar al rol de
--      la aplicación: sin él no quedaría una cuenta de DBA alcanzable.
--      La contraseña llega por placeholder de Flyway desde DB_PASSWORD.
--   3. ALTER TABLE … OWNER TO odonto_owner MIENTRAS la sesión todavía es
--      superuser (sin propiedad no se pueden revocar los privilegios
--      implícitos del dueño) + REVOKE ALL … FROM PUBLIC.
--   4. Recrear el rol de la aplicación SIN superuser («Desviación de D1»
--      más abajo) y transferirle la propiedad del resto de las tablas.
--   5. GRANT USAGE, CREATE ON SCHEMA public (PG16 no le da CREATE a PUBLIC) y
--      GRANT INSERT, SELECT sobre auditoria_log — al rol de DB_USER. Además
--      DML sobre flyway_schema_history (la propiedad NO se transfiere: ver
--      «Por qué flyway_schema_history queda fuera del loop» más abajo).
--   5b. Terminar las sesiones pre-migración que siguen autenticadas como la
--      rol bootstrap renombrada (conservan SUPERUSER): sin esto el pool
--      devolvería una conexión superuser que ignoraría el REVOKE.
--   6. SET SESSION AUTHORIZATION <DB_USER> como ÚLTIMA sentencia: la conexión
--      debe terminar como la rol de aplicación, nunca como odonto_admin.
--
-- Los nombres de rol de la aplicación NUNCA se hardcodean: adentro de los
-- bloques DO$$ se derivan de current_user (la sesión de Flyway = DB_USER) y
-- afuera se usan los placeholders ${db_user}/${db_password} (application.yml,
-- desde DB_USER/DB_PASSWORD — spec deployment: ningún valor en el repo).
-- Flyway NO reemplaza placeholders dentro de cadenas dollar-quoted, por eso
-- los placeholders solo aparecen en sentencias superiores.
--
-- Desviación de design.md D1 (paso 4 original: ALTER ROLE CURRENT_USER
-- NOSUPERUSER): PostgreSQL 16.16 REHÚSA quitar SUPERUSER al usuario bootstrap
-- de initdb (OID 10 = POSTGRES_USER) con
--   ERROR: permission denied to alter role
--   DETAIL: The bootstrap user must have the SUPERUSER attribute.
-- y ese chequeo sigue aplicando aunque el rol se renombre. Por eso el paso 4
-- renombra el bootstrap a <DB_USER>_bootstrap (NOLOGIN, inalcanzable por
-- login) y crea un rol nuevo SIN superuser con el mismo nombre. El resultado
-- es equivalente al de D1: la sesión real de la aplicación NO es superuser y
-- odonto_admin queda como break-glass documentado en D1 «Red de seguridad».
-- Consecuencia: odonto_bootstrap conserva SUPERUSER pero es NOLOGIN, por lo
-- que solo es alcanzable desde odonto_admin (que ya es superuser) — sin
-- escalada.
--
-- Idempotente: los DO capturan duplicate_object y el bloque de recreación solo
-- corre si el rol de la aplicación todavía es superuser (primera pasada).
-- Rollback manual (si hiciera falta): conectando como odonto_admin con
-- DB_PASSWORD → restaurar atributos/contraseña según design.md «Migration
-- Plan» paso 5.
-- ---------------------------------------------------------------------------

-- 1) Rol dueño sin login (no tiene sesión ni privilegios de acceso)
DO $$
BEGIN
  CREATE ROLE odonto_owner NOLOGIN;
EXCEPTION
  WHEN duplicate_object THEN
    NULL;
END $$;

-- 2) Cuenta de DBA break-glass (NO es de la aplicación: DD-07/RN-31 restringen
--    el privilegio de la aplicación; un DBA con acceso al volumen siempre puede
--    alterar los datos — limitación aceptada en design.md «Risks»).
--    CREATE idempotente SIN contraseña (los placeholders no se reemplazan
--    dentro de cadenas dollar-quoted).
DO $$
BEGIN
  CREATE ROLE odonto_admin LOGIN SUPERUSER;
EXCEPTION
  WHEN duplicate_object THEN
    NULL;
END $$;

-- La contraseña llega del placeholder db_password (application.yml, desde
-- DB_PASSWORD; ningún valor en el repo). Sentencia superior, sin cadenas
-- dollar-quoted, para que Flyway reemplace el placeholder.
ALTER ROLE odonto_admin WITH LOGIN SUPERUSER PASSWORD '${db_password}';

-- 3) Propiedad transferida mientras la sesión sigue siendo superuser
ALTER TABLE auditoria_log OWNER TO odonto_owner;

--    Nadie tiene privilegios sobre la tabla (los de PUBLIC y los implícitos
--    del dueño anterior desaparecen al transferir la propiedad)
REVOKE ALL ON auditoria_log FROM PUBLIC;

-- 4) Apartar el usuario bootstrap y recrear el rol de la aplicación sin
--    superuser, además de transferirle el resto de las tablas. El SET SESSION
--    AUTHORIZATION es necesario porque PostgreSQL prohíbe renombrar al session
--    user; se hace como odonto_admin (superuser) recién creado. El nombre de
--    la rol se captura de current_user (= DB_USER) para no hardcodearlo (design
--    D1 paso 3). El guard solo corre si la rol de la aplicación todavía es
--    superuser (primera pasada).
DO $$
DECLARE
  app_role text := current_user;
  r record;
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = app_role AND rolsuper) THEN
    EXECUTE 'SET SESSION AUTHORIZATION odonto_admin';
    EXECUTE format('ALTER ROLE %I RENAME TO %I', app_role, app_role || '_bootstrap');
    EXECUTE format('ALTER ROLE %I NOLOGIN', app_role || '_bootstrap');
    EXECUTE format('CREATE ROLE %I LOGIN NOSUPERUSER', app_role);
  END IF;

  -- Todas las tablas creadas por V001/V002 eran propiedad del rol renombrado;
  -- sin transferirlas la aplicación no podría ni leerlas ni alterarlas en
  -- migraciones futuras. Las secuencias de tipo IDENTITY siguen
  -- automáticamente a la tabla (no se listan acá: intentar ALTER SEQUENCE
  -- sobre una vinculada a una tabla falla).
  --
  -- Por qué flyway_schema_history queda fuera del loop: un ALTER TABLE …
  -- OWNER exige AccessExclusiveLock, y la propia conexión de Flyway mantiene
  -- AccessShareLock sobre flyway_schema_history (más el advisory lock de
  -- migración) durante toda la migración → la migración se auto-bloquea para
  -- siempre (medido con pg_locks + thread dump: el Test worker quedaba en
  -- PgStatement.execute y la sesión de Flyway, idle in transaction). En cambio
  -- un GRANT sobre la misma tabla sí es compatible con AccessShareLock
  -- (verificado con lock_timeout=3s contra un holder concurrente). La tabla
  -- queda propiedad de la bootstrap NOLOGIN; el rol de la aplicación recibe
  -- DML explícito en el paso 5.
  FOR r IN
    SELECT c.relname
    FROM pg_class c
    JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = 'public'
      AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
      AND c.relname <> 'auditoria_log'
      AND c.relname <> 'flyway_schema_history'
  LOOP
    EXECUTE format('ALTER TABLE public.%I OWNER TO %I', r.relname, app_role);
  END LOOP;
END $$;

-- Contraseña de la rol de aplicación (placeholder en sentencia superior).
-- La sesión en este punto es odonto_admin (superuser) cuando corrió el guard.
ALTER ROLE ${db_user} WITH LOGIN NOSUPERUSER PASSWORD '${db_password}';

-- 5) PostgreSQL 16 no otorga CREATE sobre public a PUBLIC: sin esto la
--    aplicación no podría crear tablas en una migración futura.
GRANT USAGE, CREATE ON SCHEMA public TO ${db_user};

--    Solo INSERT y SELECT sobre auditoria_log: INSERT porque la aplicación
--    audita; SELECT porque los tests y la futura consulta C-18 lo necesitan.
GRANT INSERT, SELECT ON auditoria_log TO ${db_user};

--    flyway_schema_history sigue propiedad de la bootstrap NOLOGIN (excluida
--    del loop por el auto-bloqueo explicado arriba): sin estos privilegios la
--    aplicación no podría leer ni registrar migraciones futuras.
GRANT SELECT, INSERT, UPDATE, DELETE ON flyway_schema_history TO ${db_user};

-- 5b) Cerrar las sesiones abiertas ANTES de la recreación de la rol: esas
--    conexiones del pool siguen autenticadas como la bootstrap renombrada y
--    esa rol todavía es SUPERUSER (PG16 rehúsa demover al usuario de initdb,
--    ver «Desviación» arriba) → ignorarían el REVOKE de auditoria_log. Se
--    espera a que Hikari termine de llenar el pool (pg_sleep) y se termina
--    TODO backend de esta base excepto esta sesión y quien tenga el advisory
--    lock de Flyway (matarlo abortaría la migración). Corre con sesión
--    odonto_admin (superuser) y con el nombre viejo ya renombrado: cualquier
--    conexión que se abra a partir de acá nace como la rol nueva SIN
--    superuser.
SELECT pg_sleep(2);
SELECT pg_terminate_backend(a.pid)
FROM pg_stat_activity a
WHERE a.datname = current_database()
  AND a.backend_type = 'client backend'
  AND a.pid <> pg_backend_pid()
  AND NOT EXISTS (
    SELECT 1
    FROM pg_locks l
    WHERE l.pid = a.pid
      AND l.locktype = 'advisory'
  );

-- 6) Última sentencia: la conexión de la aplicación termina como la rol de
--    aplicación (sin superuser). Sin esto el REVOKE no tendría efecto — un
--    superuser ignora los privilegios de objeto — y el UPDATE seguiría
--    funcionando.
SET SESSION AUTHORIZATION ${db_user};
