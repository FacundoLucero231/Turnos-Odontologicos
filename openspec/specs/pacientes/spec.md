# pacientes Specification

## Purpose

Registrar y mantener los pacientes del consultorio (alta, búsqueda, lectura, rectificación y baja lógica) cumpliendo la Ley 25.326 desde el diseño: datos personales cifrados en reposo, acceso solo del personal autorizado por rol, consentimiento versionado y trazabilidad append-only de cada alta, edición, baja y acceso.

## Requirements

### Requirement: Alta de paciente
El sistema SHALL exponer `POST /api/pacientes` que crea un paciente con `nombre`, `apellido`, `dni`, `telefono`, `email`, `fecha_nacimiento`, `obra_social`, `nro_afiliado` y `consentimiento_datos`, y SHALL responder 201 con el paciente creado (incluido su `id`, `activo = true`, `creado_en` y `duplicado = false`). La creación es idempotente por `clave_externa` (requisito siguiente). No existe campo de tenant ni de sede (DD-09).

#### Scenario: Alta válida
- **GIVEN** una sesión con rol ADMIN o ASISTENTE
- **WHEN** se envía `POST /api/pacientes` con `clave_externa`, nombre, apellido, DNI `30123456` y teléfono
- **THEN** la respuesta es 201 con el `id` asignado, los datos enviados y `activo = true`

#### Scenario: Paciente creado disponible para turnos
- **GIVEN** un paciente creado por `POST /api/pacientes`
- **WHEN** se consulta `GET /api/pacientes/{id}` con ese `id`
- **THEN** la respuesta es 200 y el `id` es utilizable como `paciente_id` por la agenda (C-10)

### Requirement: Alta idempotente por clave externa
`POST /api/pacientes` MUST exigir `clave_externa` (sin ella, 400 `CLAVE_EXTERNA_REQUERIDA`) y un reintento con la misma clave MUST devolver el paciente ya creado en vez de crear otro (RN-13, DD-07): 200 con `duplicado = true`, sin re-validar datos ni chocar con su propio DNI y sin un nuevo `PACIENTE_ALTA`. La clave es única entre pacientes, también ante reintentos concurrentes.

#### Scenario: Reintento con la misma clave
- **GIVEN** un alta exitosa (201) con `clave_externa = K`
- **WHEN** se envía otra vez `POST /api/pacientes` con la misma `clave_externa = K`
- **THEN** la respuesta es 200 con el mismo `id`, `duplicado = true` y existe un único paciente con esa clave

#### Scenario: Reintento sin DNI no duplica
- **GIVEN** un alta sin DNI con `clave_externa = K`
- **WHEN** se reenvía el mismo alta con `clave_externa = K`
- **THEN** la respuesta es 200 con el mismo paciente y no se crea un segundo registro

#### Scenario: Reintento con DNI propio no es DNI_DUPLICADO
- **GIVEN** un alta con DNI `30123456` y `clave_externa = K` ya creada
- **WHEN** se reenvía con la misma clave
- **THEN** la respuesta es 200 `duplicado = true` y no 409 `DNI_DUPLICADO`

#### Scenario: Reintento sin segundo evento de alta
- **GIVEN** un alta exitosa con `clave_externa = K` y su fila `PACIENTE_ALTA`
- **WHEN** se reintenta con la misma clave
- **THEN** sigue existiendo exactamente una fila `PACIENTE_ALTA` para ese paciente y el reintento registra un `PACIENTE_LEE`

#### Scenario: Reintentos concurrentes con la misma clave
- **WHEN** dos altas con la misma `clave_externa` se ejecutan en paralelo
- **THEN** exactamente una responde 201 y la otra 200 con `duplicado = true`, con un único paciente y un único `PACIENTE_ALTA`

#### Scenario: Misma clave con body distinto
- **GIVEN** un alta ya creada con `clave_externa = K`
- **WHEN** se envía otro alta con `clave_externa = K` y datos distintos
- **THEN** la respuesta es 200 con el paciente original sin modificarlo

#### Scenario: Claves distintas, mismo DNI
- **GIVEN** un paciente creado con `clave_externa = K1` y DNI `30123456`
- **WHEN** se envía un alta con `clave_externa = K2` y el mismo DNI
- **THEN** la respuesta es 409 con `codigo = DNI_DUPLICADO`

#### Scenario: Alta sin clave externa
- **WHEN** se envía un alta sin `clave_externa`
- **THEN** la respuesta es 400 con `codigo = CLAVE_EXTERNA_REQUERIDA` y no se crea ningún paciente

### Requirement: Datos obligatorios y de contacto
El sistema MUST rechazar con 400 ProblemDetail `codigo = DATOS_INVALIDOS` toda alta o edición sin `nombre` o `apellido`, sin ningún dato de contacto (`telefono` ni `email`, SU-26), con un `email` de formato inválido o con una `fecha_nacimiento` futura, indicando los campos inválidos y sin persistir cambios.

#### Scenario: Sin ningún dato de contacto
- **WHEN** se envía un alta con nombre y apellido pero sin `telefono` ni `email`
- **THEN** la respuesta es 400 con `codigo = DATOS_INVALIDOS` y no se crea ningún paciente

#### Scenario: Solo email como contacto
- **WHEN** se envía un alta con nombre, apellido y un `email` válido, sin `telefono`
- **THEN** la respuesta es 201

#### Scenario: Email con formato inválido
- **WHEN** se envía un alta con `email = "no-es-un-email"`
- **THEN** la respuesta es 400 con `codigo = DATOS_INVALIDOS` señalando el campo `email`

### Requirement: DNI normalizado y único
El sistema SHALL normalizar el `dni` a solo dígitos (sin puntos ni espacios) y MUST aceptar únicamente 7 u 8 dígitos; el `dni` es opcional, pero cuando está presente MUST ser único entre todos los pacientes, incluidos los dados de baja: un duplicado MUST responder 409 ProblemDetail `codigo = DNI_DUPLICADO` con `paciente_id` y `paciente_activo` del titular de ese DNI (para reactivar a uno inactivo en vez de duplicar), también ante altas concurrentes.

#### Scenario: DNI con puntos normalizado
- **WHEN** se da de alta un paciente con `dni = "30.123.456"`
- **THEN** el paciente queda con `dni = "30123456"`

#### Scenario: DNI duplicado
- **GIVEN** un paciente existente con DNI `30123456`
- **WHEN** se da de alta otro paciente con `dni = "30.123.456"`
- **THEN** la respuesta es 409 con `codigo = DNI_DUPLICADO` y no se crea el segundo paciente

#### Scenario: DNI de un paciente dado de baja
- **GIVEN** un paciente dado de baja con DNI `30123456`
- **WHEN** se da de alta otro paciente con ese DNI
- **THEN** la respuesta es 409 con `codigo = DNI_DUPLICADO`, `paciente_activo = false` y el `paciente_id` del paciente inactivo, y no se crea un segundo paciente

#### Scenario: DNI duplicado de un paciente activo informa su estado
- **GIVEN** un paciente activo con DNI `30123456`
- **WHEN** se da de alta otro paciente con ese DNI
- **THEN** la respuesta es 409 con `codigo = DNI_DUPLICADO`, `paciente_activo = true` y el `paciente_id` del existente

#### Scenario: Altas concurrentes con el mismo DNI
- **WHEN** dos altas con el mismo DNI y `clave_externa` distintas se ejecutan en paralelo
- **THEN** exactamente una responde 201 y la otra 409 `DNI_DUPLICADO`

#### Scenario: DNI con longitud inválida
- **WHEN** se envía un alta con `dni = "123"`
- **THEN** la respuesta es 400 con `codigo = DATOS_INVALIDOS` señalando el campo `dni`

### Requirement: Búsqueda paginada de pacientes
El sistema SHALL exponer `GET /api/pacientes?buscar=&pagina=&tamano=` devolviendo una página de pacientes activos ordenados por apellido y nombre, con el total de resultados; `buscar` SHALL coincidir por prefijo de apellido o nombre sin distinguir mayúsculas ni acentos, o por DNI exacto normalizado cuando el término son dígitos.

#### Scenario: Búsqueda por prefijo de apellido
- **GIVEN** pacientes activos con apellidos «Pérez», «Peralta» y «Gómez»
- **WHEN** se consulta `GET /api/pacientes?buscar=per`
- **THEN** la respuesta es 200 con «Peralta» y «Pérez» y sin «Gómez»

#### Scenario: Búsqueda por DNI exacto
- **GIVEN** un paciente con DNI `30123456`
- **WHEN** se consulta `GET /api/pacientes?buscar=30.123.456`
- **THEN** la respuesta contiene exactamente ese paciente

#### Scenario: Paginación
- **GIVEN** 25 pacientes activos que coinciden con la búsqueda
- **WHEN** se consulta con `pagina = 1` y `tamano = 10` (páginas desde 0)
- **THEN** la respuesta contiene 10 pacientes y un total de 25

#### Scenario: Pacientes dados de baja excluidos por defecto
- **GIVEN** un paciente dado de baja que coincide con la búsqueda
- **WHEN** se consulta sin `incluirInactivos`
- **THEN** el paciente dado de baja no aparece en los resultados

#### Scenario: Inclusión explícita de inactivos
- **GIVEN** un paciente dado de baja que coincide con la búsqueda
- **WHEN** se consulta con `incluirInactivos = true`
- **THEN** el paciente aparece con `activo = false`

### Requirement: Tamaño de página configurable
El tamaño de página por defecto y el máximo de la búsqueda SHALL ser parámetros configurables (regla dura 18, valores iniciales 20 y 100); un `tamano` mayor al máximo MUST acotarse al máximo y un `tamano` o `pagina` negativo MUST responder 400 `DATOS_INVALIDOS`.

#### Scenario: Tamaño por encima del máximo
- **GIVEN** el máximo configurado en 100
- **WHEN** se consulta con `tamano = 500`
- **THEN** la respuesta devuelve como mucho 100 pacientes

#### Scenario: Página negativa
- **WHEN** se consulta con `pagina = -1`
- **THEN** la respuesta es 400 con `codigo = DATOS_INVALIDOS`

### Requirement: Lectura de detalle de paciente
El sistema SHALL exponer `GET /api/pacientes/{id}` devolviendo todos los datos del paciente en claro, incluido el estado de consentimiento (`consentimiento_datos`, `consentimiento_fecha`, `consentimiento_version`) y `activo`; un `id` inexistente MUST responder 404 ProblemDetail `codigo = PACIENTE_NO_ENCONTRADO`.

#### Scenario: Detalle existente
- **GIVEN** un paciente existente
- **WHEN** se consulta `GET /api/pacientes/{id}`
- **THEN** la respuesta es 200 con todos sus datos legibles y su estado de consentimiento

#### Scenario: Paciente inexistente
- **WHEN** se consulta `GET /api/pacientes/999999` y ese id no existe
- **THEN** la respuesta es 404 con `codigo = PACIENTE_NO_ENCONTRADO`

### Requirement: Rectificación de paciente
El sistema SHALL exponer `PUT /api/pacientes/{id}` que reemplaza los datos editables del paciente aplicando las mismas validaciones del alta y la unicidad de DNI excluyendo al propio paciente, actualiza `actualizado_en` y responde 200 con el paciente actualizado; el campo `activo` MUST ser ignorado (un `PUT` nunca da de baja ni reactiva); un `id` inexistente MUST responder 404.

#### Scenario: Corrección de teléfono
- **GIVEN** un paciente existente
- **WHEN** se envía `PUT /api/pacientes/{id}` con un teléfono nuevo y el resto de los datos
- **THEN** la respuesta es 200 con el teléfono nuevo y `actualizado_en` posterior al valor previo

#### Scenario: Conservar el propio DNI
- **GIVEN** un paciente con DNI `30123456`
- **WHEN** se edita ese paciente enviando el mismo DNI
- **THEN** la respuesta es 200 (no es un duplicado)

#### Scenario: DNI de otro paciente
- **GIVEN** dos pacientes con DNI distintos
- **WHEN** se edita el primero con el DNI del segundo
- **THEN** la respuesta es 409 con `codigo = DNI_DUPLICADO` (con `paciente_id` y `paciente_activo` del segundo) y el primero no cambia

#### Scenario: El PUT no cambia el estado de baja
- **GIVEN** un paciente dado de baja
- **WHEN** un ADMIN envía `PUT /api/pacientes/{id}` con `activo = true`
- **THEN** la respuesta es 200 y el paciente sigue con `activo = false`

### Requirement: Baja lógica de paciente
El sistema SHALL exponer `DELETE /api/pacientes/{id}` que marca al paciente `activo = false` con fecha de baja, sin borrar físicamente su fila ni sus turnos, fichas o auditoría, y responde 204; repetir la baja de un paciente ya inactivo MUST responder 204 sin efectos adicionales. La supresión o anonimización por derechos del titular queda fuera (C-19).

#### Scenario: Baja de paciente con turnos
- **GIVEN** un paciente con turnos registrados
- **WHEN** un ADMIN envía `DELETE /api/pacientes/{id}`
- **THEN** la respuesta es 204, el paciente queda `activo = false` y sus turnos siguen existiendo

#### Scenario: Baja repetida
- **GIVEN** un paciente ya dado de baja
- **WHEN** se envía nuevamente `DELETE /api/pacientes/{id}`
- **THEN** la respuesta es 204 y no se registra un segundo evento de baja

### Requirement: Reactivación de paciente dado de baja
El sistema SHALL exponer `POST /api/pacientes/{id}/reactivar`, solo para ADMIN, que deja al paciente `activo = true` con la fecha de baja en NULL, registra un evento `PACIENTE_REACTIVA` en la misma transacción y responde 200 con el paciente; sobre un paciente ya activo MUST responder 200 sin registrar evento; un `id` inexistente MUST responder 404 `PACIENTE_NO_ENCONTRADO`; ASISTENTE MUST recibir 403 `ACCESO_DENEGADO`.

#### Scenario: Reactivación por ADMIN
- **GIVEN** un paciente dado de baja
- **WHEN** un ADMIN envía `POST /api/pacientes/{id}/reactivar`
- **THEN** la respuesta es 200, el paciente queda `activo = true`, aparece en la búsqueda por defecto y existe una fila `PACIENTE_REACTIVA` con su `recurso_id` y el `usuario_id` del admin

#### Scenario: Reactivar un paciente activo
- **GIVEN** un paciente activo
- **WHEN** un ADMIN envía `POST /api/pacientes/{id}/reactivar`
- **THEN** la respuesta es 200 y no se registra ningún evento `PACIENTE_REACTIVA`

#### Scenario: Asistente intenta reactivar
- **GIVEN** una sesión ASISTENTE y un paciente dado de baja
- **WHEN** envía `POST /api/pacientes/{id}/reactivar`
- **THEN** la respuesta es 403 con `codigo = ACCESO_DENEGADO`, el paciente sigue inactivo y queda una fila `ACCESO_DENEGADO`

#### Scenario: Reactivar un paciente inexistente
- **WHEN** un ADMIN envía `POST /api/pacientes/999999/reactivar` y ese id no existe
- **THEN** la respuesta es 404 con `codigo = PACIENTE_NO_ENCONTRADO`

### Requirement: Consentimiento de datos versionado
El sistema SHALL registrar `consentimiento_datos` en alta y edición; cuando pasa a `true` SHALL sellar en el servidor la fecha y la versión del texto de consentimiento vigente (Ley 25.326, RN-23), ignorando valores de fecha o versión enviados por el cliente; cuando pasa a `false` SHALL registrar la fecha de revocación y quitar la versión.

#### Scenario: Consentimiento otorgado en el alta
- **GIVEN** la versión vigente del texto de consentimiento es la 1
- **WHEN** se da de alta un paciente con `consentimiento_datos = true`
- **THEN** el paciente queda con `consentimiento_version = 1` y `consentimiento_fecha` igual al momento del alta

#### Scenario: Alta sin consentimiento
- **WHEN** se da de alta un paciente con `consentimiento_datos = false`
- **THEN** la respuesta es 201 y el paciente queda sin versión de consentimiento

#### Scenario: Revocación del consentimiento
- **GIVEN** un paciente con consentimiento otorgado
- **WHEN** se lo edita con `consentimiento_datos = false`
- **THEN** queda `consentimiento_datos = false`, sin versión y con `consentimiento_fecha` igual al momento de la revocación

#### Scenario: Consentimiento sin cambios en una edición
- **GIVEN** un paciente con consentimiento otorgado en la versión 1
- **WHEN** se edita su teléfono manteniendo `consentimiento_datos = true`
- **THEN** la versión y la fecha de consentimiento no cambian

### Requirement: Consulta del texto de consentimiento vigente
El sistema SHALL exponer `GET /api/pacientes/consentimiento-vigente` devolviendo la versión y el texto vigentes del consentimiento Ley 25.326 cargados en la configuración versionada del consultorio, para mostrarlos antes de registrar el consentimiento.

#### Scenario: Texto vigente
- **GIVEN** el texto de consentimiento versión 1 vigente
- **WHEN** una sesión ADMIN o ASISTENTE consulta `GET /api/pacientes/consentimiento-vigente`
- **THEN** la respuesta es 200 con `version = 1` y el texto completo

### Requirement: Cifrado en reposo de datos personales
El sistema MUST almacenar `dni`, `telefono`, `email`, `fecha_nacimiento` y `nro_afiliado` cifrados en la base de datos (RN-29, DD-06), de modo que una lectura directa de la tabla no los exponga en claro, y SHALL devolverlos en claro solo por la API autorizada. Sin las claves configuradas la aplicación MUST NO arrancar.

#### Scenario: Lectura directa de la tabla
- **GIVEN** un paciente dado de alta con DNI `30123456` y email `ana@example.com`
- **WHEN** se lee la fila de `paciente` directamente con SQL
- **THEN** las columnas de DNI, teléfono, email, fecha de nacimiento y número de afiliado no contienen esos valores en claro

#### Scenario: Lectura por la API
- **GIVEN** el mismo paciente
- **WHEN** se consulta `GET /api/pacientes/{id}` con una sesión autorizada
- **THEN** la respuesta contiene `dni = "30123456"` y `email = "ana@example.com"`

#### Scenario: Arranque sin claves de cifrado
- **WHEN** la aplicación arranca sin las claves de cifrado de datos configuradas
- **THEN** el arranque falla con un error que nombra la configuración faltante

### Requirement: Autorización de la API de pacientes
Las rutas `/api/pacientes/**` SHALL autorizarse contra la matriz rol→permisos con denegación por defecto (RN-30): ADMIN puede crear, leer, editar y dar de baja; ASISTENTE puede crear, leer y editar pero MUST recibir 403 `ACCESO_DENEGADO` en la baja y en la reactivación; sin sesión válida MUST responder 401. El paciente no tiene sesión ni acceso (RN-21).

#### Scenario: Sin sesión
- **WHEN** se consulta `GET /api/pacientes` sin sesión válida
- **THEN** la respuesta es 401

#### Scenario: Asistente opera pacientes
- **GIVEN** una sesión con rol ASISTENTE
- **WHEN** crea, busca, lee y edita un paciente
- **THEN** cada operación responde con éxito (201/200)

#### Scenario: Asistente intenta la baja
- **GIVEN** una sesión con rol ASISTENTE
- **WHEN** envía `DELETE /api/pacientes/{id}`
- **THEN** la respuesta es 403 con `codigo = ACCESO_DENEGADO`, el paciente sigue activo y queda una fila `ACCESO_DENEGADO` en la auditoría

### Requirement: Auditoría de altas, ediciones y bajas
El sistema SHALL registrar en `auditoria_log`, en la misma transacción que la escritura, un evento `PACIENTE_ALTA`, `PACIENTE_EDITA`, `PACIENTE_BAJA` o `PACIENTE_REACTIVA` sobre el recurso `paciente` con el `recurso_id` del paciente, el usuario actor y un detalle con los nombres de los campos modificados y el cambio de consentimiento; una operación rechazada MUST NO dejar evento de escritura.

#### Scenario: Auditoría del alta
- **WHEN** un ASISTENTE da de alta un paciente
- **THEN** existe una fila `accion = PACIENTE_ALTA`, `recurso = paciente`, `recurso_id` = id del paciente y `usuario_id` del asistente

#### Scenario: Auditoría de la edición
- **WHEN** se edita el teléfono y el consentimiento de un paciente
- **THEN** existe una fila `PACIENTE_EDITA` cuyo detalle lista los campos `telefono` y `consentimiento_datos` como modificados

#### Scenario: Alta rechazada sin evento
- **WHEN** un alta se rechaza por DNI duplicado
- **THEN** no existe una fila `PACIENTE_ALTA` para ese intento

### Requirement: Auditoría de accesos a datos de pacientes
El sistema SHALL registrar un evento `PACIENTE_LEE` (con `recurso_id`) por cada lectura de detalle y un evento `PACIENTE_BUSCA` por cada búsqueda con la cantidad de resultados, para la trazabilidad de acceso exigida por la Ley 25.326 (DD-06).

#### Scenario: Lectura de detalle auditada
- **WHEN** un ADMIN consulta `GET /api/pacientes/{id}`
- **THEN** existe una fila `accion = PACIENTE_LEE` con ese `recurso_id` y el `usuario_id` del admin

#### Scenario: Búsqueda auditada
- **WHEN** un ASISTENTE busca pacientes
- **THEN** existe una fila `accion = PACIENTE_BUSCA` con la cantidad de resultados en el detalle

### Requirement: Auditoría sin datos personales en claro
Los detalles de los eventos de auditoría de pacientes MUST NO contener valores de datos personales (nombre, apellido, DNI, teléfono, email, fecha de nacimiento, obra social, número de afiliado) ni el término de búsqueda, porque el log append-only no admite supresión ante un pedido del titular (RN-31, RN-37).

#### Scenario: Detalle de alta sin valores personales
- **WHEN** se da de alta un paciente con DNI `30123456` y email `ana@example.com`
- **THEN** el detalle del evento `PACIENTE_ALTA` no contiene `30123456`, `ana@example.com` ni el nombre del paciente

#### Scenario: Búsqueda por DNI sin el término en el log
- **WHEN** se busca `buscar=30123456`
- **THEN** el detalle del evento `PACIENTE_BUSCA` no contiene `30123456`
