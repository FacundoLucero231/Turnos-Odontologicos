# Preguntas Abiertas

> Versión inicial (lote 1 de la KB); **actualización en lote 3 (2026-12-03)**: PQ-01 y PQ-02 marcadas **RESUELTAS** con las decisiones del usuario del **2026-12-02**, y agregada **PQ-11**. **Actualización (2026-12-06)**: **PQ-11 RESUELTA** — caja manual/transferencia, Mercado Pago fuera del MVP (ver DD-10). Se conserva el texto previo de cada pregunta para mantener el historial.
> Fuentes de estas preguntas: gaps de `docs/discovery/informe-discovery.md` (marcados «No evidenciado»/«No publicado») y decisiones de la entrevista de fundación que quedaron sin cerrar.
> Prioridad: **P0** = bloquea decisiones de diseño del MVP · **P1** = afecta alcance/reglas de negocio · **P2** = conveniente resolver antes de una fase posterior.

## Inconsistencias detectadas

### IN-01 — Precio de DentalSoft no verificado
**Documento A dice** (`docs/discovery/informe-discovery.md` §A.1, fuente S24 — blog de un competidor): DentalSoft cuesta ARS 30.000/60.000.
**Documento B dice** (fuentes S1/S25, oficial/marketplace): precio «No publicado» / «Pricing not available».
**Impacto**: la referencia de precio de un competidor directo es dudosa; afecta la definición de política de precios propios en ARS.
**Resolución propuesta**: no usar la cifra S24 como baseline; validar en una demo directa (está en los 5 competidores prioritarios de §D.1). → ver **PQ-06**.

### IN-02 — MVP §D.3 vs. factores del operador solo
**Documento A dice** (`docs/discovery/informe-discovery.md` §D.3): el MVP imprescindible incluye facturación ARCA completa, WhatsApp Business API, seña con Mercado Pago, odontograma FDI y migración asistida.
**Documento B dice** (entrevista de fundación): operador es **dev solo/a**, prioridad de **velocidad de entrega** con deuda técnica deliberada, sin cliente piloto.
**Impacto**: el alcance §D.3 completo puede ser inviable para una sola persona en un plazo razonable; el «MVP» podría necesitar un recorte por fases internas sin perder la propuesta de valor.
**Resolución propuesta**: priorizar internamente el MVP en *fase 1a* (agenda + reserva online + recordatorios + ficha básica + RBAC + auditoría) y *fase 1b* (cobros, ARCA, obras sociales) — ver **PQ-03**.

---

## Preguntas abiertas (priorizadas)

| Prioridad | ID | Pregunta | Bloquea | Decisor |
|---|---|---|---|---|
| ~~**P0**~~ | PQ-01 | ~~¿Es viable y cuánto cuesta la WhatsApp Business API para un dev solo (cuenta Meta, plantillas aprobadas, costo por mensaje)?~~ **RESUELTA** — sin WhatsApp en la Fase 1a: recordatorios por **email**; WhatsApp API es fase posterior (ver detalle) | Diseño del flujo de recordatorios (MVP) | Dev / dueño de producto |
| ~~**P0**~~ | PQ-02 | ~~¿Cuál es el alcance exacto de facturación ARCA dentro del MVP (A/B/C, CAE, QR, numeración correlativa, notas de crédito)?~~ **RESUELTA** — **ARCA fuera del MVP**; solo caja interna (ver detalle) | Alcance de la épica de facturación (MVP) | Dev / contador asesor |
| ~~**P0**~~ | PQ-03 | ~~¿El alcance §D.3 completo cabe en la primera entrega con un solo dev, o se divide en fases internas 1a/1b?~~ **RESUELTA** — se divide en fases internas (ver detalle) | Priorización y roadmap completo | Dev / dueño de producto |
| ~~**P1**~~ | PQ-04 | ~~¿El Asistente tiene o no acceso a MovimientoCaja (señas, cobros, cuenta corriente)?~~ **RESUELTA** — NO tiene acceso (ver detalle) | RBAC (tabla de permisos) y flujos de caja | Dev (regla de negocio supuesta) |
| **P1** | PQ-05 | ¿El odontólogo/administrador es el único usuario administrador de la cuenta, o puede haber varios admins? | RBAC, alta de usuarios, onboarding | Dev |
| **P1** | PQ-06 | ¿Con qué política de precios propios se entra al mercado (publicado en ARS, plan gratuito, prueba) frente a competidores con precios opacos? | Modelo comercial / landing | Dev / dueño de producto |
| **P1** | PQ-07 | ¿Qué reglas de negocio del MVP quedan como **suposiciones** hasta tener un consultorio piloto (duraciones por prestación, anticipación mínima, política de cancelación/no-show)? | `05_reglas_de_negocio.md` y `06_funcionalidades.md` | Dev (validar con piloto futuro) |
| ~~**P2**~~ | PQ-08 | ~~¿Hace falta multi-tenant / multi-sede en el futuro previsible, o se mantiene una cuenta por consultorio?~~ **RESUELTA** — single-tenant puro: **sin `tenant_id` en el esquema** (ver detalle) | Modelo de datos (C-02 desbloqueado) | Dev / dueño de producto |
| **P2** | PQ-09 | ¿El paciente necesita cuenta con login, o se mantiene la autogestión solo por link tokenizado? | Modelo de datos de paciente y flujos de autogestión | Dev |
| **P2** | PQ-10 | ¿El rol recepcionista se descarta definitivamente o se prevé como evolución del RBAC? | Diseño del RBAC (facilidad de extensión) | Dev / dueño de producto |
| ~~**P1**~~ | PQ-11 | ~~¿Mercado Pago en Fase 1b o caja manual/transferencia?~~ **RESUELTA** — **caja manual/transferencia**, Mercado Pago fuera del MVP (DD-10); C-25 se retira del roadmap (ver detalle) | Integración de pagos (Fase 1b) y US de caja | Dev / dueño de producto |

---

### PQ-01 — Viabilidad y costo de la WhatsApp Business API (P0)
**Pregunta**: ¿Qué implica operativamente la WhatsApp Business API para un desarrollador individual — costo de cuenta Meta, costo por mensaje, plantillas aprobadas con demoras, y si existe un plan gratuito o sandbox para desarrollar?
**Por qué importa**: el recordatorio/confirmación por WhatsApp es **imprescindible del MVP §D.3** y es el canal *de facto* del mercado argentino (`docs/discovery/informe-discovery.md` §C.1). Si el costo o la aprobación de plantillas son altos/lentos, hay que diseñar un canal alterno (email/SMS) como respaldo desde el día 1. Varios competidores resuelven esto con números propios o packs caros (§C.3.3) — es una fragilidad conocida del mercado.
**Estado previo (lote 1)**: sin datos de costo; ninguna fuente del discovery publica desglose de costo por mensaje (OCLÜ lo cobra como add-on sin desglose).

**Estado: RESUELTA (decisión confirmada por el usuario, 2026-12-02)** — **sin WhatsApp Business API en la Fase 1a**. El canal de recordatorios en 1a es **email**; WhatsApp Business API queda para una **fase posterior cuando haya ingresos o piloto** (revaluando costo/operador entonces). El costo por mensaje sigue sin datos verificables («No evidenciado») pero ya **no bloquea** el diseño. Actualizados: `06_funcionalidades.md` (US-007), `07_flujos_principales.md` (flujo 2), `11_integraciones_externas.md` §2, `09_decisiones_y_supuestos.md` (DD-04).

### PQ-02 — Alcance exacto de facturación ARCA en el MVP (P0)
**Pregunta**: ¿El MVP emite el espectro completo (Facturas A/B/C, CAE, QR, numeración correlativa, notas de crédito/débito) o una variante acotada (p. ej. solo Factura C / monotributo) en la primera entrega?
**Por qué importa**: ARCA es un **diferenciador real** en el mercado (solo 2 de 18 sistemas lo demuestran de punta a punta — §C.2.1), pero su integración es técnicamente costosa (certificados, WS de ARCA, homologación). Definir el alcance exacto evita que la épica de facturación trabe el resto del MVP. **Se requiere asesoría contable/tributaria** (régimen del consultorio objetivo: monotributista vs. responsable inscripto) — el operador dev no puede decidirlo solo.
**Estado previo (lote 1)**: sin definir; el discovery lo marca como imprescindible sin desagregar.

**Estado: RESUELTA (decisión confirmada por el usuario, 2026-12-02)** — **facturación ARCA fuera del MVP**; la Fase 1b opera con **caja interna** (sin comprobantes electrónicos). La reintegración queda como **futuro post-validación** y requerirá asesoría tributaria (régimen del consultorio: monotributo vs. responsable inscripto; alcance A/B/C, CAE/QR, numeración). Actualizados: `06_funcionalidades.md` (US-021), `07_flujos_principales.md` (flujo 4), `11_integraciones_externas.md` §4, `09_decisiones_y_supuestos.md` (DD-05).

### PQ-03 — ¿Alcance §D.3 completo o recorte por fases internas? (P0)
**Pregunta**: ¿Se entrega el MVP §D.3 completo (agenda + WhatsApp + odontograma + caja/seña + ARCA + obras sociales + auditoría) de una vez, o se secuencia en fases internas manteniendo el mismo producto final?
**Por qué importa**: velocidad de entrega es la prioridad de calidad confirmada (P5), pero el operador es solo. Un secuenciamiento mal hecho deja el diferenciador clave (motor anti-hueco / ciclo de ausentes) para el final, que es justo lo que justifica competir contra actores maduros. **Resolución propuesta**: fase 1a (agenda + reserva online + recordatorios + ficha básica + RBAC + auditoría + Ley 25.326) → fase 1b (cobros/seña Mercado Pago + ARCA + obras sociales) → fase 2 (diferenciadores avanzados). Confirmar o rechazar explícitamente.
**Estado**: **RESUELTA (confirmada por el usuario)** — el alcance §D.3 se entrega en **fases internas 1a y 1b** manteniendo el mismo producto final:
- **Fase 1a** = agenda/turnos + recordatorios/confirmaciones + ficha básica (+ RBAC, auditoría, respaldo/exportación, Ley 25.326).
- **Fase 1b** = caja/cobros + presupuestos. Los diferenciadores ARCA/WhatsApp quedan **condicionados**: se incluyen solo si vienen sin costo extra (ver PQ-01/PQ-02 — ~~siguen abiertas~~ **resueltas el 2026-12-02**: ARCA queda **fuera del MVP**; WhatsApp queda **fuera de la Fase 1a** con recordatorios por **email**).
Detalle por funcionalidad: `06_funcionalidades.md`.

### PQ-04 — ¿Asistente accede a caja? (P1)
**Pregunta**: ¿El rol Asistente puede ver/registrar MovimientoCaja (señas, cobros, cuenta corriente) o caja es exclusiva del Odontólogo/Administrador?
**Por qué importa**: define permisos del RBAC (tabla en `03_actores_y_roles.md`) y el flujo de cobros en mostrador. En la práctica, registrar señas suele ser tarea de apoyo administrativo, pero tocar dinero implica confianza y auditoría reforzada. **Estado previo**: marcado como supuesto en el RBAC; sin confirmar.
**Estado**: **RESUELTA (confirmada por el usuario)** — el Asistente **NO** tiene acceso a MovimientoCaja. Caja (registro y consulta) es exclusiva del Odontólogo/Administrador. RBAC actualizado en `03_actores_y_roles.md`; regla RN-24 en `05_reglas_de_negocio.md`.

### PQ-05 — ¿Único administrador de la cuenta? (P1)
**Pregunta**: ¿Puede haber más de un Odontólogo/Administrador con permisos de administración en el mismo consultorio, o la cuenta tiene exactamente un admin?
**Por qué importa**: afecta el alta de usuarios, la recuperación de acceso (si el admin se bloquea, ¿quién lo rescata?) y la interpretación de «consultorio con equipo» (el discovery muestra multi-profesional como estándar §C.1). **Estado**: sin confirmar; el actor se llama «Odontólogo/Administrador» en singular pero la agenda es multi-profesional.

### PQ-06 — Política de precios propios (P1)
**Pregunta**: ¿Con qué precio se entra al mercado (ARS publicado, plan gratuito funcional, prueba gratuita) frente a un mercado con precios opacos (5 de 18 no publican nada)?
**Por qué importa**: «precio transparente en ARS» es un diferenciador del §D.3 y ataca la mayor debilidad competitiva detectada (§C.3.1). Pero el discovery **no** aporta precios verificados de todos los competidores («No evidenciado» para DentalSoft, Dentalink, Dentrix, Eaglesoft, OdontoGRAMA; cotización para Bilog) — el benchmark de precios está incompleto y hay que cerrarlo antes de fijar el propio.
**Estado**: benchmark parcial; ver IN-01.

### PQ-07 — Reglas de negocio supuestas hasta piloto (P1)
**Pregunta**: ¿Qué reglas se documentan como supuestas en `05_reglas_de_negocio.md` hasta tener validación con un consultorio real (duración por prestación, anticipación mínima de reserva, ventana de cancelación sin costo, política de no-show, límite de reprogramaciones)?
**Por qué importa**: no hay cliente piloto; si estas reglas se codifican como si fueran hechos, después hay que retocarlas. Cada una debe nacer marcada como **Suposición:** con forma de validarla (p. ej. configurable por el admin en lugar de hardcodeada).

### PQ-08 — Multi-tenant futuro (P2)
**Pregunta**: ¿El modelo de datos debe anticipar multi-tenant/multi-sede (campo tenant/sede desde el inicio) o se diseña a cuenta única por ahora?
**Por qué importa**: el usuario confirmó **NO multi-tenant por ahora**, pero es costoso agregar aislamiento de datos después. Migrar tarde un esquema single-tenant a multi-tenant toca todas las tablas y consultas (riesgo alto con datos de salud). Costo de anticiparlo: complejidad menor en el diseño inicial.
**Estado: RESUELTA (decisión del usuario, 2026-12-04)** — **Opción A: single-tenant puro**. El modelo de datos **no anticipa `tenant_id`**: ninguna tabla ni query lleva el campo. Se acepta el costo de una migración futura (tocaría todas las tablas y consultas) solo si aparece un piloto/uso multi-sede real; en ese caso reevaluar. Simplifica el MVP (velocidad, DD-08) y respeta la regla de no agregar `tenant_id` por cuenta propia. Actualizados: `04_modelo_de_datos.md` (nota multi-tenant), `09_decisiones_y_supuestos.md` (DD-09), `AGENTS.md` (regla 10).

### PQ-09 — ¿Login para el paciente? (P2)
**Pregunta**: ¿El paciente solo se autogestiona por link tokenizado o llegará a tener cuenta con contraseña?
**Por qué importa**: afecta el modelo de datos (tabla Usuario vs. solo Paciente), los flujos de autogestión y la superficie de ataque (una tabla de credenciales de pacientes con datos de salud es riesgo adicional bajo Ley 25.326). **Suposición actual**: sin login, solo token — más simple y más seguro para el MVP.

### PQ-10 — Rol recepcionista: ¿descartado o previsto? (P2)
**Pregunta**: ¿Se descarta el rol recepcionista definitivamente (diseño de 3 actores) o el RBAC debe prever su inclusión futura sin refactor?
**Por qué importa**: es una decisión explícita del usuario (no hay recepcionista), pero si un piloto real revela que el asistente termina haciendo de recepción, el RBAC debe poder crecer. Lo barato hoy es mantener la matriz de permisos genérica (rol → permisos por recurso) sin hardcodear los tres roles.

### PQ-11 — ¿Mercado Pago en Fase 1b o caja manual/transferencia? (P1)
**Pregunta**: ¿La Fase 1b integra **Mercado Pago** (seña/cobros con link y webhook) o el MVP opera con **caja manual/transferencia** (efectivo, transferencia y tarjeta registrados a mano)?
**Por qué importa**: afecta directamente `11_integraciones_externas.md` (estado de la integración) y las **US de caja** (`06_funcionalidades.md`: US-016 métodos de pago y US-018 seña que libera el turno — RN-28, diferenciador §C.2.2). Sin esta decisión, la seña con liberación automática no puede planificarse dentro de la Fase 1b.
**Estado previo**: **abierta (nueva en lote 3, 2026-12-03)** — no decidida por el usuario.

**Estado: RESUELTA (decisión del operador, 2026-12-06)** — **caja manual/transferencia**: la Fase 1b opera con `MovimientoCaja` registrado a mano (efectivo, transferencia, tarjeta); **Mercado Pago queda fuera del MVP**. Consecuencias: **C-25 se retira del roadmap** (24 changes activos), **RN-28** (liberación automática de turno por seña impaga) no aplica en el MVP — la seña se registra manualmente en C-21 — y **US-018** queda diferida. Registrado como **DD-10** en `09_decisiones_y_supuestos.md`; actualizados `11_integraciones_externas.md` §3 y `06_funcionalidades.md` (US-016/US-018).
