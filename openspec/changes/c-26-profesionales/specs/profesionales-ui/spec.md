# Spec Delta — profesionales-ui

## Purpose

Pantalla «Profesionales» del shell para que el ADMIN administre los médicos del consultorio (datos, baja/reactivación y horario semanal) sin tocar la base a mano.

## ADDED Requirements

### Requirement: Sección Profesionales solo para ADMIN
El shell SHALL mostrar la sección «Profesionales» (ruta `/profesionales`) únicamente al rol ADMIN; para el ASISTENTE SHALL NOT aparecer en el menú ni ser navegable.

#### Scenario: ADMIN ve la sección
- **WHEN** inicia sesión un ADMIN
- **THEN** el menú incluye «Profesionales» y la ruta muestra el listado

#### Scenario: Asistente no la ve
- **WHEN** inicia sesión un ASISTENTE
- **THEN** el menú no incluye «Profesionales»

### Requirement: Listado, alta, edición y baja desde la pantalla
La pantalla SHALL listar profesionales activos e inactivos (con distinción visual), permitir «+ Añadir médico» (nombre obligatorio, matrícula y especialidad opcionales) con alta idempotente, editar datos y dar de baja o reactivar con confirmación, mostrando los errores del servidor en términos del usuario.

#### Scenario: Añadir médico
- **WHEN** el ADMIN completa el nombre y guarda
- **THEN** el profesional aparece en el listado como activo

#### Scenario: Baja con confirmación
- **WHEN** el ADMIN pulsa «Dar de baja» y confirma
- **THEN** el profesional pasa a inactivo y se advierte que sus turnos existentes no se cancelan

### Requirement: Horario semanal por profesional
La pantalla SHALL mostrar las franjas vigentes del profesional por día de la semana y permitir agregar una franja (día, desde, hasta) y quitarla, usando la API de horarios existente; un solapamiento SHALL informarse sin perder lo cargado.

#### Scenario: Agregar franja
- **WHEN** el ADMIN agrega lunes 09:00–13:00
- **THEN** la franja aparece en el horario del profesional

#### Scenario: Franja solapada
- **WHEN** el ADMIN agrega una franja que se superpone con otra del mismo día
- **THEN** se muestra el error de solapamiento y no se agrega
