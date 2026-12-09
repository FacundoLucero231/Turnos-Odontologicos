# agenda-config Specification

## Purpose

Administrar la configuración del consultorio que alimenta la agenda: catálogo de prestaciones (la duración que deriva cada turno), horarios semanales por profesional con vigencia y anti-solapamiento, y parámetros operativos configurables, con escritura exclusiva del ADMIN, validación de conflictos y auditoría de toda modificación.

## Requirements

### Requirement: Catálogo de prestaciones administrable
El sistema SHALL exponer `GET/POST/PUT /api/prestaciones` sobre la tabla `prestacion`: la lectura devuelve el catálogo (con filtro opcional `activa`), el alta crea una prestación y la edición actualiza sus campos; la baja SHALL ser lógica (`activa = false`), sin eliminación física (RN-02, spec `core-data-model` «Bajas lógicas»). `duracion_min` MUST ser mayor que 0 y un `nombre` repetido MUST rechazarse con 409.

#### Scenario: Alta válida de prestación
- **GIVEN** una sesión de usuario con rol ADMIN
- **WHEN** envía `POST /api/prestaciones` con un nombre nuevo y `duracion_min = 30`
- **THEN** la respuesta es 201 con la prestación creada y `activa = true`

#### Scenario: Duración no positiva rechazada
- **WHEN** se envía `POST /api/prestaciones` con `duracion_min = 0`
- **THEN** la respuesta es 400 y no se crea la prestación

#### Scenario: Nombre duplicado rechazado
- **WHEN** se envía `POST /api/prestaciones` con el nombre de una prestación ya existente
- **THEN** la respuesta es 409 y no se crea una fila duplicada

#### Scenario: Baja lógica por edición
- **WHEN** un ADMIN envía `PUT /api/prestaciones/{id}` con `activa = false`
- **THEN** la prestación queda inactiva, sigue existiendo en la base y ya no aparece en el filtro de activas

#### Scenario: Prestación inexistente
- **WHEN** se envía `PUT /api/prestaciones/{id}` con un id inexistente
- **THEN** la respuesta es 404 y la base queda sin cambios

### Requirement: Horarios de profesional con vigencia
El sistema SHALL exponer `GET/POST/PUT /api/horarios` sobre `horario_profesional`: la lectura acepta el filtro opcional `profesional_id`, y el alta y la edición registran `dia_semana` (0–6), `hora_inicio`, `hora_fin` y la vigencia opcional (`vigente_desde`/`vigente_hasta`; `NULL` = abierta). `hora_fin` MUST ser posterior a `hora_inicio` y un profesional inexistente MUST rechazarse con 404 (RN-06).

#### Scenario: Lectura filtrada por profesional
- **WHEN** se invoca `GET /api/horarios?profesional_id={id}` con sesión ADMIN
- **THEN** la respuesta es 200 con los horarios de ese profesional y ningún otro

#### Scenario: Alta válida de horario
- **WHEN** un ADMIN envía `POST /api/horarios` con `dia_semana = 1`, `hora_inicio = 09:00`, `hora_fin = 13:00` y sin vigencia acotada
- **THEN** la respuesta es 201 con el horario creado

#### Scenario: Rango de horas inválido
- **WHEN** se envía un horario con `hora_fin` menor o igual a `hora_inicio`
- **THEN** la respuesta es 400 y no se crea el horario

#### Scenario: Profesional inexistente
- **WHEN** se envía un horario con un `profesional_id` inexistente
- **THEN** la respuesta es 404 y no se crea el horario

### Requirement: Anti-solapamiento de horarios del mismo profesional
Para un mismo profesional, el sistema MUST rechazar con 409 todo horario que, compartiendo `dia_semana`, tenga rangos de hora superpuestos en el semidominio `[hora_inicio, hora_fin)` y ventanas de vigencia superpuestas (`NULL` = abierta); los horarios contiguos (fin = inicio de otro) NO se consideran solapados (RN-06, KB `04_modelo_de_datos.md` §HorarioProfesional).

#### Scenario: Solapamiento parcial rechazado
- **WHEN** un ADMIN da de alta un horario lunes 10:00–14:00 existiendo uno lunes 09:00–12:00 vigente
- **THEN** la respuesta es 409 con ProblemDetail `codigo = HORARIO_SOLAPADO` y no se crea el horario

#### Scenario: Solapamiento solo por vigencia
- **WHEN** se da de alta un horario con el mismo día y hora que uno existente cuyas ventanas de vigencia se superponen
- **THEN** la respuesta es 409 y no se crea el horario

#### Scenario: Horarios contiguos aceptados
- **WHEN** se da de alta un horario lunes 12:00–14:00 existiendo uno lunes 09:00–12:00
- **THEN** la respuesta es 201 porque los rangos no se superponen

#### Scenario: Mismo día y hora en días distintos
- **WHEN** se da de alta un horario 09:00–13:00 de sábado existiendo uno 09:00–13:00 de lunes
- **THEN** la respuesta es 201 porque el `dia_semana` difiere

#### Scenario: Edición que solapa excluye el propio registro
- **WHEN** un ADMIN edita un horario para ampliarlo dentro de otro horario del mismo profesional y día
- **THEN** la respuesta es 409 sin modificar el registro original

#### Scenario: Reenvío de un alta duplicada
- **WHEN** se reenvía un `POST /api/horarios` idéntico (mismo profesional, día e inicio) por un reintento
- **THEN** la respuesta es 409 y la tabla conserva una sola fila

### Requirement: Parámetros vigentes legibles
El sistema SHALL exponer `GET /api/parametros` devolviendo únicamente la versión vigente de cada parámetro operativo (`clave` → `valor`), incluyendo los parámetros de agenda y recordatorios del seed (RN-05, RN-14, «Configurable > hardcodeado», PQ-07).

#### Scenario: Parámetros del seed disponibles
- **WHEN** un ADMIN invoca `GET /api/parametros` sobre una base con el seed aplicado
- **THEN** la respuesta es 200 con anticipación mínima, ventana de cancelación, tolerancia de gracia, cierre de caja y los dos avisos de recordatorio

#### Scenario: Solo la versión vigente
- **WHEN** un parámetro ya tiene una versión nueva vigente
- **THEN** la respuesta devuelve el valor de esa versión y no el de las versiones anteriores

### Requirement: Escritura de parámetros por clave con validación
El sistema SHALL exponer `PUT /api/parametros/{clave}`: la clave MUST pertenecer al catálogo de parámetros operativos (404 si no existe) y el valor MUST cumplir el formato del parámetro — entero no negativo o `HH:MM` según la clave — (400 si no); la escritura SHALL crear una versión nueva vigente y dejar la anterior sin vigencia, preservando el histórico.

#### Scenario: Clave desconocida
- **WHEN** se envía `PUT /api/parametros/agenda.inexistente` con cualquier valor
- **THEN** la respuesta es 404 y no se crea ninguna fila

#### Scenario: Valor con formato inválido
- **WHEN** se envía `PUT /api/parametros/agenda.anticipacion_minima_horas` con `-1` o `abc`
- **THEN** la respuesta es 400 y la versión vigente conserva su valor anterior

#### Scenario: Hora de cierre inválida
- **WHEN** se envía `PUT /api/parametros/agenda.cierre_caja_hora` con `25:00`
- **THEN** la respuesta es 400 y la versión vigente conserva su valor anterior

#### Scenario: Cambio exitoso crea versión nueva
- **WHEN** un ADMIN envía `PUT /api/parametros/agenda.anticipacion_minima_horas` con `4`
- **THEN** la respuesta es 200, existe una versión nueva vigente con `4`, la versión anterior queda sin vigencia y `GET /api/parametros` refleja el nuevo valor

### Requirement: Escritura de configuración exclusiva del ADMIN
Las rutas `/api/prestaciones`, `/api/horarios` y `/api/parametros` SHALL autorizarse contra el recurso `CONFIGURACION` de la matriz rol→permisos (ADMIN CRUD · ASISTENTE X · PACIENTE X): sin sesión válida la petición MUST responder 401, y con un rol sin permiso (ASISTENTE) MUST responder 403 ProblemDetail `codigo = ACCESO_DENEGADO` sin ejecutar la operación (RN-30, RN-31).

#### Scenario: Asistente intenta escribir
- **WHEN** un usuario con rol ASISTENTE envía `POST /api/prestaciones`
- **THEN** la respuesta es 403 `ACCESO_DENEGADO` y no se crea la prestación

#### Scenario: Asistente intenta leer configuración
- **WHEN** un usuario con rol ASISTENTE invoca `GET /api/parametros`
- **THEN** la respuesta es 403 `ACCESO_DENEGADO` (la matriz declara X para Configuración)

#### Scenario: Sin sesión
- **WHEN** se invoca `GET /api/prestaciones` sin sesión válida
- **THEN** la respuesta es 401 y la operación no se ejecuta

#### Scenario: Admin opera con éxito
- **WHEN** un usuario con rol ADMIN invoca cualquiera de los endpoints de configuración
- **THEN** la petición supera el RBAC y se ejecuta normalmente

### Requirement: Auditoría de toda escritura de configuración
Toda escritura (alta o edición de prestación, alta o edición de horario y cambio de parámetro) SHALL registrar una fila en `auditoria_log` mediante el servicio de auditoría compartido de C-04, con `accion = CONFIG_ALTA` o `CONFIG_EDITA`, `recurso` igual a la tabla afectada y `usuario_id` del ADMIN que ejecutó la operación (RN-31, excepciones globales de `05_reglas_de_negocio.md`).

#### Scenario: Alta de prestación auditada
- **WHEN** un ADMIN crea una prestación válida
- **THEN** existe una fila `accion = 'CONFIG_ALTA'`, `recurso = 'prestacion'` y `usuario_id` igual al del ADMIN

#### Scenario: Cambio de parámetro auditado
- **WHEN** un ADMIN cambia el valor de un parámetro
- **THEN** existe una fila `accion = 'CONFIG_EDITA'`, `recurso = 'parametro'` con la clave y la versión resultante en el detalle

#### Scenario: Solapamiento rechazado no audita alta
- **WHEN** el alta de un horario se rechaza con 409 por solapamiento
- **THEN** no se crea el horario ni se registra fila `CONFIG_ALTA`
