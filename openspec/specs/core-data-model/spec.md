# core-data-model Specification

## Purpose

Definir el esquema persistente de la Fase 1a del sistema (12 tablas con sus tipos, claves e índices, single-tenant sin `tenant_id`) como base común de integridad para todos los changes posteriores.

## Requirements

### Requirement: Migración inicial del esquema de la Fase 1a
El sistema SHALL provisionar el esquema de la Fase 1a mediante una migración Flyway que crea las tablas `usuario`, `paciente`, `profesional`, `horario_profesional`, `bloqueo_agenda`, `prestacion`, `turno`, `recordatorio`, `auditoria_log`, `ficha_clinica`, `odontograma_estado` y `evolucion` con sus atributos según `04_modelo_de_datos.md`.

#### Scenario: Base nueva con migración aplicada
- **WHEN** el backend arranca por primera vez contra una base PostgreSQL vacía
- **THEN** las 12 tablas existen y Flyway registra la migración como aplicada

#### Scenario: Arranque posterior sin re-ejecución
- **WHEN** el backend vuelve a arrancar con la migración ya aplicada
- **THEN** la migración no se re-ejecuta y el arranque falla si el checksum del archivo cambió

### Requirement: Single-tenant sin campo de tenant
El esquema MUST NO contener ningún campo de aislamiento por tenant (`tenant_id` ni equivalente) en ninguna tabla, ni constraint que lo anticipe (DD-09 / PQ-08 resuelta, 2026-12-04).

#### Scenario: Inspección del esquema
- **WHEN** se listan las columnas de todas las tablas de la base
- **THEN** no existe ninguna columna de tenant en ninguna tabla

### Requirement: Integridad referencial según el ERD
El esquema SHALL implementar las relaciones del ERD de `04_modelo_de_datos.md` como claves foráneas, incluida la relación 1:1 `paciente` → `ficha_clinica`.

#### Scenario: Turno referencial inválido rechazado
- **WHEN** se inserta un `turno` con un `paciente_id`, `profesional_id` o `prestacion_id` inexistente
- **THEN** la base rechaza la operación por violación de clave foránea

#### Scenario: Segunda ficha clínica para el mismo paciente
- **WHEN** se intenta insertar una segunda `ficha_clinica` para un `paciente_id` que ya tiene una
- **THEN** la base rechaza la operación por violación de unicidad de la relación 1:1

### Requirement: Índices de consulta de la Fase 1a
El esquema SHALL crear los índices de búsqueda definidos en la KB: `usuario.email`, `paciente.dni`, `paciente.apellido`, `turno (paciente_id, fecha_hora_inicio)`, `turno (estado, fecha_hora_inicio)`, `recordatorio (estado, programado_para)` y sobre `auditoria_log` los triples `(recurso, recurso_id)`, `(fecha)` y `(usuario_id, fecha)`.

#### Scenario: Índices disponibles tras la migración
- **WHEN** la migración se aplica sobre una base nueva
- **THEN** cada uno de los índices listados existe y es consultable

### Requirement: Bajas lógicas, no borrado físico
El esquema SHALL modelar la desactivación de `usuario`, `profesional` y `prestacion` como bajas lógicas (`activo = false`), preservando los registros históricos (turnos y auditoría asociados) (KB `04_modelo_de_datos.md`).

#### Scenario: Desactivar un usuario conserva su historial
- **WHEN** se marca `activo = false` en un `usuario` que tiene turnos y auditoría asociados
- **THEN** los turnos y registros de auditoría permanecen intactos en la base

### Requirement: Columnas de paciente para cifrado, unicidad de DNI, consentimiento y baja lógica
Una migración Flyway nueva (sin alterar `V001`–`V003`) SHALL agregar a `paciente`: índice ciego de DNI con índice único, `clave_externa` con índice único (idempotencia del alta, RN-13), `activo` (default `true`) y fecha de baja, versión de consentimiento, columnas normalizadas de apellido/nombre para búsqueda, y `fecha_nacimiento` como texto para alojar el valor cifrado. Sin `tenant_id` (DD-09).

#### Scenario: Paciente nuevo activo por defecto
- **WHEN** se inserta un paciente sin indicar `activo`
- **THEN** la fila queda con `activo = true` y sin fecha de baja

#### Scenario: Índice ciego de DNI único
- **GIVEN** un paciente con un valor de índice ciego de DNI
- **WHEN** se inserta otro paciente con el mismo valor de índice ciego
- **THEN** la inserción falla con SQLState `23505`

#### Scenario: Clave externa única
- **GIVEN** un paciente con `clave_externa = K`
- **WHEN** se inserta otro paciente con la misma `clave_externa`
- **THEN** la inserción falla con SQLState `23505` sobre `uq_paciente_clave_externa`

#### Scenario: Pacientes sin clave externa
- **WHEN** se insertan dos pacientes con `clave_externa` NULL
- **THEN** ambas inserciones se aceptan

#### Scenario: Pacientes sin DNI
- **WHEN** se insertan dos pacientes sin DNI (índice ciego NULL)
- **THEN** ambas inserciones se aceptan

#### Scenario: Migraciones previas intactas
- **WHEN** Flyway valida el esquema tras aplicar la migración nueva
- **THEN** `V001`, `V002` y `V003` conservan su checksum y la validación es exitosa

### Requirement: Columnas de sobreturno y trazabilidad de reprogramación en turno
El esquema SHALL mantener en `turno` las columnas `sobreturno BOOLEAN NOT NULL DEFAULT FALSE` (marca el turno creado fuera de la disponibilidad regular, RN-04/US-005) y `turno_original_id BIGINT` con clave foránea autocíclica hacia `turno.id` e índice de consulta (trazabilidad de la reprogramación: el turno nuevo referencia al cancelado, RN-11), sin ningún campo de tenant (DD-09).

#### Scenario: Turno de creación normal
- **WHEN** se inserta un turno sin indicar sobreturno ni reprogramación
- **THEN** la fila queda con `sobreturno = false` y `turno_original_id` NULL

#### Scenario: Reprogramación con trazabilidad
- **WHEN** se inserta el turno nuevo de una reprogramación con `turno_original_id` apuntando al turno cancelado
- **THEN** la base acepta el registro y la FK autocíclica queda resuelta

#### Scenario: Referencia a turno inexistente
- **WHEN** se inserta un turno con `turno_original_id` de un id inexistente
- **THEN** la base rechaza la operación por violación de clave foránea
