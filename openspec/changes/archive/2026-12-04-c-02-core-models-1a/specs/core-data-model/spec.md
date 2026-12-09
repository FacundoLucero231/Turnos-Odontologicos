# Spec Delta

## Purpose

Definir el esquema persistente de la Fase 1a del sistema (12 tablas con sus tipos, claves e índices, single-tenant sin `tenant_id`) como base común de integridad para todos los changes posteriores.

## ADDED Requirements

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
