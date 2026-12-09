# Tasks

## 1. Setup de seguridad

- [x] 1.1 Agregar `spring-boot-starter-security` a `backend/build.gradle` y verificar que `gradlew dependencies` resuelve el starter sin conflictos.
- [x] 1.2 Crear la configuración de seguridad en `infrastructure/security` con allowlist pública (`POST /api/auth/login`, `GET /api/health`), sesión cookie `httpOnly` + CSRF habilitado (D1/D2) y verificar con un test de contexto: `GET /api/health` responde 200 sin token y un endpoint no listado sin sesión responde 401.
- [x] 1.3 Declarar las propiedades configurables en `application.yml` (expiración de sesión, ventana y máximo de rate limit 5/60s, longitud mínima de contraseña) con valores por defecto y verificar que la app arranca (`bootRun` o test de contexto) leyéndolas.

## 2. Login y sesión del personal

- [x] 2.1 Implementar `POST /api/auth/login` en `api/` + `application/` (BCrypt, `activo = true`, parseo de `usuario.rol` como String → enum por el gotcha pgjdbc, D8) y verificar con test de integración: login correcto → 200 con rol y `debe_cambiar_password`; contraseña inválida → 401; usuario inactivo → 401.
- [x] 2.2 Implementar el rate limiting por IP + email (ventana fija en memoria, D4) y verificar con test: 6º intento en la ventana → 429 y posterior a 60 s vuelve a evaluar credenciales.
- [x] 2.3 Asegurar la respuesta genérica idéntica para contraseña inválida, email inexistente y usuario inactivo (RN-33) y verificar con test que compara status + cuerpo de los tres casos fallidos.
- [x] 2.4 Implementar el INSERT directo en `auditoria_log` para `LOGIN` y `LOGIN_FALLIDO` (`actor_tipo = 'USUARIO'`, `recurso = 'AUTH'`, sin contraseña, `usuario_id` NULL si el email no existe, D5) y verificar con test: fila `LOGIN` tras login exitoso y fila `LOGIN_FALLIDO` tras fallido con email inexistente.
- [x] 2.5 Implementar `GET /api/auth/me` y `POST /api/auth/logout` y verificar con tests: me → 200 con id/email/rol/flag; sin token → 401; tras logout → 401; token/sesión expirado → 401.

## 3. Cambio obligatorio de contraseña

- [x] 3.1 Implementar el endpoint de cambio de contraseña (valida no vacía + mínimo 8, re-hashea BCrypt, limpia `debe_cambiar_password`, audita) y el filtro de estado 428 `CAMBIO_PASSWORD_PENDIENTE` (D6) y verificar con tests: con flag activo cualquier endpoint protegido responde 428; cambio exitoso habilita el acceso y pone el flag en false; contraseña vacía → 400 sin cambios.

## 4. Autorización RBAC (denegación por defecto)

- [x] 4.1 Crear el mapa declarativo recurso+acción → roles derivado de la matriz de `03_actores_y_roles.md` (`Recurso`/`Accion` enum, 3 actores, sin recepcionista, caja solo ADMIN RN-24, ficha vedada a PACIENTE RN-21, D3) y verificar con test unitario: recurso no listado ⇒ denegado; permisos por rol ADMIN/ASISTENTE coinciden con la matriz.
- [x] 4.2 Implementar el filtro de autorización que consume el mapa (403 en recurso/acción fuera de matriz o en rol no soportado, D3) y verificar con test de integración: petición autenticada a recurso fuera de matriz → 403 sin ejecutar la operación; recurso permitido → no 403.
- [x] 4.3 Registrar en `auditoria_log` el intento denegado sobre recurso sensible y verificar con test: 403 ⇒ fila de auditoría del intento; rol desconocido en sesión → 403.

## 5. Verificación de integración

- [x] 5.1 Ejecutar el flujo 1 completo en un test E2E (login → me → recurso protegido → logout → 401) y verificar que pasa junto al resto de la suite con `gradlew test` sin regresiones en los tests de C-01/C-02.
- [x] 5.2 Verificar `openspec validate --strict --change c-03-auth-rbac` en verde y registrar la evidencia marcando el checkbox de `[C-03]` en `CHANGES.md`.

## Workflow follow-up

- Revisar y aplicar el change (apply) solo bajo pedido explícito del usuario (regla 14).
- Archivar el change tras la implementación con `openspec archive`.
