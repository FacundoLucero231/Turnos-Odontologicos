# Spec Delta

## Purpose

Autenticación del personal (login BCrypt, sesión expirable, rate limiting, auditoría de accesos y cambio obligatorio de contraseña) y autorización rol→permisos con denegación por defecto para los 3 actores del MVP, según la matriz de `knowledge-base/03_actores_y_roles.md`.

## ADDED Requirements

### Requirement: Login del personal
El sistema SHALL autenticar al personal mediante `POST /api/auth/login` (email + contraseña) verificando el hash BCrypt (SU-08), que el usuario esté `activo = true` y que la contraseña sea correcta; en éxito SHALL devolver la sesión/token expirable, el rol y el flag `debe_cambiar_password`.

#### Scenario: Credenciales correctas de usuario activo
- **WHEN** se envía `POST /api/auth/login` con el email y la contraseña del usuario ADMIN provisorio del seed
- **THEN** la respuesta es 200 con la sesión/token, el rol `ADMIN` y `debe_cambiar_password = true`

#### Scenario: Contraseña inválida
- **WHEN** se envía `POST /api/auth/login` con un email registrado y una contraseña incorrecta
- **THEN** la respuesta es 401 con mensaje genérico y sin sesión

#### Scenario: Usuario inactivo
- **WHEN** se envía `POST /api/auth/login` con credenciales válidas de un usuario con `activo = false`
- **THEN** la respuesta es 401 con el mismo mensaje genérico que una contraseña inválida y sin sesión

### Requirement: Rate limiting de login
El sistema SHALL limitar los intentos de login a 5 por cada 60 segundos por combinación IP + email, y SHALL responder 429 al exceder el límite (SU-08 / RN-33).

#### Scenario: Sexto intento fallido en la ventana
- **WHEN** se producen 6 intentos de login con la misma IP + email dentro de 60 segundos
- **THEN** el sexto intento responde 429 sin validar credenciales

#### Scenario: Ventana expirada
- **WHEN** la combinación IP + email espera más de 60 segundos desde su último intento
- **THEN** el siguiente intento vuelve a evaluar las credenciales normalmente

### Requirement: Respuesta genérica sin enumeración de usuarios
El sistema SHALL responder un mensaje genérico idéntico cuando el login falle por contraseña inválida, email inexistente o usuario inactivo, sin revelar si el email existe (RN-33).

#### Scenario: Email inexistente vs. contraseña inválida
- **WHEN** se comparan dos logins fallidos, uno con un email inexistente y otro con un email real y contraseña incorrecta
- **THEN** ambos obtienen el mismo status y el mismo cuerpo de respuesta

### Requirement: Sesión expirable con 401 en token inválido
El sistema SHALL expirar la sesión/token del personal después de un período configurado, y SHALL responder 401 ante un token ausente, inválido o expirado en cualquier endpoint protegido, para que el frontend redirija a login (flujo 1).

#### Scenario: Token expirado
- **WHEN** se invoca un endpoint protegido con una sesión/token vencido
- **THEN** la respuesta es 401 y no se ejecuta la lógica del endpoint

#### Scenario: Sin token
- **WHEN** se invoca un endpoint protegido sin cabecera de autenticación
- **THEN** la respuesta es 401

### Requirement: Cierre de sesión
El sistema SHALL invalidar la sesión del personal con `POST /api/auth/logout`; cualquier petición posterior con esa sesión/token SHALL responder 401.

#### Scenario: Uso posterior al logout
- **WHEN** tras `POST /api/auth/logout` se invoca `GET /api/auth/me` con el mismo token
- **THEN** la respuesta es 401

### Requirement: Usuario actual
El sistema SHALL exponer `GET /api/auth/me` devolviendo id, email, rol y `debe_cambiar_password` del usuario autenticado, y 401 si no hay sesión válida.

#### Scenario: Sesión válida
- **WHEN** se invoca `GET /api/auth/me` con un token válido
- **THEN** la respuesta es 200 con id, email, rol y flag de cambio de contraseña

#### Scenario: Sin sesión
- **WHEN** se invoca `GET /api/auth/me` sin token
- **THEN** la respuesta es 401

### Requirement: Cambio obligatorio de contraseña en el primer login
El sistema SHALL obligar a cambiar la contraseña cuando `debe_cambiar_password = true`: el endpoint de cambio SHALL actualizar el hash con BCrypt y limpiar el flag, y mientras el flag esté activo el resto de endpoints protegidos SHALL responder indicando que el cambio está pendiente (seed C-02, suposición KB).

#### Scenario: Primer login del ADMIN provisorio
- **WHEN** el usuario del seed inicia sesión con `debe_cambiar_password = true`
- **THEN** la sesión indica el cambio pendiente y los endpoints protegidos lo solicitan antes de operar

#### Scenario: Cambio exitoso de contraseña
- **WHEN** se envía el cambio de contraseña con una contraseña nueva válida
- **THEN** el hash se actualiza, `debe_cambiar_password` pasa a `false` y el acceso normal queda habilitado

#### Scenario: Contraseña nueva vacía
- **WHEN** se envía el cambio de contraseña con una contraseña vacía
- **THEN** la respuesta es 400 y el flag permanece sin cambios

### Requirement: Auditoría de accesos de login
El sistema SHALL registrar los eventos `LOGIN` y `LOGIN_FALLIDO` en `auditoria_log` mediante INSERT directo (el servicio compartido y los privilegios append-only llegan en C-04), con el detalle del intento y sin persistir nunca la contraseña.

#### Scenario: Login exitoso
- **WHEN** un login concluye correctamente
- **THEN** existe una fila `accion = LOGIN` con el `usuario_id` correspondiente

#### Scenario: Login fallido con email inexistente
- **WHEN** un login falla porque el email no existe
- **THEN** existe una fila `accion = LOGIN_FALLIDO` con `usuario_id` NULL y el detalle sin la contraseña

### Requirement: Autorización rol→permisos con denegación por defecto
El sistema SHALL autorizar toda petición autenticada contra la matriz rol→permisos de `03_actores_y_roles.md`; cualquier recurso/acción no declarado en la matriz SHALL estar denegado por defecto y responder 403, auditando el intento cuando el recurso sea sensible (RN-30, DD-06).

#### Scenario: Recurso fuera de la matriz
- **WHEN** un usuario autenticado invoca un recurso/acción no incluido en la matriz de permisos
- **THEN** la respuesta es 403 sin ejecutar la operación

#### Scenario: Recurso permitido para el rol
- **WHEN** un usuario autenticado invoca un recurso/acción permitido para su rol en la matriz
- **THEN** la petición procede y no se responde 403 por RBAC

#### Scenario: Intento denegado sobre recurso sensible
- **WHEN** se deniega el acceso a un recurso sensible por permiso insuficiente
- **THEN** se registra una fila de auditoría del intento denegado

### Requirement: Matriz de exactamente 3 actores
La matriz SHALL cubrir exactamente los actores ADMIN, ASISTENTE y PACIENTE sin rol recepcionista (DD-02): `MovimientoCaja` es exclusivo del ADMIN (RN-24), la ficha clínica está vedada al paciente (RN-21) y un rol no soportado SHALL quedar denegado por defecto.

#### Scenario: Asistente intenta acceder a caja
- **WHEN** un usuario con rol `ASISTENTE` invoca un recurso de `MovimientoCaja`
- **THEN** la respuesta es 403

#### Scenario: Rol no soportado
- **WHEN** la sesión presenta un rol fuera de {ADMIN, ASISTENTE}
- **THEN** toda petición responde 403 por denegación por defecto

### Requirement: Rutas públicas exentas de autenticación
El sistema SHALL mantener sin autenticación el login, el health check y las rutas públicas declaradas en `03_actores_y_roles.md` (reserva y autogestión por token, estas últimas consumidas desde C-10/C-12), no exigiendo token en ellas.

#### Scenario: Health check sin token
- **WHEN** se invoca `GET /api/health` sin cabecera de autenticación
- **THEN** la respuesta es 200 y no 401

#### Scenario: Login sin token
- **WHEN** se invoca `POST /api/auth/login` sin token
- **THEN** la petición se procesa normalmente
