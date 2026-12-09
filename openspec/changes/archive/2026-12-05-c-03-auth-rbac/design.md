# Design

## Context

C-02 ya entregó las tablas `usuario` (email, `password_hash` BCrypt del seed, enum `rol` ADMIN/ASISTENTE, `activo`, `debe_cambiar_password`, `ultimo_acceso`) y `auditoria_log` (INSERT directo por ahora). El backend es un monolito Spring Boot 3 en capas (`api/ application/ domain/ infrastructure/`), arranca con `gradlew bootRun` contra PostgreSQL 16 por Docker Compose, y hoy solo expone `/api/health`. No existe Spring Security ni ninguna superficie de login. El frontend (Vite + TS vanilla, C-07) se servirá desde el mismo origen que la API, lo que habilita cookies sin CORS. Ver `proposal.md` por la motivación; los requisitos observables están en `specs/auth-rbac/spec.md`.

## Goals / Non-Goals

**Goals:**

- Resolver SU-06 (JWT vs. sesión server-side) con criterio de simplicidad para un solo dev.
- Login BCrypt + rate limiting + respuesta genérica (SU-08 / RN-33) y auditoría `LOGIN`/`LOGIN_FALLIDO` por INSERT directo.
- Filtro único de autorización rol→permisos con denegación por defecto (RN-30) alineado a la matriz de `03_actores_y_roles.md`, incluidas las restricciones RN-24 (caja = ADMIN) y RN-21 (paciente sin ficha).
- Forzar el cambio de contraseña del ADMIN provisorio antes de operar.
- Dejar todo preparado para que C-04 reemplace el INSERT directo por el `AuditService` compartido sin reescribir el filtro.

**Non-Goals:**

- `AuditService` compartido, revocación append-only de UPDATE/DELETE y helpers de auditoría de transiciones (C-04).
- Gestión de usuarios (altas/bajas/roles) — C-09; autenticación del paciente por token — C-12; reservas públicas — C-10/C-12.
- Persistencia de sesiones entre reinicios (Spring Session JDBC), refresh tokens, MFA, captcha (Suposición RN-34).
- Cambios de esquema: este change no requiere migración Flyway.

## Decisions

### D1 — SU-06: sesión server-side con cookie `httpOnly` (no JWT)

**Decisión:** autenticación por sesión servlet de Spring Security persistida en memoria del contenedor, entregada al frontend en cookie de sesión `httpOnly` + `SameSite=Lax` + `Secure` (cuando haya TLS), con expiración fija configurable (`spring.session.timeout` / propiedad propia, ver D6).

**Por qué sobre JWT stateless:**

- `logout` debe garantizar 401 posterior (requisito del spec): con sesión, invalidar la sesión en servidor lo logra trivialmente; con JWT haría falta denylist/revoke store — el "estado mínimo" que se quería evitar al elegir JWT.
- El frontend se sirve desde el mismo origen que la API (C-07 frontend-shell): la cookie no necesita CORS ni manejo de `Authorization` en cada request, y se elimina el riesgo de CSRF del localStorage solo si combinamos con D2.
- Cero dependencias nuevas de librería JWT, cero gestión de `AUTH_SECRET` en este change, sin refresh tokens.

**Alternativas consideradas:** (a) JWT + denylist en memoria/BD para logout — más piezas moving por single-dev MVP; (b) JWT con logout "solo cliente" — rompería el escenario de logout del spec; (c) Spring Session JDBC — persiste entre reinicios pero agrega tabla y config sin pedirlo el MVP. Se deja como evolución documentada.

**Consecuencia para el flujo:** el diagrama de flujo 1 de `07_flujos_principales.md` muestra `Authorization: Bearer` como ilustración; SU-06 existía justamente para elegir acá. La elección queda registrada en este design (y por lo tanto en la archive del change).

### D2 — Defensa CSRF

Con sesión por cookie, el filtro CSRF de Spring Security queda **habilitado** en endpoints de estado mutating (`POST/PUT/DELETE`): el frontend obtiene el token por `GET /api/auth/me` (devuelve también el header/param esperado) y lo reenvía. **Alternativa descartada:** deshabilitar CSRF apoyándose solo en `SameSite=Lax` + header custom — menos seguro ante ataques de subdominio y más fácil de olvidar al agregar endpoints en C-05+.

### D3 — Matriz RBAC centralizada, no `@PreAuthorize` dispersos

**Decisión:** un único mapa declarativo recurso+acción → roles (`enum Recurso` / `enum Accion`, tabla literal derivada de la matriz de `03_actores_y_roles.md`) consumido por un filtro de autorización en `infrastructure/security`. Todo lo no listado ⇒ **denegado por defecto** (RN-30) ⇒ 403 + registro de auditoría si el recurso es sensible. Las rutas públicas (login, health, futuras reservas) viven en una allowlist explícita del filtro.

**Por qué:** la matriz es contrato de negocio y debe ser inspeccionable/reviewable en un solo archivo contra la KB; con `@PreAuthorize` la denegación por defecto depende de que cada endpoint nuevo se acuerde de anotarse (C-05, C-06, C-09… la regla 18/velocidad invita al error). `@PreAuthorize` queda como refuerzo opcional, no como fuente de verdad.

**Restricciones codificadas:** sin rol `recepcionista` (DD-02); `MovimientoCaja` solo ADMIN (RN-24); ficha clínica jamás para PACIENTE (RN-21); roles soportados = {ADMIN, ASISTENTE} en sesiones de personal (el actor Paciente no tiene sesión en este change).

### D4 — Rate limiting de login: ventana fija en memoria

Contador por `IP + email` (5 intentos / 60 s) en un `ConcurrentHashMap` con expiración por timestamp, dentro de `application`/`infrastructure/security`. **Alternativas:** Bucket4j/Redis — innecesarias en monolito single-instance (Docker Compose solo levanta PostgreSQL; la app corre local con `bootRun`). Limitación aceptada: el contador se pierde al reiniciar y no comparte estado entre instancias (irrelevante con una sola instancia); se documenta para futura escalamiento.

### D5 — Auditoría de login por INSERT directo

`INSERT INTO auditoria_log (usuario_id, actor_tipo, accion, recurso, detalle)` vía JDBC/JdbcTemplate propio en `infrastructure/persistence`, con `actor_tipo = 'USUARIO'`, `accion ∈ {LOGIN, LOGIN_FALLIDO}`, `recurso = 'AUTH'`, `detalle` JSONB con email e IP y **nunca** la contraseña; `usuario_id` NULL si el email no existe. **Sin** UPDATE/DELETE en ninguna dirección (el privilegio append-only lo revoca C-04; aquí solo se cumple el espíritu con INSERT). El `AuditService.register(...)` de C-04 absorberá este código (refactor previsto en el scope de C-04).

### D6 — Cambio obligatorio de contraseña: filtro de estado de sesión

Después de autenticar y antes de la lógica de negocio, un chequeo post-login: si `debe_cambiar_password = true` y la petición no es a `POST /api/auth/login` ni al endpoint de cambio de contraseña, responder **HTTP 428 Precondition Required** con ProblemDetail `codigo = CAMBIO_PASSWORD_PENDIENTE`. El endpoint de cambio valida contraseña no vacía (mínimo 8 caracteres), hashea con BCrypt, pone el flag en `false` y audita. **Por qué 428 y no 403/401:** 403/401 significan "sin permiso/sesión" y dispararían la redirección a login del frontend; 428 distingue "tu sesión es válida pero falta este paso". **Alternativa descartada:** obligar el cambio en el propio login (login responde 200 + flag) — ya se hace; el filtro es la barrera para el resto de la API.

Los valores operativos (expiración de sesión, ventana de rate limit, longitud mínima de contraseña) van en `application.yml` como propiedades configurables — regla 18 / PQ-07.

### D7 — Manejo de errores: ProblemDetail (RFC 9457)

401 (sin/expirado), 403 (RBAC), 400 (validación), 409 (ya resuelto implícitamente si aplica), 428 (cambio pendiente), 429 (rate limit) se devuelven como ProblemDetail con `codigo` de dominio, para que el frontend (C-07) distinga casos sin parsear mensajes. Consistente con `java-springboot` (validación + ProblemDetail).

### D8 — Lectura del enum `rol` de pgjdbc

Gotcha de C-02: pgjdbc no envía tipos enum nativamente. Al leer `usuario.rol` (tipo `rol` de PG) el driver lo devuelve como `String`: se parsea a enum de dominio en Java (`Rol.valueOf(...)`); si alguna escritura usara parámetro JDBC, aplicar literal SQL o cast `?::rol`. Aplica también a cualquier lectura de `estado_turno`/`origen_turno` que el filtro de auth toque de paso (p. ej. `ultimo_acceso` no usa enums, pero los tests de login sobre turnos sí).

## Risks / Trade-offs

- [Sesiones en memoria: reinicio del backend cierra todas las sesiones] → Aceptado para MVP single-dev; el ADMIN se re-loguea. Mitigación futura: Spring Session JDBC (no cambia specs).
- [Rate limit en memoria: se pierde al reiniciar y es por instancia] → Aceptado (una instancia); se documenta en la propiedad y en tasks como límite conocido.
- [Cookie de sesión implica trabajo CSRF (D2)] → Mitigado con CSRF habilitado desde el inicio + token obtenido en `/api/auth/me`; los tests de C-03 cubren que un POST sin token CSRF es rechazado.
- [Respuesta genérica puede enmascarar un email mal tipeado legítimo] → Trade-off explícito de RN-33; se mantiene por enumeración de usuarios.
- [INSERT directo en `auditoria_log` sin privilegio append-only aún] → Ventana aceptada hasta C-04 (ambos changes CRITICO en el mismo gate); no se ejecutan UPDATE/DELETE desde la app.
- [428 poco convencional] → Se documenta en el contract del frontend y en el scenario del spec; si el frontend prefiere 403, es cambio de spec, no de código.
- [Credenciales provisorias del seed en V002 (la contraseña provisoria del seed) son de dominio público en el repo] (reemplazado el 2026-12-09: contraseña inicial por ADMIN_INITIAL_PASSWORD) → Mitigado por `debe_cambiar_password` obligatorio (D6); el cambio de contraseña ocurre antes de cualquier operación.

## Migration Plan

1. Sin migración Flyway: el esquema de C-02 ya soporta todo (flag `ultimo_acceso` se actualiza en login).
2. Deploy: `gradlew bootRun` local; al arrancar, Spring Security activa el filtro con la allowlist pública.
3. Rollback: revert del change (el frontend aún no depende de la API salvo health); no hay datos que revertir.
4. Post-implementación: C-04 refactoriza el INSERT directo hacia `AuditService` y revoca UPDATE/DELETE — prever que el código de D5 quede aislado en un método para ese refactor.

## Open Questions

- Ninguna bloqueante. Diferido sin impacto en specs ni en el desglose de tareas: (a) persistencia de sesiones entre reinicios (Spring Session JDBC) cuando haya más de un usuario real operando; (b) si se agrega `ultimo_acceso` auditado también como evento separado del LOGIN (C-04 lo definirá con su helper).
