# Design

## Context

- Las tres tablas ya existen desde C-02: `prestacion`, `horario_profesional` (con `uq_horario_profesional_inicio` sobre `(profesional_id, dia_semana, hora_inicio)`) y `parametro` (PK compuesta `(clave, version)` + flag `vigente`, DDL en `V001__schema.sql`, datos en `V002__seed.sql`: 6 prestaciones, 6 horarios del profesional por defecto, 6 parámetros de agenda/recordatorio y el texto de consentimiento). **No hay ninguna capa de aplicación sobre ellas hoy.**
- `AutorizacionRbacFilter` (C-03, design D3) mapea prefijos de URL → recurso de `MatrizPermisos`; el recurso `CONFIGURACION` (ADMIN CRUD · ASISTENTE X · PACIENTE X) **ya está en la matriz**, pero `/api/prestaciones`, `/api/horarios` y `/api/parametros` **no tienen fila de prefijo**: hoy quedan denegadas por defecto para *todos* los roles, incluido el ADMIN (RN-30 funciona, pero la superficie no es usable).
- `AuditService` (C-04) es el único punto de escritura de `auditoria_log` (append-only, sin UPDATE/DELETE); expone `registrar(actor, accion, recurso, recursoId, ip, detalle)` y constantes `ACCION_*`/`RECURSO_*`. Los 403 del filtro ya se auditan solos (`ACCESO_DENEGADO`).
- Estilo del codebase: controllers en `api/`, servicios en `application/`, repositorios con `JdbcTemplate` en `infrastructure/persistence/` (no JPA), errores como `ProblemDetail` RFC 9457 con propiedad `codigo` (`ApiExceptionHandler`), tests de integración MockMvc + `DatabaseTestSupport` contra PostgreSQL 16 real, naming en español (regla 15), formato Spotless (regla 16).
- Flyway ya aplicó `V001`–`V003`: **nunca** se altera el checksum de una migración aplicada (spec `core-data-model`).
- Motivación y alcance: `proposal.md` (Why / What Changes). Requisitos: specs `agenda-config` (nueva) y `initial-seed-data` (delta).

## Goals / Non-Goals

**Goals:**

- Superficie completa de administración de las tres familias (lectura + escritura) con contratos de error claros (400/401/403/404/409 ProblemDetail con `codigo`).
- Anti-solapamiento de horarios **en el servidor** con 409 verificable, incluida la vigencia.
- Parámetros operativos modificables sin redeploy, con histórico de versiones preservado (diseño de `parametro` de C-02).
- Escritura exclusiva del ADMIN vía el filtro RBAC existente (sin ramas de autorización dentro de los controllers) y auditoría de toda escritura por `AuditService`.
- Tests de integración contra PostgreSQL real en verde + suite completa sin regresiones; sin migración nueva.

**Non-Goals:**

- UI de configuración (no hay change de vistas de configuración en el `CHANGES.md` actual; ver Risks).
- Alta/gestión de **profesionales** (el profesional por defecto viene del seed; la gestión de usuarios es C-09).
- Bloqueos de agenda y creación de turnos (C-10); cálculo de disponibilidad (C-10/C-13).
- Versionado vía API del texto de consentimiento Ley 25.326 (`consentimiento.ley_25326` queda fuera del catálogo escribible; su carga legal es C-15).
- Baja física de prestaciones/horarios (DELETE), edición de parámetros por bulk, constraint de solapamiento a nivel BD.

## Decisions

### D1 — Superficie de endpoints y contratos de error

**Elegido:**

| Método y ruta | Éxito | Errores de negocio |
|---|---|---|
| `GET /api/prestaciones?activa=` | 200 lista (filtro opcional) | — |
| `POST /api/prestaciones` | 201 prestación creada | 400 (`duracion_min ≤ 0`, campos faltantes), 409 (`nombre` duplicado) |
| `PUT /api/prestaciones/{id}` | 200 prestación actualizada | 400, 404 (id inexistente), 409 (nombre de otra) |
| `GET /api/horarios?profesional_id=` | 200 lista (filtro opcional) | — |
| `POST /api/horarios` | 201 horario creado | 400 (`hora_fin ≤ hora_inicio`, `dia_semana` fuera de 0–6), 404 (profesional inexistente), 409 (`HORARIO_SOLAPADO` o duplicado exacto) |
| `PUT /api/horarios/{id}` | 200 horario actualizado | 400, 404, 409 (excluyéndose a sí mismo) |
| `GET /api/parametros` | 200 mapa `clave → valor` de los vigentes | — |
| `PUT /api/parametros/{clave}` | 200 con la versión resultante | 400 (valor con formato inválido), 404 (clave fuera del catálogo operativo) |

- El 409 de solapamiento lleva ProblemDetail `codigo = HORARIO_SOLAPADO` y la propiedad `conflicto` con los ids de los horarios en disputa (la UI de C-11 podrá mostrar cuál pisa a cuál).
- Los errores se traducen en `ApiExceptionHandler` (o su equivalente del change) con el patrón existente: `ProblemDetail.forStatusAndDetail(...)` + `title` + `codigo` + `instance` (regla 15/estilo C-03).
- 401 (sin sesión) y 403 (`ACCESO_DENEGADO`) los produce la cadena de seguridad y el filtro RBAC **antes** del dispatcher: los controllers nunca validan rol.

**Por qué:** una tabla de códigos de error única y derivable de la spec hace testeables los escenarios GIVEN/WHEN/THEN sin acoplarlos a clases Java. *Alternativa descartada:* errores genéricos sin `codigo` (rompe el contrato que el frontend ya parsea desde C-03).

### D2 — Estructura de código coherente con C-03/C-04

- `api/`: `PrestacionController`, `HorarioProfesionalController`, `ParametroController` + DTOs *record* de request/response (`*Request`/`*Response`, como `LoginRequest`/`LoginResponse`).
- `application/`: `PrestacionService`, `HorarioProfesionalService`, `ParametroService` — transacciones, validaciones de negocio y llamadas a auditoría.
- `infrastructure/persistence/`: `PrestacionRepository`, `HorarioProfesionalRepository`, `ParametroRepository` con `JdbcTemplate` (mismo patrón que `UsuarioRepository`/`AuditService`: SQL literal, sin JPA).
- Excepciones de dominio nuevas en `domain/` (`HorarioSolapadoException`, `ParametroDesconocidoException`, …) traducidas por el `ApiExceptionHandler`.

**Por qué:** es la estructura que el proyecto ya usa y la que exige la regla dura 15; no introduce frameworks nuevos (regla 1 / DD-01).

### D3 — RBAC: tres prefijos nuevos → recurso `CONFIGURACION`, con la lectura del catálogo de prestaciones amparada en `TURNO`

**Actualización (decisión del operador, 2026-12-06 — posterior a este diseño):** la nota de alcance de `knowledge-base/03_actores_y_roles.md` («Aclaración de alcance», 2026-12-06) manda sobre la lectura literal de la matriz para **`GET /api/prestaciones`**, que pasa a autorizarse contra el recurso **`TURNO`** (R para ADMIN y ASISTENTE, US-002/RN-02: el Asistente crea turnos y la duración se deriva de la prestación). El texto original de D3 se conserva abajo como constancia.

**Elegido (tras la actualización):**

| Ruta | Método | Recurso resuelto por el filtro | ADMIN | ASISTENTE |
|---|---|---|---|---|
| `/api/prestaciones` | `GET` | **`TURNO`** (decisión 2026-12-06) | R ✓ | **R ✓** |
| `/api/prestaciones` | `POST`/`PUT` | `CONFIGURACION` | CRUD ✓ | **403** |
| `/api/horarios` | cualquier método | `CONFIGURACION` | CRUD ✓ | **403** |
| `/api/parametros` | cualquier método | `CONFIGURACION` | CRUD ✓ | **403** |

Se agrega a `RECURSOS_POR_PREFIJO` de `AutorizacionRbacFilter` las entradas `/api/prestaciones`, `/api/horarios` y `/api/parametros` → `CONFIGURACION`, **más un mapa secundario de lectura** (`RECURSO_LECTURA_POR_PREFIJO`: `/api/prestaciones` → `TURNO`) que el filtro consulta solo para `GET` sobre la colección. **No se toca `MatrizPermisos`** (la celda `CONFIGURACION` ya está: ADMIN CRUD, ASISTENTE/PACIENTE sin accesos; la lectura se ampara en la celda `TURNO` de ASISTENTE, que ya es CRU).

Consecuencias:

- ADMIN pasa de 403 (hoy: ruta sin fila) a poder operar; ASISTENTE recibe 403 en `/api/horarios` y `/api/parametros` (cualquier método) y en toda escritura de `/api/prestaciones`, pero **lee** `GET /api/prestaciones`; sin sesión → 401 por la cadena de seguridad; toda denegación queda auditada por el propio filtro (`ACCESO_DENEGADO`).
- El 403 del filtro se cumple **antes** de que el controller ejecute (RN-30).
- La lectura **no** se sirve bajo `/api/turnos/...` (colisionaría con `GET /api/turnos/{id}`): la misma ruta `/api/prestaciones` cambia de recurso según el método.

**Texto original de D3 (constancia, previo a la decisión):** «agregar a `RECURSOS_POR_PREFIJO` de `AutorizacionRbacFilter` las entradas `/api/prestaciones → CONFIGURACION`, `/api/horarios → CONFIGURACION`, `/api/parametros → CONFIGURACION`. **No se toca `MatrizPermisos`**. ASISTENTE recibiría 403 en **cualquier** método, incluida la lectura (la matriz declara X — celda «Configuración del consultorio»).»

**Alternativas descartadas:** (a) validar rol dentro de cada controller — duplica autorización y se olvida en el próximo endpoint; (b) mover las rutas bajo `/api/configuracion/...` — rompe el contrato de rutas que `CHANGES.md` fija para C-06 y para sus consumidores; (c) abrir `LEER` de `CONFIGURACION` al ASISTENTE — requeriría cambiar la matriz de la KB (regla 5); la opción (d), servir la lectura bajo `/api/turnos/prestaciones`, quedó descartada por la decisión 2026-12-06 por colisión con `GET /api/turnos/{id}`.

### D4 — Anti-solapamiento de horarios: semidominio de horas + vigencia, en transacción con lock por profesional

**Elegido:** el servicio calcula en servidor, dentro de una transacción:

1. **Horas como semidominio `[hora_inicio, hora_fin)`**: dos horarios del mismo `dia_semana` se solapan si `nuevo.inicio < existente.fin AND existente.inicio < nuevo.fin`. Los contiguos (fin = inicio) **no** solapan (evita falsos positivos con el turno de la mañana y el de la tarde).
2. **Vigencia como intervalos de fecha inclusivos** con `NULL` como abierto (`vigente_desde NULL` = desde el pasado, `vigente_hasta NULL` = hacia el futuro): solapan si NO (`a.hasta < b.desde` OR `b.hasta < a.desde`) tratando los NULL como infinito. Un horario sin vigencia acotada (los del seed) solapa con cualquier otra vigencia del mismo día/hora.
3. **Serialización:** antes de validar, la transacción hace `SELECT … FROM profesional WHERE id = ? FOR UPDATE` para serializar por profesional; dos altas simultáneas del mismo profesional quedan en fila y la segunda ve a la primera. El chequeo excluye el propio registro en ediciones.
4. El duplicado exacto (`uq_horario_profesional_inicio`) se pre-verifica y responde 409 con el mismo ProblemDetail, para no exponer SQLState crudo.

**Alternativas descartadas:** (a) *exclusion constraint* (`EXCLUDE USING btree_gist` con `daterange`/`timerange`) — la defensa más fuerte, pero exige **migración nueva** (V004), extensión `btree_gist` y este change está deliberadamente sin migración para no chocar con la numeración de migraciones de C-05/C-07 corriendo en paralelo; queda anotada como evolución si algún día hay concurrencia real de configuración; (b) chequeo sin lock — más simple pero deja la carrera entre dos altas simultáneas (barata de cerrar con el `FOR UPDATE`, se elige cerrarla); (c) calcular solapamiento en el frontend — prohibido por la regla dura 12 (RN-01 aplica el mismo principio a la configuración).

*Nota:* RN-01 (turnos) sí exige atomicidad con índice/consulta atómica y llega en C-10; aquí el volumen es un solo admin configurando, por eso el lock a nivel de fila de `profesional` es suficiente y barato.

### D5 — Parámetros: catálogo cerrado con validador por clave y versionado por inserción

**Elegido:**

- **Catálogo escribible** = las 6 claves operativas del seed (`agenda.anticipacion_minima_horas`, `agenda.ventana_cancelacion_horas`, `agenda.tolerancia_gracia_minutos`, `agenda.cierre_caja_hora`, `recordatorio.primer_aviso_horas`, `recordatorio.segundo_aviso_horas`). `consentimiento.ley_25326` queda **fuera** (texto legal versionado; modificarlo por API expondría compliance sin control — es C-15).
- **Validador por clave:** enteros ≥ 0 para horas/minutos; `HH:MM` (00:00–23:59) para el cierre de caja. Clave fuera del catálogo → 404; valor inválido → 400. El validador es una tabla declarativa `clave → predicado` (misma filosofía que `MatrizPermisos`: una sola tabla reviewable contra la KB).
- **Escritura versionada** (respeta el diseño de la tabla de C-02): en una transacción, `UPDATE parametro SET vigente = false WHERE clave = ? AND vigente` + `INSERT` de la versión `max(version) + 1` con `vigente = true`. `GET` lee `WHERE vigente`. El histórico nunca se pierde (coherente con «auditoría es el default» y con el versionado del consentimiento).
- **Sin constraint de unicidad parcial** (`UNIQUE (clave) WHERE vigente`): la unicidad de la versión vigente la garantiza la transacción de escritura; con un solo admin writer el riesgo de carrera es remoto y se acepta para no migrar (ver D4). Se documenta en el javadoc del repository.

**Alternativas descartadas:** (a) *update in-place* del `valor` — simple pero destruye el histórico que la tabla versionada existe para conservar; (b) índice único parcial vigente — requiere migración (mismos costos que D4a); (c) `PUT /api/parametros` en bulk (un solo request con todas las claves) — cómodo para un futuro form, pero obliga a semántica de fallo parcial (¿se aplican las válidas si una falla?); se deja como evolución si aparece la UI.

### D6 — Auditoría vía `AuditService`

**Elegido:** sumar al `AuditService` (C-04) las constantes `ACCION_CONFIG_ALTA = "CONFIG_ALTA"`, `ACCION_CONFIG_EDITA = "CONFIG_EDITA"` y `RECURSO_PRESTACION = "prestacion"`, `RECURSO_HORARIO = "horario_profesional"`, `RECURSO_PARAMETRO = "parametro"`, más un helper `auditarConfiguracion(accion, recurso, recursoId, usuarioId, detalle)` que garantice un único shape de `detalle` (p. ej. `{antes, despues}` para ediciones y `{clave, version}` para parámetros) — misma razón de D3 en C-04: si cada controller armaría el `detalle` a mano, C-18 tendría que interpretar N dialectos.

- Se audita **solo el éxito** de la escritura (un 409/400 no cambió nada); los 403 ya los audita el filtro.
- INSERT síncrono en la transacción de la operación: si la escritura hace rollback, su auditoría también (mismo trade-off aceptado en C-04, ver Risks).

**Alternativa descartada:** no auditar configuración — la excepción global de la KB lo permite técnicamente (el default explícito es Turno/MovimientoCaja/FichaClínica), pero el scope de C-06 y DD-06 piden trazabilidad de quién cambió duraciones/parámetros que gobiernan la agenda; el costo es un `registrar(...)` más.

### D7 — Tests (TDD, integración contra PostgreSQL 16 real)

Orden rojo→verde por grupo, con `DatabaseTestSupport` (transacción + savepoint, patrón del proyecto) y MockMvc para la superficie HTTP:

1. **Unidad:** solapamiento de horas/vigencia (contiguos, solapados, NULL de vigencia) y validadores de parámetros.
2. **Integración RBAC:** 403 ASISTENTE en GET y POST sobre las tres rutas (ProblemDetail `ACCESO_DENEGADO` + fila `ACCESO_DENEGADO` en auditoría), 401 sin sesión, ADMIN supera el filtro.
3. **Integración prestaciones:** altas/ediciones, 400 duración, 409 nombre duplicado, 404 id, baja lógica `activa=false`.
4. **Integración horarios:** 409 solapado (parcial y por vigencia), 201 contiguos y de otro día, 400 rango, 404 profesional, duplicado exacto sin fila extra.
5. **Integración parámetros:** GET con las claves del seed, PUT versiona (anterior `vigente=false`), 404 clave, 400 valores, `GET` refleja el cambio.
6. **Integración auditoría:** filas `CONFIG_ALTA`/`CONFIG_EDITA` con `usuario_id` del ADMIN y detalle esperado; sin fila de alta cuando la escritura fue rechazada.
7. **Regresión:** suite completa (C-01…C-04) sin cambios.

## Risks / Trade-offs

- [~~El ASISTENTE no puede leer `GET /api/prestaciones`, pero C-10/C-11 le piden el catálogo (US-002)~~] → **RESUELTO (decisión del operador, 2026-12-06)**: la nota de alcance de `03_actores_y_roles.md` habilita `GET /api/prestaciones` en **solo lectura para ADMIN y ASISTENTE** (amparado en el permiso R de Turno); toda escritura sigue solo ADMIN. Implementado en D3 (mapa de lectura `RECURSO_LECTURA_POR_PREFIJO`). La escritura de la celda `CONFIGURACION` no se toca: ampliarla a CR requeriría decisión nueva (regla 5).
- [No hay change de UI para configuración en el `CHANGES.md`] → el admin opera por API (o se agrega una vista futura); no bloquea C-06 ni C-10, pero conviene confirmarlo con el operador.
- [Sin defensa a nivel BD para solapamiento de horarios ni para «una sola versión vigente»] → cerrado con transacción + `FOR UPDATE` por profesional (D4/D5); si en el futuro hay concurrencia real, sumar exclusion constraint/partial unique en una migración nueva.
- [Sin migración nueva en este change] → decisión deliberada: tablas y seed ya existen y se evita el riesgo de colisión de numeración de migraciones con los changes que corren en paralelo (C-05). Cualquier futuro V004 debe coordinarse entre changes.
- [`PUT /api/parametros/{clave}` = un request por parámetro] → aceptado para MVP; un bulk con semántica de fallo parcial queda como evolución junto con la UI.
- [Auditoría en la misma transacción: un rollback borra también su fila] → trade-off ya aceptado en C-04 (mejor fallar a no auditar); aquí además solo se auditan escrituras exitosas, que rara vez hacen rollback.
- [La edición de `duracion_min` de una prestación no recalcula turnos ya creados] → correcto e intencional: `fecha_hora_fin` se deriva al crear el turno (C-10) y el histórico no se muta; queda documentado en el javadoc del servicio.

## Migration Plan

1. **Sin migración Flyway**: el change agrega código y tests; `V001`–`V003` no se tocan (checksum intacto, spec `core-data-model`).
2. Despliegue local: `docker compose` (Postgres 16) + `gradlew bootRun` — Flyway valida las 3 migraciones existentes y el health check sigue en 200 (spec `deployment`).
3. Rollback: revertir el commit (los endpoints son aditivos; quitar las 3 entradas del mapa de prefijos devuelve el comportamiento previo — denegación por defecto total — sin tocar datos).

## Open Questions

- **Catálogo de prestaciones para el ASISTENTE en C-10** → **RESUELTO (2026-12-06)** antes de implementar: `GET /api/prestaciones` sirve el catálogo en lectura a ADMIN y ASISTENTE (D3). C-10 puede consumir esa ruta directamente; no hace falta ni `/api/turnos/prestaciones` ni ampliar la celda `CONFIGURACION`.
- **Vista de configuración en el frontend**: si el operador la quiere en el MVP, debe abrirse un change nuevo (hoy no existe en el roadmap); no afecta este plan.

Ambas son diferibles sin cambiar los specs de este change ni el desglose de tareas.
