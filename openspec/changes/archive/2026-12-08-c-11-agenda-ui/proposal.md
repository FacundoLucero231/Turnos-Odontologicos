# Proposal

## Why

C-07 dejó el shell del frontend casi cerrado (19/21 tareas: router hash, cliente API con sesión/errores/idempotencia, login, layout por rol y estilos compartidos), pero la sección `#/agenda` sigue siendo un placeholder: hoy no se puede **ver la agenda** ni **pedir un turno** desde la UI. C-11 es el primer change de UI funcional del camino de la Fase 1a (GATE 6) y su dependencia original `C-10 agenda-turnos-api` **todavía no existe** (pendiente, 0/28 tareas); el operador aprobó el camino «ver ya con mocks»: entregar las vistas de agenda y el alta de turno sobre un **adaptador de datos en navegador** que emula el contrato futuro de C-10, de modo que la pantalla sea demostrable hoy y el paso a la API real sea un cambio de cableado, no una reescritura.

## What Changes

- **Vista de agenda autenticada** (`views/agenda`): vista diaria y semanal con turnos posicionados por hora, filtro por profesional, colores/etiquetas por estado de turno y bloqueos de franja visibles; responsivo mobile-first (US-001).
- **Formulario de creación de turno** (US-002): selección de paciente (búsqueda en lista — provisorio, ver abajo), prestación con **duración derivada** (`Prestacion.duracion_min`, RN-02), profesional y horario; al crear, el turno aparece en la agenda.
- **Rechazo 409 de solapamiento visible**: ante un `409 TURNO_SOLAPADO` de la fuente de datos, la vista muestra el error y **el turno en conflicto** (horario, paciente, profesional), sin crear el turno (US-002, RN-01, Flujo 3).
- **Idempotencia ante doble envío**: el alta reutiliza la `clave_externa` de la operación mientras esté pendiente (patrón `cliente-api.enviarIdempotente` de C-07); un reintento/doble click devuelve el turno existente con `duplicado = true` y la vista lo informa en lugar de duplicar (RN-13, regla dura 4).
- **Formulario de bloqueo de franja** con motivo, visible solo para ADMIN (US-003, RN-03): el bloqueo aparece en la agenda y excluye huecos de disponibilidad sin alterar turnos existentes.
- **Transiciones de estado y reprogramación** sobre un turno seleccionado, según la máquina de estados (RN-08) y con aviso de trazabilidad al turno original en la reprogramación (US-004, RN-11); transición inválida → `409 TRANSICION_INVALIDA` visible, turno intacto.
- **Sobreturno (US-005)**: el control de sobreturno es **operable solo para ADMIN** en la UI (RN-04) y el mock reproduce el `403 ACCESO_DENEGADO` del servidor para ASISTENTE; el turno creado queda marcado visualmente como sobreturno.
- **Adaptador de datos de agenda intercambiable** (desviación aprobada por el operador): una interfaz `ApiAgenda` con implementación **mock** (fixtures en navegador) que emula el contrato futuro de C-10 — `GET /api/turnos`, `GET /api/turnos/disponibilidad`, `GET /api/turnos/prestaciones`, `POST /api/turnos` con detección de solapamiento → `409 ProblemDetail` `TURNO_SOLAPADO` + turno en conflicto, `clave_externa` idempotente (`200 duplicado = true`), `POST /api/bloqueos`, `PATCH /api/turnos/{id}/estado`, `POST /api/turnos/{id}/reprogramar` — seleccionada por variable de entorno/config; migrar a C-10 = implementar el adaptador REST con `cliente-api` y cambiar la selección.
- **Selección de paciente inline**: lista/búsqueda simple sobre pacientes mock dentro del formulario de alta (US-002), **provisoria**: será reemplazada por `components/paciente-selector` cuando C-08 exista.
- **Sin validación propia de solapamiento (regla dura 12 / RN-01)**: la vista **NUNCA** decide sola si dos turnos se pisan; la decisión la emite la fuente de datos (en este change, el adaptador mock juega el rol de servidor; la validación **atómica real** llega con C-10). La verificación de los 5 US contra la API real de C-10 queda **diferida** (pendiente explícito en `tasks.md`, sin marcar).
- **Sin breaking changes**: no se modifica backend ni APIs existentes; se reemplaza el placeholder `#/agenda` de C-07 y se agregan archivos de frontend.

## Capabilities

### New Capabilities

- `agenda-ui`: comportamiento visible de la agenda autenticada — consulta diaria/semanal por profesional, alta de turno con duración derivada de la prestación, superficie de errores 409 de solapamiento con el turno en conflicto, alta idempotente ante doble envío, bloqueos de franja, transiciones/reprogramación de estado y sobreturno restringido al ADMIN, todo consumiendo un contrato de datos de agenda intercambiable (mock hoy, API de C-10 mañana).

### Modified Capabilities

- Ninguna. `frontend-shell` (delta de C-07) ya prevé en su D9 el reemplazo de placeholders por cada change que entregue su vista; C-11 registra su renderer en la ruta ya existente sin alterar ningún requisito del shell.

## Impact

- **Código frontend**: nuevo `frontend/src/views/agenda*` (vista diaria/semanal + formularios), piezas en `frontend/src/components/` (turno en la grilla, formulario de alta, aviso de conflicto), nuevo paquete de adaptador (p. ej. `frontend/src/services/agenda/` con la interfaz `ApiAgenda`, la implementación `mock` y sus fixtures: turnos, pacientes, profesionales, prestaciones, horarios, bloqueos), estilos mobile-first agregados a `shared/estilos.css` (o CSS de la vista importado desde ella); registro/reemplazo del placeholder de `#/agenda` en `main.ts`.
- **APIs**: ninguna consumida ni modificada en runtime — el contrato espejo es el de C-10 (`GET/POST /api/turnos`, `disponibilidad`, `prestaciones`, `bloqueos`, `PATCH estado`, `reprogramar`) para que el swap sea fiel.
- **Backend**: sin cambios.
- **Dependencias npm**: ninguna nueva (`package.json` sin `dependencies`, DD-01 / regla 1).
- **Cumplimiento**: regla 1 (stack sin frameworks), **regla 12** (anti-solapamiento en el servidor — aquí jugado por el adaptador mock y diferido a C-10), reglas 13/14 (sin commits ni builds/tests no solicitados), regla 15 (`any` prohibido, `tsconfig` estricto, camelCase), regla 16 (Prettier/ESLint al cierre); RN-01, RN-02, RN-03, RN-04, RN-08, RN-11, RN-13.
- **Roadmap**: dependencias originales `C-07` (en curso, 19/21 — el shell base ya existe) y `C-10` (**no existe**, 0/28); desviación aprobada «ver ya con mocks» permite avanzar sin bloquear en GATE 6.
- **Pendiente / known limitation**: la verificación de los **5 US contra la API real de C-10 queda diferida** hasta que C-10 exista; la verificación de este change es build/lint/format en verde + walkthrough en navegador con datos mock (sin backend). El cambio a la API real y su re-verificación E2E son una tarea posterior, explícitamente pendiente en `tasks.md`.
