# Spec Delta

## MODIFIED Requirements

### Requirement: Parámetros de agenda configurables
El seed SHALL cargar los parámetros de agenda con sus valores por defecto — anticipación mínima, ventana de cancelación, tolerancia de gracia, horario de cierre de caja y frecuencia de recordatorios (24 h / 3 h) — como datos configurables por el admin, sin valores hardcodeados en el código (RN-05, RN-14, «Configurable > hardcodeado», PQ-07); desde C-06 la modificación se realiza por API (`PUT /api/parametros/{clave}`), sin cambiar código ni redeploy.

#### Scenario: Parámetros con valor por defecto
- **WHEN** el seed se aplica sobre una base nueva
- **THEN** cada parámetro de agenda listado existe con un valor por defecto y puede modificarse sin cambiar código ni redeploy

#### Scenario: Modificación vía API
- **WHEN** un ADMIN cambia `agenda.anticipacion_minima_horas` mediante `PUT /api/parametros/{clave}`
- **THEN** el valor vigente queda actualizado, la versión anterior se preserva sin vigencia y un `GET /api/parametros` devuelve el nuevo valor sin reiniciar la aplicación
