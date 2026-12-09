# Tasks

## 1. Cimientos compartidos y configuración

- [x] 1.1 Crear `frontend/src/shared/tipos.ts` con `Rol` (`ADMIN|ASISTENTE`), `EstadoTurno` (`RESERVADO|CONFIRMADO|ATENDIDO|AUSENTE|CANCELADO`), `OrigenTurno`, `TipoMovimientoCaja` (`SENA|COBRO|REEMBOLSO|AJUSTE`), `MetodoPago`, `UsuarioActual` y `ProblemaHttp` (fuente única de tipos, consumida por `api-client` — derivados de `04_modelo_de_datos.md`); verificar con `npm run build` (tsc estricto) que compila sin `any`.
  - Evidencia (2026-12-06): `frontend/src/shared/tipos.ts` creado (+ helper `esRol` para parsear el rol de la API sin `any`); `tsc --noEmit` en verde y grep de `: any|<any>|as any` sobre `src/` sin resultados.
- [x] 1.2 Crear `frontend/src/shared/estilos.css` mobile-first (variables CSS, reset, formulario, botones, avisos, nav colapsable < 768px / sidebar ≥ 768px) importado una sola vez desde `main.ts`; verificar que `npm run build` genera los estáticos con el CSS incluido en `dist/`.
  - Evidencia (2026-12-06): CSS creado y `import './shared/estilos.css'` único en `main.ts`; `vite build` genera `dist/assets/index-s3JhO3q7.css` (5.38 kB) junto al JS del shell.
- [x] 1.3 Declarar `VITE_API_BASE_URL` (default mismo origen) en `frontend/src/vite-env.d.ts` y agregar el proxy de dev `'/api' → 'http://localhost:8080'` en `frontend/vite.config.ts` (D2); verificar que `npm run build` sigue en verde y que `vite.config.ts` no hardcodea secrets.
  - Evidencia (2026-12-06): `VITE_API_BASE_URL?: string` documentada; proxy `'/api'` con target `process.env.APP_PORT ?? '8080'` (solo el puerto, ningún secret); build en verde.

## 2. Cliente API (`src/api-client/`)

- [x] 2.1 Crear `api-client/errores.ts` con `ProblemaHttp` y `ErrorApi` (`status`, `codigo?`, `detail` en español, sintetizado cuando la respuesta no es JSON); verificar con `npm run build`.
  - Evidencia (2026-12-06): `ErrorApi` (status + codigo + mensaje vía `mensajePorDefecto`), guard `esProblemaHttp` sin `any` y `mensajeDeError` para vistas; build en verde.
- [x] 2.2 Crear `api-client/idempotencia.ts` con `obtenerClave(accion)` (UUID por operación, reutilizado mientras esté pendiente) y `liberarClave(accion)` (al 2xx) — D5; verificar con `npm run build`.
  - Evidencia (2026-12-06): `Map<accion, clave>` con `crypto.randomUUID()` (+ fallback v4), liberación al 2xx o rechazo 4xx y mantenimiento ante 5xx/red; build en verde.
- [x] 2.3 Crear `api-client/cliente-api.ts`: wrapper de `fetch` con base `import.meta.env.VITE_API_BASE_URL`, `credentials: 'include'`, cabeceras CSRF (`X-XSRF-TOKEN`/`X-CSRF-TOKEN` desde el cookie `XSRF-TOKEN`, D6), parseo de `ProblemDetail`, callback único de 401 con excepción para login/`me` (D3), sin redirección en 403/428, `postIdempotente(ruta, accion, cuerpo)` con inyección de `clave_externa` y un único retry ante error de red; verificar con `npm run build`.
  - Evidencia (2026-12-06): `obtener/enviar/enviarIdempotente` + `alRecibir401`/`alRecibir428` implementados según D2–D6 (incluye bootstrap CSRF vía `GET /api/auth/me` y reintento único ante 403 sin token con cookie recién publicada); `tsc --noEmit` en verde tras ajustar `RequestInit.body` por `exactOptionalPropertyTypes`.
- [x] 2.4 Documentar el contrato del cliente en JSDoc de cada módulo (español, incluido el gap CSRF de D6); verificar con `npm run lint` sin errores.
  - Evidencia (2026-12-06): cabeceras JSDoc en español en `errores.ts`, `idempotencia.ts` y `cliente-api.ts` (la de `cliente-api` detalla 401/403/428 e idempotencia; D6 documentado en `design.md`); `npm run lint` → sin errores.

## 3. Sesión y enrutamiento (`src/services/`)

- [x] 3.1 Crear `services/sesion.ts` (D7): estado tipado `cargando|sin-sesion|con-sesion` con `suscribir`, `iniciar()` vía `GET /api/auth/me`, `ingresar(email, password)` (login → `me`) y `salir()` (logout → limpia); verificar con `npm run build`.
  - Evidencia (2026-12-06): unión discriminada `EstadoSesion` + store observable (`suscribirSesion`), `iniciarSesion`/`ingresar`/`cerrarSesion`/`restablecerSesion`/`marcarCambioPendiente` (428) implementados; build en verde.
- [x] 3.2 Crear `services/router.ts` (D1): enrutamiento por hash con registro `ruta → {render, roles}`, guard de sesión y guard de rol por sección; verificar con `npm run build`.
  - Evidencia (2026-12-06): `registrarVista`/`iniciarRouter`/`navegarA`/`pintar` con guards (cargando → login → shell → «sin permiso» por rol) y ruta desconocida → `/inicio`; build en verde.

## 4. Vistas y layout del shell

- [x] 4.1 Crear `views/login.ts`: formulario email/contraseña contra `POST /api/auth/login`, mensaje genérico en 401 (RN-33), aviso en 429, aviso de cambio pendiente con `debe_cambiar_password`/428 y navegación según rol tras `GET /api/auth/me`; verificar con `npm run build`.
  - Evidencia (2026-12-06): formulario con `required`+`type=email`, errores mostrados con `textContent` (sin inyección), botón que se deshabilita durante el envío y recuperación ante fallo; el aviso de cambio pendiente se pinta en el shell (layout) desde el flag de `me`/428; build en verde.
- [x] 4.2 Crear `components/layout.ts`: header con email/rol + «Cerrar sesión» (`POST /api/auth/logout`), navegación desde `shared/navegacion.ts` con denegación visual (item `aria-disabled` + aviso al activar, sin navegar) — D8; verificar con `npm run build`.
  - Evidencia (2026-12-06): shell con header (email·rol vía `textContent`), menú móvil colapsable (`aria-expanded`), nav por matriz con items `nav-item--sin-permiso` (`aria-disabled`, evitan la navegación y muestran el aviso de denegación), banner 428 y `data-vista` para el contenido; build en verde.
- [x] 4.3 Crear `shared/navegacion.ts` con las secciones y roles de la matriz RBAC (agenda/pacientes/fichas/presupuestos/reportes = ADMIN+ASISTENTE; caja/usuarios/auditoría/configuración = ADMIN) y `views/inicio.ts` (panel por rol) + placeholders etiquetados «llega en C-xx» para las rutas de C-08/C-09/C-11/C-17/C-18/C-22 (D9); verificar con `npm run build` que ninguna ruta queda sin registro.
  - Evidencia (2026-12-06): 9 secciones declaradas (panel, agenda C-11, pacientes C-08, fichas C-17, presupuestos C-23, caja C-22, usuarios C-09, auditoría C-18, configuración C-06) — la única desviación del texto es que «Reportes» no tiene change en el roadmap y el panel (`inicio`) cumple esa entrada, y presupuestos/configuración apuntan a C-23/C-06 según el árbol de `CHANGES.md`; `main.ts` registra `/login` + las 9 rutas de `SECCIONES` (14 módulos transformados por Vite, ninguna ruta sin renderer).
- [x] 4.4 Reescribir `src/main.ts` (bootstrap: estilos + sesión + router + render login/shell) y `index.html` (`lang="es"`, viewport, título); verificar con `npm run build`.
  - Evidencia (2026-12-06): `main.ts` en el orden estilos → registro → callbacks 401/428 → suscripción → `iniciarRouter()` → `iniciarSesion()`; `index.html` con `lang="es"`, viewport, descripción, `<noscript>` y montaje en `#app`; build en verde.

## 5. Verificación integral y cierre

- [x] 5.1 Correr `cd frontend && npm install && npm run build`; verificar `BUILD` en verde: `tsc --noEmit` sin errores, ESLint sin errores y `vite build` genera `dist/`.
  - Evidencia (2026-12-06): `npm install` → «up to date, audited 110 packages, 0 vulnerabilities» (sin dependencias nuevas); `npm run build` → tsc 0 errores, eslint 0 errores, `vite build` ✓ **14 módulos**, `dist/index.html` 0.61 kB + `index-s3JhO3q7.css` 5.38 kB + `index-DSf1m2R5.js` 10.91 kB.
- [x] 5.2 Correr `npm run lint` y `npm run format:check`; verificar ambos en verde (regla 16); si format corrige archivos, re-correr `npm run build`.
  - Evidencia (2026-12-06): `npm run lint` → sin errores; `npm run format:check` → «All matched files use Prettier code style!». `npm run format` previo corrigió 3 archivos (`sesion.ts`, `inicio.ts`, `login.ts`) y el build posterior quedó en verde.
- [x] 5.3 Verificar que `frontend/package.json` no tiene dependencias de UI (solo Vite/TypeScript/ESLint/Prettier — DD-01, regla 1) y que `grep -r "any"` no encuentra `any` en `src/` fuera de comentarios (regla 15).
  - Evidencia (2026-12-06): `package.json` sin campo `dependencies` y solo 7 devDependencies (`@eslint/js`, `eslint`, `eslint-config-prettier`, `prettier`, `typescript`, `typescript-eslint`, `vite`); grep de `: any|<any>|as any|console.log` sobre `frontend/src/` → sin resultados.
- [x] 5.4 Correr `openspec validate --strict --changes c-07-frontend-shell` (o `openspec validate --strict c-07-frontend-shell`); verificar salida sin errores.
  - Evidencia (2026-12-06): `openspec validate --strict c-07-frontend-shell --type change` → **«Change 'c-07-frontend-shell' is valid»**. *Nota:* la forma con `--changes` valida TODOS los changes del repo y ahí falla `c-06-agenda-config` (change ajeno, en curso por otro agente, sin deltas aún) — `c-07-frontend-shell` figura con ✓ en ese mismo reporte.
- [x] 5.5 Registrar la evidencia en `CHANGES.md` (sección `[C-07] frontend-shell`): build/lint/format/validate ✓ y verificación conjunta pendiente; verificar que el checkbox refleja el estado real.
  - Evidencia (2026-12-06): Estado de `[C-07]` actualizado a «en curso (2026-12-06) — 18/21 tareas» con build/lint/format/validate ✓ y la verificación de navegador pendiente marcada explícitamente (el checkbox queda `[ ]` porque login/logout en navegador aún no corrieron contra el backend).

## 6. Verificación conjunta pendiente (requiere backend levantado — regla 14)

- [x] 6.1 Ejecutar con el usuario la verificación E2E: `docker compose … up -d` + `gradlew bootRun` + `npm run dev` → login OK (ADMIN y ASISTENTE), navega según rol, logout vuelve a `/login`, 401 por sesión vencida redirige, 428 muestra cambio pendiente, 403 de RBAC no redirige; verificar en el navegador.
  - *Evidencia (2026-12-08): E2E ejecutado con el usuario — **todo verde salvo «428 muestra cambio pendiente»**. Login ADMIN ✅ y ASISTENTE ✅ (fixture `asistente@consultorio.local` en BD local); navegación por rol ✅ (placeholder C-11, panel filtrado, nav «SIN PERMISO» disabled); logout → `#/login` ✅; guard 401 → redirect ✅; 403 RBAC ✅ (server `ACCESO_DENEGADO` + alerta sin navegar). **Ítem 428 rojo = defecto #2 abierto**: `login.ts` nunca implementó el aviso (tarea 4.1) y `sesion.ts refrescar()` traga el 428 — el usuario probó el loop silencioso y decidió **deferir el fix** (decisión 2026-12-08; detalle en engram `opsx/c-07-frontend-shell/e2e-defectos`).*
  - *Evidencia (2026-12-08, cierre del defecto #2): fix en `views/login.ts` (pinta el aviso con `hayCambioPendiente()` al renderizar y tras `ingresar()`, sin navegar) + `services/sesion.ts` (`refrescar()` conserva el flag ante `ErrorApi` 428 y solo lo limpia en 401). Verificado en navegador con Vite + backend simulado que reproduce la barrera D6 de C-03 (Docker apagado): `POST /api/auth/login` 200 con `debe_cambiar_password=true` → `GET /api/auth/me` 428 → se muestra «Atención: debés cambiar tu contraseña antes de operar.» sin navegar; arranque con sesión pendiente (`#/inicio`) → `#/login` con el mismo aviso. La respuesta 428 real de `me` ya se había observado en el E2E en vivo. `tsc --noEmit` ✓, `eslint .` ✓, `prettier --check .` ✓ (el frontend no tiene runner de tests, design L25).*
  - *Evidencia contra backend REAL (2026-12-08 17:50): Postgres en Docker + backend (jar con claves de prueba solo en el proceso) + `npm run dev`; fixture `asistente@consultorio.local` con `debe_cambiar_password=TRUE` temporal → `POST /api/auth/login` 200 → `GET /api/auth/me` 428 → aviso visible y queda en `#/login`; abrir `#/inicio` con la sesión pendiente → vuelve a `#/login` con el aviso. Flag revertido a FALSE al terminar.*
- [x] 6.2 Si el login responde 403 CSRF (gap de D6: `HttpSessionCsrfTokenRepository` no entrega el token al navegador), aplicar bajo pedido del usuario el fix de 1 línea en `SecurityConfig` (`CookieCsrfTokenRepository.withHttpOnlyFalse()`) y re-verificar login/logout; verificar que el cliente envía `X-XSRF-TOKEN`/`X-CSRF-TOKEN` con el cookie `XSRF-TOKEN`.
  - *Gap verificado con `javap` sobre `spring-security-web-6.5.11`: la config actual no escribe cookie de token y su cabecera por defecto es `X-CSRF-TOKEN`; el cliente ya envía ambas cabeceras y hace bootstrap + reintento único (D6 del design).*
  - *Evidencia (2026-12-08): fix aplicado con TDD (aprobado por el usuario) — **el swap de repositorio solo NO alcanzó** (probado: emitía nada); hizo falta además `EagerCsrfTokenRequestHandler` (fuerza la resolución del token en todo GET → `Set-Cookie: XSRF-TOKEN` legible por JS) y `CsrfTokenRequestAttributeHandler` sin máscara XOR (el cliente envía el valor crudo del cookie). Tests: **103/103 verdes** (98 base + 5 nuevos en `CsrfTokenCookieIntegrationTest`), `build` + spotless ✓. Verificado en vivo: cookie emitida, `POST /api/auth/login` → 200 con header `X-XSRF-TOKEN`, logout ✓.*
- [x] 6.3 Tras la verificación conjunta en verde, marcar `[C-07]` como completado con su evidencia en `CHANGES.md`; verificar que el estado refleja la verificación total.
  - *Evidencia (2026-12-08): `[C-07]` marcado `[x]` en `CHANGES.md` a pedido de la usuaria («Primero cerrar C-07»); 21/21 tareas.*

## Workflow follow-up

- Archivar el change (`openspec archive`) cuando la revisión del proyecto lo autorice, y verificar que el delta de `frontend-shell` quedó sincronizado en `openspec/specs/`.
