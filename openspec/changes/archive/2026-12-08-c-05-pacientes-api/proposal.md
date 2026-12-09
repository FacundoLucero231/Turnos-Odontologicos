# Proposal

## Why

La tabla `paciente` existe desde C-02 (`V001`) pero **no hay ninguna API que la opere**: el filtro RBAC de C-03 deniega `/api/pacientes` por defecto para todos los roles y nadie puede dar de alta, buscar ni corregir un paciente. C-05 está en el **camino crítico** (`C-04 → C-05 → C-10 → …`): C-10 necesita pacientes reales para crear turnos (404 si el `paciente_id` no existe), C-08 necesita la API para su UI, C-13 la reutiliza en la reserva pública y C-15 cuelga la ficha clínica del paciente. Además, el paciente es el **primer dato personal sensible** que el sistema persiste: la Ley 25.326 desde el diseño (DD-06, RN-29, regla dura 2) exige que llegue con cifrado en reposo, acceso por rol con denegación por defecto, trazabilidad append-only (C-04) y consentimiento versionado (RN-23) — no como parche posterior.

## What Changes

- **API de pacientes** (solo backend, sin UI):
  - `GET /api/pacientes?buscar=&pagina=&tamano=&incluirInactivos=` — búsqueda paginada por apellido/nombre (prefijo, sin distinguir mayúsculas) o DNI (coincidencia exacta normalizada); por defecto solo pacientes activos; tamaño de página máximo **configurable** (regla dura 18).
  - `POST /api/pacientes` (**idempotente** por `clave_externa`: reintento ⇒ 200 con el mismo paciente, `duplicado = true`; sin la clave ⇒ 400) · `GET /api/pacientes/{id}` · `PUT /api/pacientes/{id}` — `nombre`, `apellido`, `dni`, `telefono`, `email`, `fecha_nacimiento`, `obra_social`, `nro_afiliado` y consentimiento.
  - `DELETE /api/pacientes/{id}` — **baja lógica** (`activo = false`), solo ADMIN, sin borrado físico (Ley 25.326 + retención de la historia clínica, Ley 26.529).
  - `POST /api/pacientes/{id}/reactivar` — reactiva un paciente de baja, solo ADMIN, auditado `PACIENTE_REACTIVA`.
  - `GET /api/pacientes/consentimiento-vigente` — versión y texto vigente del consentimiento Ley 25.326 (seed `parametro` `consentimiento.ley_25326` de C-02), para que C-08 lo muestre.
- **Validación en el servidor**: `nombre` y `apellido` obligatorios; al menos un dato de contacto (`telefono` o `email`, SU-26); formato de email; DNI normalizado a dígitos (7–8) y **único entre todos los pacientes** (409 `DNI_DUPLICADO` con `paciente_id`/`paciente_activo` para poder reactivar a un inactivo en vez de duplicarlo, también ante carrera concurrente vía índice único); errores como ProblemDetail con `codigo` (convención C-03).
- **Consentimiento versionado (RN-23)**: alta/edición capturan `consentimiento_datos`; el servidor sella la fecha y la **versión del texto vigente** aceptado; revocación registrada. La exigencia «consentimiento antes de la primera ficha» se aplica en C-15 (fuera de alcance).
- **Cifrado en reposo (RN-29 / SU-07)** de los campos personales identificatorios y de contacto, con claves por variable de entorno sin valor por defecto y un índice ciego (HMAC) del DNI para unicidad y búsqueda exacta. Enfoque, campos y gestión de claves **confirmados el 2026-12-08** (ver `design.md` § Decisiones confirmadas); el mecanismo queda reutilizable por C-15.
- **RBAC (RN-30, regla dura 5)**: `/api/pacientes/**` se autoriza contra la matriz con denegación por defecto — ADMIN CRUD, ASISTENTE CRU (sin baja), PACIENTE sin acceso (no tiene sesión); 401 sin sesión, 403 `ACCESO_DENEGADO` auditado.
- **Trazabilidad (RN-31, regla dura 3)**: eventos `PACIENTE_ALTA`, `PACIENTE_EDITA`, `PACIENTE_BAJA`, `PACIENTE_REACTIVA` y accesos `PACIENTE_LEE` en `auditoria_log` vía el `AuditService` de C-04, con detalle **sin valores personales** (solo nombres de campos y flags), porque el log append-only no se puede suprimir ante un pedido RN-37.
- **Derechos del titular (RN-37)**: acceso (lectura de detalle) y rectificación (`PUT`) quedan operativos y auditados por esta API; el registro formal de solicitudes y la supresión/anonimización quedan en **C-19** (fuera de alcance).
- **Migración Flyway nueva** sobre `paciente`: `dni_hash` + índice único, `clave_externa` + índice único (idempotencia del alta), `activo`/`dado_de_baja_en`, `consentimiento_version`, y `fecha_nacimiento` pasa a texto para alojar el valor cifrado. **Numeración confirmada**: C-05 toma `V004` y **C-10 fue renumerada a `V005`** (C-10 depende de C-05).
- **BREAKING** (solo esquema, sin consumidores en producción): `paciente.fecha_nacimiento` cambia de `DATE` a `TEXT` (valor cifrado) y `dni`/`telefono`/`email`/`nro_afiliado` pasan a contener texto cifrado — cualquier SQL directo que lea esas columnas en claro deja de funcionar (hoy solo fixtures de tests de C-02).

## Capabilities

### New Capabilities

- `pacientes`: registro de pacientes — API de búsqueda/alta/lectura/edición/baja lógica, validación de contacto y DNI único, consentimiento Ley 25.326 versionado, cifrado en reposo de datos personales, autorización por rol y auditoría de altas, ediciones, bajas y accesos.

### Modified Capabilities

- `core-data-model`: se agrega el requisito de las columnas de paciente para índice ciego de DNI único, baja lógica, versión de consentimiento y almacenamiento cifrado (nueva migración; `V001`–`V003` intactas).
- `deployment`: el requisito «Configuración por variables de entorno» incorpora las claves de cifrado de datos (`DATA_ENCRYPTION_KEY`, `DATA_HMAC_KEY`) como secrets sin valor por defecto, listadas en `.env.example`.

## Impact

- **Código backend**: `api/PacienteController` + DTOs; `application/PacienteService`; `domain/Paciente` + excepciones de dominio; `infrastructure/persistence/PacienteRepository` (JdbcTemplate, sin ORM — DD-01/C-02); `infrastructure/security/CifradorDatos` (AES-GCM + HMAC) y propiedades de configuración; `MatrizPermisos` (recurso `PACIENTE`) y `AutorizacionRbacFilter` (`/api/pacientes` → `PACIENTE`); constantes/helpers nuevos en `AuditService`; handlers en `ApiExceptionHandler`.
- **Migración**: `backend/src/main/resources/db/migration/V004__pacientes.sql` (C-10 usa `V005`); nunca se altera el checksum de `V001`–`V003`.
- **Configuración**: `application.yml` (propiedades `pacientes.*` y claves por env), `.env.example` con `DATA_ENCRYPTION_KEY`/`DATA_HMAC_KEY` sin valor; los tests usan claves de prueba propias del perfil de test.
- **APIs**: 7 endpoints nuevos bajo `/api/pacientes`; ninguna API existente cambia.
- **Dependencias**: ninguna nueva (JCA del JDK 17 para AES-GCM/HMAC).
- **Otros changes**: C-10 (consume `paciente_id`; renumeración de migración), C-08 (UI), C-13 (alta mínima desde la reserva pública reutilizando `PacienteService`), C-15 (reutiliza el cifrador; exige consentimiento antes de la ficha), C-19 (derechos del titular: registro de solicitudes y supresión).
- **Cumplimiento**: DD-06/RN-29 (cifrado + acceso + trazabilidad), RN-23 (consentimiento versionado), RN-30/DD-02 (3 actores, denegación por defecto), RN-31/DD-07 (append-only), DD-09 (sin `tenant_id`), regla dura 18 (paginación configurable).
- **Roadmap**: GATE 5 junto con C-06; desbloquea C-08, C-10, C-13 y C-15. Governance **ALTO** (datos sensibles): las 11 decisiones de `design.md` fueron **confirmadas el 2026-12-08** (con la idempotencia del alta como cambio respecto de la propuesta original).
