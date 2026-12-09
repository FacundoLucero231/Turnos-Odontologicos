# Proposal

## Why

La agenda del MVP se alimenta de tres configuraciones del consultorio que hoy **solo existen como seed de la migración** (`V002`): las prestaciones (cuya `duracion_min` define la duración de cada turno — RN-02), los horarios semanales por profesional (base del cálculo de disponibilidad — RN-06) y los parámetros operativos de agenda/recordatorios (anticipación, ventana de cancelación, tolerancia, cierre de caja, avisos — RN-05/RN-14, «Configurable > hardcodeado», PQ-07). Sin API para modificarlos, cada ajuste exigiría tocar la base a mano y los valores seguirían hardcodeados en el seed. **C-06 agenda-config** entrega esa superficie de administración (solo ADMIN en escritura, según la matriz de `03_actores_y_roles.md`) y desbloquea **C-10 agenda-turnos-api** (GATE 5).

## What Changes

- **`GET/POST/PUT /api/prestaciones`** — catálogo con `nombre`, `duracion_min`, `precio`, `requiere_presupuesto`, `activa`; creación y edición solo ADMIN; la baja es lógica (`activa = false`, sin DELETE, coherente con spec `core-data-model` «Bajas lógicas»); nombre duplicado → 409; `duracion_min > 0` obligatorio (RN-02).
- **`GET/POST/PUT /api/horarios`** — `HorarioProfesional` por profesional con vigencia (`vigente_desde`/`vigente_hasta`); validación de **solapamiento de horarios del mismo profesional rechazada con 409** (mismo `dia_semana`, rangos de hora solapados en semidominio `[hora_inicio, hora_fin)` y ventanas de vigencia superpuestas); `hora_fin > hora_inicio` y `dia_semana` 0–6 validados (400); solo ADMIN.
- **`GET/PUT /api/parametros`** — lectura de los parámetros **vigentes** y escritura por clave con validación de formato por tipo; cada cambio crea una **versión nueva** (la anterior queda `vigente = false`, preservando el histórico de la tabla `parametro`); claves desconocidas o valores inválidos → 400; solo ADMIN (RN-05, RN-14, PQ-07).
- **Autorización**: las tres familias de rutas se mapean al recurso `CONFIGURACION` de la matriz RBAC (ADMIN CRUD · ASISTENTE X · PACIENTE X); cualquier método para ASISTENTE/PACIENTE responde **403** con ProblemDetail `ACCESO_DENEGADO` (RN-30), auditando el intento (C-04).
- **Auditoría**: toda escritura (alta/edición de prestación u horario, cambio de parámetro) registra fila en `auditoria_log` mediante el `AuditService` compartido de C-04 (acciones `CONFIG_ALTA`/`CONFIG_EDITA`).
- **Sin cambios de esquema**: las tablas `prestacion`, `horario_profesional` y `parametro` ya existen desde C-02 (`V001`/`V002`); este change no agrega migración.
- No hay breaking changes: es superficie de API nueva; ninguna API existente cambia de comportamiento.

## Capabilities

### New Capabilities

- `agenda-config`: administración del consultorio que alimenta la agenda — catálogo de prestaciones (duración que deriva el turno, RN-02), horarios semanales por profesional con vigencia y anti-solapamiento (RN-06), y parámetros operativos configurables (RN-05/RN-14, PQ-07), con autorización solo ADMIN sobre la superficie y auditoría de toda escritura.

### Modified Capabilities

- `initial-seed-data`: el requirement «Parámetros de agenda configurables» afirma que cada parámetro «puede modificarse sin cambiar código ni redeploy»; hasta C-06 esa modificación solo era posible por SQL. Tras este change, la modificación se hace vía `PUT /api/parametros` (se agrega un escenario que fija el canal API; los valores del seed y su idempotencia no cambian).

## Impact

- **Código backend**: nuevos controllers/servicios/repositorios en `api/ application/ infrastructure/persistence/` (`PrestacionController`, `HorarioProfesionalController`, `ParametroController` o equivalentes) siguiendo el estilo de `AuthController`/`ApiExceptionHandler` (ProblemDetail con `codigo`); extensión del mapa prefijo→recurso de `AutorizacionRbacFilter` (C-03) con `/api/prestaciones`, `/api/horarios` y `/api/parametros` → `CONFIGURACION`; constantes de acción/recurso nuevas en `AuditService` (C-04).
- **APIs**: 8 operaciones nuevas (GET/POST/PUT de prestaciones y horarios, GET/PUT de parámetros); cero endpoints existentes modificados.
- **Migración / BD**: ninguna (tablas y seed de C-02 ya aplicados; se respeta el checksum de migraciones ya corridas, spec `core-data-model`).
- **Dependencias externas / variables de entorno**: ninguna.
- **Cumplimiento**: RN-02, RN-05, RN-06, RN-14, RN-30, RN-31 (auditoría), «Configurable > hardcodeado» (PQ-07), DD-06 (trazabilidad).
- **Roadmap**: GATE 4 — depende de C-02, C-03, C-04 (completados) y **desbloquea C-10 agenda-turnos-api** junto con C-05. Governance **MEDIO**.
- **Consumidores posteriores**: C-10 deriva `fecha_hora_fin` de `Prestacion.duracion_min` y calcula disponibilidad sobre `HorarioProfesional`; C-12 y C-13 leen los parámetros de recordatorio/anticipación.
