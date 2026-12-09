# agenda-turnos Specification

## Purpose

Exponer la API autenticada de agenda y turnos del consultorio: consulta de la vista diaria/semanal, creación idempotente de turnos con anti-solapamiento atómico en el servidor, respeto de horarios y bloqueos, sobreturno y bloqueos exclusivos del ADMIN, máquina de estados auditada, reprogramación con trazabilidad, disponibilidad calculada en la zona horaria del consultorio y catálogo de prestaciones en solo lectura bajo el recurso Turno (US-001…US-005).

## Requirements

### Requirement: Consulta de agenda por fecha, profesional y vista
El sistema SHALL exponer `GET /api/turnos?fecha=&profesional_id=&vista=` devolviendo los turnos de la fecha consultada (`vista = diaria`, por defecto) o de los 7 días desde esa fecha (`vista = semanal`), con filtro opcional por profesional; cada turno SHALL incluir paciente, prestación, estado, origen, `fecha_hora_inicio`/`fecha_hora_fin` y si es sobreturno (US-001, RN-08). Sin sesión válida la petición MUST responder 401.

#### Scenario: Vista diaria
- **GIVEN** una sesión con rol ASISTENTE y tres turnos del día 2026-12-10 para el mismo profesional
- **WHEN** invoca `GET /api/turnos?fecha=2026-12-10&profesional_id={id}&vista=diaria`
- **THEN** la respuesta es 200 con exactamente esos tres turnos y ningún otro día

#### Scenario: Vista semanal
- **WHEN** se invoca `GET /api/turnos?fecha=2026-12-10&vista=semanal`
- **THEN** la respuesta es 200 con los turnos entre el 2026-12-10 y el 2026-12-16 inclusive

#### Scenario: Sin sesión
- **WHEN** se invoca `GET /api/turnos?fecha=2026-12-10` sin sesión válida
- **THEN** la respuesta es 401 y no se ejecuta la consulta

### Requirement: Creación de turno con duración derivada de la prestación
El sistema SHALL exponer `POST /api/turnos` con `paciente_id`, `profesional_id`, `prestacion_id`, `fecha_hora_inicio` y `clave_externa`: el alta crea un turno en estado `RESERVADO` con origen `ADMIN` y `fecha_hora_fin` calculado como inicio más `Prestacion.duracion_min` (RN-02). `clave_externa` MUST ser obligatoria en toda creación (regla dura 4, RN-13); un `paciente_id` o `prestacion_id` inexistente MUST responder 404 y una prestación inactiva MUST responder 409.

#### Scenario: Creación válida
- **GIVEN** una sesión con rol ADMIN, un paciente existente y una prestación activa de 30 minutos
- **WHEN** envía `POST /api/turnos` con `fecha_hora_inicio = 2026-12-10T10:00:00-03:00` y una `clave_externa` nueva
- **THEN** la respuesta es 201 con el turno en `RESERVADO`, origen `ADMIN` y `fecha_hora_fin = 2026-12-10T10:30:00-03:00`

#### Scenario: Sin clave externa
- **WHEN** se envía `POST /api/turnos` sin `clave_externa` (aunque el resto de los datos sean válidos)
- **THEN** la respuesta es 400 y no se crea ningún turno

#### Scenario: Paciente o prestación inexistente
- **WHEN** se envía un `paciente_id` o `prestacion_id` inexistente
- **THEN** la respuesta es 404 y no se crea ningún turno

#### Scenario: Prestación inactiva
- **WHEN** se envía el id de una prestación con `activa = false`
- **THEN** la respuesta es 409 y no se crea ningún turno

### Requirement: Anti-solapamiento atómico en el servidor
Para un mismo profesional, el sistema MUST rechazar con 409 `TURNO_SOLAPADO` (ProblemDetail, con el turno en conflicto) toda creación cuyo rango `[fecha_hora_inicio, fecha_hora_fin)` se superponga con otro turno `RESERVADO` o `CONFIRMADO`; la validación MUST ser atómica en el servidor, dentro de la transacción de creación (serialización por profesional), sin depender del frontend (RN-01, regla dura 12). Los turnos contiguos NO se consideran solapados.

#### Scenario: Solapamiento parcial rechazado
- **GIVEN** un turno activo del profesional de 10:00 a 10:30
- **WHEN** se crea otro turno del mismo profesional de 10:15 a 10:45
- **THEN** la respuesta es 409 `TURNO_SOLAPADO` con el turno en conflicto y no se crea el turno

#### Scenario: Turnos contiguos aceptados
- **WHEN** se crea un turno de 10:30 a 11:00 existiendo uno activo de 10:00 a 10:30 del mismo profesional
- **THEN** la respuesta es 201 porque los rangos no se superponen

#### Scenario: Mismo rango en estados no activos no bloquea
- **GIVEN** un turno del mismo profesional en estado `CANCELADO` que ocupaba 10:00 a 10:30
- **WHEN** se crea un turno nuevo de 10:00 a 10:30
- **THEN** la respuesta es 201 porque solo los estados `RESERVADO` y `CONFIRMADO` participan del anti-solapamiento (RN-01)

#### Scenario: Defensa en la base de datos
- **WHEN** se inserta directamente en la base un segundo turno `RESERVADO` del mismo profesional con exactamente la misma `fecha_hora_inicio`
- **THEN** la base rechaza el INSERT por violación del índice único parcial anti-solapamiento (última línea de defensa)

### Requirement: Idempotencia de creación con clave externa
El sistema MUST devolver el turno ya creado cuando `POST /api/turnos` se reintenta con una `clave_externa` existente, respondiendo 200 con el turno original y la propiedad `duplicado = true`, sin crear una fila nueva ni re-ejecutar las validaciones de disponibilidad (RN-13, regla dura 4). La primera creación SHALL responder 201.

#### Scenario: Reintento con la misma clave
- **GIVEN** un turno creado con la `clave_externa` "abc-123"
- **WHEN** se reenvía el mismo `POST /api/turnos` con "abc-123" (doble click o reintento de red)
- **THEN** la respuesta es 200 con el mismo `id` de turno, `duplicado = true` y la tabla conserva una sola fila

#### Scenario: Reintento cuando el cupo fue tomado después
- **GIVEN** un turno creado con la clave "abc-123" y, posteriormente, otro turno activo que ya ocupa esa franja
- **WHEN** se reenvía el `POST` original con "abc-123"
- **THEN** la respuesta es 200 con el turno existente y `duplicado = true`, sin 409 y sin turno nuevo

#### Scenario: Claves distintas crean turnos distintos
- **WHEN** se envían dos creaciones con datos idénticos pero `clave_externa` distintas
- **THEN** la segunda responde 201 o 409 según corresponda por solapamiento, nunca un duplicado silencioso de la primera

### Requirement: Respeto de horarios y bloqueos al crear
Salvo sobreturno explícito del ADMIN, el sistema MUST rechazar con 409 toda creación fuera del `HorarioProfesional` vigente del profesional (`codigo = FUERA_DE_HORARIO`) o que caiga dentro de un `BloqueoAgenda` de ese profesional, fecha y franja (`codigo = TURNO_EN_BLOQUEO`) (RN-03, RN-06); un bloqueo nuevo MUST alterar únicamente las reservas futuras y MUST NO modificar ni cancelar turnos ya existentes (RN-03).

#### Scenario: Creación fuera del horario
- **WHEN** se crea un turno un lunes a las 20:00 existiendo horario L-V 09:00-18:00 sin sobreturno
- **THEN** la respuesta es 409 `FUERA_DE_HORARIO` y no se crea el turno

#### Scenario: Creación dentro de un bloqueo
- **GIVEN** un bloqueo del profesional para el 2026-12-25 de 09:00 a 13:00
- **WHEN** se crea un turno de 10:00 ese día sin sobreturno
- **THEN** la respuesta es 409 `TURNO_EN_BLOQUEO` y no se crea el turno

#### Scenario: Bloqueo no altera turnos existentes
- **GIVEN** un turno activo de 10:00 a 11:00 el 2026-12-25
- **WHEN** un ADMIN crea un bloqueo de 09:00 a 13:00 ese día
- **THEN** la respuesta es 201 y el turno existente permanece en su estado original

### Requirement: Sobreturno exclusivo del ADMIN
El sistema SHALL aceptar el flag `sobreturno` solo en `POST /api/turnos` y solo para rol ADMIN: con `sobreturno = true` la creación MUST saltear las validaciones de horario y bloqueo, pero MUST seguir aplicando el anti-solapamiento (RN-01 prevalece sobre RN-04), y el turno resultante MUST quedar marcado `sobreturno = true` y auditado; si el rol es ASISTENTE la petición MUST responder 403 `ACCESO_DENEGADO` sin crear el turno y auditando el intento (RN-04, US-005, regla 5).

#### Scenario: Admin sobreturna fuera de horario
- **GIVEN** una sesión con rol ADMIN
- **WHEN** envía `POST /api/turnos` con `sobreturno = true` para un lunes 20:00 sin horario configurado
- **THEN** la respuesta es 201 con el turno creado y `sobreturno = true`

#### Scenario: Asistente intenta sobreturnar
- **WHEN** un usuario con rol ASISTENTE envía `POST /api/turnos` con `sobreturno = true`
- **THEN** la respuesta es 403 `ACCESO_DENEGADO`, no se crea el turno y queda registrada la fila de auditoría del intento

#### Scenario: Sobreturno no salta el anti-solapamiento
- **GIVEN** un turno activo de 10:00 a 10:30 del profesional
- **WHEN** un ADMIN envía `POST /api/turnos` con `sobreturno = true` para 10:15
- **THEN** la respuesta es 409 `TURNO_SOLAPADO` porque el solapamiento entre turnos activos no tiene excepción (RN-01)

### Requirement: Bloqueos de agenda exclusivos del ADMIN
El sistema SHALL exponer `POST /api/bloqueos` y `GET /api/bloqueos` restringidos al rol ADMIN: cualquier método con rol ASISTENTE MUST responder 403 `ACCESO_DENEGADO` y sin sesión MUST responder 401 (RN-30, Flujo 3); el alta valida `hora_fin > hora_inicio` (400) y profesional existente (404), y SHALL registrar `BLOQUEO_ALTA` en `auditoria_log` (RN-03, US-003).

#### Scenario: Admin crea un bloqueo
- **GIVEN** una sesión con rol ADMIN
- **WHEN** envía `POST /api/bloqueos` con profesional, fecha, `hora_inicio = 09:00`, `hora_fin = 13:00` y motivo
- **THEN** la respuesta es 201 con el bloqueo creado y existe una fila `BLOQUEO_ALTA` en la auditoría

#### Scenario: Asistente intenta bloquear
- **WHEN** un usuario con rol ASISTENTE envía `POST /api/bloqueos`
- **THEN** la respuesta es 403 `ACCESO_DENEGADO` y no se crea el bloqueo

#### Scenario: Rango de horas inválido
- **WHEN** se envía un bloqueo con `hora_fin` menor o igual a `hora_inicio`
- **THEN** la respuesta es 400 y no se crea el bloqueo

#### Scenario: Profesional inexistente
- **WHEN** se envía un bloqueo con `profesional_id` inexistente
- **THEN** la respuesta es 404 y no se crea el bloqueo

### Requirement: Máquina de estados del turno en la API
`PATCH /api/turnos/{id}/estado` SHALL aplicar solo las transiciones de `04_modelo_de_datos.md`: `RESERVADO → CONFIRMADO | CANCELADO | AUSENTE`, `CONFIRMADO → ATENDIDO | CANCELADO | AUSENTE | RESERVADO`, `AUSENTE → RESERVADO` (`ATENDIDO` y `CANCELADO` terminales); otra transición MUST responder 409 `TRANSICION_INVALIDA` sin modificar el turno, un id inexistente 404 y un valor fuera del enum 400 (RN-08). Repetir el estado vigente SHALL responder 200 sin auditoría nueva.

#### Scenario: Transición válida
- **GIVEN** un turno en estado `RESERVADO`
- **WHEN** se envía `PATCH /api/turnos/{id}/estado` con `estado = CONFIRMADO`
- **THEN** la respuesta es 200 y el turno queda en `CONFIRMADO`

#### Scenario: Transición desde estado terminal
- **GIVEN** un turno en estado `ATENDIDO`
- **WHEN** se envía un `PATCH` con `estado = RESERVADO`
- **THEN** la respuesta es 409 `TRANSICION_INVALIDA` y el turno conserva `ATENDIDO`

#### Scenario: Reintento de la misma transición
- **GIVEN** un turno ya en `CONFIRMADO`
- **WHEN** se reenvía `PATCH` con `estado = CONFIRMADO`
- **THEN** la respuesta es 200, el turno no cambia y no se registra una segunda fila `TURNO_ESTADO`

#### Scenario: Turno inexistente o estado fuera del enum
- **WHEN** se envía un `PATCH` con un id inexistente o con `estado = REPROGRAMADO`
- **THEN** la respuesta es 404 en el primer caso y 400 en el segundo, sin modificar nada

### Requirement: Auditoría de cada transición de estado
Toda transición aplicada por `PATCH /api/turnos/{id}/estado` y por la reprogramación SHALL registrar una fila en `auditoria_log` mediante el `AuditService` de C-04 con `accion = TURNO_ESTADO`, `recurso = turno`, `recurso_id` igual al id del turno y `detalle` JSONB `{antes, despues}` con los estados involucrados (RN-31, RN-08, decisión 2026-12-06); una transición rechazada MUST NO generar fila (RN-31).

#### Scenario: Transición auditada
- **WHEN** un ADMIN pasa un turno de `RESERVADO` a `CANCELADO`
- **THEN** existe una fila `accion = 'TURNO_ESTADO'`, `recurso = 'turno'`, `recurso_id` igual al id y `detalle = {"antes": "RESERVADO", "despues": "CANCELADO"}`

#### Scenario: Transición rechazada no audita
- **WHEN** un `PATCH` se rechaza con 409 `TRANSICION_INVALIDA`
- **THEN** no se modifica el turno ni se registra fila `TURNO_ESTADO`

### Requirement: Reprogramación con trazabilidad al original
`POST /api/turnos/{id}/reprogramar` SHALL, en una transacción, cancelar el original (`TURNO_ESTADO`) y crear un turno nuevo con `turno_original_id` (`TURNO_ALTA` con `reprogramado_de`), con las validaciones de creación y `clave_externa` obligatoria (RN-11, RN-13). Un original fuera de `RESERVADO`/`CONFIRMADO` MUST responder 409 `TURNO_NO_REPROGRAMABLE`; el reintento con la misma `clave_externa` MUST devolver el turno nuevo con `duplicado = true`.

#### Scenario: Reprogramación válida
- **GIVEN** un turno `RESERVADO` del 2026-12-10 a las 10:00
- **WHEN** se envía `POST /api/turnos/{id}/reprogramar` con nueva `fecha_hora_inicio`, nueva `clave_externa` y datos válidos
- **THEN** la respuesta es 201 con el turno nuevo cuyo `turno_original_id` es el original, el original queda `CANCELADO` y existen dos filas de auditoría (`TURNO_ESTADO` y `TURNO_ALTA`)

#### Scenario: Reintento de reprogramación
- **WHEN** se reenvía la misma reprogramación con la misma `clave_externa`
- **THEN** la respuesta es 200 con el turno nuevo, `duplicado = true`, el original sigue en `CANCELADO` y no hay turnos extra

#### Scenario: Reprogramar un turno no activo
- **GIVEN** un turno en estado `CANCELADO`
- **WHEN** se envía `POST /api/turnos/{id}/reprogramar`
- **THEN** la respuesta es 409 `TURNO_NO_REPROGRAMABLE` y no se crea ningún turno

### Requirement: Disponibilidad de agenda calculada en el servidor
`GET /api/turnos/disponibilidad?fecha=&profesional_id=&prestacion_id=` SHALL devolver los huecos libres de la fecha, restando a los `HorarioProfesional` vigentes los `BloqueoAgenda` y los turnos `RESERVADO|CONFIRMADO`, en la zona `America/Argentina/Buenos_Aires` (RN-06); con `prestacion_id` los huecos tienen la duración de esa prestación y sin él se devuelven los intervalos libres, sin duración hardcodeada (PQ-07, regla 18).

#### Scenario: Hueco ocupado excluido
- **GIVEN** horario L-V 09:00-18:00 y un turno activo de 10:00 a 10:30
- **WHEN** se invoca la disponibilidad del día con una prestación de 30 minutos
- **THEN** la respuesta es 200 y el hueco 10:00-10:30 no figura entre los disponibles

#### Scenario: Franja bloqueada excluida
- **GIVEN** un bloqueo de 13:00 a 14:00 ese día
- **WHEN** se invoca la disponibilidad del día
- **THEN** ningún hueco devuelto se superpone a 13:00-14:00

#### Scenario: Sin turnos ni bloqueos
- **WHEN** se invoca la disponibilidad de una fecha con horario 09:00-13:00 y sin ocupaciones
- **THEN** la respuesta es 200 con la franja completa disponible en los límites del horario

### Requirement: Catálogo de prestaciones en solo lectura bajo el recurso Turno
El sistema SHALL exponer `GET /api/turnos/prestaciones` devolviendo las prestaciones activas (`id`, `nombre`, `duracion_min`, `precio`, `requiere_presupuesto`) autorizada contra el recurso `TURNO` de la matriz: ADMIN y ASISTENTE MUST poder leerla (401 sin sesión), mientras que la escritura del catálogo (`/api/prestaciones`) permanece exclusiva del ADMIN bajo `CONFIGURACION` según C-06 (decisión del operador 2026-12-06, RN-02, RN-30).

#### Scenario: Asistente lee el catálogo
- **GIVEN** una sesión con rol ASISTENTE
- **WHEN** invoca `GET /api/turnos/prestaciones`
- **THEN** la respuesta es 200 con las prestaciones activas

#### Scenario: Solo lectura, sin escritura
- **WHEN** un ASISTENTE envía `POST /api/prestaciones`
- **THEN** la respuesta es 403 `ACCESO_DENEGADO` (la escritura sigue en el recurso `CONFIGURACION` de C-06)

#### Scenario: Sin sesión
- **WHEN** se invoca `GET /api/turnos/prestaciones` sin sesión válida
- **THEN** la respuesta es 401
