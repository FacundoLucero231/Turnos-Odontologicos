# Proposal

## Why

La tabla `turno` existe desde C-02 (`V001`), el filtro RBAC de C-03 ya mapea `/api/turnos` → recurso `TURNO` y C-04 dejó el helper `auditarTransicionTurno` (`TURNO_ESTADO`, detalle `{antes, despues}`) listo para consumir — pero **hoy no existe ninguna API de agenda**: no se puede consultar la vista diaria/semanal (US-001), crear un turno (US-002), bloquear franjas (US-003), transicionar estados (US-004) ni sobreturnar (US-005). C-10 es el **change de convergencia del camino crítico** (`C-05 → C-10 → C-12 → C-13 → …`): desbloquea C-11 agenda-ui, C-12 recordatorios-email y, vía estos, C-13 reserva pública. Además es el primer consumidor real de `AuditService` para el dominio agenda (RN-08/RN-31) y el lugar donde la regla dura 12 (anti-solapamiento **atómico en el servidor**) se vuelve código verificable.

## What Changes

- **`GET /api/turnos?fecha=&profesional_id=&vista=`** — consulta para vista diaria/semanal (US-001), con turno enriquecido (paciente, prestación, estado, sobreturno); sesión obligatoria (401), recurso `TURNO`.
- **`POST /api/turnos`** — creación desde administración (US-002): duración derivada de `Prestacion.duracion_min` (RN-02, `fecha_hora_fin` calculado), `clave_externa` **obligatoria** (regla dura 4 / RN-13: un reintento devuelve el turno existente con `duplicado = true`), validación **atómica** de solapamiento contra turnos `RESERVADO|CONFIRMADO` del mismo profesional (RN-01 → 409 `TURNO_SOLAPADO` con el turno en conflicto), respeto de `HorarioProfesional` y `BloqueoAgenda` (RN-06/RN-03 → 409 `FUERA_DE_HORARIO` / `TURNO_EN_BLOQUEO`), origen `ADMIN`.
- **Sobreturno** (US-005): flag `sobreturno` en el `POST` que **solo el ADMIN puede activar** (403 `ACCESO_DENEGADO` para ASISTENTE, auditado); saltea horario/bloqueo pero **nunca** el anti-solapamiento (RN-04 ⊂ RN-01) y queda marcado en la fila + en la auditoría.
- **`POST /api/bloqueos` · `GET /api/bloqueos`** — **solo ADMIN** (RN-03, US-003): impiden reservas nuevas sin alterar turnos existentes; alta auditada (`BLOQUEO_ALTA`).
- **`PATCH /api/turnos/{id}/estado`** — máquina de estados (RN-08: `RESERVADO|CONFIRMADO|ATENDIDO|AUSENTE|CANCELADO`) con tabla de transiciones explícita; cada transición auditada vía `AuditService` con acción `TURNO_ESTADO` y detalle `{antes, despues}` (RN-31, decisión 2026-12-06); transición inválida → 409 `TRANSICION_INVALIDA`.
- **`POST /api/turnos/{id}/reprogramar`** — reprogramación = cancelación del original + turno nuevo atómicos en una transacción, con trazabilidad `turno_original_id` (RN-11, US-004) e idempotencia por `clave_externa` del turno destino.
- **`GET /api/turnos/disponibilidad?fecha=&profesional_id=&prestacion_id=`** — horarios − bloques − turnos ocupados en la zona horaria `America/Argentina/Buenos_Aires` (RN-06), calculado en el servidor.
- **`GET /api/turnos/prestaciones`** — catálogo de prestaciones en **solo lectura bajo el recurso Turno** (decisión del operador 2026-12-06): ADMIN y ASISTENTE pueden leerlo (la duración se deriva de la prestación, RN-02); la **escritura** del catálogo sigue siendo solo ADMIN vía `/api/prestaciones` (C-06, recurso `CONFIGURACION`).
- **Autorización**: nueva entrada `/api/bloqueos` → `TURNO` en `RECURSOS_POR_PREFIJO` (C-03); sobreturno y bloqueos se estrechan a ADMIN **en el servidor** (helper de rol, precedent RN-20 del odontograma), porque la matriz de la KB concede `CRU` de Turno al Asistente pero el Flujo 3 exige 403 para bloqueo/sobreturno.
- **Auditoría**: `TURNO_ALTA` (creación y creación por reprogramación, con `{sobreturno, reprogramado_de}` en el detalle), `TURNO_ESTADO` (transiciones, helper de C-04) y `BLOQUEO_ALTA` (alta de bloqueo); solo en éxito, en la transacción de la operación.
- **Migración `V005`** (única del change — numerada tras la `V004` de C-05, que se aplica antes; C-06 no migra): (a) columna `sobreturno BOOLEAN NOT NULL DEFAULT FALSE`, (b) columna `turno_original_id BIGINT` + FK autocíclica e índice, (c) el constraint `uq_turno_profesional_inicio` pasa a **índice único parcial** `WHERE estado IN ('RESERVADO','CONFIRMADO')` para que un turno `CANCELADO` no bloquee la reutilización de ese mismo inicio.
- No hay breaking changes: es superficie de API nueva; los endpoints existentes no cambian de comportamiento y `V001`–`V003` no se tocan (checksum intacto).

## Capabilities

### New Capabilities

- `agenda-turnos`: API autenticada de agenda y turnos — consulta de agenda (diaria/semanal), creación idempotente con `clave_externa` obligatoria, anti-solapamiento atómico en servidor (RN-01), respeto de horarios/bloqueos, sobreturno exclusivo del ADMIN (RN-04), bloqueos exclusivos del ADMIN (RN-03), máquina de estados auditada (RN-08/RN-31), reprogramación con trazabilidad (RN-11), disponibilidad en `America/Argentina/Buenos_Aires` (RN-06) y catálogo de prestaciones en solo lectura bajo el recurso Turno (decisión 2026-12-06).

### Modified Capabilities

- `agenda-data-integrity`: el requisito de idempotencia aclara que la `clave_externa` sigue siendo opcional **en el esquema** pero es **obligatoria en la API de C-10** (regla dura 4); el requisito de defensa anti-solapamiento pasa del constraint total al **índice único parcial sobre turnos activos** (V005), de modo que un turno cancelado no impida reagendar exactamente el mismo inicio.
- `core-data-model`: se agregan las columnas de `V005` (`turno.sobreturno`, `turno.turno_original_id` con su FK e índice) — marcador de sobreturno (US-005) y trazabilidad de reprogramación (RN-11) que `04_modelo_de_datos.md` §Turno no lista pero que sus propias reglas exigen.

## Impact

- **Código backend**: nuevos `TurnoController`, `BloqueoController` (+ DTOs `*Request`/`*Response`), `TurnoService`, `BloqueoController`/`BloqueoService`, repositorios `TurnoRepository`/`BloqueoAgendaRepository` con `JdbcTemplate` en `infrastructure/persistence/`, excepciones de dominio (`TurnoSolapadoException`, `TransicionInvalidaException`, …) traducidas por `ApiExceptionHandler` con ProblemDetail `codigo`; entrada `/api/bloqueos` en `AutorizacionRbacFilter`; constantes `ACCION_TURNO_ALTA`/`ACCION_BLOQUEO_ALTA` y helper `auditarAltaTurno(...)` en `AuditService` (C-04).
- **APIs**: 9 operaciones nuevas (7 rutas); ningún endpoint existente modificado.
- **Migración / BD**: `V005__agenda_turnos.sql` (columnas + índice único parcial); `V001`–`V003` intactos; sin extensiones ni superuser (tras V003 el rol de la aplicación no es superuser — ver C-04 design D1).
- **Dependencias externas / variables de entorno**: ninguna.
- **Cumplimiento**: RN-01, RN-02, RN-03, RN-04, RN-06, RN-08, RN-11, RN-13, RN-30, RN-31; reglas duras 2 (auditoría desde el diseño), 4 (idempotencia), 5 (RBAC 3 actores), 12 (anti-solapamiento en servidor), 18 (parámetros configurables, leídos de `parametro` — PQ-07). RN-05 (anticipación mínima) no se aplica al personal: es parámetro de la reserva pública (C-13).
- **Roadmap**: GATE 5 — depende de **C-05 y C-06**; desbloquea **C-11 agenda-ui** y **C-12 recordatorios-email** (C-13 depende de C-05 + C-10 + C-12). Governance **MEDIO**.
- **Consumidores posteriores**: C-11 consume los 5 US; C-12 lee turnos `RESERVADO|CONFIRMADO`; C-13 debe **reutilizar `TurnoService.crear`** (misma atomicidad e idempotencia) para la reserva pública; C-19 exporta la tabla `turno` ya con sus columnas nuevas.
