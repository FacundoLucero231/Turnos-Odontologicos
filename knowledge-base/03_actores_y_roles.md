# Actores y Roles

## Actores del sistema

| Actor | Descripción | Verbo principal | Cómo interactúa |
|---|---|---|---|
| **Odontólogo / Administrador** | Dueño o responsable del consultorio. **Administra** el sistema (usuarios, configuración, agenda general) y **atiende** a los pacientes en la clínica. Puede haber más de uno en el consultorio, pero la cuenta la administra este rol. | **Administrar** | App web autenticada: configura agenda, prestaciones y bloqueos; gestiona fichas clínicas; aprueba presupuestos; ve reportes; gestiona usuarios y permisos. |
| **Asistente** | Personal de apoyo en clínica. Apoya en la operación diaria del consultorio sin sustituir la responsabilidad clínica del odontólogo. | **Apoyar** | App web autenticada con permisos acotados: gestiona turnos y fichas operativas, confirma pacientes, da seguimiento. |
| **Paciente** | Persona que asiste al consultorio o desea reservar. **No necesita cuenta ni login** para reservar. | **Reservar** | Web pública (reserva online 24/7) + link tokenizado de autogestión (confirmar / cancelar / reprogramar su turno) recibido por WhatsApp/email. |

> **Suposición:** el paciente no tiene cuenta de usuario con contraseña en el MVP; su identificación en la autogestión se hace por link tokenizado (y opcionalmente verificación por DNI/email). Alternativa (cuenta de paciente con login) queda como pregunta abierta P2.

### Rol que NO existe: recepcionista

**Decisión explícita del usuario (P3): no hay rol recepcionista.** A diferencia del estándar del mercado argentino (donde «recepción» es un perfil estándar — ver `docs/discovery/informe-discovery.md` §C.1), este sistema se diseña para consultorios donde:

- el **odontólogo/administrador** administra y atiende, y
- el **asistente** apoya en clínica.

Esto simplifica el RBAC a **3 actores** con permisos de rol→permisos simples, acorde al objetivo de velocidad de entrega. Si en el futuro un consultorio real necesita un perfil de recepción puro, se evaluará como evolución (ver `10_preguntas_abiertas.md`).

## RBAC — Matriz de permisos

Esquema **simple rol → permisos** (confirmado por el usuario). Permisos por recurso: **C**rear · **R**ead (ver) · **U**pdate (modificar) · **D**elete (eliminar) · **X** = sin acceso.

| Recurso | Odontólogo / Administrador | Asistente | Paciente (sin login) |
|---|---|---|---|
| **Turno** (crear, modificar estados, bloqueos) | C R U D | C R U | R (solo los suyos, vía link) · confirmar/cancelar/reprogramar (autogestión) |
| **Reserva online** (turno vía link público) | C R U D (gestión) | C R U | **C** (público, sin autenticación) |
| **FichaClínica** (ficha, odontograma, evoluciones, adjuntos) | C R U D | C R U (evoluciones y datos operativos) — **acceso auditado** | X (sin acceso) |
| **Presupuesto** | C R U D | C R | X |
| **MovimientoCaja** (señas, cobros, cuenta corriente) | C R U D | **X** (sin acceso — resuelto: caja es solo del Odontólogo/Administrador, ver PQ-04) | X |
| **Facturación ARCA** (comprobantes) | C R | X | R (solo su comprobante, vía link — *Suposición*) |
| **Usuario** (altas, bajas, roles) | C R U D | X | X |
| **Reportes / panel** | R | R (agendamiento) — *Suposición* | X |
| **Auditoría / log de accesos** | R (solo lectura; el log es **append-only** para todos, incluido el admin) | X | R (solo accesos a su propia ficha — *Suposición*, fase 2: QR con historial) |
| **Configuración del consultorio** (prestaciones, horarios, parámetros) | C R U D | X | X |

****Aclaración de alcance (decisión del operador, 2026-12-06)**:

- El **catálogo de prestaciones** se expone además en **solo lectura** a **ADMIN y ASISTENTE** vía `GET /api/prestaciones` (amparado en el permiso **R** del recurso *Turno*), porque US-002 habilita al Asistente a crear turnos y la duración se deriva de la prestación (RN-02). Cualquier **escritura** (POST/PUT) sigue **X** para el Asistente: alta/edición de prestaciones, horarios y parámetros = solo ADMIN. Las rutas `POST/PUT /api/prestaciones`, `/api/horarios`, `/api/parametros` son las de *Configuración*; la **lectura** no se sirve bajo `/api/turnos/...` para no colisionar con `GET /api/turnos/{id}`.
- **Sin UI de configuración en el MVP**: `C-06 agenda-config` es API-only; la vista queda como futuro (no se agrega change al roadmap).
- **Recurso *Paciente* (C-05, decisión 2026-12-08)**: la matriz no tiene una fila *Paciente* propia (los datos demográficos de `/api/pacientes`). Se aplican las celdas de *FichaClínica*, que es lo que esta KB describe como «gestiona fichas»: **ADMIN C R U D · Asistente C R U · Paciente X**. La **baja lógica** (`DELETE`) y la **reactivación** (`POST /api/pacientes/{id}/reactivar`) cuentan como acción **D** ⇒ solo ADMIN. Una futura restricción clínica (RN-20) puede separar la fila sin tocar los datos clínicos.

Reglas transversales del RBAC:**

- **RN (auditoría)**: todo acceso a **FichaClínica** y todo cambio de estado de **Turno** y **MovimientoCaja** genera registro append-only en el audit trail (quién, qué, cuándo). *Decisión confirmada: auditoría desde el MVP.*
- **RN (idempotencia)**: las operaciones de cobro y creación de turno aceptan clave de idempotencia para evitar duplicados (reintentos de red, doble click, reenvío de webhook).
- **RN (separación clínica)**: el Asistente puede operar fichas, pero las decisiones clínicas (diagnóstico, odontograma definitivo) competen al Odontólogo. *Suposición:* el nivel exacto de edición del asistente en el odontograma se define en `05_reglas_de_negocio.md`.

## Rutas públicas (sin autenticación)

Accesibles por cualquier visitante, según el MVP §D.3 (reserva online 24/7):

- `GET /reserva` — página pública de reserva (elección de prestación, duración, disponibilidad).
- `GET /api/reservas/disponibilidad` — consulta de cupos disponibles.
- `POST /api/reservas` — creación de turno desde el paciente (con datos mínimos de contacto).
- `GET /turno/{token}` — vista de autogestión del paciente (confirmar / cancelar / reprogramar) por link tokenizado enviado en el recordatorio.
- `POST /turno/{token}/confirmar` · `POST /turno/{token}/cancelar` · `POST /turno/{token}/reprogramar` — acciones de autogestión.

**Suposición:** la reserva pública está protegida contra abuso con medidas ligeras (rate limiting, captcha opcional, validación de datos); no requiere login porque es imprescindible del MVP («turnos online 24/7 por link»).

**No público**: fichas clínicas, caja, facturación, reportes y administración — siempre autenticado + RBAC + auditoría de acceso.
