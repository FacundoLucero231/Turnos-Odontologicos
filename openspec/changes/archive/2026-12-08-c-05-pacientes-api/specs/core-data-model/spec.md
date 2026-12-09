# Spec Delta

## ADDED Requirements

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
