# Spec Delta

## Purpose

Registrar en el modelo de datos las dos columnas que la API de agenda (C-10, migración `V005`) agrega a `turno`: el marcador de sobreturno (US-005/RN-04) y la trazabilidad de reprogramación (RN-11), que `04_modelo_de_datos.md` §Turno no lista pero que sus propias reglas exigen.

## ADDED Requirements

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
