# pacientes-ui Specification

## Purpose

Comportamiento visible de la sección «Pacientes» del frontend autenticado: búsqueda y listado de pacientes, alta idempotente, detalle con consentimiento Ley 25.326 visible, rectificación, baja lógica y reactivación restringidas al ADMIN, y mensajes claros ante los errores de la API de pacientes (C-05).

## Requirements

### Requirement: Listado y búsqueda de pacientes
La sección «Pacientes» SHALL estar disponible en la navegación para ADMIN y ASISTENTE y SHALL mostrar al abrirse la primera página de pacientes activos ordenada por apellido; SHALL ofrecer un buscador por apellido, nombre o DNI que MUST NOT consultar la API con menos de 2 caracteres y MUST esperar 300 ms sin teclear antes de consultar (cada búsqueda se audita en el servidor); SHALL paginar con controles anterior/siguiente y SHALL permitir incluir pacientes dados de baja, marcándolos como tales.

#### Scenario: Apertura de la sección
- **WHEN** un ASISTENTE con sesión abre `#/pacientes`
- **THEN** ve la primera página de pacientes activos con nombre, apellido, DNI (o «sin DNI») y contacto

#### Scenario: Búsqueda con texto corto
- **WHEN** se escribe un solo carácter en el buscador
- **THEN** no se envía ninguna consulta y se indica que hacen falta al menos 2 caracteres

#### Scenario: Búsqueda con debounce
- **WHEN** se escribe «gar» de forma continua
- **THEN** se envía una única consulta `GET /api/pacientes?buscar=gar` 300 ms después de la última tecla

#### Scenario: Sin resultados
- **WHEN** la búsqueda no encuentra pacientes
- **THEN** se informa «Sin coincidencias» y se ofrece añadir un paciente nuevo

#### Scenario: Incluir dados de baja
- **WHEN** se marca «Incluir dados de baja»
- **THEN** el listado incluye pacientes inactivos con una marca visible «Dado de baja»

### Requirement: Alta de paciente
La sección SHALL ofrecer «+ Añadir paciente» con un formulario de todos los datos editables del paciente y la casilla de consentimiento, validando en el cliente lo mismo que el servidor (nombre, apellido, DNI de 7 u 8 dígitos si se informa, teléfono o email); el envío MUST ser idempotente y un doble envío MUST NOT crear dos pacientes; tras el alta SHALL mostrarse el detalle del paciente creado.

#### Scenario: Alta válida
- **WHEN** se completa nombre, apellido y teléfono y se guarda
- **THEN** el paciente se crea y se muestra su detalle con un aviso de éxito

#### Scenario: Falta contacto
- **WHEN** se intenta guardar sin teléfono ni email
- **THEN** no se envía la petición y el formulario indica que falta un dato de contacto

#### Scenario: Reintento idempotente
- **WHEN** el servidor responde 200 con `duplicado = true` a un reintento del alta
- **THEN** se muestra el paciente existente sin crear otro

### Requirement: Detalle con consentimiento visible
Al elegir un paciente la sección SHALL mostrar su detalle completo leído del servidor y SHALL mostrar el estado del consentimiento de datos (RN-23): «Otorgado» con fecha y versión, o «No otorgado»; el formulario SHALL permitir consultar el texto vigente del consentimiento y, si no hay uno configurado, SHALL informarlo sin bloquear el alta.

#### Scenario: Consentimiento otorgado
- **WHEN** se abre el detalle de un paciente con consentimiento otorgado
- **THEN** se ve «Otorgado» con la fecha y la versión aceptada

#### Scenario: Consentimiento no otorgado
- **WHEN** se abre el detalle de un paciente sin consentimiento
- **THEN** se ve «No otorgado» de forma destacada

### Requirement: Edición de paciente
Desde el detalle la sección SHALL permitir editar los datos del paciente con el mismo formulario y validaciones del alta y SHALL enviar todos los campos editables (reemplazo completo); al guardar SHALL mostrar el detalle actualizado.

#### Scenario: Corrección de teléfono
- **WHEN** se edita el teléfono de un paciente y se guarda
- **THEN** el detalle muestra el teléfono nuevo y un aviso de éxito

### Requirement: Baja y reactivación solo para ADMIN
Las acciones «Dar de baja» y «Reactivar» SHALL mostrarse solo a usuarios ADMIN; la baja SHALL pedir confirmación explícita antes de enviarse; el servidor MUST seguir siendo la autoridad y un 403 SHALL mostrarse como falta de permiso sin cerrar la sesión.

#### Scenario: ASISTENTE no ve la baja
- **WHEN** un ASISTENTE abre el detalle de un paciente
- **THEN** no se muestran las acciones «Dar de baja» ni «Reactivar»

#### Scenario: ADMIN da de baja
- **WHEN** un ADMIN confirma la baja de un paciente activo
- **THEN** el detalle muestra al paciente como «Dado de baja» y se ofrece «Reactivar»

### Requirement: Errores de la API explicados
La sección SHALL traducir los errores de la API de pacientes a mensajes en español: 400 `DATOS_INVALIDOS` marcando cada campo informado en `campos`; 409 `DNI_DUPLICADO` indicando que el DNI ya existe y ofreciendo ver ese paciente (si está activo) o reactivarlo (si está de baja y el usuario es ADMIN, o pedirlo a un administrador si no); 409 `CONSENTIMIENTO_NO_CONFIGURADO`; 403 como falta de permiso; 404 como paciente inexistente; y fallos de red indicando que reintentar no duplica.

#### Scenario: DNI duplicado de paciente activo
- **WHEN** el alta responde 409 `DNI_DUPLICADO` con `paciente_activo = true`
- **THEN** el campo DNI se marca y se ofrece «Ver ese paciente»

#### Scenario: DNI duplicado de paciente dado de baja
- **WHEN** el alta responde 409 `DNI_DUPLICADO` con `paciente_activo = false` a un ADMIN
- **THEN** se ofrece «Reactivar ese paciente» en lugar de duplicarlo

#### Scenario: Datos inválidos del servidor
- **WHEN** el servidor responde 400 `DATOS_INVALIDOS` con `campos = ["email"]`
- **THEN** el campo email se marca con un mensaje de formato inválido
