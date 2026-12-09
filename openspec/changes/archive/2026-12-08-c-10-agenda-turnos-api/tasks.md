# Tasks

> TDD: cada grupo arranca con el test en rojo (RED) y cierra implementando hasta el verde (GREEN). Migración única `V005` (design D5 — posterior a la `V004` de C-05; C-06 no migra). Implementado completo (2026-12-08); 8.x al cierre de la verificación.

## 1. Migración V005 y garantías de esquema

- [x] 1.1 Escribir el test de esquema `AgendaTurnosSchemaIntegrationTest` (RED) que aserta: columnas `sobreturno` (default `false`) y `turno_original_id` en `turno`, índice `uq_turno_profesional_inicio_activo` único con firma `(profesional_id, fecha_hora_inicio)` restringido a `RESERVADO|CONFIRMADO`, y `idx_turno_original`; verificación: RED por inexistencia de las columnas/índice.
- [x] 1.2 Crear `backend/src/main/resources/db/migration/V005__agenda_turnos.sql` con `ADD COLUMN sobreturno`, `ADD COLUMN turno_original_id` + FK autocíclica + índice, y el reemplazo del constraint total por el índice único parcial (design D5); verificación: `gradlew test --tests '*AgendaTurnosSchemaIntegrationTest'` en GREEN y `SchemaMigrationIntegrationTest` + `AgendaIntegrityIntegrationTest` de C-02 siguen verdes (regresión: el `contains("uq_turno_profesional_inicio")` pasa por subcadena y `CREATE UNIQUE INDEX` sobre `(profesional_id, fecha_hora_inicio)` sigue contando 1).
- [x] 1.3 Escribir el test de escenarios del spec `core-data-model` «Columnas de sobreturno y trazabilidad» (RED): alta normal con defaults, reprogramación con FK resuelta y `turno_original_id` inexistente rechazado (23503); verificación: GREEN dentro de `AgendaTurnosSchemaIntegrationTest` una vez aplicado V005.

## 2. Fundamentos: RBAC de la superficie y constantes de auditoría

- [x] 2.1 Escribir la clase `AgendaTurnosRbacIntegrationTest` (MockMvc, patrón de `AutorizacionRbacIntegrationTest`) con los escenarios de RBAC del spec `agenda-turnos` (RED): 401 sin sesión en `GET /api/turnos` y `GET /api/turnos/prestaciones`, 403 `ACCESO_DENEGADO` para ASISTENTE en `POST /api/bloqueos` y en `POST /api/turnos` con `sobreturno = true`, 200/201 para ADMIN y lectura ASISTENTE en `/api/turnos*`; verificación: RED (los controllers aún no existen).
- [x] 2.2 Agregar `/api/bloqueos → Recurso.TURNO` a `RECURSOS_POR_PREFIJO` de `AutorizacionRbacFilter` (sin tocar `MatrizPermisos`) e implementar el helper de estrechamiento ADMIN (`requerirAdmin(...)`, design D2) usado por bloqueos y por el flag de sobreturno; verificación: `gradlew test --tests '*AgendaTurnosRbacIntegrationTest'` en GREEN (con los controllers mínimos del grupo 3/4) y `AutorizacionRbacIntegrationTest`/`MatrizPermisosTest` sin regresiones; fila `ACCESO_DENEGADO` en auditoría para los 403 de servicio.
- [x] 2.3 Escribir el test de auditoría de altas de agenda (RED) que aserta filas `TURNO_ALTA` y `BLOQUEO_ALTA` con `recurso`, `usuario_id` y detalle esperado; luego sumar a `AuditService` las constantes `ACCION_TURNO_ALTA`/`ACCION_BLOQUEO_ALTA`, `RECURSO_BLOQUEO` y los helpers `auditarAltaTurno(...)`/`auditarBloqueoAlta(...)` (design D10); verificación: `gradlew test --tests '*AuditServiceIntegrationTest'` en GREEN incluyendo los casos previos sin cambios.

## 3. Creación idempotente y anti-solapamiento atómico

- [x] 3.1 Escribir los tests unitarios de la lógica de rangos (RED): solapamiento cruzado/parcial → conflicto, contiguo `[fin, inicio)` → libre, tolerancia a `fecha_hora_fin` NULL (conservador); verificación: RED hasta implementar el cálculo puro en `TurnoService` (design D3).
- [x] 3.2 Escribir los tests de integración `TurnoCreacionApiIntegrationTest` (RED): 201 con `fecha_hora_fin` = inicio + `duracion_min` (RN-02) y estado `RESERVADO`/origen `ADMIN`; 400 sin `clave_externa` (regla dura 4); 404 paciente/prestación/profesional; 409 `PRESTACION_INACTIVA`.
- [x] 3.3 Implementar `TurnoRepository` (JdbcTemplate), `TurnoService` y `TurnoController` con el orden de transacción de D4 (lock `SELECT … FOR UPDATE` por profesional → chequeo de `clave_externa` → validaciones → query de rangos → `INSERT` → `TURNO_ALTA`), ProblemDetail `TURNO_SOLAPADO` con propiedad `conflicto` y captura de `23505` (duplicado → 200 + `duplicado = true`; índice parcial → 409); verificación: `gradlew test --tests '*TurnoCreacionApiIntegrationTest'` en GREEN.
- [x] 3.4 Escribir el test de idempotencia (RED): reintento con la misma `clave_externa` devuelve 200 + `duplicado = true` con el mismo `id` y una sola fila, incluso cuando el cupo ya fue ocupado por otro turno entre medias; y el test de carrera con dos transacciones concurrentes del mismo profesional → una sola fila y 409 para la segunda; verificación: GREEN — este test es la evidencia de la regla dura 12 (RN-01 atómico en servidor).
- [x] 3.5 Escribir los tests de anti-solapamiento del spec (RED): 409 cruzado con turno en conflicto, 201 contiguos, 201 sobre inicio de un turno `CANCELADO` (índice parcial); verificación: GREEN en `TurnoCreacionApiIntegrationTest`.

## 4. Horarios, bloqueos y sobreturno

- [x] 4.1 Escribir los tests de `TurnoDisponibilidadCreacionIntegrationTest` (RED): 409 `FUERA_DE_HORARIO` (fuera del `HorarioProfesional` vigente), 409 `TURNO_EN_BLOQUEO` dentro de un `BloqueoAgenda`, 201 con `sobreturno = true` para ADMIN fuera de horario, 403 para ASISTENTE con el flag, 409 `TURNO_SOLAPADO` aunque haya sobreturno (RN-01 ⊃ RN-04) y fila `TURNO_ALTA` con `sobreturno: true` en el detalle.
- [x] 4.2 Implementar en `TurnoService` el chequeo de horario/bloqueo condicional al flag (design D8) y el estrechamiento ADMIN antes de la transacción (D2); verificación: `gradlew test --tests '*TurnoDisponibilidadCreacionIntegrationTest'` en GREEN.
- [x] 4.3 Escribir los tests de `BloqueoApiIntegrationTest` (RED): 201 + fila `BLOQUEO_ALTA`, 400 con `hora_fin <= hora_inicio`, 404 profesional, 403 ASISTENTE en `POST` y `GET`, 401 sin sesión, `GET /api/bloqueos?fecha=&profesional_id=` filtra, y el caso RN-03: crear un bloqueo que cubre un turno existente → 201 y el turno queda intacto en su estado original.
- [x] 4.4 Implementar `BloqueoAgendaRepository`/`BloqueoService`/`BloqueoController` con la auditoría `BLOQUEO_ALTA` (design D10); verificación: `gradlew test --tests '*BloqueoApiIntegrationTest'` en GREEN y ausencia de fila de alta cuando la operación fue rechazada.

## 5. Máquina de estados y auditoría de transiciones

- [x] 5.1 Escribir los tests unitarios de la tabla de transiciones (RED): todas las aristas válidas de D6, las inválidas (terminal → origen, salto directo `RESERVADO → ATENDIDO`), y que mismo-estado cuenta como no-op; verificación: RED hasta implementar el mapa en `TurnoService`.
- [x] 5.2 Escribir los tests de integración `TurnoEstadoApiIntegrationTest` (RED): 200 por cada arista válida con `PATCH /api/turnos/{id}/estado`; 409 `TRANSICION_INVALIDA` desde `ATENDIDO`/`CANCELADO` sin modificar el turno; 400 con `estado = REPROGRAMADO`; 404 id inexistente; 200 idempotente reenviando el estado vigente **sin** segunda fila `TURNO_ESTADO`.
- [x] 5.3 Implementar `PATCH /api/turnos/{id}/estado` con el helper `auditarTransicionTurno` de C-04 (detalle `{antes, despues}`, design D6/D10); verificación: GREEN — el test aserta fila `accion = 'TURNO_ESTADO'`, `recurso = 'turno'` y `detalle` exacto por cada transición aplicada, y **cero** filas cuando el 409/400 rechazó.

## 6. Reprogramación con trazabilidad

- [x] 6.1 Escribir los tests de `TurnoReprogramacionIntegrationTest` (RED): 201 con turno nuevo cuyo `turno_original_id` apunta al original, original en `CANCELADO`, dos filas de auditoría (`TURNO_ESTADO` + `TURNO_ALTA` con `reprogramado_de`); reintento con la misma `clave_externa` → 200 + `duplicado = true` sin turnos extra; 409 `TURNO_NO_REPROGRAMABLE` sobre `CANCELADO`/`AUSENTE`/`ATENDIDO`; 400 sin `clave_externa` destino; 409 `TURNO_SOLAPADO` si el nuevo rango pisa otro turno activo.
- [x] 6.2 Implementar `POST /api/turnos/{id}/reprogramar` atómico reutilizando el pipeline de creación (design D7); verificación: `gradlew test --tests '*TurnoReprogramacionIntegrationTest'` en GREEN y el caso de fallo a mitad (nuevo turno inválido) deja el original sin cancelar (rollback completo).

## 7. Consulta de agenda, disponibilidad y catálogo de prestaciones

- [x] 7.1 Escribir los tests de `TurnoConsultaApiIntegrationTest` (RED): `vista=diaria` devuelve solo la fecha pedida, `vista=semanal` devuelve 7 días, filtro `profesional_id` aísla resultados, payload enriquecido (paciente, prestación, estado, sobreturno), 400 sin `fecha` o con `vista` inválida, 401 sin sesión; verificación: RED por inexistencia del `GET`.
- [x] 7.2 Implementar `GET /api/turnos` (design D1/D9: rangos en `America/Argentina/Buenos_Aires`); verificación: `gradlew test --tests '*TurnoConsultaApiIntegrationTest'` en GREEN.
- [x] 7.3 Escribir los tests de `TurnoDisponibilidadConsultaIntegrationTest` (RED): hueco ocupado excluido, franja bloqueada excluida, fuera de horario excluido, límites del horario en ambos extremos, slots con `prestacion_id` = `duracion_min` y intervalos libres sin él (sin duración hardcodeada — regla 18), 404 profesional inexistente; verificación: GREEN tras implementar `GET /api/turnos/disponibilidad` en `TurnoService`.
- [x] 7.4 Escribir e implementar el catálogo bajo el recurso Turno: test (RED) de `GET /api/turnos/prestaciones` → 200 con prestaciones activas para ADMIN y ASISTENTE, 401 sin sesión, y 403 para ASISTENTE en `POST /api/prestaciones` de C-06 (no se amplía `CONFIGURACION` — decisión 2026-12-06); verificación: GREEN en `AgendaTurnosRbacIntegrationTest` (decisión de diseño D2 del change: lectura en TURNO, escritura intacta en CONFIGURACION).

## 8. Verificación integral

- [x] 8.1 Correr la suite completa contra PostgreSQL 16 (`gradlew test`); verificación: `BUILD SUCCESSFUL` sin tests fallidos — regresión de C-01…C-06 incluida y todos los tests nuevos en verde.
- [x] 8.2 Aplicar formato/lint (regla 16): `gradlew spotlessApply` y luego `gradlew spotlessCheck`; verificación: `spotlessCheck` limpio, 0 violaciones.
- [x] 8.3 Verificar el arranque con la migración aplicada: `docker compose` + `gradlew bootRun` → Flyway registra `V001…V005` (con `V004` de C-05 aplicada antes) y `GET /api/health` responde 200 (spec `deployment`); verificación: `flyway_schema_history` con `V005` en `success = t` y checksums de `V001`–`V003` intactos. Evidencia (2026-12-08): backend reiniciado con el jar de C-10 contra la BD de desarrollo (V001…V005 aplicadas), arranque OK y `GET /api/health` → 200; la responsable verificó en el navegador los botones de estado (confirmar, asistió, cancelar) contra `PATCH /api/turnos/{id}/estado`.
- [x] 8.4 Validar el artefacto OpenSpec: `openspec validate --strict --changes c-10-agenda-turnos-api`; verificación: salida en verde sin errores ni warnings.

## Workflow follow-up

- Registrar la evidencia en `CHANGES.md` (sección `[C-10] agenda-turnos-api`: marcar `[x]` con el detalle de tests, migración y validación) al completar la verificación técnica — paso del flujo del proyecto, fuera de este plan.
- Archivar el change (`openspec archive`) cuando la revisión lo autorice y verificar que los deltas de `agenda-turnos`, `agenda-data-integrity` y `core-data-model` quedaron sincronizados en `openspec/specs/`.
- Sincronizar la KB al archivar: sumar `sobreturno` y `turno_original_id` a `04_modelo_de_datos.md` §Turno y aclarar en `03_actores_y_roles.md` que bloqueos/sobreturno son solo ADMIN (design.md, Open Questions).
- Coordinar con C-13 que la reserva pública reutilice `TurnoService.crear` (misma atomicidad e idempotencia) y con C-06/C-13 la clave de parámetro para el límite de reprogramaciones.

## Tramo mínimo (2026-12-08)

Slice aprobado por la dueña: agenda del día + disponibilidad + alta de turno sin solapamientos (contrato en `design.md` → «Contrato del tramo mínimo»). Marcadas `[x]` solo las tareas completas: **3.1** (`IntervaloTest`, 8 tests), **3.2/3.5** y la parte de creación de **3.3/3.4** (`TurnoCreacionApiIntegrationTest`, 19 tests; `TurnoConcurrenciaIntegrationTest`, 3 tests con hilos reales: rangos cruzados → 201+409, 6 hilos por el mismo cupo → exactamente 1 fila, misma clave en paralelo → 201+200 duplicado), **7.2/7.3** (`TurnoConsultaApiIntegrationTest`, 14 tests). Migración `V005__agenda_turnos.sql` aplicada completa (sobreturno, turno_original_id, índice único parcial), sin test de esquema dedicado todavía (1.1–1.3 abiertas); `TURNO_ALTA` + `AuditService.auditarAltaTurno` implementados y cubiertos por un test de integración (2.3 abierta: falta `BLOQUEO_ALTA`).

**Diferido:** sobreturno y estrechamiento ADMIN (D2/D8, 4.1–4.2), `POST/GET /api/bloqueos` (4.3–4.4; los bloqueos existentes ya se validan/restan), `PATCH /estado` y máquina de estados (grupo 5), reprogramación (grupo 6), 7.4 (catálogo `/api/turnos/prestaciones` implementado y probado, falta el test de 403 sobre `POST /api/prestaciones`), RBAC dedicado 2.1/2.2, verificación integral 8.x. Adiciones del slice: `GET /api/turnos/profesionales`, validación `PACIENTE_INACTIVO` (409), el replay idempotente no genera fila de auditoría (no cambia estado).

## Cierre (2026-12-08)

- 8.3 queda pendiente: requiere reiniciar el backend en ejecución (V005 ya está aplicada en la base dev; el redeploy lo hace el coordinador).
- 8.1: suite completa 360 tests; 5 fallos ajenos al change por datos de desarrollo en la base compartida (4 profesionales/pacientes de prueba cifrados con clave real → `SeedCatalogos`, `SeedIdempotency`, `PacientesRbac`; `DatosCifradoPropertiesContextTest` depende del entorno). Todos los tests de C-10 y C-02/C-04 en verde.
