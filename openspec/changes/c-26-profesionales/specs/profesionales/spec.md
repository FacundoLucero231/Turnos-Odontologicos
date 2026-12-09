# Spec Delta — profesionales

## Purpose

Administración de los profesionales (odontólogos) del consultorio por parte del ADMIN: alta idempotente, edición, baja y reactivación lógicas, con auditoría append-only y sin exigir una cuenta de usuario, ya que los profesionales no inician sesión.

## ADDED Requirements

### Requirement: Profesional sin cuenta de usuario obligatoria
El sistema SHALL permitir registrar un profesional con nombre propio y sin usuario asociado. Un profesional con usuario asociado SHALL seguir siendo único por usuario. Los profesionales existentes SHALL conservar su nombre visible (tomado de su usuario) tras la migración. El esquema SHALL seguir siendo single-tenant (sin `tenant_id`).

#### Scenario: Alta de profesional sin usuario
- **WHEN** se registra un profesional con nombre y sin usuario
- **THEN** queda persistido con `usuario_id` nulo y su nombre propio

#### Scenario: Profesionales previos conservan el nombre
- **WHEN** se aplica la migración sobre profesionales ligados a un usuario
- **THEN** cada profesional tiene `nombre` igual al nombre de su usuario (o su email si el usuario no tiene nombre)

#### Scenario: Agenda muestra profesionales sin usuario
- **WHEN** existe un profesional activo sin usuario
- **THEN** la lista de profesionales activos de la agenda lo incluye con su nombre propio

### Requirement: Alta idempotente de profesionales solo ADMIN
`POST /api/profesionales` SHALL crear un profesional activo con `nombre` obligatorio y `matricula`/`especialidad` opcionales, exigiendo `clave_externa`. Un reintento con la misma `clave_externa` SHALL devolver el profesional existente (200) sin crear otro. El alta SHALL auditarse como `CONFIG_ALTA` sobre `recurso = profesional`.

#### Scenario: Alta válida
- **WHEN** el ADMIN envía nombre, matrícula, especialidad y una `clave_externa` nueva
- **THEN** responde 201 con el profesional activo y queda una fila `CONFIG_ALTA` en la auditoría con su usuario

#### Scenario: Reintento idempotente
- **WHEN** el ADMIN reenvía el alta con la misma `clave_externa`
- **THEN** responde 200 con el mismo `id` y no existe una segunda fila

#### Scenario: Datos inválidos
- **WHEN** el alta no trae `nombre` (o viene en blanco)
- **THEN** responde 400 `CONFIGURACION_INVALIDA` sin crear filas

#### Scenario: Falta la clave externa
- **WHEN** el alta no trae `clave_externa`
- **THEN** responde 400 `CLAVE_EXTERNA_REQUERIDA` sin crear filas

### Requirement: Edición, baja y reactivación lógicas
`PUT /api/profesionales/{id}` SHALL reemplazar `nombre`, `matricula` y `especialidad` y, si viene, `activo`. La baja SHALL ser lógica (`activo = false`); el sistema SHALL NOT borrar profesionales. Cada edición SHALL auditarse como `CONFIG_EDITA` con `{antes, despues}`. Un profesional inactivo SHALL dejar de aparecer en la agenda y no admitir turnos nuevos; sus turnos existentes no se modifican.

#### Scenario: Edición de datos
- **WHEN** el ADMIN cambia el nombre y la especialidad de un profesional
- **THEN** responde 200 con los datos nuevos y audita `CONFIG_EDITA` con antes y después

#### Scenario: Baja y reactivación
- **WHEN** el ADMIN envía `activo = false` y luego `activo = true`
- **THEN** el profesional queda inactivo (fuera de la agenda) y luego activo nuevamente, con la fila siempre presente

#### Scenario: Profesional inexistente
- **WHEN** se edita un id que no existe
- **THEN** responde 404 `CONFIGURACION_NO_ENCONTRADA`

### Requirement: Consulta y autorización solo ADMIN
`GET /api/profesionales` SHALL listar profesionales ordenados por nombre, con filtro opcional `activo`, y `GET /api/profesionales/{id}` SHALL devolver uno. Toda la superficie `/api/profesionales` SHALL ser exclusiva del ADMIN: el ASISTENTE SHALL recibir 403 `ACCESO_DENEGADO` (auditado) y una petición sin sesión SHALL recibir 401.

#### Scenario: Listado con filtro
- **WHEN** el ADMIN lista con `activo=false`
- **THEN** solo obtiene profesionales inactivos

#### Scenario: Asistente rechazado
- **WHEN** el ASISTENTE intenta listar, crear o editar profesionales
- **THEN** recibe 403 `ACCESO_DENEGADO` y no se crea ni modifica nada
