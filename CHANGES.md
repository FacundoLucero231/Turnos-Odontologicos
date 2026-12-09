# CHANGES — Secuencia de Implementación

> Índice canónico de todos los changes del proyecto **Global_Odontologia**.
> Cada change es atómico: un agente puede implementarlo en una sesión (~4-6 horas).
> **Leer este archivo antes de empezar un item.**

---

## Cómo usar este documento

1. Identificar el item a implementar y verificar que sus dependencias figuran completas en este roadmap.
2. Leer los docs de la knowledge-base indicados en "Leer antes".
3. Acordar el alcance y los criterios de aceptación del item.
4. Implementar, verificar los criterios acordados y registrar la evidencia.
5. Marcar el checkbox `[x]` en este archivo al completar la verificación técnica.

Conservá los IDs de las fichas al editar o reordenar. Si el proyecto usa ClickUp,
este roadmap conserva el alcance y las dependencias. Consultá el responsable y el estado operativo
en ClickUp y el último dato confirmado en `.active-stack/roadmap-state.json`.

## Revisión de PR en equipo

En modo equipo, al abrir un PR solicitá revisión al responsable de la siguiente
ficha elegible según el orden de este roadmap. Saltá fichas con cierre u omisión
confirmados. Si no hay ficha siguiente, su responsable no está confirmado,
es el autor o no está disponible, el equipo aprueba un revisor independiente
y registra su identidad en el PR.

El revisor comprueba el SHA actual y los checks requeridos. Si todo está
correcto, aprueba y fusiona el PR tras cumplir las revisiones y checks exigidos.
Si encuentra errores, solicita cambios y devuelve el PR abierto al autor.
El autor actualiza la misma rama y pide otra revisión del nuevo SHA.

---

## Árbol de dependencias

```
C-01 foundation-setup
  └── C-02 core-models-1a                    ← PQ-08 resuelta (2026-12-04): sin tenant_id
        └── C-03 auth-rbac                    ← desbloquea todo lo protegido
              ├── C-07 frontend-shell          ← base de todas las UI
              ├── C-09 usuarios-admin          (+ C-07)
              └── C-04 audit-log-append-only   ← mínimo obligatorio (DD-07)
                    ├── C-06 agenda-config     (+ C-02)
                    ├── C-05 pacientes-api     (+ C-02)
                    │     ├── C-08 pacientes-ui          (+ C-07)
                    │     ├── C-15 ficha-clinica-api
                    │     │     ├── C-16 odontograma-fdi
                    │     │     │     └── C-17 clinica-ui (+ C-07)
                    │     │     └── C-19 backup-exportacion
                    │     └── C-10 agenda-turnos-api      (+ C-06)
                    │           ├── C-11 agenda-ui        (+ C-07)
                    │           ├── C-12 recordatorios-email
                    │           │     └── C-13 reserva-publica-api (+ C-05)
                    │           │           ├── C-14 reserva-publica-ui (+ C-07)
                    │           │           └── C-25 senal-mercado-pago (retirado 2026-12-06, DD-10)
                    │           └── (C-13 usa también C-05)
                    ├── C-18 auditoria-consulta (+ C-07)
                    └── C-20 caja-presupuestos-modelos (1b — gate de fase: 1a cerrada)
                          └── C-21 caja-movimientos-api   (+ C-03, C-04)
                                ├── C-22 caja-ui          (+ C-07)
                                ├── C-23 presupuestos     (+ C-20)
                                ├── C-24 obras-sociales   (+ C-05)
                                └── C-25 (retirado 2026-12-06, DD-10)
```

### Paralelismo por fase

> Cada "gate" es un punto de sincronización. Los changes dentro de un grupo pueden ejecutarse en paralelo.

```
GATE 0: ninguna
  → C-01 foundation-setup                     [Agente A]

GATE 1: C-01 ✓
  → C-02 core-models-1a                      [Agente A]

GATE 2: C-02 ✓
  → C-03 auth-rbac                           [Agente A]

GATE 3: C-03 ✓                              ← PRIMER FORK (2 paralelos)
  → C-04 audit-log-append-only               [Agente A]
  → C-07 frontend-shell                      [Agente C]

GATE 4: C-04 + C-07 ✓                       ← FORK (3 paralelos)
  → C-05 pacientes-api                       [Agente A]
  → C-06 agenda-config                       [Agente B]
  → C-09 usuarios-admin                      [Agente C — si C-07 ✓]

GATE 5: C-05 + C-06 ✓                       ← FORK (3 paralelos)
  → C-15 ficha-clinica-api                   [Agente A — si C-04 ✓]
  → C-10 agenda-turnos-api                   [Agente B — si C-06 ✓]
  → C-08 pacientes-ui                        [Agente C — si C-05 ✓]

GATE 6: C-10 + C-15 ✓
  → C-16 odontograma-fdi                     [Agente A — si C-15 ✓]
  → C-12 recordatorios-email                 [Agente B — si C-10 ✓]
  → C-11 agenda-ui                           [Agente C — si C-07 ✓]

GATE 7: C-12 + C-16 ✓
  → C-19 backup-exportacion                  [Agente A — si C-15 ✓]
  → C-13 reserva-publica-api                 [Agente B — si C-12 ✓]
  → C-17 clinica-ui                          [Agente C — si C-16 ✓]

GATE 8: C-13 ✓
  → C-18 auditoria-consulta                  [Agente A — si C-04 + C-07 ✓]
  → C-14 reserva-publica-ui                  [Agente C — si C-13 ✓]

GATE 9: 1a completa (C-14 + C-18 + C-19 ✓)  ← GATE DE FASE (DD-03: 1a antes que 1b)
  → C-20 caja-presupuestos-modelos           [Agente A]

GATE 10: C-20 ✓
  → C-21 caja-movimientos-api                [Agente A]

GATE 11: C-21 ✓                              ← FORK (fin de 1b)
  → C-23 presupuestos                        [Agente A]
  → C-24 obras-sociales                      [Agente B]
  → C-22 caja-ui                             [Agente C]

GATE 12: C-21 + C-13 ✓ + PQ-11 resuelta = "caja manual" (DD-10, 2026-12-06)
  → C-25 SENAL_MERCADO_PAGO: RETIRADO del roadmap — no se ejecuta ningún paso
```

### Camino crítico (12 changes — mínimo irreducible)

```
C-01 → C-02 → C-03 → C-04 → C-05 → C-10 → C-12 → C-13 → C-14 → C-20 → C-21 → C-23*
```

- `*` **C-23** y **C-24** son los terminales del MVP: ambos exigen C-21 y ninguno depende del otro (ambos cierran la Fase 1b).
- El salto `C-14 → C-20` es el **gate de fase** (1a completa antes que 1b, DD-03); la dependencia técnica de C-20 es solo C-02.
- **C-25 queda fuera del camino crítico**: bloqueado por PQ-11 (si se decide Mercado Pago, entra como último change del MVP).
- C-18 y C-19 cierran la 1a en paralelo con C-14 (no están en la cadena porque sus dependencias tempranas ya se cumplieron).

### Plan óptimo con 3 agentes

```
Paso │ Agente A (Backend Core) │ Agente B (Backend Aux) │ Agente C (Frontend)
─────┼─────────────────────────┼────────────────────────┼──────────────────────────
  1  │ C-01 foundation-setup   │          —             │          —
  2  │ C-02 core-models-1a     │          —             │          —
  3  │ C-03 auth-rbac          │          —             │          —
  4  │ C-04 audit-log          │          —             │ C-07 frontend-shell
  5  │ C-05 pacientes-api      │ C-06 agenda-config     │ C-09 usuarios-admin
  6  │ C-15 ficha-clinica-api  │ C-10 agenda-turnos-api │ C-08 pacientes-ui
  7  │ C-16 odontograma-fdi    │ C-12 recordatorios     │ C-11 agenda-ui
  8  │ C-19 backup-exportacion │ C-13 reserva-publica   │ C-17 clinica-ui
  9  │ C-18 auditoria-consulta │          —             │ C-14 reserva-publica-ui
 10  │ C-20 caja-modelos (1b)  │          —             │          —
 11  │ C-21 caja-api (1b)      │          —             │          —
 12  │ C-23 presupuestos       │ C-24 obras-sociales    │ C-22 caja-ui
 13  │ C-25* (si PQ-11 = MP)   │          —             │          —
```

> Los 3 agentes terminan aproximadamente al mismo tiempo: B y C quedan libres al final de 1a porque el cierre (auditoría/exportación) es backend-core. Si PQ-11 resuelve "caja manual", el paso 13 no existe.

---

## FASE 0 — Cimientos y seguridad base

> Sin paralelismo real: C-01 → C-02 → C-03 es secuencial. El FORK recién aparece en GATE 3.

### [C-01] `foundation-setup`
- **Estado**: `[x]` completado (2026-12-04) — 14/14 tareas, `openspec validate --strict` ✓; archivado en `openspec/changes/archive/2026-12-04-c-01-foundation-setup/`; specs sincronizadas en `openspec/specs/health-check/` y `openspec/specs/deployment/`
- **Scope**: Scaffolding completo del monorepo según el stack obligatorio (DD-01)
  - `backend/`: proyecto Spring Boot 3 + Java 17 con Gradle wrapper incluido; estructura de paquetes `api/ application/ domain/ infrastructure/`; endpoint `GET /api/health` → 200
  - `frontend/`: Vite + TypeScript vanilla (sin frameworks JS); `index.html`, `src/{views,components,services,api-client,shared}`; `npm run build` compila a estáticos
  - `docker/docker-compose.yml`: **solo PostgreSQL 16** — el backend corre en local con `gradlew bootRun` (decisión del usuario 2026-12-04, reemplaza el alcance «PG + backend»); frontend estático servido por Spring Boot (supuesto SU-05, vía tarea Gradle `processResources`)
  - `.env.example` raíz con `DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_PORT`, `AUTH_SECRET`, `FRONTEND_BASE_URL`, `SMTP_HOST/PORT/USER/PASSWORD`, `MAIL_FROM`, `BACKUP_DIR` — secrets sin defaults hardcodeados
  - Flyway inicializado en `backend/src/main/resources/db/migration/` (sin migraciones todavía)
  - Tests: `./gradlew build` y `npm run build` pasan; `GET /api/health` responde 200 con compose levantado
- **Dependencias**: ninguna
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/02_descripcion_general.md` §Stack tecnológico
  - `knowledge-base/08_arquitectura_propuesta.md` §Estructura de directorios
  - `knowledge-base/08_arquitectura_propuesta.md` §Despliegue (local / Docker)
  - `knowledge-base/09_decisiones_y_supuestos.md` DD-01, SU-04, SU-05

---

### [C-02] `core-models-1a`
- **Estado**: `[x]` completado (2026-12-04) — 11/11 tareas, `openspec validate --strict` ✓; 39 tests en verde (36 nuevos de integridad/seed contra PostgreSQL 16 real) con `gradlew build` + Spotless ✓; migración limpia desde cero verificada (`flyway_schema_history` V001+V002 `success=t`, `GET /api/health` 200) y seed re-ejecutable sin duplicar (V002 re-ejecutado en test, conteos idénticos). **Supuesto confirmado por el operador (2026-12-04)**: la tabla `parametro` (design.md decisión 3) está aprobada; su DDL vive en `V001` y sus datos en `V002` (separación DDL/datos de la decisión 1). Pendiente de revisión del operador para archivar.
- **Scope**: Modelo de datos completo de la Fase 1a + migración + seed
  - **PQ-08 RESUELTA (2026-12-04): single-tenant puro — sin `tenant_id` en el esquema** (Opción A, registrada en `10_preguntas_abiertas.md` y `09_decisiones_y_supuestos.md` §DD-09). La migración escribe las tablas sin campo de tenant; si aparece un uso multi-sede real, reevaluar (costo de migración tardía aceptado).
  - Migración 001: tablas `usuario`, `paciente`, `profesional`, `horario_profesional`, `bloqueo_agenda`, `prestacion`, `turno`, `recordatorio`, `auditoria_log`, `ficha_clinica`, `odontograma_estado`, `evolucion`
  - Constraints: UQ `usuario.email`; UQ `turno.clave_externa` (idempotencia RN-13); UQ `turno.token_autogestion`; índice único anti-solapamiento `(profesional_id, fecha_hora_inicio)`; enum estados de turno; FKs según ERD de `04_modelo_de_datos.md`
  - `auditoria_log`: índices `(recurso, recurso_id)`, `(fecha)`, `(usuario_id, fecha)` (los privilegios append-only se revocan en C-04)
  - Seed idempotente: usuario ADMIN provisorio (cambio obligatorio en primer login), enum roles ADMIN/ASISTENTE, 6 prestaciones base con duraciones, horarios por defecto (L-V 09:00-18:00, S 09:00-13:00), parámetros de agenda (anticipación, ventana de cancelación, gracia, cierre de caja, recordatorio 24h/3h), texto de consentimiento Ley 25.326 versionado
  - Tests: restricciones UNIQUE aplican; seed re-ejecutable sin duplicar; máquina de estados del turno representada en CHECK/enum
- **Dependencias**: `C-01`
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §Entidades, §ERD
  - `knowledge-base/04_modelo_de_datos.md` §Multi-tenant (PQ-08)
  - `knowledge-base/04_modelo_de_datos.md` §Seed data inicial
  - `knowledge-base/10_preguntas_abiertas.md` §PQ-08
  - `knowledge-base/09_decisiones_y_supuestos.md` §Decisiones pendientes

---

### [C-03] `auth-rbac`
- **Estado**: `[x]` completado (2026-12-05) — 14/14 tareas, `openspec validate --strict --changes c-03-auth-rbac` ✓; 86 tests en verde (47 nuevos de login/sesión/barrera 428/RBAC/auditoría contra PostgreSQL 16 real) con `gradlew test` + Spotless ✓; E2E flujo 1 (login → me → recurso protegido → logout → 401) en verde; sin regresiones de C-01/C-02. *Nota de implementación*: la sesión server-side es cookie `httpOnly` (D1, en lugar del `Bearer` del diagrama de la KB) y la barrera 428 es un `OncePerRequestFilter` que escribe el mismo ProblemDetail que `ApiExceptionHandler` (D6/D7).
- **Scope**: Autenticación del personal + matriz RBAC (US-013, backend)
  - `POST /api/auth/login` — hash BCrypt (SU-08), sesión expirable (elegir JWT vs. sesión server-side al implementar, SU-06, criterio: simplicidad para un solo dev), rate limiting 5/60s por IP+email, respuesta genérica sin revelar si el email existe (RN-33)
  - `POST /api/auth/logout` · `GET /api/auth/me` — 401 en token expirado → frontend redirige a login
  - `infrastructure/security`: filtro de autorización rol→permisos contra la matriz de `03_actores_y_roles.md` con **denegación por defecto** (RN-30); 403 en recurso no autorizado + auditoría del intento si es sensible
  - `GET /api/turnos`... no: registro de `LOGIN`/`LOGIN_FALLIDO` en `auditoria_log` por INSERT directo (la tabla viene de C-02; el servicio compartido y los privilegios append-only llegan en C-04)
  - Tests: login correcto/contraseña inválida/usuario inactivo; rate limit dispara 429; denegación por defecto devuelve 403 para recurso fuera de matriz; token expirado → 401
- **Dependencias**: `C-02`
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/03_actores_y_roles.md` §RBAC — Matriz de permisos
  - `knowledge-base/05_reglas_de_negocio.md` §Seguridad RN-30, RN-33
  - `knowledge-base/07_flujos_principales.md` §Flujo 1: Autenticación
  - `knowledge-base/08_arquitectura_propuesta.md` §Seguridad
  - `knowledge-base/09_decisiones_y_supuestos.md` SU-06, SU-08

---

### [C-04] `audit-log-append-only`
- **Estado**: `[x]` completado (2026-12-06) — 9/9 tareas, `openspec validate --strict --changes c-04-audit-log-append-only` ✓; **98 tests en verde** (25 clases, 0 failures, 0 skipped) con `gradlew test` + `spotlessApply`/`spotlessCheck` ✓; archivado en `openspec/changes/archive/2026-12-06-c-04-audit-log-append-only/`; specs sincronizadas en `openspec/specs/audit-log/` (creada) y `openspec/specs/auth-rbac/` (actualizada). Migración V003 aplicada: UPDATE/DELETE sobre `auditoria_log` rechazados con SQLState `42501`, INSERT/SELECT operativos; `AuditService` con actores USUARIO/PACIENTE_TOKEN/SISTEMA + helpers `auditarTransicionTurno`/`auditarFicha`; `AuditoriaAuthRepository` de C-03 delegando en el servicio. *Nota de entorno*: los secrets llegan solo por env (sin defaults) y el daemon Gradle nuevo arrancó sin `DB_URL` — se levantó `docker compose --env-file .env` y se cargó el `.env` en la sesión antes del run.
- **Scope**: Mecanismo de auditoría append-only — mínimo obligatorio exento de deuda técnica (DD-07)
  - Revocar UPDATE y DELETE sobre `auditoria_log` a nivel de PostgreSQL: el rol de la aplicación recibe solo INSERT (RN-31)
  - `AuditService` compartido en `infrastructure/persistence`: `register(actor_tipo, accion, recurso, recurso_id, detalle)` con actor `USUARIO | PACIENTE_TOKEN | SISTEMA`; refactor de C-03 para usarlo
  - Helper de auditoría de transiciones (`TURNO_ESTADO`) y accesos (`FICHA_LEE`, `FICHA_EDITA`) listo para consumir desde C-10/C-15
  - Tests: UPDATE y DELETE fallan desde la sesión de la aplicación; INSERT funciona; registro con `usuario_id` nulo para sistema/paciente público
- **Dependencias**: `C-02, C-03`
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/05_reglas_de_negocio.md` §Seguridad RN-31
  - `knowledge-base/04_modelo_de_datos.md` §AuditoriaLog
  - `knowledge-base/08_arquitectura_propuesta.md` §Idempotencia y auditoría append-only
  - `knowledge-base/09_decisiones_y_supuestos.md` DD-06, DD-07

---

## FASE 1 — Base de dominio y shell (GATE 4)

> Tras GATE 4 se desbloquean en paralelo: pacientes (A), configuración de agenda (B) y usuarios/UI shell (C).

### [C-05] `pacientes-api`
- **Estado**: `[x]` completo y archivado (2026-12-08) en `openspec/changes/archive/2026-12-08-c-05-pacientes-api/`. Evidencia: migración `V004__pacientes.sql`; cifrado AES-256-GCM (`CifradorDatos`) + índice ciego HMAC del DNI; suite completa 299/299 en verde y spotlessCheck OK; verificado con claves reales (DNI/teléfono persistidos como `v1:…`, alta idempotente); `.env.example` con ambas variables sin valor y claves respaldadas por la responsable.
- **Scope**: API de pacientes (dominio Pacientes, datos sensibles)
  - `GET /api/pacientes?buscar=` — búsqueda por apellido/DNI/nombre (índices `dni`, `apellido`), paginada
  - `POST /api/pacientes` · `GET /api/pacientes/{id}` · `PUT /api/pacientes/{id}` — nombre, apellido, DNI, teléfono, email, fecha_nacimiento, obra_social, nro_afiliado
  - `consentimiento_datos` (boolean + fecha) capturable en alta/edición (RN-23, Ley 25.326)
  - Validación: al menos un dato de contacto obligatorio (SU-26); DNI único por consultorio; alta/edición auditadas (`PACIENTE_ALTA/EDITA`)
  - Baja siempre lógica (nunca borrado físico; Ley 25.326 + retención Ley 26.529), solo ADMIN; reactivación solo ADMIN (`POST /api/pacientes/{id}/reactivar`, auditada)
  - Alta idempotente con `clave_externa` (RN-13/DD-07): reintento con la misma clave devuelve el paciente existente (200), sin duplicar
  - Tests: búsqueda, validación de contacto y DNI duplicado, consentimiento persistido, auditoría de alta
- **Dependencias**: `C-02, C-03, C-04`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §Paciente
  - `knowledge-base/05_reglas_de_negocio.md` §Clínica RN-23
  - `knowledge-base/03_actores_y_roles.md` §RBAC (matriz)
  - `knowledge-base/09_decisiones_y_supuestos.md` SU-26

---

### [C-06] `agenda-config`
- **Estado**: `[x]` completado (2026-12-08) — 15/15 tareas, 46 tests de C-06 verdes, suite backend 299/299 + `spotlessCheck` ✓; archivado 2026-12-08 (`openspec/changes/archive/2026-12-08-c-06-agenda-config/`).
- **Scope**: Configuración del consultorio que alimenta la agenda
  - `GET/POST/PUT /api/prestaciones` — nombre, `duracion_min`, precio, `requiere_presupuesto`, `activa` (RN-02: la duración del turno se deriva de aquí); solo ADMIN
  - `GET/POST/PUT /api/horarios` — `HorarioProfesional` por profesional con vigencia; validación de solapamiento de horarios del mismo profesional (rechazo 409)
  - `GET/PUT /api/parametros` — anticipación mínima, ventana de cancelación, tolerancia de gracia, cierre de caja, recordatorio 24h/3h (PQ-07: configurable > hardcodeado, RN-05/RN-14)
  - Tests: solapamiento de horarios rechazado; parámetros persistidos y devueltos; 403 para ASISTENTE en escritura
- **Dependencias**: `C-02, C-03, C-04`
- **Governance**: MEDIO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §Prestacion, §HorarioProfesional
  - `knowledge-base/05_reglas_de_negocio.md` §Agenda RN-02, RN-05, RN-06
  - `knowledge-base/05_reglas_de_negocio.md` §Excepciones globales (configurable > hardcodeado)
  - `knowledge-base/10_preguntas_abiertas.md` §PQ-07

---

### [C-07] `frontend-shell`
- **Estado**: `[x]` completado (2026-12-08) — **21/21** tareas de `openspec/changes/c-07-frontend-shell/tasks.md`; `tsc`/`lint`/`format:check` ✓. E2E en navegador con la usuaria: login ADMIN ✅ y ASISTENTE ✅, navegación por rol ✅, logout → `/login` ✅, guard 401 ✅, 403 RBAC sin redirigir ✅; fix CSRF (6.2) verificado en vivo (103/103 tests backend). **Defecto #2 (aviso 428) corregido** en `views/login.ts` + `services/sesion.ts` y verificado en navegador contra backend simulado con la barrera D6 (login 200 → `me` 428 → aviso sin navegar). 428 verificado también contra el backend REAL (2026-12-08). Archivado 2026-12-08 (`openspec/changes/archive/2026-12-08-c-07-frontend-shell/`).
- **Scope**: Shell de la app autenticada + cliente API (base de todas las UI)
  - `src/api-client/`: wrapper de fetch con `FRONTEND_BASE_URL`, envío de token, redirección a `/login` en 401, manejo de errores HTTP, reintentos idempotentes (genera y reutiliza `clave_externa` por operación de escritura)
  - `index.html` + `views/login` — formulario email/contraseña contra `POST /api/auth/login`; guarda sesión y navega según rol
  - Layout por rol (ADMIN/ASISTENTE) con navegación y logout; denegación visual de secciones fuera de matriz
  - `shared/`: estilos base responsive mobile-first, tipos TS compartidos (roles, enums de estado de turno, tipos de movimiento)
  - Verificación: build pasa; login/logout funcionan; 401 redirige; sin frameworks JS instalados
- **Dependencias**: `C-03`
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/08_arquitectura_propuesta.md` §Estructura de directorios (frontend)
  - `knowledge-base/07_flujos_principales.md` §Flujo 1
  - `knowledge-base/02_descripcion_general.md` §Arquitectura general
  - `knowledge-base/03_actores_y_roles.md` §RBAC (matriz para navegación por rol)

---

### [C-08] `pacientes-ui`
- **Estado**: `[x]` completo y archivado 2026-12-08 (`openspec/changes/archive/2026-12-08-c-08-pacientes-ui/`) — vista `#/pacientes` (listado/búsqueda con mín. 2 caracteres + debounce 300 ms, alta idempotente, detalle con consentimiento, edición, baja/reactivación solo ADMIN); servicio compartido `services/pacientes.ts` reutilizado por la agenda. `components/paciente-selector` cubierto por el selector + alta rápida de C-11 (design D3). Evidencia: `tsc`/ESLint/Prettier en verde y recorrido manual contra el backend real como ASISTENTE.
- **Scope**: Vista de gestión de pacientes (US de alta/búsqueda previas a agenda y clínica)
  - `views/pacientes`: lista con búsqueda (apellido/DNI), alta, edición, vista detalle con consentimiento visible (RN-23)
  - `components/paciente-selector`: buscador reutilizable + **alta rápida de paciente** (lo consume C-11 al crear un turno — US-002)
  - Formulario marca `consentimiento_datos` con fecha; sin edición de datos clínicos (eso es C-17)
  - Verificación: CRUD completo contra la API de C-05; responsivo mobile-first; errores de validación visibles
- **Dependencias**: `C-05, C-07`
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §Fase 1a US-002 (alta rápida)
  - `knowledge-base/03_actores_y_roles.md` §RBAC (matriz)
  - `knowledge-base/08_arquitectura_propuesta.md` §Estructura de directorios (frontend)

---

### [C-09] `usuarios-admin`
- **Estado**: `[ ]` pendiente
- **Scope**: Alta/baja de usuarios del personal (US-013, parte administrativa)
  - `GET /api/usuarios` · `POST /api/usuarios` · `PATCH /api/usuarios/{id}` — nombre, email, rol (ADMIN|ASISTENTE), `activo`; **solo ADMIN** (403 para ASISTENTE)
  - Baja lógica (`activo=false`), nunca borrado físico si tiene turnos o auditoría asociada (RN-31 coherencia)
  - `views/usuarios`: lista + alta + cambio de rol/baja, accesible solo desde navegación ADMIN
  - Auditoría de alta/baja/cambio de rol (`USUARIO_ALTA/BAJA/ROL`)
  - Tests: 403 para ASISTENTE; no se puede dar de baja al último ADMIN activo; auditoría registrada
- **Dependencias**: `C-03, C-07`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §US-013
  - `knowledge-base/03_actores_y_roles.md` §RBAC (matriz: Usuario solo ADMIN)
  - `knowledge-base/04_modelo_de_datos.md` §Usuario (bajas lógicas)
  - `knowledge-base/05_reglas_de_negocio.md` §Seguridad RN-30

---

## FASE 2 — Agenda, recordatorios y reserva pública (GATE 5-8)

> Corazón de la Fase 1a. C-10 es el change de convergencia del dominio; a partir de él se abre el fork de recordatorios (backend) vs. vistas de agenda (frontend).

### [C-10] `agenda-turnos-api`
- **Estado**: `[x]` completo y archivado 2026-12-08 (`openspec/changes/archive/2026-12-08-c-10-agenda-turnos-api/`; suite completa 360/360 en verde + spotlessCheck OK) — migración `V005__agenda_turnos.sql`; `GET/POST /api/turnos`, `PATCH /api/turnos/{id}/estado`, `POST /api/turnos/{id}/reprogramar`, `GET /api/turnos/disponibilidad|prestaciones|profesionales`, `POST/GET /api/bloqueos` (solo ADMIN); sobreturno ADMIN; tests de esquema, RBAC, creación/concurrencia, bloqueos, estados, reprogramación, consulta y disponibilidad
- **Scope**: API completa de turnos — US-001..US-005 (backend)
  - `GET /api/turnos?fecha=&profesional=&vista=` — consulta para vista diaria/semanal (US-001)
  - `POST /api/turnos` — crea turno desde administración (US-002): duración derivada de la prestación (RN-02), validación **atómica** de solapamiento por profesional/sillón (RN-01, 409 con turno en conflicto), `clave_externa` idempotente (RN-13: reintentado devuelve el existente con indicador de duplicado), origen ADMIN
  - Sobreturno: flag que solo ADMIN puede activar (RN-04, 403 para ASISTENTE), marcado y auditado (US-005)
  - `POST /api/bloqueos` · `GET /api/bloqueos` — solo ADMIN; impide reservas nuevas sin alterar turnos existentes (RN-03, US-003)
  - `PATCH /api/turnos/{id}/estado` — máquina de estados (RN-08: RESERVADO|CONFIRMADO|ATENDIDO|AUSENTE|CANCELADO), cada transición auditada (`TURNO_ESTADO`, RN-31); reprogramación = cancelación + turno nuevo con trazabilidad al original (RN-11, US-004)
  - `GET /api/turnos/disponibilidad?fecha=&profesional=` — horarios − bloques − turnos ocupados, zona horaria `America/Argentina/Buenos_Aires` (RN-06)
  - Tests obligatorios (unit + integración contra PostgreSQL real en Docker): solapamiento (RN-01), idempotencia (RN-13), máquina de estados (RN-08), 403 de sobreturno a ASISTENTE
- **Dependencias**: `C-05, C-06`
- **Governance**: MEDIO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §Turno (máquina de estados)
  - `knowledge-base/05_reglas_de_negocio.md` §Agenda RN-01…RN-07
  - `knowledge-base/05_reglas_de_negocio.md` §Turnos RN-08…RN-13
  - `knowledge-base/07_flujos_principales.md` §Flujo 3
  - `knowledge-base/06_funcionalidades.md` §US-001…US-005

---

### [C-11] `agenda-ui`
- **Estado**: `[x]` completo y archivado (2026-12-08, `openspec/changes/archive/2026-12-08-c-11-agenda-ui/`; flujos ADMIN verificados por la responsable) — implementado contra la API real de C-10: vista diaria/semanal, alta con alta rápida de paciente, gestionar turno (confirmar/asistió/ausente/cancelar), reprogramar, bloqueos, sobreturno (ADMIN). `tsc`/ESLint/Prettier/`openspec validate` en verde y recorrido como ASISTENTE ✓. **Pendiente**: clic con ADMIN de bloqueo y sobreturno; luego archivar.
- **Scope**: Vistas de agenda autenticada (US-001…US-005, frontend)
  - `views/agenda`: vista diaria y semanal con turnos posicionados por hora, filtro por profesional, colores por estado de turno (US-001), responsivo mobile-first
  - Formulario de creación de turno con `paciente-selector` de C-08 (alta rápida), prestación con duración derivada, rechazo 409 de solapamiento visible con el turno en conflicto, idempotente ante doble envío (US-002)
  - Formulario de bloqueo de franja con motivo (US-003); acciones de transición de estado y reprogramación con aviso de trazabilidad (US-004); botón de sobreturno visible solo para ADMIN (US-005)
  - Verificación: los 5 US operativos contra la API de C-10; doble click no duplica turnos
- **Dependencias**: `C-07, C-10`
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §US-001…US-005
  - `knowledge-base/07_flujos_principales.md` §Flujo 3
  - `knowledge-base/08_arquitectura_propuesta.md` §Estructura de directorios (frontend)

---

### [C-12] `recordatorios-email`
- **Estado**: `[ ]` pendiente
- **Scope**: Canal de recordatorios por email — canal de la Fase 1a (DD-04 / PQ-01 resuelta)
  - Adaptador SMTP en `infrastructure/integrations/email` detrás de interfaz `NotificationChannel` (preparado para WhatsApp futuro sin tocar dominio, patrón de `08_arquitectura_propuesta.md`); usa `SMTP_*`, `MAIL_FROM`, `FRONTEND_BASE_URL`
  - Plantillas: confirmación de reserva, recordatorio T-24h (T-3h opcional, SU-12), aviso de cancelación/cambio — todas con link tokenizado `/turno/{token}` (RN-18)
  - Job `@Scheduled` que procesa `Recordatorio` PENDIENTE → ENVIADO → ENTREGADO/FALLIDO (RN-15); un fallo **no bloquea el turno**, queda `FALLIDO` visible (SU-17)
  - Opt-out (RN-16, US-009): endpoint de baja desde el email que marca `OPT_OUT` y detiene envíos, con registro persistido
  - `GET /api/recordatorios?turno_id=` — estado de cada envío visible en panel (US-007)
  - Tests: cola procesa PENDIENTE y no reenvía ENVIADO; fallo marca FALLIDO sin romper el turno; opt-out detiene la cola; plantilla incluye el token correcto
- **Dependencias**: `C-10`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/11_integraciones_externas.md` §1 Email
  - `knowledge-base/05_reglas_de_negocio.md` §Automatización RN-14…RN-17
  - `knowledge-base/07_flujos_principales.md` §Flujo 2 (pasos 4-5)
  - `knowledge-base/09_decisiones_y_supuestos.md` DD-04, SU-16, SU-17
  - `knowledge-base/06_funcionalidades.md` §US-007, §US-009

---

### [C-13] `reserva-publica-api`
- **Estado**: `[ ]` pendiente
- **Scope**: Reserva pública 24/7 + autogestión del paciente (US-006, US-008 — backend)
  - `GET /api/reservas/disponibilidad` — público; respeta horarios, bloqueos y anticipación mínima (RN-05, RN-06)
  - `POST /api/reservas` — datos mínimos de contacto (SU-26), `clave_externa` idempotente (RN-13), crea `Turno` RESERVADO con origen PUBLICO + `token_autogestion` ≥128 bits con expiración (RN-32), agenda `Recordatorio` PENDIENTE (RN-14) y envía email de confirmación con link (C-12); auditoría con actor `PACIENTE_TOKEN`/`SISTEMA`
  - `GET /turno/{token}` · `POST /turno/{token}/confirmar|cancelar|reprogramar` — autogestión sin login (RN-18): anticipación mínima y límite de reprogramaciones (RN-05, RN-11), reprogramación con trazabilidad al turno original, cambios auditados; token inválido/expirado → 404/410
  - Protección anti-abuso (RN-34, SU-10): rate limiting por IP en los endpoints públicos, validación de datos; sin captcha en v1 (opcional)
  - Tests: idempotencia de reserva; condición de carrera de solapamiento → 409; token inválido/expirado; rate limit; límite de reprogramaciones; asistente no puede reservar por la ruta pública con datos de admin
- **Dependencias**: `C-05, C-10, C-12`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/03_actores_y_roles.md` §Rutas públicas (sin autenticación)
  - `knowledge-base/07_flujos_principales.md` §Flujo 2
  - `knowledge-base/05_reglas_de_negocio.md` §Turnos RN-13, RN-18
  - `knowledge-base/05_reglas_de_negocio.md` §Seguridad RN-32, RN-34
  - `knowledge-base/06_funcionalidades.md` §US-006, §US-008

---

### [C-14] `reserva-publica-ui`
- **Estado**: `[ ]` pendiente
- **Scope**: Frontend público de reserva y autogestión (US-006, US-008 — frontend)
  - `GET /reserva`: flujo en pasos prestación → disponibilidad → datos de contacto → confirmación (US-006), mobile-first, sin login; cupo ocupado (409) muestra disponibilidad refrescada
  - `GET /turno/{token}`: vista de autogestión con turno, estado y acciones confirmar / cancelar / reprogramar (US-008); avisos de token inválido o expirado con instrucción para contactar al consultorio
  - Estados de confirmación visibles tras la acción; errores de anticipación mínima y límite de reprogramaciones explicados en lenguaje claro
  - Verificación: reserva completa desde celular; las acciones de autogestión reflejan el cambio vía API
- **Dependencias**: `C-07, C-13`
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §US-006, §US-008
  - `knowledge-base/07_flujos_principales.md` §Flujo 2
  - `knowledge-base/03_actores_y_roles.md` §Rutas públicas

---

## FASE 3 — Clínica básica (GATE 5-7)

> Rama paralela a la agenda: arranca en GATE 5 (C-15 solo requiere C-04 + C-05). Datos sensibles de salud → governance CRITICO/ALTO.

### [C-15] `ficha-clinica-api`
- **Estado**: `[ ]` pendiente
- **Scope**: Ficha clínica, evoluciones y adjuntos (US-010, US-012 — backend)
  - `GET/PUT /api/fichas/{paciente_id}` — anamnesis como JSONB flexible (SU-18): antecedentes, alergias, medicación, observaciones; `consentimiento_firmado` (boolean + fecha, RN-23)
  - `GET/POST /api/fichas/{paciente_id}/evoluciones` — fecha, profesional/autor, detalle; alta y listado (US-012)
  - `POST /api/fichas/{paciente_id}/adjuntos` · `GET .../adjuntos/{id}` — fotos/PDF ligados a la evolución; validación de tipo MIME y tamaño; guardado como archivo con referencia en BD
  - Cifrado en reposo de anamnesis y adjuntos (RN-29, SU-07): implementar el enfoque elegido (pgcrypto o cifrado a nivel de tabla) y documentarlo en el código
  - **Todo acceso y modificación genera `AuditoriaLog`** (`FICHA_LEE`, `FICHA_EDITA`, RN-19); solo ADMIN/ASISTENTE según matriz; sin ruta para paciente (RN-21)
  - Tests: auditoría en cada lectura/escritura; 403 sin rol; 404 para paciente inexistente; adjuntos rechazan tipo/tamaño inválidos; datos clínicos no aparecen en respuestas a roles sin permiso
- **Dependencias**: `C-04, C-05`
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §FichaClinica, §Evolucion
  - `knowledge-base/05_reglas_de_negocio.md` §Clínica RN-19, RN-21, RN-23
  - `knowledge-base/03_actores_y_roles.md` §RBAC (matriz: FichaClínica)
  - `knowledge-base/08_arquitectura_propuesta.md` §Seguridad (cifrado)
  - `knowledge-base/06_funcionalidades.md` §US-010, §US-012

---

### [C-16] `odontograma-fdi`
- **Estado**: `[ ]` pendiente
- **Scope**: Odontograma FDI básico versionado (US-011)
  - `GET /api/fichas/{paciente_id}/odontograma` — última versión; `PUT /api/fichas/{paciente_id}/odontograma` — guarda **versión nueva** incremental con `registrado_por` y `registrado_en` (RN-22: no se pisa el historial)
  - `estado_dientes` JSONB: dientes FDI permanente (11-48) y temporal (51-85) → estado/superficie por diente
  - Edición definitiva de estados **solo Odontólogo/ADMIN** (RN-20): el servidor rechaza el cierre de estado con rol ASISTENTE (403) — el frontend solo oculta el control
  - Guardado auditado (`FICHA_EDITA`, RN-19)
  - Tests: versionado incremental conserva versiones previas; 403 a ASISTENTE en cierre definitivo; estructura FDI válida (permanent + temporal); auditoría del guardado
- **Dependencias**: `C-15`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §OdontogramaEstado
  - `knowledge-base/05_reglas_de_negocio.md` §Clínica RN-20, RN-22
  - `knowledge-base/06_funcionalidades.md` §US-011
  - `knowledge-base/09_decisiones_y_supuestos.md` SU-19

---

### [C-17] `clinica-ui`
- **Estado**: `[ ]` pendiente
- **Scope**: Vistas de ficha clínica (US-010, US-011, US-012 — frontend)
  - `views/ficha`: pestañas anamnesis (formulario estructurado + estado del consentimiento), evoluciones (alta con detalle + lista con autor/fecha), adjuntos (subida, preview de imagen/PDF)
  - `views/odontograma`: grilla FDI permanente y temporal, estados por diente/superficie, badge de versión/autor/fecha; guardado como versión nueva
  - Control de cierre definitivo de estados oculto para ASISTENTE (RN-20 — la validación de autoridad vive en el servidor)
  - Verificación: US-010/011/012 operativos; responsivo; sin datos clínicos en red sin sesión
- **Dependencias**: `C-07, C-15, C-16`
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §US-010, §US-011, §US-012
  - `knowledge-base/03_actores_y_roles.md` §RBAC (matriz: FichaClínica)
  - `knowledge-base/08_arquitectura_propuesta.md` §Estructura de directorios (frontend)

---

## FASE 4 — Auditoría visible y portabilidad (cierre de la 1a)

> C-18 y C-19 cierran la Fase 1a en paralelo con C-14. Son exigidos por Ley 25.326 (DD-06).

### [C-18] `auditoria-consulta`
- **Estado**: `[ ]` pendiente
- **Scope**: Log de actividad visible + cobertura de auditoría (US-014)
  - `GET /api/auditoria?usuario=&recurso=&recurso_id=&fecha_desde=&fecha_hasta=&page=` — **solo ADMIN, solo lectura** (RN-31); paginación sobre los índices de `auditoria_log`
  - `views/auditoria`: panel filtrable por usuario, recurso y fecha; muestra acciones LOGIN, FICHA_LEE/FICHA_EDITA, TURNO_ESTADO, CAJA_ALTA, EXPORTACION con actor, fecha y resumen antes/después
  - Verificación de cobertura: recorrer accesos a fichas y transiciones de turno y ajustar el wiring donde falte registro (RN-19, RN-31)
  - Tests: 403 para ASISTENTE y para rutas sin sesión; filtros devuelven lo esperado; no existe endpoint de escritura sobre el log
- **Dependencias**: `C-04, C-07`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/05_reglas_de_negocio.md` §Seguridad RN-31
  - `knowledge-base/07_flujos_principales.md` §Flujo 5
  - `knowledge-base/06_funcionalidades.md` §US-014
  - `knowledge-base/04_modelo_de_datos.md` §AuditoriaLog

---

### [C-19] `backup-exportacion`
- **Estado**: `[ ]` pendiente
- **Scope**: Respaldo automático + exportación íntegra + derechos del titular (US-015)
  - Job de respaldo periódico de PostgreSQL (RN-35: supuesto diario, retención 30 días, `BACKUP_DIR`), script/contenedor verificable con restauración de prueba; alerta al admin por email ante fallo (supuesto)
  - `POST /api/exportacion` — exporta CSV/JSON + adjuntos; **registry de entidades exportables** que hoy incluye pacientes, turnos, fichas, odontograma y evoluciones (caja/presupuestos se suman desde C-20 sin reescribir)
  - Toda exportación genera `AuditoriaLog` (`EXPORTACION`, RN-36); descarga solo por canal autenticado, 403 sin ADMIN
  - Derechos del titular (RN-37): flujo admin para registrar solicitud de acceso/rectificación/eliminación con su registro en auditoría (mecanismo manual en MVP)
  - Tests: respaldo genera archivo; export incluye todas las tablas del registry; `EXPORTACION` auditado; 403 sin ADMIN
- **Dependencias**: `C-15`
- **Governance**: ALTO
- **Leer antes**:
  - `knowledge-base/05_reglas_de_negocio.md` §Datos RN-35, RN-36, RN-37
  - `knowledge-base/07_flujos_principales.md` §Flujo 5
  - `knowledge-base/06_funcionalidades.md` §US-015
  - `knowledge-base/08_arquitectura_propuesta.md` §Despliegue (respaldo)

---

## FASE 5 — Caja, cobros y presupuestos (Fase 1b, GATE 9-12)

> Gate de fase: **no arrancar hasta que la Fase 1a esté cerrada** (DD-03). ARCA queda fuera del MVP (DD-05); WhatsApp fuera de 1a (DD-04).

### [C-20] `caja-presupuestos-modelos`
- **Estado**: `[ ]` pendiente
- **Scope**: Modelo de datos de la Fase 1b + seeds
  - Migración 002: tablas `movimiento_caja`, `presupuesto`, `presupuesto_linea`, `plan_pago`; índices `(fecha)` y `(paciente_id, fecha)` para cierre y cuenta corriente
  - Constraints: **UQ `movimiento_caja.clave_externa`** (idempotencia de cobros RN-25 — no negociable), UQ `presupuesto.numero`, FKs paciente/turno/presupuesto/usuario según ERD
  - Cobertura de obras sociales: completar campos de cobertura en `paciente` (obra_social, nro_afiliado ya previstos) + seed del catálogo de obras sociales (SU-24, carga manual)
  - Extender el registry de exportación de C-19 con `movimiento_caja` y `presupuesto`
  - Tests: UQ clave_externa aplicada; seed de catálogo idempotente; FKs correctas
- **Dependencias**: `C-02` *(gate de fase: tras cerrar la Fase 1a)*
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §MovimientoCaja, §Presupuesto
  - `knowledge-base/05_reglas_de_negocio.md` §Caja RN-24…RN-28
  - `knowledge-base/04_modelo_de_datos.md` §Seed data inicial
  - `knowledge-base/09_decisiones_y_supuestos.md` SU-21…SU-24

---

### [C-21] `caja-movimientos-api`
- **Estado**: `[ ]` pendiente
- **Scope**: Caja con idempotencia — US-016, US-017 (backend)
  - `POST /api/caja/movimientos` — tipo `SENA|COBRO|REEMBOLSO|AJUSTE`, método `EFECTIVO|TRANSFERENCIA|TARJETA|MERCADO_PAGO`, `clave_externa` **obligatoria** (RN-25: reintento devuelve el existente con indicador de duplicado), vinculación opcional a turno y/o presupuesto, **solo ADMIN** (RN-24: 403 para ASISTENTE), auditoría `CAJA_ALTA`
  - `GET /api/caja/movimientos?fecha=` · `GET /api/caja/cuenta-corriente?paciente_id=` — saldo **derivado** de movimientos, nunca editable a mano (RN-27)
  - `POST /api/caja/cierre?fecha=` — solo ADMIN, congela el resumen del día con auditoría (RN-26); movimientos posteriores al cierre quedan registrados con auditoría (SU-23: sin anulación, solo ajustes)
  - Tests obligatorios (contra PostgreSQL real): idempotencia RN-25 (doble envío no duplica), 403 de ASISTENTE (RN-24), saldo derivado, cierre único por fecha
- **Dependencias**: `C-03, C-04, C-20`
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/05_reglas_de_negocio.md` §Caja RN-24…RN-27
  - `knowledge-base/07_flujos_principales.md` §Flujo 4
  - `knowledge-base/04_modelo_de_datos.md` §MovimientoCaja
  - `knowledge-base/06_funcionalidades.md` §US-016, §US-017
  - `knowledge-base/03_actores_y_roles.md` §RBAC (MovimientoCaja: solo ADMIN)

---

### [C-22] `caja-ui`
- **Estado**: `[ ]` pendiente
- **Scope**: Vistas de caja y cuenta corriente (US-016, US-017 — frontend)
  - `views/caja`: registro de movimiento (tipo, método, monto, paciente/turno/presupuesto, detalle) con **`clave_externa` generada en el cliente por operación** para que doble click no duplique; lista del día; botón de cierre con resumen
  - `views/cuenta-corriente`: saldo por paciente derivado de movimientos, con desglose
  - Navegación visible solo para ADMIN (RN-24)
  - Verificación: US-016/US-017 operativos; doble click no duplica movimientos; ASISTENTE no ve la sección
- **Dependencias**: `C-07, C-21`
- **Governance**: BAJO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §US-016, §US-017
  - `knowledge-base/03_actores_y_roles.md` §RBAC (caja solo ADMIN)
  - `knowledge-base/07_flujos_principales.md` §Flujo 4

---

### [C-23] `presupuestos`
- **Estado**: `[ ]` pendiente
- **Scope**: Presupuestos con plan de pago y avance financiero — US-019, US-020
  - `POST/GET/PUT /api/presupuestos` — líneas por prestación (cantidad, precio_unitario, subtotal), total, vigencia; estados `BORRADOR → ENVIADO → APROBADO|RECHAZADO|CANCELADO`; `numero` correlativo UQ; plan de pago en cuotas **manuales sin intereses** (SU-21); solo ADMIN crea, ASISTENTE consulta (matriz)
  - `GET /api/presupuestos/{id}/avance` — avance financiero derivado de los movimientos de caja vinculados (RN-27, US-020): pagado = suma de movimientos, saldo = total − pagado; sin desconciliación caja↔presupuesto
  - Envío al paciente por email (adaptador de C-12) con detalle de líneas y plan de pago
  - `views/presupuestos`: lista, detalle con líneas y plan de cuotas, barra de avance, transiciones de estado
  - Tests: transiciones de estado válidas; avance = suma exacta de movimientos; 403 a ASISTENTE en creación
- **Dependencias**: `C-20, C-21`
- **Governance**: MEDIO
- **Leer antes**:
  - `knowledge-base/04_modelo_de_datos.md` §Presupuesto
  - `knowledge-base/05_reglas_de_negocio.md` §Caja RN-25, RN-27
  - `knowledge-base/06_funcionalidades.md` §US-019, §US-020
  - `knowledge-base/09_decisiones_y_supuestos.md` SU-21

---

### [C-24] `obras-sociales`
- **Estado**: `[ ]` pendiente
- **Scope**: Cobertura por plan + liquidación básica — US-022 (condicionada por alcance)
  - Cobertura por plan en el paciente: alta/edición de plan, nro_afiliado y vigencia desde la ficha del paciente
  - `GET/POST/PUT /api/obras-sociales` — catálogo (seed SU-24, carga manual); escritura solo ADMIN
  - `GET /api/obras-sociales/{id}/liquidacion?desde=&hasta=` — liquidación básica exportable (CSV/JSON) por paciente/plan; toda exportación genera `AuditoriaLog` (`EXPORTACION`, RN-36)
  - `views/obras-sociales`: gestión del catálogo + vista de liquidación con descarga
  - Tests: exportación auditada; catálogo solo ADMIN; cobertura persistida en el paciente
- **Dependencias**: `C-05, C-21`
- **Governance**: MEDIO
- **Leer antes**:
  - `knowledge-base/06_funcionalidades.md` §US-022
  - `knowledge-base/11_integraciones_externas.md` §5 Obras sociales / prepagas
  - `knowledge-base/04_modelo_de_datos.md` §Paciente (cobertura)
  - `knowledge-base/05_reglas_de_negocio.md` §Datos RN-36

---

### [C-25] `senal-mercado-pago`
- **Estado**: `[ ]` **RETIRADO del roadmap (2026-12-06)** — PQ-11 resuelta = **caja manual/transferencia** (DD-10). Mercado Pago queda fuera del MVP: la seña se registra manualmente en C-21 y RN-28 (liberación automática) no aplica en el MVP. Reintegración como change futuro (dependería de C-13 + C-21). **No implementar.**
- **Scope original**: Seña con Mercado Pago que libera el turno — US-018 (diferenciador §C.2.2)
  - **Gate de decisión**: no iniciar sin que **PQ-11** ("¿Mercado Pago en Fase 1b o caja manual/transferencia?") esté resuelta y registrada en `10_preguntas_abiertas.md` y `09_decisiones_y_supuestos.md`
  - **Si PQ-11 = Mercado Pago en 1b**: `POST /api/caja/senas` crea preferencia de pago; webhook firmado `POST /api/webhooks/mercadopago` con **idempotencia por `clave_externa` derivada del id de pago** (RN-25); ventana de seña configurable (SU-22, 24 h) → sin pago se libera el turno a lista de espera (RN-28); UI de link de seña en la autogestión del paciente (C-14)
  - **Si PQ-11 = caja manual**: este change se retira del roadmap; la seña se registra manualmente en C-21 y la liberación automática queda como futuro
  - Tests: webhook repetido no duplica el movimiento; ventana vencida libera el turno; firma inválida → 401; turno liberado queda en lista de espera
- **Dependencias**: `C-13, C-21`
- **Governance**: CRITICO
- **Leer antes**:
  - `knowledge-base/11_integraciones_externas.md` §3 Mercado Pago
  - `knowledge-base/10_preguntas_abiertas.md` §PQ-11
  - `knowledge-base/05_reglas_de_negocio.md` §Caja RN-25, RN-28
  - `knowledge-base/06_funcionalidades.md` §US-016, §US-018
  - `knowledge-base/07_flujos_principales.md` §Flujo 4

---

## Resumen

| ID | Change | Fase | Governance | Depende de | Bloqueo / decisión |
|---|---|---|---|---|---|
| C-01 | foundation-setup | 0 | BAJO | ninguna | — |
| C-02 | core-models-1a | 0 | CRITICO | C-01 | — (PQ-08 resuelta 2026-12-04) |
| C-03 | auth-rbac | 0 | CRITICO | C-02 | — |
| C-04 | audit-log-append-only | 0 | CRITICO | C-02, C-03 | — |
| C-05 | pacientes-api | 1 | ALTO | C-02, C-03, C-04 | — |
| C-06 | agenda-config | 1 | MEDIO | C-02, C-03, C-04 | — |
| C-07 | frontend-shell | 1 | BAJO | C-03 | — |
| C-08 | pacientes-ui | 1 | BAJO | C-05, C-07 | — |
| C-09 | usuarios-admin | 1 | ALTO | C-03, C-07 | — |
| C-10 | agenda-turnos-api | 2 | MEDIO | C-05, C-06 | — |
| C-11 | agenda-ui | 2 | BAJO | C-07, C-10 | — |
| C-12 | recordatorios-email | 2 | ALTO | C-10 | proveedor SMTP sin elegir (SU-16) |
| C-13 | reserva-publica-api | 2 | ALTO | C-05, C-10, C-12 | — |
| C-14 | reserva-publica-ui | 2 | BAJO | C-07, C-13 | — |
| C-15 | ficha-clinica-api | 3 | CRITICO | C-04, C-05 | enfoque de cifrado a definir (SU-07) |
| C-16 | odontograma-fdi | 3 | ALTO | C-15 | — |
| C-17 | clinica-ui | 3 | BAJO | C-07, C-15, C-16 | — |
| C-18 | auditoria-consulta | 4 | ALTO | C-04, C-07 | — |
| C-19 | backup-exportacion | 4 | ALTO | C-15 | — |
| C-20 | caja-presupuestos-modelos | 5 (1b) | CRITICO | C-02 | gate de fase: 1a cerrada |
| C-21 | caja-movimientos-api | 5 (1b) | CRITICO | C-03, C-04, C-20 | — |
| C-22 | caja-ui | 5 (1b) | BAJO | C-07, C-21 | — |
| C-23 | presupuestos | 5 (1b) | MEDIO | C-20, C-21 | — |
| C-24 | obras-sociales | 5 (1b) | MEDIO | C-05, C-21 | — |
| C-25 | senal-mercado-pago | 5 (1b) | CRITICO | C-13, C-21 | **RETIRADO del roadmap (2026-12-06): PQ-11 = caja manual (DD-10)** |

**Primer item elegible**: `C-01` (`foundation-setup`).

**Fuera de este roadmap (futuro / fuera del MVP)**: US-021 facturación ARCA (DD-05, fuera del MVP), WhatsApp Business API (DD-04, fase posterior), **seña online con Mercado Pago / US-018 (DD-10, 2026-12-06 — C-25 retirado)**, **UI de configuración del consultorio (decisión 2026-12-06 — C-06 es API-only)**, motor anti-hueco completo, panel de métricas de ausentes, consentimientos firmados con respaldo legal, auditoría/portabilidad visibles para el paciente, migración asistida desde Excel, multi-sede. Ver `knowledge-base/06_funcionalidades.md` §Futuro.
