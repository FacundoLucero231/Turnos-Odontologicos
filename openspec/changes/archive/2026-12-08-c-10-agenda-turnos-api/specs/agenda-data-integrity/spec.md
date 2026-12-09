# Spec Delta

## Purpose

Ajustar las garantías de integridad de `turno` tras la API de C-10: la `clave_externa` sigue siendo opcional en el esquema pero pasa a ser obligatoria en la API de creación, y la defensa anti-solapamiento pasa de un constraint total a un índice único parcial sobre turnos activos para no bloquear la reutilización de un inicio cancelado.

## MODIFIED Requirements

### Requirement: Idempotencia de creación de turno
El esquema SHALL imponer unicidad sobre `turno.clave_externa` (RN-13, DD-07): un reintento con la misma clave MUST devolver el turno existente en lugar de crear un duplicado. La columna es opcional en el esquema (NULL no participa en la unicidad), pero la API de creación de turnos (C-10, spec `agenda-turnos`) MUST exigirla en toda creación (regla dura 4).

#### Scenario: Reintento con la misma clave
- **WHEN** se crea un segundo turno con una `clave_externa` que ya existe
- **THEN** la base rechaza el segundo INSERT y el sistema devuelve el turno original, sin duplicado

#### Scenario: Turno sin clave externa
- **WHEN** se inserta un turno sin `clave_externa` directamente en la base
- **THEN** la base acepta el registro, porque la restricción única solo aplica a valores no nulos (la API de C-10 nunca envía NULL — ver `agenda-turnos`)

### Requirement: Defensa anti-solapamiento en la base
El esquema SHALL incluir un índice único **parcial** sobre `(profesional_id, fecha_hora_inicio)` de `turno` restringido a los estados `RESERVADO` y `CONFIRMADO`, como última línea de defensa del anti-solapamiento (RN-01); la validación completa de rangos MUST ser atómica en el servidor (C-10). Un turno `CANCELADO`, `ATENDIDO` o `AUSENTE` MUST poder coexistir con uno nuevo en la misma `fecha_hora_inicio` (reagendar el cupo cancelado).

#### Scenario: Mismo profesional, mismo inicio rechazado
- **WHEN** se inserta un segundo turno `RESERVADO` del mismo profesional con exactamente la misma `fecha_hora_inicio`
- **THEN** la base rechaza la operación por violación del índice único parcial

#### Scenario: Inicio reutilizado tras cancelar
- **WHEN** existe un turno `CANCELADO` del mismo profesional con `fecha_hora_inicio = X` y se inserta un turno nuevo `RESERVADO` en `X`
- **THEN** la base acepta el registro porque el índice parcial solo cubre turnos activos
