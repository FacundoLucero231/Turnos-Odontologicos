# Proposal

## Why

C-02 dejó el esquema y el seed listos (usuario ADMIN provisorio con `debe_cambiar_password`, roles enum ADMIN/ASISTENTE, tabla `auditoria_log`), pero **no hay forma de autenticar ni autorizar a nadie**: sin login no hay API protegida, sin matriz RBAC aplicada en el servidor no se cumplen RN-30/RN-21/RN-24 y sin trazabilidad de acceso no se cumple DD-06 desde el MVP. **C-03 auth-rbac** es el GATE 3 del camino crítico: desbloquea todo lo protegido (C-04, C-05, C-06, C-07, C-09, C-21…).

## What Changes

- **`POST /api/auth/login`**: valida email + contraseña contra el hash BCrypt del seed (SU-08), rechaza usuarios inactivos, aplica rate limiting 5 intentos/60 s por IP+email (429), responde con mensaje genérico sin revelar si el email existe (RN-33) y registra `LOGIN` / `LOGIN_FALLIDO` en `auditoria_log` por INSERT directo (el servicio compartido y los privilegios append-only son de C-04).
- **Sesión del personal**: elección JWT vs. sesión server-side resuelta en este change con criterio de simplicidad para un solo dev (SU-06); expiración configurable y **401 en token expirado/ausente** para que el frontend redirija a login.
- **`POST /api/auth/logout` · `GET /api/auth/me`**: cierre de sesión y obtención del usuario actual (id, email, rol, `debe_cambiar_password`).
- **Cambio obligatorio de contraseña en el primer login**: el flag `debe_cambiar_password` del seed ADMIN se **fuerza** — endpoint de cambio de contraseña que actualiza el hash, limpia el flag y registra el acceso en auditoría; mientras esté activo, el resto de la API responde indicando que debe cambiarse (flujo 1 + suposición KB de C-02).
- **`infrastructure/security` — filtro de autorización rol→permisos**: matriz de `03_actores_y_roles.md` aplicada en el servidor con **denegación por defecto** (RN-30): recurso/acción fuera de la matriz ⇒ 403 + auditoría del intento si el recurso es sensible; caja (`MovimientoCaja`) exclusiva ADMIN (RN-24) y ficha clínica vedada al paciente (RN-21); sin rol «recepcionista» (DD-02).
- **Tests**: login correcto / contraseña inválida / usuario inactivo; rate limit dispara 429; denegación por defecto devuelve 403 para recurso fuera de matriz; token expirado → 401; `debe_cambiar_password` bloquea hasta cambiar la contraseña.
- No hay breaking changes: antes de este change no existía autenticación ni autorización funcionando.

## Capabilities

### New Capabilities

- `auth-rbac`: autenticación del personal (login BCrypt, sesión expirable, logout, me, rate limiting, respuesta genérica, auditoría de LOGIN/LOGIN_FALLIDO, cambio obligatorio de contraseña) y autorización rol→permisos con denegación por defecto para los 3 actores del MVP (matriz RBAC de `03_actores_y_roles.md`).

### Modified Capabilities

- Ninguna — `health-check`, `deployment`, `core-data-model`, `agenda-data-integrity` e `initial-seed-data` no cambian de requisito: el seed ADMIN y `auditoria_log` ya existen desde C-02 y C-03 solo los consume.

## Impact

- **Código**: nuevo paquete `infrastructure/security` (filtro JWT/sesión, extractor de principal, mapa rol→permisos, rate limiter de login), `api/AuthController` (+ DTOs), `application` para login/cambio de contraseña, escritura directa en `auditoria_log`; `application.yml` con tiempos de expiración y secretos (`AUTH_SECRET` si JWT — ver `08_arquitectura_propuesta.md` §Variables de entorno).
- **APIs**: superficie nueva `POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me` + endpoint de cambio de contraseña; todos los endpoints existentes y futuros quedan protegidos por el filtro (rutas públicas de reserva según `03_actores_y_roles.md` quedan exentas hasta C-10/C-12).
- **Dependencias Gradle**: Spring Security (+ JJWT u otro soporte de sesión, según la elección SU-06); sin cambios en infraestructura (PostgreSQL/Flyway/Docker ya operativos).
- **Sistemas**: ninguno externo; sin email ni WhatsApp en este change.
- **Cumplimiento**: DD-06 (control de acceso por rol y trazabilidad desde el MVP), RN-29/RN-30/RN-33, RN-21/RN-24 como restricciones de la matriz; auditoría append-only completa sigue siendo de C-04 (aquí solo INSERT directo).
- **Roadmap**: GATE 3 — desbloquea C-04, C-05, C-06, C-07, C-09, C-21; governance CRITICO, depende de C-02.
