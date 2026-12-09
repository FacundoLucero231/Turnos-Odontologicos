# Tasks

## 1. Esquema — migración `V001` y tests de integridad

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V001__schema.sql` con los tipos enum (`rol`, `estado_turno`, `origen_turno`) y las 12 tablas de la Fase 1a con sus columnas, nulos y `creado_en/actualizado_en` según `04_modelo_de_datos.md`, **sin ninguna columna `tenant_id`** (DD-09); verificar aplicando la migración sobre una base vacía (compose de C-01) y listando las 12 tablas en `information_schema`
- [x] 1.2 Agregar en `V001` los constraints únicos con nombre (`uq_usuario_email`, `uq_turno_clave_externa`, `uq_turno_token_autogestion`), el índice único anti-solapamiento `(profesional_id, fecha_hora_inicio)` y los índices de consulta (`paciente.dni`, `paciente.apellido`, `turno(paciente_id, fecha_hora_inicio)`, `turno(estado, fecha_hora_inicio)`, `recordatorio(estado, programado_para)`, `auditoria_log(recurso, recurso_id)`, `auditoria_log(fecha)`, `auditoria_log(usuario_id, fecha)`); verificar con un test de integración que el INSERT duplicado de `usuario.email` y de `token_autogestion` falla, que un turno **sin** `clave_externa` se inserta y que un segundo turno del mismo profesional con el mismo `fecha_hora_inicio` falla (spec `agenda-data-integrity`)
- [x] 1.3 Definir en `V001` las FKs del ERD (incluida 1:1 `paciente` → `ficha_clinica`); verificar con un test que un `turno` con `paciente_id/profesional_id/prestacion_id` inexistente es rechazado y que una segunda `ficha_clinica` para el mismo paciente es rechazada (spec `core-data-model`)
- [x] 1.4 Restringir `turno.estado` y `turno.origen` con sus enums/checks; verificar con un test que `estado = 'REPROGRAMADO'` y un `origen` fuera de `ADMIN|PUBLICO|LISTA_ESPERA` son rechazados por la base, y que `estado = 'RESERVADO'` es aceptado (spec `agenda-data-integrity`)
- [x] 1.5 Verificar con un test que ninguna tabla del esquema contiene una columna `tenant` (query a `information_schema.columns` con `column_name ILIKE '%tenant%'` que debe volver vacía — spec `core-data-model`, DD-09)

## 2. Seed — migración `V002` idempotente y tests

- [x] 2.1 Crear `backend/src/main/resources/db/migration/V002__seed.sql` con `INSERT ... ON CONFLICT DO NOTHING`: usuario `ADMIN` provisorio con `debe_cambiar_password = true`, el enum de roles `ADMIN/ASISTENTE` y el `profesional` por defecto vinculado a ese usuario (decisión 4 del design); verificar con un test que tras aplicar el seed existe exactamente un `ADMIN` marcado para cambio de contraseña (spec `initial-seed-data`)
- [x] 2.2 Agregar en `V002` las 6 prestaciones base (Control, Limpieza, Obturación, Extracción, Endodoncia, Ortodoncia (control)) con `duracion_min > 0` y los 6 horarios por defecto (L-V 09:00-18:00, S 09:00-13:00) del profesional por defecto, sin solaparse; verificar con un test que los conteos y valores son los esperados (spec `initial-seed-data`)
- [x] 2.3 Agregar en `V002` la tabla `parametro` con los parámetros de agenda (anticipación, ventana de cancelación, gracia, cierre de caja, recordatorio 24h/3h) y el texto de consentimiento Ley 25.326 versionado; verificar con un test que cada parámetro existe con valor por defecto modificable sin redeploy y que hay al menos una versión vigente del consentimiento (spec `initial-seed-data`; supuesto documentado en design.md, decisión 3)
- [x] 2.4 Verificar con un test de idempotencia que ejecutar el contenido de `V002` una segunda vez sobre la misma base no cambia ningún conteo de filas sembradas (spec `initial-seed-data`)

## 3. Verificación de integración

- [x] 3.1 Verificar la migración limpia desde cero: `docker compose down -v`, levantar PostgreSQL 16 y arrancar el backend; comprobar que `flyway_schema_history` registra `V001` y `V002` como aplicadas y `GET /api/health` sigue respondiendo 200 (specs `core-data-model` + `health-check` de C-01)
- [x] 3.2 Ejecutar `./gradlew build` (incluye tests de los grupos 1-2 y Spotless — regla dura 16) y verificar que pasa de extremo a extremo

## Workflow follow-up

- Registrar la evidencia y marcar el checkbox de `[C-02]` en `CHANGES.md` siguiendo el Flujo de Trabajo de `AGENTS.md`.
- Correr `openspec validate --strict` y archivar el change cuando el operador lo indique (tras la revisión).
