# Design

## Context

Motivación y alcance: ver `proposal.md`. Requisitos observables: `specs/pacientes/spec.md`, `specs/core-data-model/spec.md`, `specs/deployment/spec.md`.

Estado actual que condiciona el enfoque:

- **Esquema** (`V001`, C-02): `paciente` tiene `nombre`, `apellido`, `dni`, `telefono`, `email` (`TEXT`), `fecha_nacimiento` (`DATE`), `obra_social`, `nro_afiliado` (`TEXT`), `consentimiento_datos BOOLEAN NOT NULL DEFAULT FALSE`, `consentimiento_fecha TIMESTAMPTZ`, `creado_en`, `actualizado_en`; índices **no únicos** `idx_paciente_dni` e `idx_paciente_apellido`; FKs entrantes desde `turno`, `ficha_clinica`, `odontograma_estado`, `evolucion`. No hay columna de baja ni de versión de consentimiento. Ninguna API escribe pacientes todavía: las filas existentes son fixtures de tests de C-02.
- **Consentimiento** (`V002`): `parametro (clave, version, valor, vigente)` con `consentimiento.ley_25326` v1 vigente (texto «sujeto a revisión legal», SU-20).
- **Acceso a datos**: JDBC + `JdbcTemplate`, sin ORM (DD-01, decisión de C-02). Capas `api/ application/ domain/ infrastructure/`.
- **RBAC** (C-03): `MatrizPermisos` (tabla literal recurso→actor→acciones, sin fila `PACIENTE`) + `AutorizacionRbacFilter` (prefijo de URL → recurso; método HTTP → acción). `/api/pacientes` hoy cae en «sin recurso mapeado» ⇒ 403 para todos.
- **Auditoría** (C-04): `AuditService.registrar(actorTipo, accion, recurso, recursoId, usuarioId, ip, detalle)` sobre `auditoria_log` append-only (UPDATE/DELETE revocados, SQLState `42501`).
- **Errores**: `ApiExceptionHandler` devuelve ProblemDetail RFC 9457 con propiedad `codigo`.
- **Configuración**: secrets solo por env sin default (`application.yml`); valores operativos en `app.*` vía `@ConfigurationProperties` (patrón `AuthProperties`).
- **Formato**: el build tiene Spotless; **no hay Checkstyle configurado** (la regla dura 16 lo menciona: se ejecuta Spotless y se deja constancia).
- **Coordinación de migraciones**: C-10 declaró `V004` asumiendo que C-05 no migraba; C-06 no migra.

## Goals / Non-Goals

**Goals:**

- Superficie `/api/pacientes` completa para el personal (buscar, alta, detalle, edición, baja lógica, texto de consentimiento) con validación en el servidor.
- Dejar establecido el **mecanismo de cifrado de campos** (y su gestión de claves) que C-15 reutilizará para la anamnesis (SU-07).
- Trazabilidad append-only de escrituras y lecturas sin filtrar datos personales al log.
- Contrato estable para C-10 (`paciente_id` resoluble, 404 si no existe), C-08 (UI) y C-13 (reutiliza `PacienteService` para el alta mínima pública).

**Non-Goals:**

- UI (C-08); reserva pública y su alta mínima sin sesión (C-13); ficha clínica y la exigencia de consentimiento previo a la primera ficha (C-15); registro formal de solicitudes de derechos del titular, supresión y anonimización, exportación (C-19); consulta del log por el admin (C-18); catálogo de obras sociales (C-24 — aquí `obra_social` es texto libre).
- Rotación de claves de cifrado (solo se deja el formato preparado), búsqueda parcial por DNI/teléfono/email, búsqueda trigram, deduplicación/fusión de pacientes, borrado físico o anonimización (C-19).

## Decisions

### D1 — Cifrado de campos a nivel de aplicación con AES-256-GCM

`infrastructure/security/CifradorDatos` cifra/descifra con **AES-256-GCM** (JCA del JDK 17, sin dependencias): IV aleatorio de 12 bytes por valor, tag de 128 bits, salida `v1:` + Base64(IV ‖ ciphertext). El prefijo de versión de clave permite rotación futura sin migrar el formato. El repositorio cifra al escribir y descifra al leer; el dominio y la API solo ven valores en claro.

**Por qué**: la clave nunca viaja en el SQL ni queda en logs de PostgreSQL; funciona igual en Docker local y en cualquier Postgres; testeable en unitario; reutilizable por C-15.
**Alternativas**: (a) `pgcrypto` (`pgp_sym_encrypt` en SQL) — la clave viaja en cada sentencia y puede quedar en `pg_stat_statements`/logs, y requiere `CREATE EXTENSION` con un rol que ya no es superuser tras C-04; (b) cifrado de volumen/disco solamente — no protege ante un dump o un acceso SQL directo y no es verificable desde el sistema; (c) no cifrar datos de contacto y diferir todo a C-15 — contradice la regla dura 2 (compliance desde el diseño).

### D2 — Qué campos se cifran

| Campo | Tratamiento | Motivo |
|---|---|---|
| `dni` | cifrado + índice ciego (`dni_hash`) | identificador fuerte; se necesita unicidad y búsqueda exacta |
| `telefono`, `email` | cifrados | datos de contacto; se descifran para recordatorios (C-12) |
| `fecha_nacimiento` | cifrado (columna pasa a `TEXT`) | dato personal; no se filtra por él |
| `nro_afiliado` | cifrado | vincula al paciente con cobertura de salud |
| `nombre`, `apellido` | **en claro** | búsqueda por prefijo (núcleo de la recepción) |
| `obra_social` | **en claro** | catálogo compartido (C-24), no identifica por sí sola |

**Alternativa**: cifrar también nombre/apellido con índices ciegos por prefijo — complejidad alta y fuga por frecuencia igual; descartado para el MVP.

### D3 — Índice ciego HMAC-SHA256 para DNI

`dni_hash = HMAC-SHA256(DATA_HMAC_KEY, dni_normalizado)` en hex, con **índice único** (`uq_paciente_dni_hash`; NULL no colisiona, así varios pacientes sin DNI conviven). La búsqueda por DNI calcula el HMAC del término normalizado y compara por igualdad. La unicidad en BD cierra la carrera de dos altas concurrentes: el `23505` se traduce a 409 `DNI_DUPLICADO`. El índice viejo `idx_paciente_dni` (sobre texto cifrado, inútil) se elimina en la migración nueva. Clave HMAC **distinta** de la de cifrado.

### D4 — Gestión de claves

- Dos secrets por env, **sin default** (spec `deployment`): `DATA_ENCRYPTION_KEY` (Base64 de 32 bytes) y `DATA_HMAC_KEY` (Base64 de ≥ 32 bytes), ligadas a `app.datos.cifrado.*` en `application.yml` como `${DATA_ENCRYPTION_KEY}`.
- Validación **fail-fast** al arrancar (`@Validated` + verificación de longitud tras decodificar): sin clave o con longitud inválida, el contexto no levanta.
- Tests: claves de prueba fijas en la configuración de test (no dependen del `.env` del usuario).
- Nombres genéricos (`DATA_*`, no `PACIENTES_*`) porque C-15 usará las mismas claves para la anamnesis.
- **Custodia**: perder `DATA_ENCRYPTION_KEY` = perder los datos cifrados, y perder `DATA_HMAC_KEY` = perder la búsqueda/unicidad por DNI (el índice ciego no se puede recalcular sin la clave). **Nota explícita para el usuario: debe respaldar AHORA ambas claves (`DATA_ENCRYPTION_KEY` y `DATA_HMAC_KEY`) en un gestor de contraseñas**, antes del primer dato real — no esperar a C-19 (que automatiza el respaldo de la BD y formaliza la custodia). La generación de las claves para el `.env` local la hace el usuario (el agente no lee ni escribe `.env`).

### D5 — Migración `V004__pacientes.sql`

1. `ALTER TABLE paciente ADD COLUMN dni_hash TEXT`, `clave_externa TEXT` (idempotencia del alta, D11), `activo BOOLEAN NOT NULL DEFAULT TRUE`, `dado_de_baja_en TIMESTAMPTZ`, `consentimiento_version INTEGER`, `apellido_busqueda TEXT`, `nombre_busqueda TEXT`.
2. `ALTER COLUMN fecha_nacimiento TYPE TEXT USING fecha_nacimiento::text` (aloja el cifrado).
3. `DROP INDEX idx_paciente_dni`; `CREATE UNIQUE INDEX uq_paciente_dni_hash ON paciente (dni_hash)`; `CREATE UNIQUE INDEX uq_paciente_clave_externa ON paciente (clave_externa)` (NULL no colisiona); índices `text_pattern_ops` sobre `apellido_busqueda` y `nombre_busqueda`; índice parcial `WHERE activo` para el listado por defecto.
4. Comentarios `COMMENT ON COLUMN` indicando qué columnas contienen texto cifrado.

**Numeración (confirmada)**: C-10 depende de C-05, así que C-05 se aplica antes. Flyway rechaza por defecto una versión menor aplicada después de una mayor; por eso C-05 toma **`V004`** y C-10 fue renumerada a **`V005`** (ya editados su `proposal.md`/`design.md`/`tasks.md`/specs). `outOfOrder` descartado por frágil. C-06 no tiene migración (su `V004` aparece solo como alternativa descartada).
**Filas preexistentes**: solo fixtures de tests de C-02 (en claro). No se cifran por SQL (la clave no está en la BD); quedan como datos de test. Riesgo cubierto abajo.

### D6 — Columnas normalizadas para búsqueda sin acentos

`apellido_busqueda`/`nombre_busqueda` = minúsculas + sin diacríticos (`java.text.Normalizer` NFD + quitar marcas), calculadas por la aplicación en cada alta/edición. La búsqueda normaliza el término igual y usa `LIKE termino || '%'`. **Por qué**: la extensión `unaccent` requiere `CREATE EXTENSION` (rol sin superuser tras C-04) y no es inmutable para índices. Términos solo numéricos (tras quitar puntos/espacios) se tratan como DNI (D3).

### D7 — RBAC: nuevo recurso `PACIENTE` en la matriz

Se agrega `Recurso.PACIENTE` a `MatrizPermisos` con celdas **ADMIN CRUD · ASISTENTE CRU · PACIENTE X** y `/api/pacientes → PACIENTE` en `RECURSOS_POR_PREFIJO` del filtro (incluye `/api/pacientes/consentimiento-vigente` como lectura). `DELETE` ⇒ acción `ELIMINAR` ⇒ 403 para ASISTENTE sin código adicional. Se agrega una aclaración en `knowledge-base/03_actores_y_roles.md` (la matriz no tiene fila *Paciente*; las celdas replican *FichaClínica*, que es lo que la KB describe como «gestiona fichas»).
**Alternativa**: mapear `/api/pacientes` al recurso existente `FICHA_CLINICA` — sin tocar la matriz, mismas celdas, pero mezcla dos superficies y una futura restricción clínica (RN-20) arrastraría a los datos demográficos.

### D8 — Baja siempre lógica, solo ADMIN

`DELETE /api/pacientes/{id}` ⇒ `activo = false`, `dado_de_baja_en = now()`, `PACIENTE_BAJA` auditado; idempotente (segunda baja = 204 sin evento). Reactivación con **`POST /api/pacientes/{id}/reactivar`** (solo ADMIN, auditada `PACIENTE_REACTIVA`, ver D13); `PUT` **ignora** el campo `activo` para todos los roles (un `PUT` nunca cambia el estado de baja). **No** hay borrado físico en C-05, ni siquiera sin turnos/fichas.
**Por qué**: la ficha de C-05 en `CHANGES.md` dice «sin borrado físico si tiene turnos/fichas», lo que admitiría borrar físicamente pacientes sin historia; se propone no hacerlo porque (1) la supresión del titular debe pasar por el flujo RN-37 de C-19 con su registro y la retención clínica/legal, y (2) el `recurso_id` del log append-only quedaría apuntando a un paciente inexistente sin trazabilidad del motivo.
**Turnos de pacientes inactivos**: el contrato hacia C-10 es que `paciente_id` inexistente ⇒ 404; si C-10 debe además rechazar pacientes inactivos (409 `PACIENTE_INACTIVO`) se coordina en C-10 (no cambia este change).

### D9 — Consentimiento sellado por el servidor

En alta/edición el cliente envía solo `consentimiento_datos`. Transiciones: `false→true` ⇒ `consentimiento_fecha = now()`, `consentimiento_version` = versión vigente de `parametro` `consentimiento.ley_25326` (consulta `vigente = true`); `true→false` ⇒ fecha = now(), versión NULL; sin cambio ⇒ se conservan. El consentimiento **no bloquea** el alta (C-13 crea pacientes desde la reserva pública y la ley lo exige antes de la ficha, que controla C-15). Si no hay texto vigente cargado, otorgar consentimiento ⇒ 409 `CONSENTIMIENTO_NO_CONFIGURADO`.
**Alternativa**: exigir consentimiento en el alta — bloquearía la reserva pública y el alta telefónica; descartado.

### D10 — Auditoría: eventos y detalle sin datos personales

Nuevas constantes en `AuditService`: `PACIENTE_ALTA`, `PACIENTE_EDITA`, `PACIENTE_BAJA`, `PACIENTE_REACTIVA`, `PACIENTE_LEE`, `PACIENTE_BUSCA`; recurso `paciente`; helper `auditarPaciente(accion, pacienteId, usuarioId, ip, detalle)`. Detalle:

- Alta/edición: `{"campos": ["telefono", ...], "consentimiento": {"antes": false, "despues": true, "version": 1}}` — **solo nombres de campos**, nunca valores.
- Baja/reactivación: `{"activo": {"antes": true, "despues": false}}` (o `false → true`).
- Reintento idempotente del alta (D11): **no** genera `PACIENTE_ALTA`; la devolución del registro existente se audita como `PACIENTE_LEE` (se sirven datos personales).
- Búsqueda: `{"resultados": n, "tipo": "TEXTO"|"DNI", "pagina": p}` — sin el término.
- Lectura: sin detalle adicional.

Escrituras: el evento va en la **misma transacción** que el cambio (si el INSERT de auditoría falla, la escritura se revierte — auditar es el default). Lecturas: el evento se registra antes de devolver la respuesta; si falla, la petición falla (500) — sin trazabilidad no se sirven datos.
**Alternativa**: no auditar lecturas (solo lo pedido en `CHANGES.md`) — más barato pero deja sin trazabilidad el acceso a datos personales (DD-06); se auditan (confirmado); el volumen que agrega `PACIENTE_BUSCA` (una fila por búsqueda; con autocompletado de C-08 podría ser alto → C-08 debe hacer debounce).

### D11 — Alta idempotente con `clave_externa`

**Contrato del frontend (C-07)**: `enviarIdempotente(ruta, accion, cuerpo)` genera un UUID por acción lógica (`obtenerClave`), lo inyecta como `clave_externa` en el body JSON de un `POST`, lo **reutiliza** en reintentos (doble click, red caída, 5xx) y lo libera tras 2xx o 4xx definitivo. El backend debe, por tanto, aceptar `clave_externa` en el body de `POST /api/pacientes` y devolver el **mismo registro** ante la misma clave; el cliente trata 200 y 201 como éxito.

**Diseño (mismo patrón que C-10 D4 / RN-13 / DD-07):**

- **Almacenamiento**: columna `paciente.clave_externa TEXT` con índice único `uq_paciente_clave_externa` (V004). **Nullable en el esquema** (filas preexistentes y altas internas, p. ej. C-13, que pueden no traerla); **obligatoria en la API** `POST /api/pacientes` (sin ella → 400 `CLAVE_EXTERNA_REQUERIDA`, igual que C-10), porque el frontend siempre la envía. `PacienteService.crear` recibe la clave como parámetro para que C-13 pueda reutilizarlo.
- **Orden dentro de `crear`**: (1) `SELECT` por `clave_externa`; si existe ⇒ **200** con el `PacienteDetalle` existente y `duplicado = true`, **sin re-validar** el body ni chequear DNI (un reintento nunca falla porque el DNI «ya existe»: existe por ser el propio paciente); (2) validar datos; (3) `INSERT` + `PACIENTE_ALTA` en la misma transacción ⇒ **201** con `duplicado = false`.
- **Concurrencia**: dos requests simultáneos con la misma clave ⇒ el segundo `INSERT` falla con `23505` sobre `uq_paciente_clave_externa` (se distingue por `ServerErrorMessage.getConstraint()`); su transacción se revierte (incluida su fila de auditoría) y el servicio, en una transacción nueva, relee por clave y responde **200 + `duplicado = true`**. Un `23505` sobre `uq_paciente_dni_hash` ⇒ 409 `DNI_DUPLICADO` (D12). Resultado: exactamente un alta y un `PACIENTE_ALTA`.
- **Misma clave, body distinto**: se devuelve el registro existente sin comparar el payload (idéntico a C-10; la clave identifica la operación y el cliente la libera tras el éxito).
- **Claves distintas, mismo DNI**: 409 `DNI_DUPLICADO` (la unicidad por DNI sigue vigente, incluidas bajas). **Misma clave sin DNI**: 200 con el existente — el caso que antes se aceptaba como riesgo (duplicado sin DNI por doble envío) queda cerrado.
- **Auditoría**: el reintento **no** escribe un segundo `PACIENTE_ALTA` (D10); sí un `PACIENTE_LEE`, porque se devuelven datos personales.

**Por qué**: replica la regla de idempotencia del proyecto (RN-13/DD-07) en el primer dato sensible, evita duplicados sin DNI y aprovecha el cliente ya implementado. **Descartado**: dejar el alta sin clave (decisión original: riesgo de duplicado sin DNI); responder 409 al reintento (obliga al cliente a distinguirlo de un DNI duplicado real).

### D12 — Forma de la API

- `GET /api/pacientes` ⇒ `{ "contenido": [PacienteResumen], "pagina", "tamano", "total" }`; `PacienteResumen` = `id, nombre, apellido, dni, telefono, email, activo` (lo que necesita el selector de C-10/C-11). Orden `apellido_busqueda, nombre_busqueda, id`.
- `POST /api/pacientes` ⇒ **201** `PacienteDetalle` + `duplicado = false`; reintento con la misma `clave_externa` ⇒ **200** + `duplicado = true` (D11). `GET/PUT /api/pacientes/{id}` ⇒ `PacienteDetalle` con todos los campos + `consentimiento_datos`, `consentimiento_fecha`, `consentimiento_version`, `activo`, `dado_de_baja_en`, `creado_en`, `actualizado_en`.
- `{id}` restringido a dígitos (`{id:\d+}`) para no colisionar con `/consentimiento-vigente`.
- JSON en `snake_case` para los campos del modelo, coherente con C-10 (`paciente_id`, `fecha_hora_inicio`).
- Parámetros configurables en `app.pacientes.busqueda.tamano-defecto` (20) y `tamano-maximo` (100) — regla dura 18.
- `POST /api/pacientes/{id}/reactivar` ⇒ 200 `PacienteDetalle` (D13).
- `DNI_DUPLICADO` (409) incluye las propiedades `paciente_id` y `paciente_activo` del paciente que ya tiene ese DNI: si `paciente_activo = false`, el cliente ofrece **reactivarlo** (D13) en lugar de duplicar. El `PUT` con DNI de otro paciente devuelve lo mismo.
- Errores ProblemDetail: `DATOS_INVALIDOS` (400, con `campos`), `CLAVE_EXTERNA_REQUERIDA` (400), `PACIENTE_NO_ENCONTRADO` (404), `DNI_DUPLICADO` (409), `CONSENTIMIENTO_NO_CONFIGURADO` (409), `ACCESO_DENEGADO` (403, del filtro C-03).

### D13 — Reactivación explícita de pacientes dados de baja

`POST /api/pacientes/{id}/reactivar` (solo ADMIN): `activo = true`, `dado_de_baja_en = NULL`, evento `PACIENTE_REACTIVA` `{"activo": {"antes": false, "despues": true}}` en la misma transacción; sobre un paciente ya activo ⇒ 200 sin evento (idempotente); inexistente ⇒ 404. **RBAC**: como un `POST` mapea a la acción `CREAR` (que ASISTENTE tiene), `AutorizacionRbacFilter` trata la subruta `/{id}/reactivar` como acción `ELIMINAR` (mismo privilegio que la baja) ⇒ ASISTENTE recibe 403 `ACCESO_DENEGADO` auditado. **Por qué**: el DNI es único incluso para pacientes de baja (decisión 9), por lo que un alta que choca con un paciente inactivo debe resolverse reactivándolo y no duplicándolo; un `PUT` no reactiva (evita que una edición revierta una baja y deja un evento específico auditado).

## Decisiones confirmadas (2026-12-08, Facundo)

Governance **ALTO/CRÍTICO**. La responsable aprobó las 11 decisiones tal como se propusieron, con el cambio de #11 y las notas de #4, #5 y #9. Precondición de `apply` cumplida.

1. **Enfoque de cifrado (D1)** — *Aprobada*: AES-256-GCM a nivel de aplicación (descartados `pgcrypto` y solo cifrado de disco). Fija también el enfoque de C-15 (SU-07).
2. **Campos cifrados (D2)** — *Aprobada*: cifrar `dni`, `telefono`, `email`, `fecha_nacimiento`, `nro_afiliado`; en claro `nombre`, `apellido`, `obra_social`.
3. **Búsqueda por DNI solo exacta vía índice ciego HMAC (D3)** — *Aprobada*; se pierde la búsqueda parcial por DNI.
4. **Gestión de claves (D4)** — *Aprobada*: `DATA_ENCRYPTION_KEY`/`DATA_HMAC_KEY` sin default y fail-fast; el usuario las genera y agrega a su `.env`. **Nota añadida**: el usuario debe respaldar **ambas** claves en un gestor de contraseñas **ahora**, no recién en C-19.
5. **Baja siempre lógica y solo ADMIN (D8)** — *Aprobada*, sin borrado físico ni anonimización en C-05 (a C-19, RN-37). **Fundamento ampliado**: además de la Ley 25.326, la **Ley 26.529** (derechos del paciente, historia clínica) impone la retención de la historia clínica, por lo que no se borra físicamente.
6. **Recurso `PACIENTE` en `MatrizPermisos` + aclaración en la KB (D7)** — *Aprobada*: ADMIN CRUD · ASISTENTE CRU · PACIENTE X.
7. **Auditoría de lecturas (D10)** — *Aprobada*: `PACIENTE_LEE` y `PACIENTE_BUSCA` además de alta/edición/baja, sin datos personales en el detalle.
8. **Consentimiento opcional en el alta (D9)** — *Aprobada*: capturable y versionado, sin bloquear el alta; la obligatoriedad antes de la primera ficha la aplica C-15.
9. **DNI opcional y único global, incluidas bajas** — *Aprobada*. **Adenda**: cuando un alta (o `PUT`) choca por DNI con un paciente **inactivo**, el 409 `DNI_DUPLICADO` informa `paciente_id` y `paciente_activo = false` para que el cliente ofrezca reactivarlo (**D13**, `POST /api/pacientes/{id}/reactivar`, solo ADMIN, auditado `PACIENTE_REACTIVA`) en vez de duplicarlo.
10. **Numeración de migración (D5)** — *Aprobada*: C-05 toma `V004`; **C-10 renumerada a `V005`** (artefactos de C-10 ya editados).
11. **Alta idempotente con `clave_externa` (D11)** — *Modificada respecto de la propuesta* (antes: «sin `clave_externa`»). `POST /api/pacientes` es idempotente: columna `paciente.clave_externa` única en `V004` (nullable en el esquema, obligatoria en la API), reintento ⇒ 200 + `duplicado = true` con el registro existente, sin segundo `PACIENTE_ALTA`; compatible con `enviarIdempotente` de C-07.

## Risks / Trade-offs

- [Pérdida o filtración de `DATA_ENCRYPTION_KEY`] → fail-fast sin defaults, secret solo en `.env` (ignorado por git, regla 17); respaldo de la clave como requisito explícito de C-19; prefijo `v1:` habilita rotación futura.
- [Fixtures de tests de C-02 con DNI/email en claro en una BD de desarrollo reutilizada] → son datos de prueba sin titular real; el repositorio, al leer un valor sin prefijo `v1:`, lanza error explícito (no devuelve basura); la tarea de migración verifica que la suite de C-02 sigue verde y que no hay datos reales (no existe producción).
- [`SchemaMigrationIntegrationTest`/`ReferentialIntegrityIntegrationTest` de C-02 insertan `fecha_nacimiento` como fecha] → al pasar la columna a `TEXT` los INSERTs con literal de fecha siguen siendo válidos (cast implícito a texto); se verifica en la tarea de migración.
- [Búsqueda por prefijo sin trigram] → suficiente para el volumen de un consultorio; trigram (`pg_trgm`) queda como evolución con extensión instalada por el rol de mantenimiento.
- [Volumen de `PACIENTE_BUSCA` con autocompletado] → C-08 debe aplicar debounce/longitud mínima; los índices de `auditoria_log` de C-04 soportan el volumen del MVP.
- [Nombre y apellido en claro] → aceptado (D2); el acceso a la tabla sigue restringido al rol de la app y el detalle de auditoría no los replica.
- [C-10 renumerada a `V005`] → resuelto (decisión 10); si C-10 se implementara con `V004`, Flyway fallaría en validación — bloqueo visible, no silencioso.
- [Reintento con la misma `clave_externa` y body distinto] → se devuelve el registro existente sin comparar (patrón C-10); el cliente libera la clave tras el éxito, así que solo ocurriría por un bug del cliente.
- [`clave_externa` es un identificador de operación, no un dato personal] → se guarda en claro con índice único; el reintento devuelve datos personales solo a una sesión autorizada y queda auditado como `PACIENTE_LEE`.
- [`DNI_DUPLICADO` revela `paciente_id` de otro paciente] → solo lo ven ADMIN/ASISTENTE ya autorizados a buscar pacientes; necesario para la reactivación (D13).
- [Texto de consentimiento sin revisión legal (SU-20)] → se versiona; cargar una versión revisada no invalida consentimientos previos (cada paciente guarda la versión que aceptó).

## Migration Plan

1. Precondición: decisiones confirmadas (2026-12-08); C-10 ya renumerada a `V005`; el usuario respaldó ambas claves en un gestor de contraseñas y agrega `DATA_ENCRYPTION_KEY` y `DATA_HMAC_KEY` a su `.env` local (p. ej. `openssl rand -base64 32`).
2. `docker compose` (Postgres 16) + `gradlew bootRun`: Flyway aplica `V004__pacientes.sql`; `V001`–`V003` conservan checksum; `GET /api/health` 200.
3. Rollback: no hay datos reales; se revierte con una migración correctiva (`DROP` de columnas/índices nuevos y `fecha_nacimiento` a `DATE`) — nunca editando `V004` ya aplicada. El código se revierte junto con la migración.

## Open Questions

- Mensajes exactos de validación y formato de teléfono (solo se exige no vacío y caracteres de teléfono): se pueden ajustar sin cambiar specs ni tareas.
- Si C-10 debe rechazar turnos para pacientes inactivos (409) se decide al implementar C-10; C-05 expone `activo` en el detalle.
