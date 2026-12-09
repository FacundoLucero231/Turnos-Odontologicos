# Spec Delta

## Purpose

Garantizar en la base de datos las reglas críticas de integridad del dominio agenda/turnos: idempotencia de creación, token de autogestión único, defensa anti-solapamiento y máquina de estados del turno.

## ADDED Requirements

### Requirement: Idempotencia de creación de turno
El esquema SHALL imponer unicidad sobre `turno.clave_externa` (RN-13, DD-07): un reintento con la misma clave MUST devolver el turno existente en lugar de crear un duplicado. La columna es opcional (NULL no participa en la unicidad).

#### Scenario: Reintento con la misma clave
- **WHEN** se crea un segundo turno con una `clave_externa` que ya existe
- **THEN** la base rechaza el segundo INSERT y el sistema devuelve el turno original, sin duplicado

#### Scenario: Turno sin clave externa
- **WHEN** se crea un turno sin `clave_externa` (alta manual del admin)
- **THEN** la base acepta el registro, porque la restricción única solo aplica a valores no nulos

### Requirement: Token de autogestión único por turno
El esquema SHALL imponer unicidad sobre `turno.token_autogestion` (RN-32): un token de alta entropía MUST remitir a un único turno.

#### Scenario: Dos turnos no comparten token
- **WHEN** se intenta insertar un turno cuyo `token_autogestion` ya pertenece a otro turno
- **THEN** la base rechaza la operación por violación de unicidad

### Requirement: Defensa anti-solapamiento en la base
El esquema SHALL incluir un índice único sobre `(profesional_id, fecha_hora_inicio)` de `turno`, como última línea de defensa del anti-solapamiento (RN-01); la validación completa de rangos superpuestos MUST ser atómica en el servidor y se entrega en C-10.

#### Scenario: Mismo profesional, mismo inicio rechazado
- **WHEN** se inserta un segundo turno del mismo profesional con exactamente la misma `fecha_hora_inicio`
- **THEN** la base rechaza la operación por violación del índice único

### Requirement: Máquina de estados del turno en la BD
El esquema SHALL restringir `turno.estado` a los valores `RESERVADO`, `CONFIRMADO`, `ATENDIDO`, `AUSENTE` y `CANCELADO` (RN-08); la base MUST rechazar cualquier otro valor. Las transiciones entre estados se validan en aplicación (C-10) y toda transición genera `auditoria_log`.

#### Scenario: Estado inválido rechazado
- **WHEN** se inserta o actualiza un turno con `estado = 'REPROGRAMADO'`
- **THEN** la base rechaza la operación por violación del check/enum de estados

#### Scenario: Estado válido aceptado
- **WHEN** se inserta un turno con `estado = 'RESERVADO'`
- **THEN** la base acepta el registro

### Requirement: Origen de reserva restringido
El esquema SHALL restringir `turno.origen` a los valores `ADMIN`, `PUBLICO` y `LISTA_ESPERA` (KB `04_modelo_de_datos.md`).

#### Scenario: Origen inválido rechazado
- **WHEN** se inserta un turno con un `origen` distinto de los tres valores admitidos
- **THEN** la base rechaza la operación
