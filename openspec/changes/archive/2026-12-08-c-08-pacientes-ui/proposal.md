# Proposal

## Why

La API de pacientes (C-05) está terminada y archivada, pero el personal todavía no tiene una pantalla para buscar, dar de alta, ver ni corregir pacientes: hoy solo existe el alta rápida embebida en el diálogo de turno de la agenda (C-11). La sección «Pacientes» de la navegación figura como no disponible. C-08 entrega esa pantalla para que la recepción gestione los datos demográficos y el consentimiento (RN-23) antes de agenda y clínica.

## What Changes

- Nueva vista autenticada `#/pacientes` (ADMIN y ASISTENTE): listado paginado con búsqueda por apellido/nombre/DNI (mínimo 2 caracteres y debounce de 300 ms, porque cada búsqueda se audita en C-05), filtro «incluir dados de baja».
- Alta de paciente («+ Añadir paciente») con todos los campos editables de C-05 (nombre, apellido, DNI, teléfono, email, fecha de nacimiento, obra social, nº de afiliado) y consentimiento Ley 25.326, idempotente con `clave_externa`.
- Detalle de paciente con el consentimiento visible (otorgado/no otorgado, fecha y versión) y el texto vigente del consentimiento.
- Edición (rectificación) de un paciente (`PUT`).
- Baja lógica y reactivación visibles solo para ADMIN (el servidor sigue siendo la autoridad: 403 para ASISTENTE).
- Mensajes claros para 400 `DATOS_INVALIDOS` (por campo), 409 `DNI_DUPLICADO` (ofrece ver el paciente existente o reactivarlo si está de baja), 409 `CONSENTIMIENTO_NO_CONFIGURADO`, 403 y 404.
- Funciones de acceso a la API de pacientes extraídas a un servicio compartido; la agenda las reutiliza sin cambiar su comportamiento.
- La sección «Pacientes» pasa a `disponible: true` en la navegación.

## Capabilities

### New Capabilities
- `pacientes-ui`: pantalla de gestión de pacientes del personal (listado/búsqueda, alta, detalle con consentimiento, edición, baja/reactivación por rol y manejo de errores de la API de pacientes).

### Modified Capabilities
<!-- Ninguna: `frontend-shell` ya exige mostrar la sección por rol; `pacientes` (API) no cambia. -->

## Impact

- Frontend únicamente: `frontend/src/views/pacientes.ts` (nueva), `frontend/src/services/pacientes.ts` (nuevo), `frontend/src/shared/tipos-pacientes.ts` (nuevo), `frontend/src/shared/pacientes.css` (nuevo), `frontend/src/services/agenda.ts` (delegación a servicio compartido), `frontend/src/shared/navegacion.ts`, `frontend/src/main.ts`.
- Consume la API de C-05 sin modificarla: `GET/POST /api/pacientes`, `GET/PUT/DELETE /api/pacientes/{id}`, `POST /api/pacientes/{id}/reactivar`, `GET /api/pacientes/consentimiento-vigente`.
- Sin dependencias nuevas, sin cambios de backend ni de base de datos.
