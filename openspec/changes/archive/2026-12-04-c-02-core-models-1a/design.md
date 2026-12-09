# Design

## Context

C-01 dejó Flyway en el classpath con `backend/src/main/resources/db/migration/` vacío y PostgreSQL 16 operativo vía Docker Compose (`docker/docker-compose.yml`, solo la BD; el backend corre con `gradlew bootRun`). Este change escribe la primera migración real. El contrato de comportamiento está en los deltas `specs/core-data-model/spec.md`, `specs/agenda-data-integrity/spec.md` y `specs/initial-seed-data/spec.md`; la motivación en `proposal.md` (Why). Restricciones que enmarcan el diseño: stack obligatorio DD-01 (JDBC + Flyway, sin JPA/ORM en este change), single-tenant puro sin `tenant_id` (DD-09/PQ-08 resuelta 2026-12-04), idempotencia y auditoría como mínimo obligatorio (DD-07), compliance Ley 25.326 desde el diseño (DD-06), «Configurable > hardcodeado» (PQ-07) y formato/lint antes de cerrar (regla dura 16).

## Goals / Non-Goals

**Goals:**

- Migración única de esquema (V001) que crea las 12 tablas de la Fase 1a con PK/FK/índices y los constraints críticos de `agenda-data-integrity`.
- Seed idempotente (V002) re-ejecutable sin duplicar filas, con los datos de arranque listados en `CHANGES.md` [C-02].
- Tests que verifiquen contra PostgreSQL 16 real: UNIQUE aplican, seed re-ejecutable, estados restringidos, migración limpia desde cero.
- Dejar el esquema listo para C-03 (login sobre `usuario.email`), C-04 (INSERT sobre `auditoria_log`) y C-10 (agenda) sin refactorizar.

**Non-Goals:**

- Revocar UPDATE/DELETE sobre `auditoria_log` (llega en C-04; aquí solo existen la tabla y sus índices).
- Endpoints REST, JPA/Hibernate, servicios de dominio o lógica de transiciones de estado (C-03 en adelante).
- Validación de solapamiento de rangos cruzados (RN-01 completo) y parámetros de agenda expuestos por API (C-10).
- Catálogo de obras sociales, tablas de fase 1b (`presupuesto`, `movimiento_caja`) y `sillon` como entidad.
- Agregar `tenant_id` «por si acaso» — prohibido por DD-09 y regla dura 10.

## Decisions

1. **Dos migraciones versionadas: `V001__schema.sql` (DDL) + `V002__seed.sql` (datos), ambas idempotentes** — separa esquema de datos y permite re-ejecutar el seed manualmente en tests sin re-ejecutar el DDL. El seed usa `INSERT ... ON CONFLICT DO NOTHING` con constraints únicos con nombre conocido. Alternativa considerada: migración repetible `R__seed.sql` (se re-ejecuta al cambiar el checksum) — descartada porque su re-ejecución queda ligada a cambios de archivo, no a una garantía verificable de idempotencia, y el alcance pide probar «seed re-ejecutable sin duplicar» explícitamente.
2. **Enums nativos de PostgreSQL (`CREATE TYPE`) para `rol`, `estado_turno` y `origen_turno`** — la restricción es impermeable a errores de tipeo a nivel de columna, auto-documenta el dominio y permite `ALTER TYPE ... ADD VALUE` sin reescribir la tabla. Alternativa: `CHECK (col IN (...))` — más fácil de modificar pero disperso y sin nombre de tipo reutilizable; queda como recurso si aparece un enum de muchos valores.
3. **Tabla `parametro` (clave/valor/versión/actualizado_en) como repositorio de parámetros de agenda y del texto de consentimiento** — el alcance pide sembrar «parámetros de agenda» y «texto de consentimiento versionado», y ambos deben ser modificables por el admin sin redeploy (PQ-07, RN-05, RN-23), lo que descarta `application.yml`. Esta es una tabla adicional a las 12 listadas en `CHANGES.md` (que enumeran el dominio, no el DDL literal — la KB autoriza variación del DDL físico); queda registrada como supuesto en Open Questions. Alternativa descartada: tabla separada `consentimiento` (más formalidad de la necesaria para v1; la versión en `parametro` cubre RN-23).
4. **El seed crea un `profesional` por defecto vinculado al usuario ADMIN** — `horario_profesional` exige `profesional_id`, y el rol de negocio del admin es «Odontólogo/Administrador» (KB `04_modelo_de_datos.md` §Usuario). Alternativa: sembrar horarios «cuando exista un profesional» (deferido) — descartada porque el alcance exige los horarios por defecto en el seed; el profesional de prueba se desactiva/elimina cuando se cargue el real.
5. **`turno.clave_externa` y `turno.token_autogestion` como UNIQUE simple (NULL participa libremente)** — en PostgreSQL los NULL no colisionan en índices únicos, por lo que el UNIQUE simple ya cumple RN-13 (opcional, sin duplicar) y RN-32 sin índices parciales. Los constraints reciben nombres fijos (`uq_turno_clave_externa`, `uq_turno_token_autogestion`) para el `ON CONFLICT` del seed.
6. **Índice único compuesto `(profesional_id, fecha_hora_inicio)` como defensa de RN-01 en BD** — bloquea el caso más común (doble click / doble request al mismo inicio) incluso si falla la validación de aplicación. Limitación conocida: no detecta rangos que se cruzan con inicios distintos; eso es responsabilidad de la validación atómica del servidor que llega en C-10 (fuera de alcance aquí, documentado en la spec).
7. **Columna `usuario.debe_cambiar_password` (boolean)** — materializa «cambio obligatorio en primer login» (Suposición de la KB) para que C-03 lo consulte sin tocar el esquema de nuevo.
8. **Tests de integración contra PostgreSQL 16 real (compose de C-01), sin H2 ni Testcontainers** — los CHECK/ENUM/índices y el `ON CONFLICT` no son portables a H2, y Testcontainers agregaría una dependencia que SU-04 (sin cloud, local) no pide. Los tests existentes de C-01 ya corren con el datasource real; se sigue ese patrón.

## Risks / Trade-offs

- **[Índice único anti-solapamiento cubre solo inicios idénticos] →** la spec lo declara como última línea de defensa; el rechazo completo de rangos cruzados es de C-10. No se promete más de lo que el índice da.
- **[Seed atado a `V002`: cambiar valores requiere nueva migración] →** el seed idempotente permite escribir `V003__seed_ajuste.sql` o corregir filas; los valores son Suposición (PQ-07) y se re-configuran desde la UI en fases posteriores.
- **[Tabla `parametro` fuera de la lista literal de 12 tablas] →** es la única desviación del alcance escrito; queda documentada aquí y en Open Questions. Si el operador la rechaza, los parámetros caen a `application.yml` (y la spec de parámetros configurables se reescribe).
- **[Usuario ADMIN con contraseña provisoria en la BD] →** obligatorio en el seed, pero exige que C-03 fuerce el cambio en el primer login; el flag `debe_cambiar_password` queda listo desde ahora para no migrar después.
- **[Enum nativo: agregar valores posteriores exige `ALTER TYPE`] →** operación trivial y online en PostgreSQL; preferible a reescribir CHECKs.
- **[Datos de salud en una BD local sin cifrado en reposo] →** fuera de alcance de C-02 (DD-06 lo pospone a un momento documentado); el esquema no lo impide ni lo exige.

## Migration Plan

1. Levantar PostgreSQL 16 (`docker compose up -d`) con `.env` de C-01.
2. Aplicar `V001` + `V002` en el primer arranque (`gradlew bootRun` o `gradlew test`); Flyway registra ambas en `flyway_schema_history`.
3. Verificación: `./gradlew build` (incluye Spotless) pasa y los tests de integridad/seed son verdes.
4. Rollback: en desarrollo, `docker compose down -v` y borrar los archivos de migración (no hay datos valiosos ni entorno productivo); en fases posteriores, Flyway no permite editar migraciones ya aplicadas → cambios por migración nueva (`V003...`).

## Open Questions

- **~~Supuesto a confirmar con el operador~~ RESUELTO (2026-12-04, confirmado por el operador)**: la tabla `parametro` (decisión 3) está **aprobada** — es la única pieza de DDL no listada literalmente en `CHANGES.md` [C-02]. No se mueve a `application.yml`. Ubicación: DDL en `V001__schema.sql` (separación DDL/datos de la decisión 1) y filas sembradas en `V002__seed.sql`.
- Ninguna otra que cambie specs, enfoque o desglose de tareas. **PQ-11** (Mercado Pago) sigue abierta pero bloquea C-25, no este change; **PQ-08** está resuelta (DD-09) y por eso el esquema es single-tenant.
