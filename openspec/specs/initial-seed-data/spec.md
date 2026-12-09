# initial-seed-data Specification

## Purpose

Definir el seed de arranque idempotente del consultorio: usuario ADMIN provisorio, roles, prestaciones base, horarios por defecto, parámetros de agenda configurables y texto de consentimiento Ley 25.326 versionado.

## Requirements

### Requirement: Seed idempotente
El sistema SHALL provener los datos de arranque mediante un seed que puede ejecutarse múltiples veces sin duplicar filas (INSERT con condición de no-duplicado / `ON CONFLICT DO NOTHING`).

#### Scenario: Re-ejecución del seed
- **WHEN** el seed se ejecuta una segunda vez sobre la misma base
- **THEN** los conteos de filas de todas las tablas sembradas no cambian

### Requirement: Usuario ADMIN provisorio con cambio obligatorio de contraseña
El seed SHALL crear exactamente un usuario con rol `ADMIN` sin contraseña usable en el repositorio, marcado para cambio de contraseña obligatorio en el primer login (KB `04_modelo_de_datos.md`, Suposición registrada). La contraseña inicial la define cada instalación con `ADMIN_INITIAL_PASSWORD` y el backend la aplica al arrancar solo si el usuario todavía no la cambió (decisión del usuario 2026-12-09; ídem `asistente@consultorio.local` con `ASISTENTE_INITIAL_PASSWORD`, sembrado en V006).

#### Scenario: Usuario admin presente tras el seed
- **WHEN** el seed se aplica sobre una base nueva
- **THEN** existe exactamente un usuario `ADMIN` marcado con cambio de contraseña obligatorio en el primer login

#### Scenario: Re-ejecución sin duplicar al admin
- **WHEN** el seed vuelve a ejecutarse
- **THEN** sigue habiendo exactamente un usuario `ADMIN`

### Requirement: Roles y prestaciones base
El seed SHALL definir los roles `ADMIN` y `ASISTENTE`, y crear 6 prestaciones base (Control, Limpieza, Obturación, Extracción, Endodoncia, Ortodoncia (control)) con duración en minutos y precio, editables por el admin después del arranque (PQ-07).

#### Scenario: Prestaciones base cargadas
- **WHEN** el seed se aplica sobre una base nueva
- **THEN** existen al menos 6 prestaciones activas, cada una con `duracion_min > 0`

### Requirement: Horarios por defecto del consultorio
El seed SHALL crear los horarios semanales por defecto — lunes a viernes 09:00–18:00 y sábado 09:00–13:00 (Suposición, PQ-07) — asociados al profesional por defecto, sin solaparse entre sí.

#### Scenario: Horarios por defecto presentes
- **WHEN** el seed se aplica sobre una base nueva
- **THEN** existen 6 filas de `horario_profesional` para el profesional por defecto: 5 de lunes a viernes de 09:00 a 18:00 y 1 el sábado de 09:00 a 13:00

### Requirement: Parámetros de agenda configurables
El seed SHALL cargar los parámetros de agenda con sus valores por defecto — anticipación mínima, ventana de cancelación, tolerancia de gracia, horario de cierre de caja y frecuencia de recordatorios (24 h / 3 h) — como datos configurables por el admin, sin valores hardcodeados en el código (RN-05, RN-14, «Configurable > hardcodeado», PQ-07); desde C-06 la modificación se realiza por API (`PUT /api/parametros/{clave}`), sin cambiar código ni redeploy.

#### Scenario: Parámetros con valor por defecto
- **WHEN** el seed se aplica sobre una base nueva
- **THEN** cada parámetro de agenda listado existe con un valor por defecto y puede modificarse sin cambiar código ni redeploy

#### Scenario: Modificación vía API
- **WHEN** un ADMIN cambia `agenda.anticipacion_minima_horas` mediante `PUT /api/parametros/{clave}`
- **THEN** el valor vigente queda actualizado, la versión anterior se preserva sin vigencia y un `GET /api/parametros` devuelve el nuevo valor sin reiniciar la aplicación

### Requirement: Consentimiento de datos sensibles versionado
El seed SHALL cargar el texto de consentimiento de datos sensibles de la Ley 25.326 con número de versión, como texto vigente hasta que el admin cargue una versión nueva (RN-23).

#### Scenario: Consentimiento vigente disponible
- **WHEN** el seed se aplica sobre una base nueva
- **THEN** existe al menos una versión activa del texto de consentimiento Ley 25.326
