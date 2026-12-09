# Design

## Context

- **Dominio ya materializado, API inexistente**: `V001__schema.sql` crea `turno` (enum `estado_turno`, `clave_externa` UQ, `token_autogestion` UQ, `fecha_hora_fin` calculado en aplicación), `bloqueo_agenda` y `horario_profesional`; el índice `uq_turno_profesional_inicio UNIQUE (profesional_id, fecha_hora_inicio)` está pensado como «última línea de defensa; el rechazo completo de rangos cruzados llega en C-10» (comentario del propio `V001`). `V002` trae 6 prestaciones, 6 horarios y 6 parámetros de agenda (anticipación, ventana de cancelación, tolerancia de gracia, cierre de caja, recordatorios 24h/3h).
- **C-03 ya mapea `/api/turnos` → recurso `TURNO`** en `AutorizacionRbacFilter.RECURSOS_POR_PREFIJO` (matriz `MatrizPermisos`: ADMIN CRUD · ASISTENTE CRU), pero **`/api/bloqueos` no tiene fila** → hoy está denegada por defecto hasta para el ADMIN (RN-30). `AutorizacionRbacFilter` audita todo 403 (`ACCESO_DENEGADO`).
- **C-04 entregó `AuditService`** con `registrar(actor, accion, recurso, recursoId, detalle)`, constantes `ACCION_TURNO_ESTADO`/`RECURSO_TURNO` y el helper `auditarTransicionTurno(turnoId, antes, despues, usuarioId)` con detalle `{antes, despues}` — «listo para consumir desde C-10».
- **C-06 agenda-config (paralelo)** define `GET/POST/PUT /api/prestaciones|horarios|parametros` bajo `CONFIGURACION` (ASISTENTE sin acceso ni a lectura) y resuelve en sus Open Questions la tensión que arrastra a C-10: el Asistente necesita el catálogo de prestaciones para crear turnos. **Decisión del operador (2026-12-06): catálogo en solo lectura bajo el recurso Turno** (`GET /api/turnos/prestaciones`), sin ampliar la fila *Configuración*.
- **Parámetros operativos**: se leen de la tabla `parametro` (versión vigente) — nunca hardcodeados (PQ-07, regla 18).
- **Post-V003 el rol de la aplicación NO es superuser** (C-04 design D1): `V005` no puede depender de `CREATE EXTENSION` no trusted.
- **Tests**: `DatabaseTestSupport` (transacción + savepoint) + MockMvc contra PostgreSQL 16 real; `AgendaIntegrityIntegrationTest` ya aserta `contains("uq_turno_profesional_inicio")` y `CREATE UNIQUE INDEX` sobre `(profesional_id, fecha_hora_inicio)` (ver D5 — el nombre nuevo conserva el prefijo y la firma).
- Estilo: controllers en `api/`, servicios en `application/`, repositorios `JdbcTemplate` en `infrastructure/persistence/` (sin JPA), `ProblemDetail` con propiedad `codigo` (`ApiExceptionHandler`), naming español (regla 15), Spotless (regla 16).
- Motivación y alcance: `proposal.md`. Requisitos: specs `agenda-turnos` (nueva), `agenda-data-integrity` y `core-data-model` (deltas).

## Goals / Non-Goals

**Goals:**

- Los 5 US (US-001…US-005) operativos por API con contratos de error claros (400/401/403/404/409 ProblemDetail con `codigo`).
- RN-01 **atómico en servidor**: creación concurrente del mismo profesional nunca produce dos turnos activos solapados, con 409 verificable y el turno en conflicto.
- RN-13 sin ambigüedad: `clave_externa` obligatoria, reintento = 200 + `duplicado = true`, cero duplicados por doble click.
- Máquina de estados cerrada (RN-08) con `TURNO_ESTADO {antes, despues}` en **cada** transición aplicada (RN-31).
- Sobreturno y bloqueos exclusivos del ADMIN **validados en el servidor** (no solo ocultos en UI).
- Migración `V005` mínima, sin extensiones ni superuser, idempotente y coordinada.
- Tests TDD (unit + integración contra PostgreSQL real) + suite completa sin regresiones de C-01…C-06.

**Non-Goals:**

- Reserva pública y autogestión por token (`/api/reservas`, `/turno/{token}`) — es C-13; **pero C-13 debe reutilizar `TurnoService.crear`** para heredar atomicidad e idempotencia.
- Envío/lectura de `Recordatorio` (C-12) y job automático de AUSENTE por ventana de gracia (RN-10 — ver Open Questions).
- Edición de la fecha/hora de un turno existente por `PUT`: la reprogramación **es** la edición (cancelar + crear, D7); si algún día hay `PUT`, debe reutilizar el mismo helper anti-solapamiento.
- Asignación por sillón/box (RN-07): `turno.sillon` se acepta como campo informativo, pero la validación es por profesional (ver D3).
- UI (C-11), `GET /api/turnos/{id}` puntual (C-11 puede listar), lista de espera (RN-12, futuro), límite de reprogramaciones del paciente (RN-11 → C-13).
- Cambios en `MatrizPermisos` de la matriz de la KB (regla 5) y en `V001`–`V003`.

## Decisions

### D1 — Superficie de endpoints y contratos de error

| Método y ruta | Éxito | Errores de negocio |
|---|---|---|
| `GET /api/turnos?fecha=&profesional_id=&vista=` | 200 lista (diaria por defecto, semanal = 7 días) | 401 sin sesión, 400 `fecha` ausente o `vista` inválida |
| `POST /api/turnos` | 201 turno creado | 400 (`clave_externa` ausente o datos inválidos), 401/403, 404 (paciente/profesional/prestación), 409 `PRESTACION_INACTIVA` / `FUERA_DE_HORARIO` / `TURNO_EN_BLOQUEO` / `TURNO_SOLAPADO`; **200 + `duplicado = true`** si la `clave_externa` ya existe |
| `PATCH /api/turnos/{id}/estado` | 200 turno actualizado (o sin cambios si el estado ya era el pedido) | 400 enum inválido, 401/403, 404, 409 `TRANSICION_INVALIDA` |
| `POST /api/turnos/{id}/reprogramar` | 201 turno nuevo con `turno_original_id` (200 + `duplicado` en reintento) | 400 (sin `clave_externa` destino), 401/403, 404, 409 `TURNO_NO_REPROGRAMABLE` / `TURNO_SOLAPADO` / `FUERA_DE_HORARIO` / `TURNO_EN_BLOQUEO` |
| `GET /api/turnos/disponibilidad?fecha=&profesional_id=&prestacion_id=` | 200 con huecos libres | 400 sin `fecha`/`profesional_id`, 401, 404 profesional |
| `GET /api/turnos/prestaciones` | 200 catálogo activo | 401 |
| `POST /api/bloqueos` | 201 bloqueo creado | 400 rango inválido, 401, 403 `ACCESO_DENEGADO` (ASISTENTE), 404 profesional |
| `GET /api/bloqueos?fecha=&profesional_id=` | 200 lista | 401, 403 (ASISTENTE) |

- El parámetro se llama `profesional_id` (no `profesional` del `CHANGES.md`) para unificarse con `GET /api/horarios?profesional_id=` de C-06; el alcance no cambia y C-11 es el único consumidor inicial.
- El 409 de solapamiento lleva propiedad `conflicto` con el turno en disputa (mismo patrón que `HORARIO_SOLAPADO` de C-06) para que C-11 muestre «cuál pisa a cuál».
- 401/403 de la cadena RBAC se producen **antes** del dispatcher; los controllers no validan rol salvo el estrechamiento ADMIN de D2.

### D2 — RBAC: prefijo `/api/bloqueos` → `TURNO` + estrechamiento ADMIN en el servidor

**Elegido:**

1. Agregar `/api/bloqueos → Recurso.TURNO` a `RECURSOS_POR_PREFIJO` (con esto el filtro pasa a denegar solo a quien no tiene permiso sobre Turno; `/api/turnos` ya estaba mapeado desde C-03, y `GET /api/turnos/prestaciones` cae bajo ese prefijo sin tocar nada).
2. **Sobreturno y bloqueos se estrechan a ADMIN dentro del servicio**, mediante un helper compartido (p. ej. `AutorizacionService.requerirAdmin(usuarioActual)` → lanza `AccesoDenegadoException` → 403 `ACCESO_DENEGADO` + fila de auditoría del intento): el flag `sobreturno` en `POST /api/turnos` y los métodos de `/api/bloqueos`.

**Por qué:** la matriz de `03_actores_y_roles.md` da al Asistente `CRU` sobre Turno (cuyo rótulo incluye «bloqueos»), pero el Flujo 3 de `07_flujos_principales.md` es tajante: «Asistente intenta sobreturno/bloqueo → 403» y la ficha de C-10 repite «solo ADMIN». La denegación por defecto no resuelve la tensión porque el recurso *sí* está en la matriz. Estrechar en el servidor es **más restrictivo** que la matriz (no amplía permisos, regla 5 intacta) y sigue el precedent de RN-20 («el servidor rechaza…»). *Alternativas descartadas:* (a) validar rol en el controller — se olvida en el próximo endpoint; (b) agregar una fila `BLOQUEO` a `MatrizPermisos` — es un recurso nuevo que la KB no declara (decisión nueva, regla 5) y rompe el espejo matriz-KB ↔ matriz-código; (c) confiar en ocultar el botón en la UI — viola la regla dura 12/5.

### D3 — Anti-solapamiento atómico: transacción + `FOR UPDATE` por profesional + índice único parcial

**Elegido** (dentro de la transacción de creación, en este orden):

1. `SELECT … FROM profesional WHERE id = ? FOR UPDATE` — **serializa por profesional**: dos creaciones simultáneas del mismo profesional quedan en fila y la segunda ve a la primera (mismo mecanismo que C-06 design D4, allí resuelto para horarios).
2. Query de rangos sobre turnos activos: `fecha_hora_inicio < :nuevoFin AND (fecha_hora_fin IS NULL OR fecha_hora_fin > :nuevoInicio) AND estado IN ('RESERVADO','CONFIRMADO')` → si hay fila, 409 `TURNO_SOLAPADO` con `conflicto`. El semidominio `[inicio, fin)` hace que los turnos contiguos no cuenten como solapados; el `IS NULL` es conservador (ante datos viejos, prefiere rechazar antes que duplicar — `fecha_hora_fin` es NULL en fixtures de C-02 y C-10 siempre lo escribe).
3. **Backstop en BD**: el índice único parcial de D5 cubre el inicio idéntico entre activos si algún camino se saltea el lock.

El solapamiento se evalúa **siempre**, con o sin sobreturno (RN-01 no tiene excepción; RN-04 solo saltea horario/bloqueo). La validación es por **profesional** — la regla absoluta de RN-01 («dos turnos activos del mismo profesional…») subsume la cláusula de sillón; `sillon` queda informativo hasta que exista un catálogo de sillones (RN-07 marcada como Suposición de alcance en la KB).

*Alternativas descartadas:* (a) *exclusion constraint* `EXCLUDE USING gist (profesional_id WITH =, tstzrange(…) WITH &&) WHERE estado IN (…)` — la defensa más fuerte, pero exige `btree_gist` (extensión que **no es trusted** y el rol de la aplicación perdió superuser en V003 → rompería el arranque de Flyway); queda como evolución si se coordina un `odonto_admin` puntual; (b) chequeo sin lock — deja la carrera fantasma entre dos INSERT simultáneos (el índice parcial solo cubre inicio idéntico, no rangos cruzados); (c) validar en el frontend — prohibido por la regla dura 12; (d) confiar solo en el índice único total actual — además de insuficiente para rangos cruzados, **no puede quedarse tal cual** (ver D5).

### D4 — Idempotencia: `clave_externa` obligatoria y orden de la transacción

**Elegido:** `POST /api/turnos` y `POST /api/turnos/{id}/reprogramar` exigen `clave_externa` (regla dura 4; sin ella → 400 `CLAVE_EXTERNA_REQUERIDA`). Orden dentro de la transacción:

1. Validación de forma (400) y del flag de sobreturno contra el rol (403, D2) — antes de tocar la BD.
2. `BEGIN` → lock del profesional (D3.1; 404 si no existe/inactivo).
3. `SELECT` por `clave_externa` → si existe → `ROLLBACK` + **200 con el turno y `duplicado = true`** (sin re-ejecutar validaciones de disponibilidad: un reintento jamás falla porque el cupo se ocupó después).
4. Validaciones de referencia (404) y de disponibilidad (409) según D3/D8.
5. `INSERT` → auditoría `TURNO_ALTA` → `COMMIT` → **201**.
6. Backstop: captura de SQLState `23505` — sobre `uq_turno_clave_externa` → vuelve a leer y responde 200 + `duplicado` (carrera entre dos mismas claves); sobre el índice parcial → 409 `TURNO_SOLAPADO`.

**Por qué:** el pre-chequeo da el camino feliz legible; el lock cierra la carrera de solapamiento; el `23505` cierra la carrera de idempotencia sin advisory locks ni `INSERT … ON CONFLICT` (que requeriría conocer el conflicto a priori). *Descartado:* respuesta 201 también en duplicado — indistinguible para el cliente; el `duplicado` explícito es lo que el `CHANGES.md` pide y lo que C-11 usará para mostrar «turno ya creado».

### D5 — Migración `V005__agenda_turnos.sql` (punto de coordinación)

Contenido (sin extensiones, sin superuser, como dueño de la tabla):

1. `ALTER TABLE turno ADD COLUMN sobreturno BOOLEAN NOT NULL DEFAULT FALSE;`
2. `ALTER TABLE turno ADD COLUMN turno_original_id BIGINT;` + FK autocíclica `turno_turno_original_id_fkey` + `CREATE INDEX idx_turno_original ON turno (turno_original_id);`
3. `ALTER TABLE turno DROP CONSTRAINT uq_turno_profesional_inicio;` + `CREATE UNIQUE INDEX uq_turno_profesional_inicio_activo ON turno (profesional_id, fecha_hora_inicio) WHERE estado IN ('RESERVADO','CONFIRMADO');`

**Por qué el paso 3:** el constraint total de `V001` impide que un turno `CANCELADO` comparta inicio con uno nuevo — es decir, **bloquearía reagendar un cupo cancelado** (caso central de la operación diaria: cancelar a las 10:00 y agendar a otro paciente a las 10:00). El índice parcial mantiene la «última línea de defensa» exactamente donde RN-01 aplica (turnos activos).

**Coordinación:** C-05 (pacientes-api) **sí tiene migración** (`V004__pacientes.sql`: cifrado, `dni_hash`, `clave_externa`, baja lógica; decisión confirmada 2026-12-08) y se aplica antes porque C-10 depende de C-05; por eso C-10 usa **`V005`**. C-06 (agenda-config) no tiene migración. Si algún cambio paralelo termina necesitando una migración, la numeración se acuerda antes de implementar (C-06 design, Risks ya lo anticipa). *Compatibilidad con tests de C-02 verificada:* `AgendaIntegrityIntegrationTest` inserta turnos `RESERVADO` (el índice parcial sigue rechazando su caso) y aserta `contains("uq_turno_profesional_inicio")` — el nombre `uq_turno_profesional_inicio_activo` lo satisface por subcadena; la aserción de `CREATE UNIQUE INDEX` sobre `(profesional_id, fecha_hora_inicio)` también sigue valiendo; `SchemaMigrationIntegrationTest` usa `contains` sobre columnas (agregar columnas no lo rompe) y no aserta `fecha_hora_fin NOT NULL` (D3 conserva el NULL-tolerante). **Nunca** se altera el checksum de `V001`–`V003`.

### D6 — Máquina de estados: tabla explícita en el servicio, idempotencia de reintentos

**Elegido:** mapa estático `estado → {destinos permitidos}` en `TurnoService`:

| Origen | Destinos |
|---|---|
| `RESERVADO` | `CONFIRMADO`, `CANCELADO`, `AUSENTE` |
| `CONFIRMADO` | `ATENDIDO`, `CANCELADO`, `AUSENTE`, `RESERVADO` (desconfirmación — Suposición KB) |
| `AUSENTE` | `RESERVADO` (recuperación — Suposición KB) |
| `ATENDIDO` | — (terminal) |
| `CANCELADO` | — (terminal) |

- Destino fuera de la tabla → 409 `TRANSICION_INVALIDA`; valor fuera del enum → 400 (lo rechaza el binding del enum + validación); id inexistente → 404.
- **Mismo estado que el vigente → 200 sin cambios y sin auditoría**: un reintento de red no debe producir un 409 espurio ni una fila `TURNO_ESTADO` fantasma (excepción global de la KB: «reintentos sin efectos duplicados»). No es una transición → no se audita.
- `AUSENTE` **manual** por `PATCH` (RN-10 lo permite: «el clínico lo marca manualmente»); la marca automática por ventana de gracia es un job que ningún change del roadmap cubre (Open Questions).
- El orden dentro del `PATCH` es: cargar turno → validar transición → `UPDATE estado, actualizado_en` → `AuditService.auditarTransicionTurno(...)` (helper de C-04, detalle `{antes, despues}`) → commit. Si la auditoría falla, falla la transacción completa (mejor fallar a no auditar, trade-off ya aceptado en C-04).

### D7 — Reprogramación: endpoint dedicado atómico, no dos llamadas

**Elegido:** `POST /api/turnos/{id}/reprogramar` ejecuta en **una transacción**: validar que el original esté `RESERVADO|CONFIRMADO` (si no → 409 `TURNO_NO_REPROGRAMABLE`) → `UPDATE` del original a `CANCELADO` + `TURNO_ESTADO {antes, despues}` → `INSERT` del nuevo turno (mismo paciente/profesional/prestación por defecto, nueva `fecha_hora_inicio`, `turno_original_id = original.id`, `clave_externa` **del request**) con las validaciones completas de creación (D3/D4/D8) → `TURNO_ALTA` con `reprogramado_de` → commit. Reintento con la misma clave → 200 + `duplicado = true` (el original ya está cancelado y no se vuelve a tocar).

**Por qué:** cancelar y crear en dos requests deja una ventana en la que no hay ni uno ni otro turno (y un fallo a mitad deja la agenda rota). *Descartado:* (a) `PATCH` de fecha sobre el mismo turno — perdería el histórico y chocaría con «Reprogramado no es estado» (V001/KB); (b) sin `clave_externa` obligatoria — viola la regla dura 4. El límite de N reprogramaciones (RN-11) aplica a la **autogestión del paciente** (C-13): aquí opera el personal, que no abusa de su propio sistema; además la clave de parámetros vigente de C-06 no incluye ese límite (Open Questions para C-13/C-06).

### D8 — Sobreturno: flag de creación, saltea disponibilidad pero no solapamiento

**Elegido:** `sobreturno: boolean` solo en el body de `POST /api/turnos`:

- `true` + rol ADMIN → se omiten los chequeos de `HorarioProfesional` y `BloqueoAgenda`; se aplican idénticos los de referencia y anti-solapamiento; la fila se escribe `sobreturno = true` y `TURNO_ALTA` lo incluye en el detalle (auditado, US-005).
- `true` + ASISTENTE → 403 `ACCESO_DENEGADO` + auditoría del intento (D2), **antes** de la transacción.
- `false`/ausente → flujo normal (409 `FUERA_DE_HORARIO` / `TURNO_EN_BLOQUEO` si corresponde).

**Por qué:** RN-04 define el sobreturno como exceder la *disponibilidad regular* (horario/bloqueo), no como pisar otro turno — RN-01 es absoluta. La anticipación mínima (RN-05) no se aplica aquí: es un parámetro de la reserva pública (C-13), no de la creación del personal.

### D9 — Disponibilidad: semidominios en la zona del consultorio, sin valores hardcodeados

**Elegido:** `GET /api/turnos/disponibilidad` calcula en el servidor, para la `fecha` pedida (interpretada en `ZoneId America/Argentina/Buenos_Aires`, RN-06):

1. `HorarioProfesional` vigente del profesional para el `dia_semana` de la fecha (`vigente_desde`/`vigente_hasta` con `NULL` abierto — misma semántica que C-06 D4.2) → franjas base como semidominio `[hora_inicio, hora_fin)`.
2. Menos `BloqueoAgenda` de profesional+fecha superpuestos.
3. Menos turnos `RESERVADO|CONFIRMADO` cuyo rango se superponga.
4. Si viene `prestacion_id` → subdividir el hueco restante en slots de `Prestacion.duracion_min` (RN-02); si no viene → devolver los **intervalos libres** con su inicio/fin. **No existe ningún redondeo de 30 min hardcodeado** (regla 18 / PQ-07).

Los timestamps se almacenan como `TIMESTAMPTZ`; la API recibe `fecha_hora_inicio` ISO-8601 con offset (p. ej. `-03:00`) y `fecha` como fecha local — el servidor convierte con la zona del consultorio. *Descartado:* calcular en el frontend (regla 12) o servir la disponibilidad «cruda» sin restar turnos (inútil para US-002).

### D10 — Auditoría: tres acciones, helpers sobre `AuditService`

- `ACCION_TURNO_ALTA = "TURNO_ALTA"` + helper `auditarAltaTurno(turnoId, usuarioId, detalle)` → `recurso = turno`, detalle `{origen, profesional_id, fecha_hora_inicio, sobreturno?, reprogramado_de?}`.
- `ACCION_BLOQUEO_ALTA = "BLOQUEO_ALTA"` + `RECURSO_BLOQUEO = "bloqueo_agenda"` → alta de bloqueo (`{profesional_id, fecha, hora_inicio, hora_fin, motivo}`).
- Transiciones → helper existente `auditarTransicionTurno` (`TURNO_ESTADO`, `{antes, despues}`) — sin dialectos nuevos para C-18.
- Se audita **solo el éxito** (un 409 no cambió nada); los 403 ya los auditan el filtro (RBAC) y el helper de rol (sobreturno/bloqueo). INSERT síncrono en la transacción de la operación (mismo trade-off de C-04: rollback ⇒ se va la auditoría).
- *Descartado:* reusar `TURNO_ESTADO` con `antes = null` para altas — borra la distinción «quién creó» vs «quién transicionó» que C-18 mostrará.

### D11 — Tests (TDD, integración contra PostgreSQL 16 real)

Orden rojo→verde por grupo con `DatabaseTestSupport` + MockMvc (patrón del proyecto):

1. **Unidad:** tabla de transiciones (todas las aristas válidas, las inválidas y la idempotencia de mismo-estado); cálculo de rangos solapados/contiguos; construcción de slots de disponibilidad (con y sin `prestacion_id`).
2. **Esquema V005:** columnas presentes con defaults; índice parcial rechaza doble inicio activo y acepta tras cancelar; FK `turno_original_id`.
3. **Creación e idempotencia:** 201 con `fecha_hora_fin` derivado (RN-02), 400 sin `clave_externa`, 200 + `duplicado` en reintento (incluido cuando el cupo ya fue tomado), 404 FK, 409 `PRESTACION_INACTIVA`.
4. **Anti-solapamiento:** 409 cruzado con `conflicto`, 201 contiguos, 201 sobre inicio cancelado, carrera (dos hilos con el mismo profesional → una sola fila) vía transacción real.
5. **RBAC y disponibilidad de rutas:** 403 ASISTENTE en `POST/GET /api/bloqueos` y en `sobreturno = true` (+ fila `ACCESO_DENEGADO`), 401 sin sesión, 200 ADMIN, 200 ASISTENTE en `GET /api/turnos` y `GET /api/turnos/prestaciones`.
6. **Horarios/bloqueos:** 409 `FUERA_DE_HORARIO`, 409 `TURNO_EN_BLOQUEO`, 201 con sobreturno (ADMIN), bloqueo no altera turnos existentes.
7. **Estados y auditoría:** cada arista válida → 200 + fila `TURNO_ESTADO {antes, despues}`; terminal → 409 sin fila; mismo estado → 200 sin fila; 400/404.
8. **Reprogramación:** cancela+crea con trazabilidad, dos filas de auditoría, reintento idempotente, 409 sobre turno no activo.
9. **Disponibilidad:** excluye ocupados/bloqueados, límites del horario, slots por duración de prestación.
10. **Regresión:** suite completa C-01…C-06 sin cambios (incluidos los tests de C-02 citados en D5).

## Risks / Trade-offs

- [**`V005` posterior a la `V004` de C-05**] → C-05 aplica `V004__pacientes.sql` antes (C-10 depende de C-05); C-06 no migra. Si un tercer cambio necesitara migración, la numeración se acuerda antes de implementar (C-06 design Risks).
- [**KB `04_modelo_de_datos.md` §Turno no lista `sobreturno` ni `turno_original_id`**] → son requeridas por US-005 y RN-11 que la misma KB define; se agregan en `V005` y se anota la **sincronización de la KB al archivar** (regla 15: nombres alineados a la KB — aquí se alinea la KB al dominio, no al revés).
- [**Tensión matriz KB (Turno CRU incluye «bloqueos») vs. Flujo 3 (403)**] → resuelta a favor de lo más restrictivo en el servidor (D2); conviene que el operador clarifique el rótulo de la fila Turno al archivar. Ningún permiso se amplía.
- [Sin *exclusion constraint*: un bug futuro que se saltee el lock podría insertar un solapamiento cruzado] → mitigado con el helper único de creación (D3) + backstop parcial para inicio idéntico; la extensión `btree_gist` queda descartada por V003 (sin superuser). Si aparece concurrencia real multi-writer, reevaluar con `odonto_admin`.
- [**La carrera de solapamiento es difícil de testear determinísticamente**] → se prueba con dos transacciones reales en paralelo (una espera el lock y luego recibe 409) y, como red de seguridad, el escenario de índice parcial.
- [`fecha_hora_fin` nullable en el esquema] → C-10 siempre lo escribe; la query es tolerante al NULL de forma conservadora (rechaza ante la duda). `SET NOT NULL` quedó descartado para no romper fixtures existentes de C-02.
- [RN-10 (AUSENTE automático por ventana de gracia) y RN-12 (lista de espera) no tienen change] → fuera de alcance de C-10; quedan en Open Questions para el roadmap.
- [Auditoría en la misma transacción] → trade-off ya aceptado en C-04/C-06.
- [Duplicidad de lectura de prestaciones (`/api/prestaciones` de C-06 y `/api/turnos/prestaciones` de C-10)] → deliberada: dos recursos con permisos distintos sobre el mismo catálogo, decisión del operador 2026-12-06; la escritura es una sola (C-06).
- [El `POST /api/turnos` acopla a C-11 y C-13 al shape de error `codigo`] → mismo contrato de C-06 (ProblemDetail + `codigo` + `conflicto`), estable para los consumidores.

## Migration Plan

1. Crear `backend/src/main/resources/db/migration/V005__agenda_turnos.sql` con las tres sentencias de D5 (idempotentes por naturaleza: `ADD COLUMN` sobre base recién creada por V001–V003; el `DROP CONSTRAINT`/`CREATE INDEX` se aplica una sola vez — Flyway registra la migración y no re-ejecuta).
2. Verificar en base dev existente: `docker compose` (Postgres 16) + `gradlew bootRun` → Flyway aplica `V005` y el health check sigue en 200 (spec `deployment`); `V001`–`V003` conservan checksum.
3. Tests de esquema (D11.2) + suite completa sin regresiones (D11.10).
4. **Rollback:** revertir el commit (los endpoints son aditivos) y, si hiciera falta revertir el esquema, `DROP COLUMN` + recrear el constraint total como script manual (`odonto_owner` es el dueño de la tabla tras V003); en la base dev sin datos también vale recrear el volumen y re-correr Flyway.

## Open Questions

- **Sincronización de la KB al archivar**: sumar `sobreturno` y `turno_original_id` a `04_modelo_de_datos.md` §Turno y aclarar el rótulo de la fila Turno (bloqueos = solo ADMIN). No cambia este plan; es documental.
- **AUSENTE automático (RN-10)**: quién ejecuta la ventana de gracia (job `@Scheduled` en C-12 recordatorios o change nuevo) — ningún change del roadmap lo cubre hoy. C-10 deja `AUSENTE` manual operativo; el spec no exige el job.
- **Límite de reprogramaciones (RN-11) para el paciente**: requiere una clave de `parametro` nueva que el catálogo cerrado de C-06 no tiene → coordinar con C-13/C-06 (aquí no aplica: solo el personal reprograma).
- **Concurrencia multi-writer de turnos**: si en el futuro conviven varios procesos escribiendo agenda, valorar la *exclusion constraint* (D3) con extensión vía `odonto_admin`.

Ninguna de estas preguntas altera los specs ni el desglose de tareas de este change.

## Contrato del tramo mínimo (2026-12-08)

Slice aprobado por la dueña: agenda del día + disponibilidad + alta de turno sin solapamientos. Todo bajo el recurso `TURNO` (ADMIN y ASISTENTE; 401 sin sesión; el filtro RBAC no se tocó). JSON `snake_case`; todas las horas se devuelven con offset de `America/Argentina/Buenos_Aires` (`-03:00`); las entradas aceptan cualquier offset ISO-8601 (`Z`, `-03:00`). Errores: ProblemDetail con `codigo` (+ `campos` en 400, + `conflicto` en `TURNO_SOLAPADO`). Las mutaciones exigen el header CSRF como el resto de la API.

**Decisión del slice (no definida en D1):** se agrega `GET /api/turnos/profesionales` (profesionales activos, solo lectura bajo `TURNO`) porque la UI necesita elegir profesional; `/api/turnos/**` ya está mapeado a `TURNO`, no hay cambios en `MatrizPermisos` ni en el filtro. Los bloqueos se **restan** de la disponibilidad y se **validan** al crear (`TURNO_EN_BLOQUEO`), pero `POST/GET /api/bloqueos` queda diferido.

| Endpoint | Respuesta |
|---|---|
| `GET /api/turnos/profesionales` | `200 [{id, nombre, especialidad, matricula}]` (`especialidad`/`matricula` pueden ser `null`) |
| `GET /api/turnos/prestaciones` | `200 [{id, nombre, duracion_min, precio, requiere_presupuesto}]` solo activas |
| `GET /api/turnos?fecha=YYYY-MM-DD&profesional_id=&vista=diaria\|semanal` | `200 [Turno]` ordenado por inicio, todos los estados (la UI filtra CANCELADO si quiere). `profesional_id` y `vista` opcionales (`diaria` por defecto; `semanal` = 7 días). 400 `DATOS_INVALIDOS` si falta/está mal `fecha` o `vista` inválida |
| `GET /api/turnos/disponibilidad?fecha=&profesional_id=&prestacion_id=` | `200 {fecha, profesional_id, prestacion_id?, duracion_min?, huecos:[{inicio, fin}]}`. Sin `prestacion_id`: intervalos libres (horario − bloqueos − turnos RESERVADO/CONFIRMADO). Con `prestacion_id`: slots consecutivos de `duracion_min` dentro de cada intervalo libre (arrancan donde empieza el hueco, sin redondeo fijo). 400 sin `fecha`/`profesional_id`; 404 `PROFESIONAL_NO_ENCONTRADO` / `PRESTACION_NO_ENCONTRADA`; 409 `PRESTACION_INACTIVA` |
| `POST /api/turnos` body `{clave_externa, paciente_id, profesional_id, prestacion_id, fecha_hora_inicio, notas?}` | `201 Turno` con `duplicado:false`; reintento con la misma clave: `200 Turno` con `duplicado:true` (sin revalidar disponibilidad) |

`Turno` = `{id, paciente:{id,nombre,apellido}, profesional_id, prestacion:{id,nombre,duracion_min}, fecha_hora_inicio, fecha_hora_fin, estado, origen, sobreturno, clave_externa, notas?, duplicado?}` (`duplicado` solo en el POST).

Errores de `POST /api/turnos`: 400 `CLAVE_EXTERNA_REQUERIDA`; 400 `DATOS_INVALIDOS` (`campos:[...]`: `paciente_id`, `profesional_id`, `prestacion_id`, `fecha_hora_inicio`); 404 `PACIENTE_NO_ENCONTRADO` / `PROFESIONAL_NO_ENCONTRADO` / `PRESTACION_NO_ENCONTRADA`; 409 `PACIENTE_INACTIVO` / `PRESTACION_INACTIVA` / `FUERA_DE_HORARIO` / `TURNO_EN_BLOQUEO` / `TURNO_SOLAPADO` (con `conflicto: Turno`, el turno que ocupa el lugar). `sobreturno` en el body se ignora (diferido; siempre `false`).

Anti-solapamiento: transacción + `SELECT … FROM profesional WHERE id=? FOR UPDATE` (serializa por profesional) → chequeo de `clave_externa` → validaciones → query de rangos `[inicio, fin)` sobre RESERVADO/CONFIRMADO → `INSERT` → `TURNO_ALTA`; backstop: índice único parcial `uq_turno_profesional_inicio_activo` (V005) con captura de `23505` por nombre de constraint.
