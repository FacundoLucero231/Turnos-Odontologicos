# Modelo de Datos

> Base de datos: **PostgreSQL 16** (ver `02_descripcion_general.md`). Este documento describe el modelo lógico mínimo del MVP; el DDL físico puede variar en implementación sin romper estas reglas.
> Convención: PK = clave primaria, FK = clave foránea, UQ = restricción única. Todo registro sensible sigue la **Ley 25.326** (ver `05_reglas_de_negocio.md`, dominio Seguridad).

## Dominios

| Dominio | Descripción | Fase |
|---|---|---|
| **Identidad y acceso** | Usuarios del consultorio, autenticación y roles (RBAC). | 1a |
| **Agenda** | Profesionales, disponibilidad, bloques, prestaciones y turnos. | 1a |
| **Pacientes** | Ficha administrativa del paciente (datos de contacto, DNI, cobertura). | 1a |
| **Clínica** | Ficha clínica: anamnesis, odontograma FDI, evoluciones, adjuntos. | 1a |
| **Automatización** | Recordatorios y confirmaciones hacia el paciente. | 1a |
| **Caja** | Movimientos de caja, señas, cobros y cuenta corriente. | 1b |
| **Presupuestos** | Presupuestos con líneas, planes de pago y avance financiero. | 1b |
| **Auditoría** | Registro de actividad append-only (accesos y cambios sensibles). | 1a |

## ERD (Entity Relationship Diagram)

```mermaid
erDiagram
    Usuario ||--o{ Turno : "crea_gestiona"
    Usuario ||--o{ AuditoriaLog : "genera"
    Paciente ||--o{ Turno : "tiene"
    Paciente ||--o| FichaClinica : "posee_1a1"
    Paciente ||--o{ Presupuesto : "recibe"
    Paciente ||--o{ MovimientoCaja : "cuenta_corriente"
    Profesional ||--o{ Turno : "atiende"
    Profesional ||--o{ HorarioProfesional : "define"
    Profesional }o--|| Usuario : "es_usuario"
    Prestacion ||--o{ Turno : "programa"
    Turno ||--o{ Recordatorio : "genera"
    Turno ||--o{ MovimientoCaja : "origina"
    Presupuesto ||--o{ MovimientoCaja : "paga"
    FichaClinica ||--o{ Evolucion : "registra"
    FichaClinica ||--o{ OdontogramaEstado : "versiona"
    BloqueoAgenda }o--|| Profesional : "bloquea"
```

Relaciones no dibujadas por legibilidad:

- `AuditoriaLog` referencia (polimórficamente) a `recurso` + `recurso_id` (Turno, MovimientoCaja, FichaClinica, etc.).
- `Turno.sillón/box` es un valor de configuración (parámetro del consultorio), no una entidad en el MVP. **Suposición:** sillón se modela como columna de texto/código en `Turno`; si se necesita historial propio, promoverse a entidad en fase posterior.

## Entidades

### Usuario
- Atributos: `id` (PK), `email` (UQ, not null), `password_hash` (not null), `nombre`, `rol` (`ADMIN` | `ASISTENTE`, not null), `activo` (boolean), `ultimo_acceso` (timestamp), `creado_en`.
- Relaciones: 1:N → `Turno` (creador/gestor), N:1 desde `Profesional` (un usuario con rol ADMIN puede ser también profesional; el rol de negocio es «Odontólogo/Administrador»).
- Constraints: `rol` sólo admite los valores del enum; bajas son lógicas (`activo=false`), nunca borrado físico de usuarios que tengan turnos o auditoría asociada.
- Índices: `email` (lookup de login).
- **Nota**: no existe `Usuario` de tipo paciente — el paciente no tiene login (ver `03_actores_y_roles.md` y PQ-09).

### Paciente
- Atributos: `id` (PK), `nombre`, `apellido`, `dni` (índice; **Suposición:** UQ por consultorio), `telefono` (WhatsApp), `email`, `fecha_nacimiento`, `obra_social` (texto libre o referencia a catálogo), `nro_afiliado`, `consentimiento_datos` (boolean + fecha, Ley 25.326), `creado_en`, `actualizado_en`.
- Relaciones: 1:1 → `FichaClinica`; 1:N → `Turno`, `Presupuesto`, `MovimientoCaja`.
- Constraints: datos de contacto obligatorios para poder enviar recordatorios (**Suposición:** al menos `telefono` o `email`).
- Índices: `dni`, `apellido` (búsqueda en recepción/clínica), trigram sobre `nombre` (búsqueda parcial — *Suposición*).

### Profesional
- Atributos: `id` (PK), `usuario_id` (FK → Usuario, UQ), `matricula`, `especialidad` (**Suposición:** texto; sin nomenclador obligatorio), `activo`.
- Relaciones: 1:N → `Turno`, `HorarioProfesional`, `BloqueoAgenda`.
- **Nota**: la agenda es multi-profesional (estándar de mercado, `discovery` §C.1); el MVP admite uno o varios profesionales en el mismo consultorio.

### HorarioProfesional
- Atributos: `id` (PK), `profesional_id` (FK), `dia_semana` (0–6), `hora_inicio`, `hora_fin`, `vigente_desde`, `vigente_hasta` (opcional).
- Relaciones: N:1 → `Profesional`.
- Constraints: solapamiento de horarios del mismo profesional prohibido (validación de aplicación, ver RN de agenda).
- **Suposición:** los horarios son semanales recurrentes con vigencia; no se modelan feriados como entidad separada en el MVP (feriados = `BloqueoAgenda` cargado a mano).

### BloqueoAgenda
- Atributos: `id` (PK), `profesional_id` (FK), `fecha`, `hora_inicio`, `hora_fin`, `motivo` (texto), `creado_por` (FK → Usuario), `creado_en`.
- Relaciones: N:1 → `Profesional`.
- Constraints: un bloqueo vuelve indisponible la franja para reservas nuevas; no modifica turnos ya existentes (esos se cancelan/reprograman explícitamente).

### Prestacion
- Atributos: `id` (PK), `nombre`, `duracion_min` (not null), `precio` (decimal, opcional), `requiere_presupuesto` (boolean), `activa`.
- Relaciones: 1:N → `Turno`; 1:N → líneas de `Presupuesto`.
- **Suposición:** las duraciones y precios los carga el admin (seed data base, ver abajo); son configurables, no hardcodeadas (PQ-07).

### Turno
- Atributos: `id` (PK), `paciente_id` (FK), `profesional_id` (FK), `prestacion_id` (FK), `fecha_hora_inicio` (timestamp), `fecha_hora_fin` (calculado: inicio + duración de la prestación), `sillon` (texto/código, opcional), `estado` (enum, ver máquina abajo), `origen` (`ADMIN` | `PUBLICO` | `LISTA_ESPERA`), `token_autogestion` (UQ, aleatorio), `token_expira` (timestamp), `clave_externa` (UQ, opcional — idempotencia de creación), `notas`, `creado_por` (FK → Usuario, nullable si es reserva pública), `creado_en`, `actualizado_en`.
- Relaciones: N:1 → `Paciente`, `Profesional`, `Prestacion`; 1:N → `Recordatorio`, `MovimientoCaja`.
- Constraints:
  - **Solapamiento prohibido** por profesional (y por sillón si se usa) — validación atómica en creación/edición (RN de agenda).
  - `token_autogestion` con alta entropía y expiración; un token remite a un único turno.
  - `clave_externa` única para creación idempotente (reintentos, doble click).
- Índices: `(profesional_id, fecha_hora_inicio)` (vista de agenda), `(paciente_id, fecha_hora_inicio)` (historial), `(estado, fecha_hora_inicio)` (consultas de pendientes).

**Máquina de estados del Turno** (propuesta, coherente con los estados estándar de `discovery` §C.1):

```mermaid
stateDiagram-v2
    [*] --> Reservado: creación (admin o reserva pública)
    Reservado --> Confirmado: confirmación (paciente o admin)
    Reservado --> Cancelado: cancelación (paciente/admin/bloqueo)
    Reservado --> Ausente: ventana de gracia vencida sin confirmar ni atender
    Confirmado --> Atendido: atención marcada por el clínico
    Confirmado --> Cancelado: cancelación
    Confirmado --> Ausente: no se presenta
    Confirmado --> Reservado: desconfirmación (reprogramación en curso) [Suposición]
    Atendido --> [*]
    Cancelado --> [*]
    Ausente --> Reservado: recuperación / reasignación de cupo [Suposición]
    note right of Reservado
        Estados intermedios (p. ej. Reprogramado)
        se modelan como nuevo Turno con origen/referencia,
        no como estado final: [Suposición]
    end note
```

**Suposición:** «Reprogramado» se implementa como cancelación + creación de un turno nuevo (manteniendo trazabilidad), no como estado independiente; los estados del enum son `RESERVADO | CONFIRMADO | ATENDIDO | AUSENTE | CANCELADO`. Toda transición genera `AuditoriaLog`.

### FichaClinica
- Atributos: `paciente_id` (PK/FK → Paciente, 1:1), `anamnesis` (JSONB o texto estructurado: antecedentes, alergias, medicación, observaciones), `consentimiento_firmado` (boolean + fecha), `creado_en`, `actualizado_en`.
- Relaciones: 1:N → `Evolucion`, `OdontogramaEstado`.
- **Suposición:** anamnesis como JSONB flexible en el MVP (velocidad de entrega); migración a tablas normalizadas queda como evolución.

### OdontogramaEstado
- Atributos: `id` (PK), `paciente_id` (FK), `version` (incremental), `estado_dientes` (JSONB: diente FDI → estado/superficie), `registrado_por` (FK → Usuario), `registrado_en`.
- Relaciones: N:1 → `FichaClinica` (vía paciente).
- **Nota:** FDI permanente y temporal (estándar §C.1). Cada guarda es una versión → trazabilidad de quién modificó qué (diferenciador §C.2.5, ya cubierto por el audit trail del MVP).

### Evolucion
- Atributos: `id` (PK), `paciente_id` (FK), `fecha` (timestamp), `profesional_id` (FK → Profesional), `detalle` (texto), `adjuntos` (referencias a archivos: fotos/Rx), `creado_en`.
- Relaciones: N:1 → paciente.
- **Suposición:** los adjuntos se guardan como archivos con referencia en BD; cifrado en reposo según dominio Seguridad.

### Presupuesto *(fase 1b)*
- Atributos: `id` (PK), `paciente_id` (FK), `numero` (UQ, correlativo por consultorio), `estado` (`BORRADOR | ENVIADO | APROBADO | RECHAZADO | CANCELADO`), `total` (decimal), `moneda` (ARS), `vigencia_hasta`, `creado_por`, `creado_en`, `actualizado_en`.
- Relaciones: N:1 → `Paciente`; 1:N → líneas (`prestacion_id`, `cantidad`, `precio_unitario`, `subtotal`); 1:N → `PlanPago` (cuotas: monto, vencimiento, estado); 1:N → `MovimientoCaja`.
- **Suposición:** planes de pago simples (cuotas manuales), sin cálculo de intereses en el MVP.

### MovimientoCaja *(fase 1b)*
- Atributos: `id` (PK), `fecha` (timestamp), `tipo` (`SENA | COBRO | REEMBOLSO | AJUSTE`), `metodo` (`EFECTIVO | TRANSFERENCIA | TARJETA | MERCADO_PAGO`), `monto` (decimal, > 0), `paciente_id` (FK, nullable si es movimiento genérico de caja), `turno_id` (FK, opcional), `presupuesto_id` (FK, opcional), `clave_externa` (**UQ — idempotencia obligatoria**), `registrado_por` (FK → Usuario), `detalle`, `creado_en`.
- Relaciones: N:1 → `Paciente`, `Turno`, `Presupuesto`; N:1 → `Usuario` (quién registró).
- Constraints:
  - `clave_externa` UNIQUE: reintentos con la misma clave devuelven el movimiento existente, no crean duplicado (RN de caja).
  - Solo rol ADMIN crea/modifica (PQ-04 resuelta: el Asistente **no** tiene acceso).
  - Toda creación/modificación genera `AuditoriaLog`.
- Índices: `(fecha)` (cierre diario), `(paciente_id, fecha)` (cuenta corriente).

### Recordatorio
- Atributos: `id` (PK), `turno_id` (FK), `tipo` (`RECORDATORIO | CONFIRMACION | CANCELACION | LISTA_ESPERA`), `canal` (`WHATSAPP | EMAIL | SMS`), `estado` (`PENDIENTE | ENVIADO | ENTREGADO | FALLIDO | OPT_OUT`), `programado_para`, `enviado_en`, `respuesta_paciente` (opcional), `detalle_error`.
- Relaciones: N:1 → `Turno`.
- Índices: `(estado, programado_para)` (cola de envío).
- **Suposición:** cola interna con job programado; sin servicio externo de mensajería propio (ver integraciones en `02_descripcion_general.md`).

### AuditoriaLog *(append-only, desde el MVP)*
- Atributos: `id` (PK, monótono), `fecha` (timestamp con zona), `usuario_id` (nullable si es sistema/paciente público), `actor_tipo` (`USUARIO | PACIENTE_TOKEN | SISTEMA`), `accion` (p. ej. `LOGIN`, `FICHA_LEE`, `FICHA_EDITA`, `TURNO_ESTADO`, `CAJA_ALTA`, `EXPORTACION`), `recurso` (tabla), `recurso_id`, `ip` (opcional), `detalle` (JSONB antes/después resumido).
- Constraints: **sin UPDATE ni DELETE** — restricción a nivel de base de datos (privilegio revocado a la aplicación; ver RN de seguridad). Nadie, incluido el admin, puede alterar el log.
- Índices: `(recurso, recurso_id)`, `(fecha)`, `(usuario_id, fecha)`.
- **Nota:** el log contiene también accesos a fichas clínicas (trazabilidad exigida por Ley 25.326) y cambios de estado de turnos y cobros.

## Relaciones — resumen de cardinalidades

| Relación | Cardinalidad |
|---|---|
| Usuario → Turno (creador) | 1:N |
| Paciente → FichaClinica | 1:1 |
| Paciente → Turno / Presupuesto / MovimientoCaja | 1:N |
| Profesional → Turno / HorarioProfesional / BloqueoAgenda | 1:N |
| Prestacion → Turno | 1:N |
| Turno → Recordatorio | 1:N |
| Turno → MovimientoCaja | 1:N |
| Presupuesto → MovimientoCaja | 1:N |
| FichaClinica → Evolucion / OdontogramaEstado | 1:N |

## Multi-tenant (PQ-08 resuelta)

**Decisión (2026-12-04): single-tenant puro — el modelo NO incluye `tenant_id`.** Una cuenta por consultorio (decisión «no multi-tenant» confirmada) y **sin campo de aislamiento por tenant** en ninguna tabla ni query (Opción A, PQ-08 resuelta → DD-09). Si en el futuro aparece un uso multi-sede real, la migración tocaría todas las tablas y consultas (riesgo alto con datos de salud): costo aceptado documentado, reabriendo PQ-08 solo entonces. **Este documento refleja la decisión resuelta**: el modelo actual no tiene aislamiento por tenant, por diseño.

## Seed data inicial

Datos mínimos para arrancar (cargados por migración/seed, ajustables por el admin):

| Seed | Contenido | Origen |
|---|---|---|
| Usuario admin inicial | 1 usuario rol `ADMIN` con email/contraseña provisorios (cambio obligatorio en primer login — **Suposición**) | Migración |
| Roles | Enum `ADMIN`, `ASISTENTE` | Migración |
| Prestaciones base | Ej.: Control, Limpieza, Obturación, Extracción, Endodoncia, Ortodoncia (control) con duraciones típicas | **Suposición:** valores de ejemplo; PQ-07 — el admin los reconfigura |
| Horarios por defecto | Lunes a viernes 09:00–18:00, sábado 09:00–13:00 | **Suposición:** sin validación con piloto |
| Parámetros de agenda | Anticipación mínima, ventana de cancelación, tolerancia de gracia, horario de cierre de caja | **Suposición:** valores por defecto configurables (PQ-07) |
| Catálogo de obras sociales | Lista básica de obras sociales/prepagas argentinas | **Suposición:** carga manual inicial; nomenclador completo en fase posterior |
| Ficha de consentimiento | Texto de consentimiento de datos sensibles (Ley 25.326) versionado | Legal — **Suposición:** redacción inicial a revisar con asesor |
