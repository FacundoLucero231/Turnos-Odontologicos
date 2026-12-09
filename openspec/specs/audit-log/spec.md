# audit-log Specification

## Purpose

Garantizar la traza de auditoría append-only del sistema (DD-07 / RN-31): `auditoria_log` solo admite INSERT a nivel de PostgreSQL y el registro de eventos se hace mediante un servicio de auditoría compartido, con los helpers de transiciones de turno y accesos a ficha clínica que consumen C-10 y C-15.

## Requirements

### Requirement: Solo INSERT sobre auditoria_log en la sesión de la aplicación
La sesión de la aplicación MUST poder insertar en `auditoria_log` y MUST quedar sin privilegio de `UPDATE` y `DELETE` sobre esa tabla, revocado a nivel de PostgreSQL (RN-31, DD-07): la operación destrucción o modificación SHALL fallar con SQLState `42501` (insufficient_privilege), sin importar el rol de negocio del usuario (incluido el admin).

#### Scenario: UPDATE rechazado desde la sesión de la aplicación
- **WHEN** la sesión de la aplicación ejecuta `UPDATE auditoria_log SET detalle = '{}'` sobre cualquier fila
- **THEN** la operación falla con SQLState `42501` y la fila queda intacta

#### Scenario: DELETE rechazado desde la sesión de la aplicación
- **WHEN** la sesión de la aplicación ejecuta `DELETE FROM auditoria_log` sobre cualquier fila
- **THEN** la operación falla con SQLState `42501` y la fila queda intacta

#### Scenario: INSERT aceptado
- **WHEN** la sesión de la aplicación inserta una fila válida en `auditoria_log`
- **THEN** la fila persiste y queda consultable

### Requirement: Lectura del log para trazabilidad
La sesión de la aplicación SHALL poder consultar `auditoria_log` (SELECT) con los índices `(recurso, recurso_id)`, `(fecha)` y `(usuario_id, fecha)`, de modo que la consulta de auditoría del admin (C-18) pueda leer la traza completa.

#### Scenario: Consulta por usuario y fecha
- **WHEN** se consulta `auditoria_log` filtrando por `usuario_id` y rango de `fecha`
- **THEN** la consulta devuelve los registros coincidentes sin error de privilegio

### Requirement: Servicio de auditoría con actor y usuario nullable
El sistema SHALL expone un servicio de auditoría compartido que registre cada evento con `actor_tipo` limitado a `USUARIO`, `PACIENTE_TOKEN` o `SISTEMA`, con `accion`, `recurso`, `recurso_id` opcional, `ip` opcional y `detalle` JSONB; `usuario_id` SHALL ser `NULL` cuando el actor es `SISTEMA` o un paciente por token, y corresponder al usuario del personal cuando el actor es `USUARIO`. La fecha se asigna en la base y el servicio MUST NO ofrecer ninguna forma de modificar ni eliminar registros.

#### Scenario: Registro con actor SISTEMA
- **WHEN** el servicio registra un evento con `actor_tipo = SISTEMA` y sin usuario
- **THEN** la fila resultante tiene `usuario_id` NULL, `actor_tipo = 'SISTEMA'` y la `fecha` de registro

#### Scenario: Registro con actor USUARIO
- **WHEN** el servicio registra un evento con `actor_tipo = USUARIO` y un `usuario_id`
- **THEN** la fila resultante conserva ese `usuario_id` y el `detalle` JSONB enviado

#### Scenario: Sin operación de modificación
- **WHEN** se revisa la superficie del servicio de auditoría
- **THEN** no expone operaciones de UPDATE ni DELETE sobre `auditoria_log`

### Requirement: Auditoría de transiciones de turno
El sistema SHALL ofrecer una forma de auditar toda transición de estado de un turno como evento `TURNO_ESTADO` sobre el recurso `turno` (con `recurso_id` = id del turno), dejando en el `detalle` JSONB el estado anterior y el nuevo, disponible para que C-10 la registre en cada cambio de estado (RN-31, RN-08).

#### Scenario: Transición registrada
- **WHEN** se audita la transición de un turno de `RESERVADO` a `CONFIRMADO`
- **THEN** existe una fila `accion = 'TURNO_ESTADO'`, `recurso = 'turno'`, `recurso_id` igual al id del turno y un `detalle` con el estado anterior y el nuevo

### Requirement: Auditoría de accesos a ficha clínica
El sistema SHALL ofrecer formas de auditar los accesos a la ficha clínica como eventos `FICHA_LEE` y `FICHA_EDITA` sobre el recurso `ficha_clinica` (con `recurso_id` = id de la ficha o del paciente correspondiente), disponibles para que C-15 las registre en cada lectura y edición (RN-31, DD-06 — trazabilidad Ley 25.326).

#### Scenario: Lectura de ficha auditada
- **WHEN** se audita la lectura de una ficha clínica
- **THEN** existe una fila `accion = 'FICHA_LEE'` con el `recurso` y `recurso_id` correspondientes

#### Scenario: Edición de ficha auditada
- **WHEN** se audita la modificación de una ficha clínica
- **THEN** existe una fila `accion = 'FICHA_EDITA'` con el `recurso` y `recurso_id` correspondientes
