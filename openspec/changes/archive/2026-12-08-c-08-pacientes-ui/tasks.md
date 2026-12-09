# Tasks

## 1. Servicio y tipos compartidos

- [x] 1.1 Crear `frontend/src/shared/tipos-pacientes.ts` (detalle, solicitud de alta/edición, consentimiento vigente) y `frontend/src/services/pacientes.ts` (buscar, obtener, crear idempotente, actualizar, baja, reactivar, consentimiento vigente); verificar con `npx tsc --noEmit` — ✅ `tsc --noEmit` OK
- [x] 1.2 Hacer que `fuenteAgendaReal` (`services/agenda.ts`) delegue búsqueda/lectura/alta de pacientes en el servicio compartido con los mismos endpoints y parámetros; verificar con `tsc` y revisando que las peticiones de la agenda no cambian (mismo `tamano=10`, misma acción de idempotencia) — ✅ `tsc` OK; en navegador la búsqueda del diálogo «Dar turno» devuelve «Prueba C08 Verificacion · sin DNI» vía el servicio compartido

## 2. Vista de pacientes

- [x] 2.1 Listado + búsqueda (mín. 2 caracteres, debounce 300 ms), paginación e «Incluir dados de baja» en `frontend/src/views/pacientes.ts` con estilos en `frontend/src/shared/pacientes.css`; verificar en navegador que el listado carga y que 1 carácter no consulta — ✅ navegador (ASISTENTE): listado inicial con 3 pacientes; «f» ⇒ 0 peticiones + pista; «fe»,«fer» seguidos ⇒ una sola `GET /api/pacientes?buscar=fer&pagina=0`
- [x] 2.2 Detalle con consentimiento visible (otorgado con fecha/versión o no otorgado); verificar en navegador abriendo un paciente — ✅ detalle de Lucía Fernández Prueba: «Otorgado el 8/12/26, 4:39 p. m. (versión 1)»; nuevo paciente «No otorgado»
- [x] 2.3 Formulario de alta/edición (todos los campos, consentimiento con texto vigente, validación cliente, alta idempotente, PUT completo); verificar en navegador alta y edición — ✅ texto vigente «versión 1» cargado; validación de vacíos y email; alta «Prueba C08 Verificacion» ⇒ «Paciente creado.»; edición de teléfono ⇒ «Cambios guardados.»
- [x] 2.4 Baja con confirmación y reactivación solo para ADMIN; verificar que un ASISTENTE no ve las acciones — ✅ como ASISTENTE el detalle solo muestra «Editar»/«Cerrar» (flujo ADMIN no recorrido en navegador: sin sesión ADMIN)
- [x] 2.5 Manejo de errores 400 por campo, 409 `DNI_DUPLICADO` (ver/reactivar), 409 consentimiento no configurado, 403, 404 y red; verificar en navegador con un DNI repetido y un email inválido — ✅ DNI 40.123.456 repetido ⇒ 409 mostrado en el campo DNI + «Ver ese paciente»; email inválido marcado; 403/404/red/400 por `campos` cubiertos en código

## 3. Integración en el shell

- [x] 3.1 Registrar la vista en `main.ts` y marcar `pacientes` como `disponible: true` en `navegacion.ts`; verificar que «Pacientes» aparece en el menú — ✅ menú: Panel · Agenda · Pacientes
- [x] 3.2 Ejecutar `npx tsc --noEmit`, `npx eslint .` y `npx prettier --check .` en `frontend/` en verde — ✅ tsc + ESLint + «All matched files use Prettier code style!»
- [x] 3.3 Actualizar la entrada C-08 de `CHANGES.md` con el estado y la evidencia — ✅ entrada C-08 de `CHANGES.md` actualizada
