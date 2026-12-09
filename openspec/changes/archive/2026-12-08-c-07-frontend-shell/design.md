# Design

## Context

- El shell arranca desde el `main.ts` de scaffolding de C-01 (un `<h1>`), con la estructura `src/{views,components,services,api-client,shared}` ya creada y vacía. `frontend/` ya tiene Vite 7 + TypeScript 5.9 en modo estricto (`strict`, `noUncheckedIndexedAccess`, `exactOptionalPropertyTypes`, `verbatimModuleSyntax`), ESLint (`no-explicit-any` en error, `no-console`) y Prettier (regla 15/16) — sin frameworks de UI (DD-01).
- El backend autenticado de C-03 expone `POST /api/auth/login` (200 con `{rol, debe_cambiar_password}`), `POST /api/auth/logout` (200), `GET /api/auth/me` (200 con `{id, email, rol, debe_cambiar_password}` o 401) y `POST /api/auth/change-password`; **la sesión vive en cookie `httpOnly`** (D1 de C-03: no JWT, no `Authorization`), los errores son `ProblemDetail` (RFC 9457) con `codigo` de dominio (`NO_AUTENTICADO`, `CREDENCIALES_INVALIDAS`, `LIMITE_INTENTOS`, `CAMBIO_PASSWORD_PENDIENTE`), hay rate limit 5/60 s (429), barrera 428 si `debe_cambiar_password` y **CSRF activo: toda escritura sin token responde 403 aunque la ruta sea pública** (test `postLoginSinTokenCsrfResponde403`, D2 de C-03).
- Hallazgo de verificación previa (ver D6/Risks): `SecurityConfig` declara el token sincronizador por cabecera `X-XSRF-TOKEN` «obtenido en `GET /api/auth/me`», pero el repositorio configurado (`HttpSessionCsrfTokenRepository`) **no escribe ningún cookie** y su cabecera por defecto es `X-CSRF-TOKEN` (verificado con `javap` sobre `spring-security-web-6.5.11`); no existe `CsrfCookieFilter` en esa versión. El navegador, por lo tanto, no tiene hoy de dónde leer el token.
- En producción los estáticos de `frontend/dist` entran al classpath de Spring Boot vía `processResources` (SU-05, `backend/build.gradle`) ⇒ frontend y API son **mismo origen**. En desarrollo, Vite sirve en `:5173` y el backend corre en `:8080` (`APP_PORT`) **sin CORS configurado**.
- El RBAC (matriz de `03_actores_y_roles.md`, autoridad en el servidor — RN-30) define qué secciones ve cada rol; C-07 solo necesita la traducción a navegación. Motivación completa: `proposal.md`; contrato observable: `specs/frontend-shell/spec.md`.

## Goals / Non-Goals

**Goals:**

- Un cliente API único y tipado que los C-08…C-22 consuman sin repetir fetch/errores/idempotencia/401.
- Login → shell por rol → logout funcionando como UX completa, con los 4 errores del backend (401/403/428/429) distinguibles en pantalla.
- Navegación declarativa derivada de la matriz RBAC, con denegación visual y sin duplicar la autorización del servidor.
- `npm run build` (tsc estricto + ESLint + Vite) en verde y `package.json` sin dependencias de UI.

**Non-Goals:**

- Vistas funcionales de agenda/pacientes/clínica/caja/etc.: los placeholders se reemplazan en C-08, C-09, C-11, C-17, C-18, C-22 (el registry de rutas queda listo para que cada change registre su vista).
- Vista de cambio de contraseña (formulario): C-07 solo informa el 428/`debe_cambiar_password`; el flujo completo queda para el change que lo agregue.
- Reserva pública (C-14) y autogestión por token (C-12): fuera del shell autenticado.
- Tests automatizados de frontend (sin runner en el stack de C-01) y cambios en el backend (incluido el fix CSRF de D6) — verificabilidad pendiente en `tasks.md`.

## Decisions

### D1 — Enrutamiento por hash (`#/…`), no History API

**Elegido:** un router mínimo en `services/router.ts` que mapea `location.hash` → vista (`#/login`, `#/inicio`, `#/agenda`, `#/caja`, …), con guard de sesión/rol por ruta y re-render al cambiar el hash. El registro vive en un mapa `ruta → {render, roles}` que C-08+ amplía.

**Por qué:** el frontend se sirve estático desde Spring Boot (y desde Vite en dev) **sin rewrites de servidor**: con History API, un F5 en `/agenda` respondería 404 desde el classpath estático; con hash, el deep link es solo un fragmento que el servidor ignora. *Alternativa descartada:* History API + `forward:/` del backend (toca el backend y agrega configuración por un lujo que el MVP no necesita).

### D2 — Cliente API: `fetch` con base `VITE_API_BASE_URL` (default: mismo origen) + proxy de Vite en dev

**Elegido:** `api-client/cliente-api.ts` envuelve `fetch`; la base sale de `import.meta.env.VITE_API_BASE_URL` con default `''` (mismo origen, caso de producción con estáticos en Spring Boot) y toda petición lleva `credentials: 'include'` para portar la cookie `httpOnly`. En desarrollo, `vite.config.ts` agrega un proxy `'/api' → 'http://localhost:8080'` (puerto desde `APP_PORT`), de modo que el navegador vea **un solo origen**: la cookie de sesión y el token CSRF viajan sin CORS y sin tocar el backend.

**Por qué sobre las alternativas:** *habilitar CORS en Spring Security* expondría credenciales cross-origin, obligaría a configurar `allowCredentials` + orígenes exactos en el backend (fuera del alcance de C-07, regla 14) y sigue sin resolver `SameSite`. *Leer `FRONTEND_BASE_URL` (env de raíz) desde el cliente* no aplica: esa variable es la base del frontend **para que el backend arme links** (KB 08 §Variables de entorno); el cliente solo necesita su propia base, que es la de `import.meta.env`.

### D3 — 401 ⇒ `/login`, con excepciones explícitas para evitar bucles

**Elegido:** el cliente dispara un callback único `en401()` (inyectado por `main.ts`: limpiar sesión + `location.hash = '#/login'`) solo en respuestas 401 de peticiones **autenticadas**; las rutas login y `me` de arranque llevan la marca `excluirEn401` — su 401 es información («sin sesión»), no un evento de expiración. Guard adicional: si ya se está en `#/login`, no se re-navega.

**Alternativa descartada:** que cada vista maneje 401 (se olvida en una vista nueva y el usuario queda con UI rota); el punto único es el que garantiza el requisito del spec.

### D4 — Errores tipados: `ErrorApi` con `status`, `codigo` y `detail` en español

`api-client/errores.ts` define `ProblemaHttp` (`title/status/detail/instance/codigo`) y `ErrorApi extends Error` con `status` y `codigo?`; si la respuesta no es `application/problem+json`/JSON (proxy caído, HTML de error), se sintetiza un `ErrorApi` con mensaje genérico en español. Mapeo de comportamiento: **403** ⇒ la vista muestra «sin permiso» y **no** se limpia sesión; **428** ⇒ banner «contraseña pendiente de cambio» con `codigo` preservado; **429** ⇒ «demasiados intentos, esperá un momento» sin reintento automático; **400/409** ⇒ mensaje del `detail` (C-01/C-11 los usarán para validaciones y solapamientos). El `codigo` de dominio es el contrato (D7 de C-03): las vistas deciden por código, nunca por mensaje.

### D5 — Idempotencia: mapa `acción → clave_externa` liberado al éxito

**Elegido:** `api-client/idempotencia.ts` mantiene `Map<string, string>`; `obtenerClave(accion)` genera un UUID (v4, con fallback si `crypto.randomUUID` no está disponible) la primera vez y **devuelve el mismo** en llamadas posteriores mientras la acción siga pendiente; `liberarClave(accion)` se llama tras un 2xx. `clienteApi.postIdempotente(ruta, accion, cuerpo)` inyecta `clave_externa` en el body y reintenta **una sola vez** ante error de red (nunca ante error HTTP) con la misma clave.

**Por qué:** el scope exige «UUID por operación, reutilizada si se reintenta la misma acción»; la *acción* es la clave estable (p. ej. `'turno-crear'`, `'movimiento-caja-registrar'`) que la vista usa tanto en el doble click como en su reintento manual. *Alternativa descartada:* UUID por request (el doble click generaría dos claves ⇒ duplicado) y UUID por hash del payload (caro e innecesario: dos payloads distintos de la misma acción siguen siendo la misma intención del usuario). La clave se envía como `clave_externa` en el body porque así la exigen RN-13/RN-25 en el backend; la liberación al éxito evita que una segunda acción legítima reutilice la clave del primero.

### D6 — CSRF: cliente listo para el contrato D2, con el gap del backend documentado

**Elegido:** en toda escritura, el cliente lee el token del cookie `XSRF-TOKEN` y envía **las dos** cabeceras `X-XSRF-TOKEN` y `X-CSRF-TOKEN` (cubre `CookieCsrfTokenRepository` — cookie `XSRF-TOKEN` + cabecera `X-XSRF-TOKEN` — y `HttpSessionCsrfTokenRepository` — cabecera `X-CSRF-TOKEN`); si el cookie no existe antes de la primera escritura, fuerza un `GET /api/auth/me` para que el servidor lo renderice, tal como declara el D2 de C-03.

**Gap verificado (queda como riesgo + verificación conjunta):** con la configuración actual (`HttpSessionCsrfTokenRepository`, sin cookie) el navegador **no puede** obtener el valor → un `POST /api/auth/login` real respondería 403. El fix mínimo (1 línea, **fuera del alcance de C-07** porque toca backend y la regla 14 pide instrucción explícita) es cambiar `csrfTokenRepository()` por `CookieCsrfTokenRepository.withHttpOnlyFalse()` en `SecurityConfig`, que entrega exactamente el cookie/cabecera que el cliente ya envía. Se documenta en `tasks.md` como verificación pendiente de ejecución conjunta con el backend levantado.

### D7 — Estado de sesión observable, sin framework

`services/sesion.ts` expone un estado tipado `{estado: 'cargando'|'sin-sesion'|'con-sesion', usuario?: UsuarioActual}` con `suscribir(cb)` y acciones `iniciar()` (llama `GET /api/auth/me`), `ingresar(email, password)` (login → `me` → estado), `salir()` (logout → limpia). `main.ts` se suscribe y renderiza `login` o `layout`. **Por qué:** con `exactOptionalPropertyTypes` y sin framework, un store mínimo de 40 líneas evita que el estado de rol viva en variables globales sueltas; el re-render es una llamada a la vista actual. *Alternativa:* leer `me` en cada vista (latencia y race conditions al navegar).

### D8 — Navegación declarativa derivada de la matriz RBAC

`shared/navegacion.ts` declara `SECCIONES: {id, ruta, etiqueta, roles: Rol[]}[]` mapeando la matriz de `03_actores_y_roles.md`: agenda, pacientes, fichas clínicas, presupuestos y reportes → `[ADMIN, ASISTENTE]`; caja, usuarios, auditoría y configuración → `[ADMIN]`. El layout renderiza: dentro de la matriz ⇒ enlace operable; fuera ⇒ `<a aria-disabled>` con clase `nav-item--sin-permiso`, candado y «sin permiso»; al activarlo muestra el aviso de denegación **sin** navegar. **Por qué ocultar-los por completo queda descartado:** el asistente necesita saber que la sección existe para pedir acceso al admin, y el requisito pide denegación *visual*; la autorización real sigue en el servidor (RN-30) — esta capa es solo UX.

### D9 — Vistas placeholder etiquetadas con el change que las entregará

C-07 registra `login`, `inicio` (panel con accesos rápidos por rol) y placeholders para las rutas de C-08/C-09/C-11/C-17/C-18/C-22, cada uno con un aviso «Sección en construcción — llega en C-xx». El registry queda documentado en el header de `router.ts` para que cada change reemplace su placeholder registrando su propia vista (un archivo, una línea).

### D10 — `shared/`: un solo CSS base importado una vez + tipos como fuente única de verdad

`shared/estilos.css` (importado en `main.ts`): variables CSS (paleta, espaciado, breakpoints), reset liviano, tipografía, `container`, botones/formularios/avisos, nav mobile-first (barra superior con menú colapsable < 768px, sidebar ≥ 768px). `shared/tipos.ts`: `Rol`, `EstadoTurno` (`RESERVADO|CONFIRMADO|ATENDIDO|AUSENTE|CANCELADO`), `OrigenTurno`, `TipoMovimientoCaja` (`SENA|COBRO|REEMBOLSO|AJUSTE`), `MetodoPago`, `UsuarioActual`, `ProblemaHttp` (re-exportado del api-client) — todos derivados de `04_modelo_de_datos.md`. **Por qué:** los cambios siguientes deben importar estos tipos en lugar de re-declararlos (romperlos rompe el build de todos — eso es exactamente lo que queremos que el compilador estricto detecte). Sin `any`, sin `console.log` (ESLint).

## Risks / Trade-offs

- [**El backend actual no entrega el token CSRF al navegador** → login real devolvería 403 en la verificación conjunta] → D6 deja el cliente compatible con ambas configuraciones y `tasks.md` deja la verificación conjunta pendiente con el fix de 1 línea (`CookieCsrfTokenRepository.withHttpOnlyFalse()`) listo para aplicar **bajo pedido del usuario** (regla 14). Es el punto #1 de la verificación manual.
- [Sin tests automatizados de frontend (no hay runner en el stack)] → deuda deliberada aceptada por DD-08: la red de seguridad es `tsc --noEmit` + ESLint + `vite build` + checklist manual de humo (spec `deployment` ya asume checklist manual por release).
- [Router hash ⇒ URLs no «limpias» y rutas públicas de la KB (`/reserva`, `/turno/{token}`) no son hashes] → esas rutas son del backend (C-12/C-14) y no entran acá; si en el futuro se quiere `/agenda` limpio, el cambio es agregar el rewrite en Spring Boot — no altera specs ni el registry de vistas.
- [Rate limit de login 5/60 s choca con un usuario que reintenta rápido] → el cliente **no** reintenta automáticamente ante 429; muestra el mensaje con la espera sugerida y habilita el botón nuevamente.
- [Auto-retry de red (1 intento) en escrituras] → solo ante `TypeError` de `fetch` (red caída) y siempre con la misma `clave_externa` (D5), nunca ante 4xx/5xx; si el primer request llegó al servidor, la idempotencia lo cubre (RN-13/RN-25).
- [Denegación visual es bypasseable (la ruta hash no está «protegida» por el cliente)] → aceptado y explícito: el servidor es la única autoridad (RN-30); el guard de rol del router es UX, no seguridad — ninguna vista nueva debe guardar datos sensibles sin haberlos recibido de la API (que ya los deniega con 403).
- [`FRONTEND_BASE_URL`/`VITE_API_BASE_URL` mal configurados en un entorno futuro] → default `''` (mismo origen) es siempre correcto para el despliegue SU-05; el proxy de dev solo afecta `npm run dev`.
- [Estado de sesión en memoria: al recargar se pierde] → se restaura con `GET /api/auth/me` en el arranque (D7); no hay tokens en `localStorage` (D1 de C-03: nada que robar del storage).

## Migration Plan

1. Sin backend ni BD: este change solo toca `frontend/` (más el proxy en `vite.config.ts`).
2. Verificación local permitida: `cd frontend && npm install && npm run build` (tsc estricto + ESLint + Vite) y `npm run format:check`.
3. Verificación conjunta **pendiente** (documentada en `tasks.md`): backend con `gradlew bootRun` + `npm run dev` → login/logout/401/428/403 y, si hace falta, el fix CSRF de D6 bajo pedido.
4. Rollback: revertir los archivos de `frontend/` (no hay datos ni contratos de backend que revertir).

## Open Questions

- Ninguna que cambie specs, enfoque o desglose de tareas. El nombre exacto de las rutas placeholder (`#/agenda`, `#/caja`, …) se confirma al implementar cada vista sin alterar el contrato; el fix CSRF de D6 requiere instrucción explícita del usuario y queda como verificación conjunta, no como duda de diseño.
