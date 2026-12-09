# frontend-shell Specification

## Purpose

Capa visible y de acceso del frontend: cliente API con sesión por cookie, errores `ProblemDetail`, idempotencia con `clave_externa`, login/logout, navegación por rol con denegación visual según la matriz RBAC y cimientos compartidos (tipos TS y estilos mobile-first) — todo sin frameworks JS (DD-01).

## Requirements

### Requirement: Cliente API con base configurable y sesión por cookie
El cliente API del frontend SHALL enviar todas las peticiones contra la API usando una base URL leída de `import.meta.env` (mismo origen por defecto) y MUST adjuntar las credenciales de sesión (cookie `httpOnly` creada por el backend en C-03), sin manejar tokens de autenticación de forma manual (SU-06, D1).

#### Scenario: Petición autenticada con sesión válida
- **WHEN** el cliente invoca un endpoint protegido con una sesión activa
- **THEN** la petición llega al backend con la cookie de sesión incluida y sin cabecera `Authorization` propia

#### Scenario: Base URL desde variables de entorno
- **WHEN** se compila el frontend con una base API configurada en `import.meta.env`
- **THEN** las peticiones se resuelven contra esa base y, si no hay valor, contra el mismo origen del frontend

### Requirement: Redirección a /login ante un 401
El cliente API SHALL redirigir a `/login` y limpiar el estado de sesión local ante cualquier respuesta 401 de una petición autenticada; el intento de login mismo es la excepción: su 401 SHALL mostrar el error genérico en el formulario sin navegar (flujo 1, RN-33).

#### Scenario: Sesión expirada en un endpoint protegido
- **WHEN** una petición a un endpoint protegido responde 401
- **THEN** el estado de sesión local se limpia y el usuario queda en `/login`

#### Scenario: Login con credenciales inválidas
- **WHEN** el formulario de login recibe un 401 por credenciales inválidas
- **THEN** se muestra el mensaje genérico en el formulario y la vista permanece en `/login`

### Requirement: Errores HTTP tipados como ProblemDetail
El cliente API SHALL parsear los errores de la API según `ProblemDetail` (RFC 9457: `title`, `status`, `detail` y el `codigo` de dominio del backend) y SHALL exponerlos tipados con su mensaje en español, incluso cuando la respuesta no tenga cuerpo JSON.

#### Scenario: Error de validación del backend
- **WHEN** la API responde 400 con `ProblemDetail` y un `codigo` de dominio
- **THEN** el consumidor recibe el status, el `codigo` y el `detail` originales para mostrarlos en la vista

#### Scenario: Respuesta sin cuerpo ProblemDetail
- **WHEN** una petición falla con una respuesta que no es JSON (p. ej. red caída o error de proxy)
- **THEN** el cliente entrega un error tipado con un mensaje genérico en español, sin lanzar un error no controlado

### Requirement: Sin redirección ante 403 ni 428
El cliente MUST NOT redirigir a `/login` ni limpiar la sesión ante un 403 (denegación RBAC, RN-30) ni ante un 428 `CAMBIO_PASSWORD_PENDIENTE` (D6 de C-03); cada caso SHALL distinguirse por su `codigo` para que la vista muestre «sección no disponible para tu rol» o «contraseña pendiente de cambio» según corresponda.

#### Scenario: Acceso fuera de la matriz RBAC
- **WHEN** una petición autenticada responde 403
- **THEN** la sesión se conserva y la vista muestra la denegación sin navegar a `/login`

#### Scenario: Cambio de contraseña pendiente
- **WHEN** una petición autenticada responde 428 con `codigo = CAMBIO_PASSWORD_PENDIENTE`
- **THEN** la sesión se conserva y se muestra el aviso de cambio pendiente, sin navegar a `/login`

### Requirement: Reintentos idempotentes con clave_externa
Toda operación de escritura que el cliente envíe SHALL llevar una `clave_externa` UUID generada una única vez por operación lógica y reutilizada en cada reintento de esa misma operación hasta que ella concluya con éxito, de modo que el backend devuelva el recurso existente en lugar de duplicarlo (RN-13, RN-25, DD-07).

#### Scenario: Reintento tras un fallo de red
- **WHEN** una escritura falla por red y la vista reintenta la misma acción
- **THEN** la segunda petición reenvía exactamente la misma `clave_externa` de la primera

#### Scenario: Nueva operación después del éxito
- **WHEN** una escritura concluye con éxito y el usuario inicia otra acción equivalente
- **THEN** la nueva operación usa una `clave_externa` distinta

### Requirement: Token CSRF en toda escritura
El cliente API SHALL adjuntar el token CSRF (cabecera `X-XSRF-TOKEN`/`X-CSRF-TOKEN`, valor del token de sesión según el contrato D2 de C-03) en cada petición POST/PUT/PATCH/DELETE, dado que el backend rechaza con 403 las escrituras sin token aunque la ruta sea pública.

#### Scenario: Escritura con token disponible
- **WHEN** el cliente envía un `POST` con el token CSRF disponible
- **THEN** la petición incluye la cabecera del token junto con la sesión

### Requirement: Login con navegación según rol
La vista de login SHALL enviar email y contraseña a `POST /api/auth/login`, y en éxito SHALL recuperar la identidad con `GET /api/auth/me` para guardar el estado de sesión (rol `ADMIN`/`ASISTENTE`) y navegar según el rol; si la respuesta indica `debe_cambiar_password`, SHALL mostrar el aviso de cambio pendiente.

#### Scenario: Login exitoso de ADMIN
- **WHEN** el usuario envía credenciales válidas de un ADMIN
- **THEN** la sesión queda guardada y la navegación muestra el panel y las secciones del ADMIN

#### Scenario: Login exitoso de ASISTENTE
- **WHEN** el usuario envía credenciales válidas de un ASISTENTE
- **THEN** la sesión queda guardada y la navegación muestra el panel y las secciones del ASISTENTE

#### Scenario: Primer login con cambio de contraseña obligatorio
- **WHEN** el login responde `debe_cambiar_password = true`
- **THEN** la vista informa que la contraseña debe cambiarse antes de operar

### Requirement: Sesión restaurada al abrir la app
Al cargar la aplicación el shell SHALL consultar `GET /api/auth/me`: con 200 restaura la sesión y muestra el shell autenticado; con 401 muestra `/login` sin bucles de redirección.

#### Scenario: Usuario con sesión vigente
- **WHEN** se abre la aplicación con una cookie de sesión vigente
- **THEN** se restaura el estado con email, rol y flag de la consulta `me` y se muestra la vista correspondiente al rol

#### Scenario: Usuario sin sesión
- **WHEN** se abre la aplicación sin sesión (o con sesión vencida)
- **THEN** se muestra `/login` una sola vez, sin redirecciones repetidas

### Requirement: Cierre de sesión desde el shell
El shell SHALL exponer un control de cierre que invoca `POST /api/auth/logout`, limpia el estado de sesión local y devuelve al usuario a `/login`; cualquier petición posterior SHALL recibir 401 y volver a `/login`.

#### Scenario: Logout exitoso
- **WHEN** el usuario pulsa «Cerrar sesión»
- **THEN** se invoca el logout, se limpia el estado local y se muestra `/login`

#### Scenario: Petición posterior al logout
- **WHEN** después del logout se invoca un endpoint protegido
- **THEN** la respuesta 401 deja al usuario en `/login`

### Requirement: Navegación por rol con denegación visual
El layout autenticado SHALL mostrar la navegación de secciones según la matriz RBAC de `03_actores_y_roles.md` (caja, usuarios, auditoría y configuración solo ADMIN; agenda, pacientes, fichas, presupuestos y reportes también para ASISTENTE) y SHALL presentar como denegadas, de forma visual, las secciones fuera de la matriz del rol; la autoridad real de acceso MUST seguir siendo el servidor (RN-30).

#### Scenario: Sección disponible para el rol
- **WHEN** el rol del usuario incluye la sección en la matriz
- **THEN** la sección se muestra como enlace operable que abre su vista

#### Scenario: Sección fuera de la matriz del rol
- **WHEN** el rol del usuario no incluye la sección en la matriz
- **THEN** la sección se muestra deshabilitada con indicación de «sin permiso» y su activación informa la denegación sin exponer la vista

### Requirement: Cimientos compartidos de tipos y estilos
`shared/` SHALL exponer los tipos TS compartidos (roles, estados de turno `RESERVADO | CONFIRMADO | ATENDIDO | AUSENTE | CANCELADO`, tipos de movimiento `SENA | COBRO | REEMBOLSO | AJUSTE` y el `ProblemDetail`) y los estilos base responsive mobile-first usados por todas las vistas, sin `any` y con `tsconfig` en modo estricto (regla 15).

#### Scenario: Tipos compartidos por las vistas
- **WHEN** una vista nueva referencia un estado de turno o un tipo de movimiento
- **THEN** lo importa de `shared/` y el compilador en modo estricto la acepta sin `any`

#### Scenario: Uso en pantalla angosta
- **WHEN** la aplicación se abre en un viewport móvil
- **THEN** la navegación y el contenido siguen siendo accesibles sin scroll horizontal

### Requirement: Sin frameworks JS en el frontend
El `package.json` del frontend MUST NO incluir dependencias de frameworks de UI ni librerías de componentes; el shell se construye con HTML + CSS + TypeScript vanilla sobre Vite (DD-01, regla 1).

#### Scenario: Inventario de dependencias
- **WHEN** se revisa `frontend/package.json`
- **THEN** solo aparecen herramientas de compilación/lint (Vite, TypeScript, ESLint, Prettier) y ninguna dependencia de UI
