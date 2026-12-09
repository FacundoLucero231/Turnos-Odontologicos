# Funcionalidades

Organizadas por **épica** y luego por **historia de usuario** (formato US-NNN). El alcance §D.3 del `docs/discovery/informe-discovery.md` se entrega en **fases internas 1a y 1b** (PQ-03 resuelta): el producto final es el mismo, secuenciado para velocidad de entrega con un solo dev.

| Fase | Contenido |
|---|---|
| **Fase 1a** | Agenda/turnos + reserva pública + recordatorios/confirmaciones **por email** (PQ-01 resuelta) + ficha clínica básica + RBAC + auditoría + respaldo/exportación (Ley 25.326). |
| **Fase 1b** | Caja/cobros + presupuestos + cobertura de obras sociales. **Actualización 2026-12-02**: facturación **ARCA queda fuera del MVP** (PQ-02 resuelta → futuro post-validación); **WhatsApp Business API queda fuera de la Fase 1a** (PQ-01 resuelta → fase posterior cuando haya ingresos/piloto). |
| **Futuro** | Diferenciadores avanzados y lo diferido de §D.3/§C.2 (ver sección final). |

> Los items marcados **[Diferenciador §C.2]** provienen del análisis competitivo del discovery (funcionalidades diferenciadoras reales, verificadas en competidores). Los marcados **[Condicionado]** dependen de una pregunta abierta aún sin resolver (PQ-06).
> **Actualización 2026-12-02**: PQ-01 y PQ-02 quedaron **RESUELTAS** — WhatsApp queda **fuera de la Fase 1a** (en 1a el canal de recordatorios es **email**) y ARCA queda **fuera del MVP**. Los ítems afectados ya no se marcan [Condicionado]; ver su nuevo estado en línea de cada uno y en `10_preguntas_abiertas.md`.

---

## Fase 1a

### Épica 1: Agenda y turnos

#### US-001 — Vista de agenda diaria/semanal
**Como** Odontólogo/Administrador
**Quiero** ver la agenda por día y por semana, por profesional y sillón
**Para** entender de un vistazo cómo está el consultorio.

**Criterios de aceptación**:
- [ ] Vista diaria y semanal con turnos posicionados por hora
- [ ] Filtro por profesional; colores/estados por estado de turno
- [ ] Responsivo en mobile-first (stack sin frameworks)

**Reglas relacionadas**: RN-06, RN-08

#### US-002 — Crear turno desde administración
**Como** Odontólogo/Administrador o Asistente
**Quiero** crear un turno eligiendo paciente, prestación, profesional y horario
**Para** agendar pacientes que llaman o presencialmente.

**Criterios de aceptación**:
- [ ] Selección de paciente existente o alta rápida
- [ ] Duración derivada de la prestación (RN-02)
- [ ] Rechazo visible si hay solapamiento (RN-01)
- [ ] Idempotente ante doble envío (RN-13)

**Reglas relacionadas**: RN-01, RN-02, RN-13

#### US-003 — Bloqueo de franjas
**Como** Odontólogo/Administrador
**Quiero** bloquear franjas horarias (feriado, ausencia, mantenimiento)
**Para** que no se reserven cupos en esos períodos.

**Criterios de aceptación**:
- [ ] Bloqueo por profesional, fecha y rango horario con motivo
- [ ] Impide reservas nuevas; no altera turnos existentes (RN-03)

**Reglas relacionadas**: RN-03

#### US-004 — Estados de turno y transiciones
**Como** personal del consultorio
**Quiero** pasar turnos entre estados (confirmado, atendido, ausente, cancelado)
**Para** que la agenda refleje la realidad del día.

**Criterios de aceptación**:
- [ ] Transiciones según máquina de estados (RN-08)
- [ ] Cada transición auditada (RN-31)
- [ ] Reprogramación con trazabilidad al turno original (RN-11)

**Reglas relacionadas**: RN-08, RN-10, RN-11

#### US-005 — Sobreturno *(admin)*
**Como** Odontólogo/Administrador
**Quiero** poder agendar fuera de la disponibilidad regular cuando sea necesario
**Para** atender urgencias sin romper la agenda.

**Criterios de aceptación**:
- [ ] Solo rol ADMIN (RN-04)
- [ ] Marcado como sobreturno y auditado

**Reglas relacionadas**: RN-04

#### US-006 — Reserva pública 24/7 por link
**Como** Paciente
**Quiero** reservar un turno desde el celular a cualquier hora, sin cuenta
**Para** no depender del horario telefónico del consultorio.

**Criterios de aceptación**:
- [ ] Flujo público: prestación → disponibilidad → datos de contacto → confirmación (rutas de `03_actores_y_roles.md`)
- [ ] Respeta anticipación mínima, horarios y bloqueos (RN-05, RN-06)
- [ ] Protección anti-abuso básica (RN-34)
- [ ] Crea turno en estado RESERVADO con origen PUBLICO

**Reglas relacionadas**: RN-05, RN-06, RN-34

### Épica 2: Automatización de recordatorios y confirmaciones

#### US-007 — Recordatorio automático del turno
**Como** Odontólogo/Administrador
**Quiero** que el sistema recuerde los turnos automáticamente al paciente
**Para** reducir ausencias sin dedicar tiempo manual.

**Criterios de aceptación**:
- [ ] Recordatorio programado por defecto 24 h antes (configurable, RN-14)
- [ ] Envío con canal principal y respaldo (RN-17)
- [ ] Estado de cada envío visible en el panel (RN-15)

**Reglas relacionadas**: RN-14, RN-15, RN-17
**Nota (2026-12-02, PQ-01 resuelta)**: en la **Fase 1a el canal de recordatorios es email**. **WhatsApp Business API queda fuera de la Fase 1a** y pasa a fase posterior (cuando haya ingresos o piloto). En 1a no hay canal de respaldo alternativo al email: si el envío falla, queda `FALLIDO` visible en panel (RN-15).

#### US-008 — Confirmación/cancelación/reprogramación autogestada
**Como** Paciente
**Quiero** confirmar, cancelar o reprogramar mi turno desde el link recibido
**Para** gestionar mi turno sin llamar.

**Criterios de aceptación**:
- [ ] Acciones sin login mediante token de un solo turno (RN-18, RN-32)
- [ ] Respetar anticipación mínima y límite de reprogramaciones (RN-05, RN-11)
- [ ] Cambios reflejados en la agenda y auditados

**Reglas relacionadas**: RN-09, RN-11, RN-18, RN-32

#### US-009 — Opt-out de mensajes
**Como** Paciente
**Quiero** dejar de recibir recordatorios si así lo indico
**Para** no recibir mensajes no deseados.

**Criterios de aceptación**:
- [ ] Respuesta de baja marca OPT_OUT y detiene envíos (RN-16)
- [ ] Queda registro del opt-out

**Reglas relacionadas**: RN-16

### Épica 3: Clínica básica

#### US-010 — Ficha clínica y anamnesis
**Como** Odontólogo/Administrador o Asistente
**Quiero** registrar anamnesis y datos clínicos del paciente
**Para** atender con la información relevante a mano.

**Criterios de aceptación**:
- [ ] Formulario de anamnesis por paciente (1:1)
- [ ] Consentimiento de datos registrado (RN-23)
- [ ] Acceso solo personal autenticado y auditado (RN-19)

**Reglas relacionadas**: RN-19, RN-23

#### US-011 — Odontograma FDI básico
**Como** Odontólogo/Administrador
**Quiero** registrar estados por diente en notación FDI (permanente y temporal)
**Para** llevar el estado odontológico del paciente.

**Criterios de aceptación**:
- [ ] Dientes permanentes y temporales en FDI
- [ ] Versionado con autor y fecha (RN-22)
- [ ] Edición definitiva de estados solo Odontólogo (RN-20)

**Reglas relacionadas**: RN-20, RN-22
**Nota**: alcance **básico** en 1a (odontograma avanzado, periodontograma y DICOM son Futuro).

#### US-012 — Evoluciones y adjuntos
**Como** Odontólogo/Administrador o Asistente
**Quiero** agregar evoluciones de texto con fotos/radiografías adjuntas
**Para** documentar el tratamiento en el tiempo.

**Criterios de aceptación**:
- [ ] Evolución con fecha, autor y detalle
- [ ] Adjuntos de imagen/PDF ligados a la evolución
- [ ] Acceso auditado (RN-19)

**Reglas relacionadas**: RN-19, RN-20

### Épica 4: Seguridad, auditoría y portabilidad

#### US-013 — Login y RBAC del personal
**Como** Odontólogo/Administrador
**Quiero** que solo el personal autorizado ingrese con su rol
**Para** proteger los datos del consultorio.

**Criterios de aceptación**:
- [ ] Login con sesión expirable (RN-33)
- [ ] Autorización por matriz rol→permisos con denegación por defecto (RN-30)
- [ ] Alta/baja de usuarios solo ADMIN

**Reglas relacionadas**: RN-30, RN-33

#### US-014 — Auditoría visible (log de actividad)
**Como** Odontólogo/Administrador
**Quiero** consultar quién accedió a qué ficha y qué cambios hubo en turnos y cobros
**Para** tener trazabilidad exigida por la Ley 25.326.

**Criterios de aceptación**:
- [ ] Log append-only: sin editar ni borrar, incluso para el admin (RN-31)
- [ ] Filtrable por usuario, recurso y fecha
- [ ] Cubre accesos a fichas y transiciones de turno/caja

**Reglas relacionadas**: RN-31, RN-19

#### US-015 — Respaldo y exportación íntegra
**Como** Odontólogo/Administrador
**Quiero** contar con respaldo automático y poder exportar todos los datos
**Para** no depender del sistema y cumplir con la portabilidad de datos.

**Criterios de aceptación**:
- [ ] Backup automático periódico (RN-35)
- [ ] Exportación completa en formato legible, auditada (RN-36)
- [ ] Derechos del titular atendibles (RN-37)

**Reglas relacionadas**: RN-35, RN-36, RN-37

---

## Fase 1b

### Épica 5: Caja y cobros

#### US-016 — Registrar señas y cobros
**Como** Odontólogo/Administrador
**Quiero** registrar señas y cobros en caja (efectivo, transferencia, tarjeta, Mercado Pago)
**Para** controlar el dinero del consultorio.

**Criterios de aceptación**:
- [ ] Solo rol ADMIN accede a caja (RN-24 — PQ-04 resuelta)
- [ ] Cobro idempotente por `clave_externa` (RN-25)
- [ ] Toda operación auditada
- [ ] Movimiento vinculable a turno y/o presupuesto

**Reglas relacionadas**: RN-24, RN-25, RN-27
**Nota**: el método `MERCADO_PAGO` del modelo está previsto en el esquema, pero **queda inactivo en el MVP**: **PQ-11 resuelta (2026-12-06, DD-10)** → caja manual/transferencia (efectivo, transferencia, tarjeta); Mercado Pago es futuro.

#### US-017 — Cuenta corriente y cierre de caja
**Como** Odontólogo/Administrador
**Quiero** ver la cuenta corriente por paciente y cerrar la caja del día
**Para** cuadrar ingresos diarios.

**Criterios de aceptación**:
- [ ] Saldo derivado de movimientos, no editable a mano (RN-27)
- [ ] Cierre diario solo ADMIN, con auditoría (RN-26)

**Reglas relacionadas**: RN-26, RN-27

#### US-018 — Seña con Mercado Pago que libera el turno
**Como** Odontólogo/Administrador
**Quiero** exigir seña para ciertos turnos y liberar el cupo si no se paga
**Para** atacar el no-show con dinero, no solo con mensajes.

**Criterios de aceptación**:
- [ ] Seña configurable por prestación/turno
- [ ] Pago no confirmado dentro de la ventana → turno liberado a lista de espera (RN-28)
- [ ] Webhook de pago idempotente (RN-25)

**Reglas relacionadas**: RN-28, RN-25
**Nota**: **[Diferenciador §C.2.2]** (seña que libera el turno, verificado en Dentidad/AgendaPro). **Decidido (2026-12-06, PQ-11 / DD-10)**: **no entra en la Fase 1b** — la seña se registra **manualmente en caja** (C-21) y la liberación automática del turno queda como proceso manual/futuro; US-018 diferida.

### Épica 6: Presupuestos

#### US-019 — Crear presupuesto con plan de pago
**Como** Odontólogo/Administrador
**Quiero** armar presupuestos por líneas con planes de pago y enviarlos al paciente
**Para** cerrar tratamientos con un acuerdo claro.

**Criterios de aceptación**:
- [ ] Líneas por prestación con precios; total y vigencia
- [ ] Estados: borrador → enviado → aprobado/rechazado
- [ ] Plan de pago en cuotas manual (**Suposición:** sin intereses en MVP)
- [ ] Solo ADMIN crea; Asistente consulta (matriz RBAC)

**Reglas relacionadas**: RN-27

#### US-020 — Avance financiero del presupuesto
**Como** Odontólogo/Administrador
**Quiero** que los cobros vinculados actualicen el avance del presupuesto
**Para** ver cuánto se pagó y cuánto falta.

**Criterios de aceptación**:
- [ ] Pagos ligados al presupuesto actualizan saldo (RN-27)
- [ ] Sin desconciliación entre caja y presupuesto

**Reglas relacionadas**: RN-27, RN-25

### Épica 7: Integraciones *(estado actualizado 2026-12-02)*

> **Estado**: US-021 (ARCA) → **fuera del MVP** (PQ-02 resuelta, DD-05); US-022 (obras sociales) → sigue en Fase 1b, condicionada por alcance.

#### US-021 — Facturación electrónica ARCA **[Fuera del MVP — futuro]**
**Como** Odontólogo/Administrador
**Quiero** emitir comprobantes A/B/C con CAE y QR al cobrar
**Para** facturar electrónicamente conforme a ARCA.

**Criterios de aceptación**:
- [ ] Emisión desde caja/presupuesto según régimen
- [ ] Numeración correlativa y CAE/QR guardados
- [ ] ~~Bloqueado por PQ-02~~ **PQ-02 resuelta (2026-12-02): ARCA queda fuera del MVP** — reintegración futura post-validación (alcance exacto y asesoría contable pendientes en esa fase)

**Reglas relacionadas**: RN-25
**Nota**: **[Diferenciador §C.2.1]** (solo 2 de 18 sistemas lo demuestran de punta a punta §C.3.2). **Estado (2026-12-02, DD-05)**: fuera del MVP; la Fase 1b opera con caja interna sin comprobantes electrónicos. Ver `11_integraciones_externas.md` §4.

#### US-022 — Cobertura de obras sociales **[Condicionado por alcance]**
**Como** Odontólogo/Administrador
**Quiero** registrar la cobertura por plan del paciente y una liquidación básica
**Para** presentar a obras sociales y cobrar por cuenta propia.

**Criterios de aceptación**:
- [ ] Cobertura por plan en el paciente
- [ ] Liquidación básica exportable

**Reglas relacionadas**: —
**Nota**: catálogo de obras sociales como seed (**Suposición:** carga manual inicial).

---

## Futuro (diferido de §D.3 / §C.2 — no entra en 1a/1b)

- **Motor anti-hueco completo**: lista de espera con reasignación automática en tiempo real y métrica de «turnos rescatados» (diferenciador §D.3.1) — en 1a entra solo la lista de espera simple (RN-12).
- **Ciclo de ausentes completo medible en panel**: recordatorio → confirmación → seña → reasignación → recuperación con panel de métricas (§D.3.2) — en 1a/1b están las piezas por separado, el panel integrado queda para después.
- **Consentimientos firmados con respaldo legal local** completos (§C.4) — en 1a: consentimiento simple versionado (RN-23).
- **Auditoría y portabilidad visibles para el paciente** (QR con historial, exportación en un clic del paciente, §D.3.5) — en 1a: exportación solo ADMIN y log interno.
- **Facturación ARCA** — **fuera del MVP desde 2026-12-02 (PQ-02 resuelta, DD-05)**: queda para fase futura post-validación, con asesoría contable y alcance completo (A/B/C, CAE/QR, notas de crédito). Cobertura/liquidación de obras sociales más allá de lo previsto en 1b.
- **Recordatorios por WhatsApp Business API** — **fuera de la Fase 1a desde 2026-12-02 (PQ-01 resuelta, DD-04)**: fase posterior cuando haya ingresos o piloto; en 1a el canal de recordatorios es email. Ver `11_integraciones_externas.md` §2.
- **Agente IA conversacional en WhatsApp/Instagram** (§C.2.3), **API pública documentada** (§C.2.4), **profundidad diagnóstica** (periodontograma, DICOM 3D, dictado por voz — §C.2.6), **liquidaciones complejas** (§C.2.7), **reserva sin fricción avanzada** (ficha por QR, check-in por DNI — §C.2.8), **canal de captación** (§C.2.9).
- **Multi-sede, comisiones/honorarios, marketplace, app nativa, IA de dictado premium** (fuera de alcance definido en `01_vision_y_objetivos.md`).
- **Migración asistida desde Excel/sistema anterior** (§D.3, ítem no incluido en 1a/1b — **Suposición:** se evalúa tras el piloto).
- **Precios publicados en ARS y prueba gratuita** (§D.3) — es decision de producto/comercial, bloqueada por PQ-06, fuera del desarrollo de funcionalidades del sistema.

---

**Resumen**: 22 historias de usuario (US-001…US-022) en 7 épicas; 15 en fase 1a, 5 en fase 1b; de la épica 7, US-021 (ARCA) quedó **fuera del MVP** (2026-12-02) y US-022 (obras sociales) sigue condicionada por alcance. Diferenciadores §C.2 y diferidos de §D.3 marcados como tales.
