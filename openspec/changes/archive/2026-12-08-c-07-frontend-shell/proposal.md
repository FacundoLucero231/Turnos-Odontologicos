# Proposal

## Why

El backend de autenticación (C-03) y auditoría (C-04) ya están cerrados, pero **no existe ninguna pantalla**: el frontend sigue siendo el `main.ts` de scaffolding de C-01, sin cliente API, sin login y sin navegación. Todo el trabajo de UI del roadmap (C-08 pacientes-ui, C-09 usuarios-admin, C-11 agenda-ui, C-14 reserva pública, C-17 clínica, C-18 auditoría, C-22 caja) cuelga de la misma base — `C-07 frontend-shell` es GATE 4 junto con C-04: sin el shell (cliente fetch con sesión/errores/idempotencia, login, layout por rol y estilos compartidos) ningún change de UI puede arrancar.

## What Changes

- **Cliente API en `src/api-client/`**: wrapper de `fetch` sobre `import.meta.env` (base configurable `VITE_API_BASE_URL`, mismo origen por defecto), envío de la sesión (cookie `httpOnly` del backend — el cliente **no** maneja tokens manuales), **redirección a `/login` ante un 401** en cualquier petición, manejo de errores HTTP como `ProblemDetail` (RFC 9457: `title`/`status`/`detail`/`codigo`) con mensajes en español, cabecera CSRF en toda escritura (contrato D2 de C-03) y **reintentos idempotentes**: `clave_externa` UUID generada una vez por operación de escritura y reutilizada en cada reintento (RN-13/RN-25).
- **`index.html` + `views/login`**: formulario email/contraseña contra `POST /api/auth/login`; con sesión válida navega según rol (`ADMIN`/`ASISTENTE`); maneja los códigos de error del backend (401 genérico RN-33, 429 rate limit, 428 `CAMBIO_PASSWORD_PENDIENTE` sin confundirlo con «sesión inválida»).
- **Shell autenticado**: layout con navegación por rol y logout (`POST /api/auth/logout`); denegación **visual** de las secciones fuera de la matriz RBAC de `03_actores_y_roles.md` (la autoridad real sigue siendo el servidor — RN-30); vistas placeholder para las secciones que los cambios siguientes reemplazarán.
- **`shared/`**: estilos base responsive mobile-first (variables CSS, formulario, botones, nav) y tipos TypeScript compartidos (roles, máquina de estados del turno, tipos de movimiento de caja, ProblemDetail) para que todos los cambios de UI hablen el mismo lenguaje.
- **Configuración de desarrollo**: proxy de Vite `/api` → backend (`APP_PORT`), de modo que en dev el navegador vea un solo origen (sesión + CSRF funcionan sin CORS).
- **Sin breaking changes**: la API no cambia; solo se agrega código de frontend y configuración de Vite.

## Capabilities

### New Capabilities

- `frontend-shell`: contrato del shell de la aplicación — cliente API (sesión por cookie, redirección en 401, ProblemDetail, `clave_externa` idempotente, CSRF), vista de login, navegación y layout por rol con denegación visual según la matriz RBAC, y cimientos compartidos (tipos TS y estilos mobile-first) sin frameworks JS.

### Modified Capabilities

- Ninguna. Los requisitos de `auth-rbac` (login, logout, `me`, 401, 428, denegación por defecto) ya cubren el comportamiento del backend que este shell consume; C-07 solo agrega el lado del navegador.

## Impact

- **Código**: nuevo `frontend/src/{api-client,views,components,services,shared}` (login, panel por rol, secciones placeholder, router hash, sesión, cliente fetch, idempotencia, estilos y tipos); reescritura de `frontend/src/main.ts` y `frontend/index.html`; `frontend/vite.config.ts` (proxy dev `/api`) y `frontend/src/vite-env.d.ts` (tipos de `import.meta.env`).
- **APIs**: ninguna nueva ni modificada — se consumen `POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me` y `POST /api/auth/change-password` (solo lectura del flag 428).
- **Backend**: sin cambios. *Riesgo verificado en design.md*: la config actual (`HttpSessionCsrfTokenRepository`, C-03 D2) no entrega el token CSRF al navegador; queda documentado con su fix mínimo y como verificación pendiente de ejecución conjunta.
- **Dependencias npm**: ninguna nueva (Vite/TypeScript/ESLint/Prettier ya en C-01); `package.json` MUST seguir sin dependencias de UI (DD-01, regla 1).
- **Cumplimiento**: DD-01 (stack obligatorio sin frameworks), reglas 15 (`any` prohibido, `tsconfig` estricto) y 16 (Prettier/ESLint), RBAC visual sobre la matriz de `03_actores_y_roles.md` (la autoridad de servidor es RN-30), idempotencia client-side para RN-13/RN-25.
- **Roadmap**: GATE 4 (junto con C-04) — desbloquea C-08, C-09, C-11, C-14, C-17, C-18 y C-22. Governance **BAJO**; depende de C-03.
