# Design

## Context

- **Shell disponible, sección placeholder**: C-07 (19/21 tareas, E2E de navegador verificado 2026-12-08) entregó `services/router.ts` (registro `ruta → {render, roles}` + guards), `api-client/cliente-api.ts` (`obtener`/`enviar`/`enviarIdempotente`, `ErrorApi` con `status`+`codigo`, redirección 401, CSRF), `api-client/idempotencia.ts` (`obtenerClave`/`liberarClave` UUID por operación), `services/sesion.ts` (estado `cargando|sin-sesion|con-sesion` con rol), `shared/tipos.ts` (`Rol`, `EstadoTurno`, `ProblemaHttp`), `shared/navegacion.ts` (sección `agenda` con roles `[ADMIN, ASISTENTE]`) y `views/placeholder.ts` — `#/agenda` hoy muestra «llega en C-11» y `main.ts` es el único archivo a tocar para reemplazarlo.
- **Dependencias del roadmap inexistentes**: `C-10 agenda-turnos-api` está **pendiente, 0/28 tareas** (no hay endpoints de turnos) y `C-08 pacientes-api` **tampoco existe** (no hay `GET /api/pacientes` ni `components/paciente-selector`). El operador aprobó avanzar **ver ya con mocks** (desviación documentada en `proposal.md`).
- **Contrato a espejar**: `openspec/changes/c-10-agenda-turnos-api/specs/agenda-turnos/spec.md` + su `design.md` D1 (tabla de endpoints y errores) definen el contrato real futuro: `GET /api/turnos?fecha=&profesional_id=&vista=`, `POST /api/turnos` (201 / 200 `duplicado` / 409 `TURNO_SOLAPADO`+`conflicto`, `FUERA_DE_HORARIO`, `TURNO_EN_BLOQUEO`, `PRESTACION_INACTIVA`, 400 `CLAVE_EXTERNA_REQUERIDA`, 404), `GET /api/turnos/disponibilidad`, `GET /api/turnos/prestaciones`, `POST/GET /api/bloqueos`, `PATCH /api/turnos/{id}/estado` (409 `TRANSICION_INVALIDA`), `POST /api/turnos/{id}/reprogramar`.
- **Regla dura 12 (RN-01)**: el anti-solapamiento se valida **atómicamente en el servidor**; en C-11 el rol de servidor lo juega el adaptador mock y la validación real llega con C-10. La vista no debe contener lógica de solapamiento ni pretender sustituir al servidor.
- **Verificación de C-07 ya existente**: `npm run build` (tsc estricto + ESLint + Vite), `npm run lint`, `npm run format:check` — mismas herramientas para este change; no hay runner de tests de frontend en el stack (DD-08).
- Motivación y alcance: `proposal.md`. Contrato observable: `specs/agenda-ui/spec.md`.

## Goals / Non-Goals

**Goals:**

- Los 5 US (US-001…US-005) operativos en el navegador con la fuente mock: agenda diaria/semanal, alta con duración derivada, 409 de solapamiento visible con el turno en conflicto, idempotencia de doble envío, bloqueos, transiciones/reprogramación y sobreturno por rol.
- Un contrato `ApiAgenda` **fiel al futuro spec de C-10** para que el swap a la API real sea: implementar el adaptador REST (wrapper delgado sobre `cliente-api`) + cambiar la variable de entorno — sin tocar vistas.
- Cero lógica de solapamiento en la vista (regla dura 12) y cero dependencias npm nuevas (DD-01, regla 1).
- `npm run build` / `lint` / `format:check` en verde (regla 16) y walkthrough en navegador con datos mock.

**Non-Goals:**

- Implementar la API de turnos (C-10), pacientes (C-08), reserva pública (C-13) o recordatorios (C-12).
- Verificar los 5 US contra la API real de C-10 — **diferido** (tarea pendiente sin marcar en `tasks.md`).
- Reemplazar la selección de paciente inline por `components/paciente-selector` de C-08 — queda anotado como reemplazo futuro.
- Tests automatizados de frontend (sin runner en el stack, deuda DD-08) y cualquier cambio de backend.
- Persistencia de los datos mock entre recargas y autenticación mock (la sesión sigue siendo la real de C-03).

## Decisions

### D1 — Adaptador `ApiAgenda`: interfaz única + implementación mock seleccionada por env

**Elegido:** paquete `frontend/src/services/agenda/` con:

- `api-agenda.ts` — **interfaz** `ApiAgenda` con un método por operación del contrato de C-10 (tipos de datos en `shared/` o en el propio paquete, sin `any`): `obtenerTurnos`, `obtenerDisponibilidad`, `obtenerPrestaciones`, `obtenerPacientes`, `obtenerProfesionales`, `crearTurno`, `crearBloqueo`, `obtenerBloqueos`, `transicionarEstado`, `reprogramarTurno`.
- `mock/api-agenda-mock.ts` + `mock/fixtures.ts` — implementación en navegador con fixtures (ver D4).
- `seleccion.ts` — fábrica que elige la implementación según `import.meta.env.VITE_AGENDA_FUENTE` (`mock` por defecto hoy; `api` cuando exista C-10), tipada en `vite-env.d.ts`.

Las vistas **nunca** llaman `fetch` ni `cliente-api` para agenda: solo la interfaz. *Descartado:* (a) que la vista consuma `cliente-api` directamente contra rutas inexistentes (rompe el walkthrough y obliga a reescribir el mapeo de errores al llegar C-10); (b) un mock que intercepte `window.fetch` (frágil, toca el login/`me` real y mezcla capas).

### D2 — Contrato espejo del spec de C-10 (incluidos los errores)

**Elegido:** cada método replica request/response y códigos de `agenda-turnos/spec.md` y de la tabla D1 de C-10:

| Método `ApiAgenda` | Éxito | Errores (lanzados como `ErrorApi` con `status` + `codigo`) |
|---|---|---|
| `obtenerTurnos({fecha, profesionalId?, vista})` | `TurnoLista[]` (diaria/semanal) | 400 `PARAMETRO_INVALIDO` |
| `crearTurno(datos)` | 201 turno / 200 turno + `duplicado = true` | 400 `CLAVE_EXTERNA_REQUERIDA`, 404, 409 `TURNO_SOLAPADO` (+ `conflicto`), `FUERA_DE_HORARIO`, `TURNO_EN_BLOQUEO`, `PRESTACION_INACTIVA`, 403 `ACCESO_DENEGADO` (sobreturno ASISTENTE) |
| `transicionarEstado(id, estado)` | 200 turno (o sin cambios) | 404, 409 `TRANSICION_INVALIDA` |
| `reprogramarTurno(id, datos)` | 201 turno nuevo con `turno_original_id` / 200 + `duplicado` | 409 `TURNO_NO_REPROGRAMABLE` / `TURNO_SOLAPADO` |
| `crearBloqueo(datos)` | 201 bloqueo | 400 rango inválido, 403 (ASISTENTE), 404 |
| `obtenerDisponibilidad` / `obtenerPrestaciones` / `obtenerPacientes` / `obtenerProfesionales` / `obtenerBloqueos` | listas | 400/403 según aplique |

El `409` de solapamiento incluye la propiedad `conflicto` con el turno en disputa (mismo patrón que C-10 D1) para que la vista muestre «cuál pisa a cuál» (US-002). *Por qué espejar tan exhaustivamente:* cualquier divergencia hoy es un bug latente de la migración a C-10; el spec de C-10 es la fuente y se revisa al implementar.

### D3 — Regla dura 12: el mock es el «servidor» de esta fase; la vista no valida solapamiento

**Elegido:** toda decisión de dominio (solapamiento, horario/bloqueo, máquina de estados, idempotencia, rol para sobreturno/bloqueo) vive **detrás de `ApiAgenda`**, exactamente donde vivirá en el servidor de C-10. La vista solo: pide, muestra el resultado y pinta el error que llega. El mock, además, reproduce los rechazos (409/403/400) para que la UI los tenga que manejar desde ya.

**Por qué:** la regla dura 12 prohíbe validar disponibilidad/solapamiento solo en el frontend; si la vista tuviera un `haySolapamiento()`, estaríamos enseñando el patrón prohibido y ocultando el409 real. *Descartado:* (a) pre-filtrar en la vista los huecos ocupados antes de enviar — es una segunda autoridad que diverge del servidor; la vista puede **sugerir** horarios desde `obtenerDisponibilidad` (dato del servidor/mock) pero nunca **veto** propio; (b) «deshabilitar botón si solapa» — también validación client-side disfrazada.

**Consecuencia documentada (pendiente):** la verificación de RN-01 contra el **servidor real** es de C-10; en este change queda una tarea de integración **sin marcar**: «verificar los 5 US contra la API real de C-10 cuando exista».

### D4 — Fixtures mock en memoria, sembradas desde la seed del dominio

**Elegido:** `mock/fixtures.ts` declara datos deterministas alineados a `04_modelo_de_datos.md` y a la seed `V002` de C-02: ~6 prestaciones (nombre, `duracion_min`, precio), ~4 profesionales con `HorarioProfesional` L-V 09:00-18:00, ~12 pacientes (nombre, DNI, teléfono), turnos de ejemplo en estados variados (RESERVADO/CONFIRMADO/ATENDIDO/AUSENTE/CANCELADO) y un bloqueo de referencia. El estado derivado (turnos creados, bloqueos, transiciones) vive en un store **en memoria** del módulo, que se resetea al recargar la página.

**Por qué:** determinismo para el walkthrough (mismo arranque siempre), cero dependencias y sin datos en `localStorage` (nada que robar ni staleness; la sesión real no se mezcla). *Descartado:* persistencia en `localStorage` — innecesaria para la demo y crea datos huérfanos al cambiar de fuente; si el walkthrough la pidiera, es un cambio local de D4 sin tocar specs.

### D5 — Idempotencia: reutilizar `api-client/idempotencia.ts`, clave viajando en el DTO

**Elegido:** el alta usa el mismo mecanismo que `cliente-api.enviarIdempotente` (D5 de C-07): la vista/servicio de pantalla llama `obtenerClave('turno-crear')` **una vez** por operación, envía `clave_externa` en el DTO a `ApiAgenda.crearTurno`, y `liberarClave('turno-crear')` solo tras éxito; ante `TypeError`/error de red reintenta con la **misma** clave. El mock guarda `clave_externa → turno` y, ante un reintento, devuelve el turno existente con `duplicado = true` **sin re-ejecutar** validaciones (espejo de D4 de C-10).

**Por qué:** reutiliza la infraestructura ya testeada de C-07 en lugar de duplicar la lógica de clave; la clave llega al adaptador como dato, igual que llegará al backend. *Descartado:* clave generada dentro del mock (rompería el reintento si el mock se cambia por el REST); clave por payload (descartada en C-07 D5).

### D6 — Errores: el mock lanza `ErrorApi` igual que `cliente-api`

**Elegido:** el mock construye `ErrorApi(status, detail, codigo)` (de `api-client/errores.ts`) con el `ProblemDetail` que C-10 devolvería; las vistas usan `mensajeDeError(error)` y distinguen por `codigo` (patrón D4 de C-07: «las vistas deciden por código, nunca por mensaje»). Así el manejo de 409/403/400 en la UI es idéntico hoy y con la API real.

### D7 — Grilla de agenda sin framework: CSS posicionado + mobile-first

**Elegido:** la vista diaria renderiza una columna de horas y tarjetas de turno posicionadas por `top`/`height` derivados de `fecha_hora_inicio`/`fecha_hora_fin` (porcentaje del rango de la jornada, configurable); la semanal usa 7 columnas en ≥768px y **días apilados** (secciones por día) en móvil; bloqueos como franjas con motivo; colores por estado desde las variables CSS de `shared/estilos.css`. Se registra en `main.ts` reemplazando el renderer placeholder de `#/agenda` (una línea, D9 de C-07); roles `[ADMIN, ASISTENTE]` ya declarados en `shared/navegacion.ts`.

*Descartado:* librería de calendario (regla 1), `<table>` de horas para la vista diaria (complica el posicionamiento por duración variable), scroll horizontal semanal en móvil (rompe el criterio mobile-first de US-001).

### D8 — Alta de turno: duración derivada informada, paciente inline provisorio

**Elegido:** el formulario muestra el fin calculado (`inicio + duracion_min` de la prestación elegida, dato de `obtenerPrestaciones`) como **información**, no como validación propia; la selección de paciente es un campo de búsqueda sobre `obtenerPacientes` (lista filtrada en el cliente sobre el mock) con nota de reemplazo futuro por `components/paciente-selector` de C-08 — la interfaz `ApiAgenda.obtenerPacientes` es la que C-08/la API real terminará implementando de otra forma.

### D9 — Transiciones y sobreturno: acciones derivadas de la máquina + rol; el rechazo manda

**Elegido:** la tarjeta de turno ofrece solo las transiciones válidas según la máquina de C-10 D6 (UX: no mostrar botones inválidos) y el mock las rechaza igualmente con 409 `TRANSICION_INVALIDA` (defensa de la fuente). El flag de sobreturno y el control de bloqueo se habilitan solo si `obtenerEstadoSesion().usuario?.rol === 'ADMIN'` (denegación visual, D8 de C-07); el mock reproduce el 403 `ACCESO_DENEGADO` para ASISTENTE, de modo que la vista ya maneje el caso que el servidor real emitirá. La autoridad sigue siendo el servidor (RN-30) — la habilitación por rol es UX.

## Risks / Trade-offs

- [**El mock diverge del contrato real de C-10**] → D2 espeja `specs/agenda-turnos/spec.md` + D1 de C-10 y `tasks.md` deja la tarea «verificar contra la API real» **pendiente sin marcar**; al integrar, la divergencia se caza con esa verificación, no con una reescritura (la interfaz es el contrato único).
- [**Falsa sensación de «US verificados»**] → la propuesta documenta como *known limitation* que la verificación de este change es build/lint + walkthrough con mock; el checkbox de CHANGES.md no se cierra con la integración pendiente incumplida.
- [Regla dura 12: sin servidor real, RN-01 no está probada en este change] → aceptado y explícito: el mock implementa la misma regla que D3 de C-10 (`[inicio, fin)` sobre `RESERVADO|CONFIRMADO`, turnos contiguos permitidos) como **especificación ejecutable provisional**; la prueba atómica real (transacción + carrera) es de C-10.
- [Walkthrough requiere backend para login] → la sesión es real (C-03 ya verificado en E2E de C-07); el walkthrough levanta `bootRun` + `npm run dev` con `VITE_AGENDA_FUENTE=mock`. *Alternativa descartada:* mock de sesión — duplicaría el flujo de auth ya cubierto y ensuciaría el alcance.
- [Estado mock en memoria: recargar la página pierde los cambios del walkthrough] → aceptado para la demo; si se necesita persistencia, se agrega localmente en D4 sin tocar specs.
- [Grilla semanal con muchos turnos en móvil] → días apilados (D7); si el contenido crece, el ajuste es de CSS.
- [Acoplamiento de tipos entre `ApiAgenda` y el futuro DTO de C-10] → los tipos viven en el paquete del adaptador (no en `shared/`), de modo que el swap real no rompa a otros consumidores de `shared/`.

## Migration Plan

1. Implementar solo en `frontend/` (vista, componentes, paquete `services/agenda/`, registro en `main.ts`, estilos y `vite-env.d.ts`); sin backend ni migraciones.
2. Verificación local: `cd frontend && npm run build && npm run lint && npm run format:check` (reglas 14/16: bajo instrucción del usuario en la fase de implementación) + `openspec validate --strict --changes c-11-agenda-ui`.
3. Walkthrough en navegador con el usuario: backend arriba (login real) + Vite dev + fuente mock → los 5 US sobre fixtures.
4. **Futuro (tarea pendiente, no incluida):** cuando C-10 exista, escribir `mock → api` (adaptador REST delgado sobre `cliente-api`), cambiar `VITE_AGENDA_FUENTE` por defecto a `api` y re-correr los 5 US contra la API real.
5. Rollback: revertir los archivos de `frontend/` (no hay datos ni contratos de backend que revertir).

## Open Questions

- **Default de `VITE_AGENDA_FUENTE` al llegar C-10**: hoy `mock`; el cambio a `api` como default se decide en la tarea de integración (no altera specs ni este desglose).
- **Persistencia del mock entre recargas**: resuelto a favor de memoria volátil (D4); se reabre solo si el walkthrough la pide.
- **Reemplazo por `paciente-selector` de C-08**: cuando C-08 exista, la vista cambia el componente inline sin tocar `ApiAgenda` — coordinación pendiente, no cambia este plan.
