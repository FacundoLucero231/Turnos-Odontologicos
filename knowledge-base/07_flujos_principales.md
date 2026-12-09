# Flujos Principales

Cada flujo se documenta extremo a extremo entre actores, frontend, API y base de datos. Los diagramas usan Mermaid (`sequenceDiagram`). Fases: **1a** (agenda, automatización, clínica, seguridad) y **1b** (caja, presupuestos) — ver `06_funcionalidades.md`.

---

## Flujo 1: Autenticación de profesional (fase 1a)

**Disparador**: profesional quiere acceder a la app del consultorio.
**Actor**: Odontólogo/Administrador o Asistente.

**Pasos**:
1. Frontend muestra el formulario de login (`/login`).
2. Usuario envía email + contraseña → `POST /api/auth/login`.
3. Backend valida credenciales (hash, usuario activo), crea sesión/token con expiración.
4. Backend responde con token + rol; el frontend guarda la sesión y navega según rol.
5. Cada petición posterior envía el token; el backend autoriza contra la matriz RBAC (denegación por defecto, RN-30) y registra accesos sensibles en `AuditoriaLog` (RN-31).

```mermaid
sequenceDiagram
    actor P as Profesional (admin/asistente)
    participant F as Frontend (TS vanilla)
    participant A as API Spring Boot
    participant DB as PostgreSQL

    P->>F: ingresa email y contraseña
    F->>A: POST /api/auth/login
    A->>DB: SELECT usuario WHERE email
    DB-->>A: usuario + password_hash + rol
    A->>A: verifica hash, usuario activo, rate limit
    A->>DB: INSERT AuditoriaLog (LOGIN)
    A-->>F: token + rol
    F->>P: sesión iniciada (vista según rol)
    loop cada petición autenticada
        F->>A: request + Authorization: Bearer
        A->>A: valida token + RBAC (RN-30)
    end
```

**Casos de error**:
- Credenciales inválidas / usuario inactivo → 401/403 con mensaje genérico (sin revelar si el email existe); reintento limitado (RN-33).
- Token expirado → 401; el frontend redirige a login.
- Intento de acceso a recurso sin permiso → 403 (denegación por defecto) y, si es recurso sensible, auditoría del intento.

---

## Flujo 2: Reserva pública del paciente → confirmación → recordatorio → atención (fase 1a)

**Disparador**: paciente abre el link público de reserva (24/7, sin login).
**Actor**: Paciente (público) + sistema.

**Pasos**:
1. Paciente entra a `GET /reserva`, elige prestación → el frontend consulta disponibilidad (`GET /api/reservas/disponibilidad`) respetando horarios, bloqueos y anticipación mínima (RN-05, RN-06).
2. Paciente selecciona cupo y completa datos mínimos de contacto → `POST /api/reservas` con `clave_externa` (idempotencia, RN-13).
3. API valida solapamiento atómicamente (RN-01) y crea `Turno` en estado `RESERVADO` (origen `PUBLICO`) + token de autogestión.
4. Se agenda un `Recordatorio` (RN-14) y se envía la confirmación de reserva al paciente **por email** (canal de la Fase 1a — PQ-01 resuelta 2026-12-02) con el link tokenizado.
5. Recordatorio automático antes del turno (24 h, **Suposición**), enviado **por email en Fase 1a** (PQ-01 resuelta) → el paciente puede confirmar/cancelar/reprogramar por link (`POST /turno/{token}/confirmar|cancelar|reprogramar`, RN-18).
6. El día del turno, el clínico marca `ATENDIDO` (o el sistema marca `AUSENTE` según RN-10); toda transición se audita.

```mermaid
sequenceDiagram
    actor Pa as Paciente (público)
    participant F as Frontend público
    participant A as API Spring Boot
    participant DB as PostgreSQL
    participant W as Email (canal Fase 1a)

    Pa->>F: GET /reserva, elige prestación
    F->>A: GET /api/reservas/disponibilidad
    A->>DB: horarios + bloqueos - turnos ocupados
    A-->>F: cupos disponibles
    Pa->>F: selecciona cupo + datos de contacto
    F->>A: POST /api/reservas (clave_externa)
    A->>A: valida solapamiento (RN-01) e idempotencia (RN-13)
    A->>DB: INSERT Turno (RESERVADO, token) + AuditoriaLog
    A->>DB: INSERT Recordatorio (PENDIENTE)
    A-->>F: turno creado + link de autogestión
    A->>W: envía confirmación de reserva
    W-->>Pa: mensaje con link tokenizado
    Note over A,W: T-24h (Suposición): recordatorio automático
    Pa->>A: POST /turno/{token}/confirmar
    A->>DB: Turno → CONFIRMADO + AuditoriaLog
    Note over Pa,A: alternativas: cancelar / reprogramar (RN-05, RN-11)
    A->>W: notificación de cambio al consultorio
    Note over A,DB: día del turno: ATENDIDO por el clínico o AUSENTE (RN-10)
```

**Casos de error**:
- Cupo ya ocupado (condición de carrera) → rechazo con disponibilidad refrescada; el paciente reintenta con otra franja.
- Envío de mensaje fallido → `Recordatorio` en estado `FALLIDO`, turno intacto y visible en panel (RN-15); en Fase 1a el canal es **email** (PQ-01 resuelta) y no hay otro canal alternativo (RN-17 queda para cuando vuelva el WhatsApp en fase posterior).
- Token inválido/expirado → 404/410 con aviso para solicitar ayuda al consultorio (sin login).
- Datos de contacto insuficientes → validación impide crear la reserva (**Suposición:** teléfono o email obligatorio).

---

## Flujo 3: Gestión de agenda por administración (crear / bloquear / sobreturno) (fase 1a)

**Disparador**: consulta telefónica o presencial, o necesidad de bloquear una franja.
**Actor**: Odontólogo/Administrador (y Asistente para crear/modificar turnos dentro de su matriz).

**Pasos**:
1. Usuario autenticado abre la agenda → `GET /api/turnos?fecha=…&profesional=…`.
2. **Crear turno**: elige paciente/prestación/profesional/horario → `POST /api/turnos` con `clave_externa`; la API valida solapamiento (RN-01) y duración por prestación (RN-02), crea el turno y audita.
3. **Bloquear franja**: `POST /api/bloqueos` (solo ADMIN) → la franja desaparece de la disponibilidad pública sin tocar turnos existentes (RN-03).
4. **Sobreturno**: solo ADMIN puede forzar un turno fuera de disponibilidad (RN-04) → queda marcado y auditado.
5. Cambios de estado y reprogramaciones siguen la máquina de estados (RN-08) con auditoría.

```mermaid
sequenceDiagram
    actor Ad as Admin/Asistente
    participant F as Frontend (app autenticada)
    participant A as API Spring Boot
    participant DB as PostgreSQL

    Ad->>F: abre vista de agenda
    F->>A: GET /api/turnos (fecha, profesional)
    A->>DB: SELECT turnos por franja
    A-->>F: turnos + disponibilidad
    alt crear turno
        Ad->>F: paciente + prestación + horario
        F->>A: POST /api/turnos (clave_externa)
        A->>A: valida solapamiento (RN-01) + duración (RN-02)
        A->>DB: INSERT Turno + AuditoriaLog
    else bloquear franja (solo ADMIN)
        Ad->>F: fecha + rango + motivo
        F->>A: POST /api/bloqueos
        A->>DB: INSERT BloqueoAgenda + AuditoriaLog
    else sobreturno (solo ADMIN)
        Ad->>F: fuerza turno fuera de disponibilidad
        F->>A: POST /api/turnos (flag sobreturno)
        A->>A: verifica rol ADMIN (RN-04)
        A->>DB: INSERT Turno (sobreturno) + AuditoriaLog
    end
    A-->>F: resultado + agenda actualizada
    F-->>Ad: confirmación visual
```

**Casos de error**:
- Solapamiento → 409 con el turno en conflicto (RN-01).
- Asistente intenta sobreturno/bloqueo → 403 (matriz RBAC).
- Reintento duplicado (doble click) → se devuelve el turno original (RN-13), sin duplicado.

---

## Flujo 4: Atención + caja con idempotencia (fase 1b)

**Disparador**: paciente se presenta, se le aplica tratamiento y/o paga seña o saldo.
**Actor**: Odontólogo/Administrador (único rol con caja — PQ-04 resuelta, RN-24).

**Pasos**:
1. El clínico marca el turno `ATENDIDO` (audita la transición, RN-31).
2. Opcionalmente registra evolución/odontograma en la ficha (acceso auditado, RN-19).
3. En caja, registra el movimiento (SENA/COBRO) con `clave_externa` y referencia a turno/presupuesto → `POST /api/caja/movimientos`.
4. El backend aplica **idempotencia**: si la `clave_externa` ya existe, devuelve el movimiento existente en lugar de duplicar (RN-25).
5. El movimiento impacta la cuenta corriente del paciente (RN-27) y, si hay presupuesto, su avance financiero.
6. Si aplica seña con Mercado Pago y no se paga en la ventana, el turno se libera a lista de espera (RN-28).
7. **Sin facturación ARCA en el MVP** (PQ-02 resuelta 2026-12-02: ARCA queda fuera del MVP); la emisión de comprobantes se difiere a fase futura post-validación.
8. Al cierre del día, el ADMIN ejecuta el cierre de caja (RN-26).

```mermaid
sequenceDiagram
    actor Od as Odontólogo/Administrador
    participant F as Frontend (app autenticada)
    participant A as API Spring Boot
    participant DB as PostgreSQL
    participant MP as Mercado Pago (opcional)

    Od->>F: marca turno ATENDIDO
    F->>A: PATCH /api/turnos/{id}/estado
    A->>DB: Turno → ATENDIDO + AuditoriaLog
    Od->>F: registra cobro (monto, método, clave_externa)
    F->>A: POST /api/caja/movimientos (clave_externa)
    A->>A: ¿clave_externa ya existe? (RN-25)
    alt movimiento nuevo
        A->>DB: INSERT MovimientoCaja + AuditoriaLog
        A->>DB: recalcular cuenta corriente (RN-27)
    else reintento con misma clave
        A-->>F: devuelve movimiento existente (sin duplicar)
    end
    opt seña pendiente
        Od->>A: genera link de seña
        A->>MP: preferencia de pago
        MP-->>A: webhook de pago (idempotente)
        A->>DB: movimiento SENA + liberación/confirmación (RN-28)
    end
    opt cierre de caja (solo ADMIN)
        Od->>A: POST /api/caja/cierre?fecha=…
        A->>DB: resumen del día + AuditoriaLog (RN-26)
    end
    A-->>F: resultado
    F-->>Od: saldo y estado actualizados
```

**Casos de error**:
- Reenvío del mismo cobro (red/doble click/webhook repetido) → se detecta por `clave_externa`; nunca se duplica (RN-25).
- Intento del Asistente a caja → 403 (RN-24).
- Webhook de Mercado Pago sin pago dentro de la ventana → turno liberado a lista de espera (RN-28), notificado al paciente (**Suposición:** aviso automático).
- Emisión ARCA: **no aplica en el MVP** (PQ-02 resuelta 2026-12-02); el cobro queda registrado en caja sin comprobante electrónico y la facturación es un flujo futuro.

---

## Flujo 5: Exportación y auditoría básica (fase 1a)

**Disparador**: solicitud de respaldo, exportación de datos o revisión de actividad (Ley 25.326).
**Actor**: Odontólogo/Administrador.

**Pasos**:
1. El ADMIN abre `Auditoría` → `GET /api/auditoria?recurso=&usuario=&fecha=…` (solo lectura; el log es append-only para todos, RN-31).
2. Para exportar: `POST /api/exportacion` → el backend serializa pacientes, turnos, fichas, caja y presupuestos (CSV/JSON + adjuntos) — RN-36.
3. La exportación genera su propio registro en `AuditoriaLog` (`EXPORTACION`).
4. Los respaldos automáticos de BD corren en servidor (**Suposición:** diario, RN-35); este flujo cubre la exportación manual bajo demanda.

```mermaid
sequenceDiagram
    actor Ad as Odontólogo/Administrador
    participant F as Frontend (app autenticada)
    participant A as API Spring Boot
    participant DB as PostgreSQL

    Ad->>F: consulta de actividad
    F->>A: GET /api/auditoria (filtros)
    A->>A: verifica rol ADMIN + RBAC (RN-30)
    A->>DB: SELECT AuditoriaLog (solo lectura)
    A-->>F: registros (quién, qué, cuándo)
    Ad->>F: solicita exportación íntegra
    F->>A: POST /api/exportacion
    A->>DB: SELECT datos (pacientes, turnos, fichas, caja)
    A->>DB: INSERT AuditoriaLog (EXPORTACION)
    A-->>F: archivo CSV/JSON + adjuntos
    F-->>Ad: descarga disponible
    Note over A,DB: respaldo automático programado (RN-35, Suposición)
```

**Casos de error**:
- Intento de editar/borrar el log (incluido admin) → denegado a nivel de aplicación y de base de datos (RN-31).
- Exportación sin permiso → 403.
- Exportación con datos sensibles → descarga solo por canal autenticado y registro de auditoría (**Suposición:** sin expiración de enlace en el MVP).
- Fallo parcial de respaldo → alerta al admin (**Suposición:** notificación por email; sin cliente piloto que defina el canal).

---

**Resumen**: 5 flujos extremo a extremo (auth, reserva pública completa, gestión de agenda, atención + caja 1b con idempotencia, exportación/auditoría). Todos respetan los dominios de `05_reglas_de_negocio.md` referenciados por código RN.
