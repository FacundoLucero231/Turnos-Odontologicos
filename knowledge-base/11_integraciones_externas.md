# Integraciones Externas

> Detalla cada integración prevista o posible, con **estado actual**, requisitos y riesgos. Referencia cruzada: tabla resumen en `02_descripcion_general.md`. Decisiones: `09_decisiones_y_supuestos.md` (DD-04, DD-05, DD-10) y preguntas `10_preguntas_abiertas.md` (PQ-01, PQ-02, PQ-11 — todas resueltas).
> **Regla de costo**: cuando no hay dato verificable en las fuentes, se indica **«No evidenciado»** — no se inventan precios.

## Resumen de estados

| Integración | Estado | Fase | Referencia |
|---|---|---|---|
| **Email** (recordatorios) | **Activo en la Fase 1a** — canal efectivo de recordatorios | 1a | DD-04 |
| **WhatsApp Business API** | **Fuera del MVP** — fase posterior cuando haya ingresos/piloto | Futuro | DD-04 / PQ-01 |
| **Mercado Pago** | **Fuera del MVP** | Futuro post-validación | PQ-11 resuelta (DD-10) |
| **ARCA** (facturación electrónica) | **Fuera del MVP** — futuro post-validación | Futuro | DD-05 / PQ-02 |
| Obras sociales / prepagas | Sin integración automática: catálogo manual + liquidación exportable | 1b | `06_funcionalidades.md` (US-022) |
| Google Calendar / sitio web / redes (captación) | **Futuro** | Futuro | discovery §C.2.9, §D.3 |
| APIs públicas propias | **Futuro** | Futuro | discovery §C.2.4, `01_vision_y_objetivos.md` |
| Agente IA WhatsApp/Instagram | **Futuro** | Futuro | discovery §C.2.3 |

---

## 1. Email — recordatorios y confirmaciones (Fase 1a)

- **Estado**: **canal efectivo de recordatorios en la Fase 1a** (decisión DD-04 / PQ-01 resuelta, 2026-12-02). Reemplaza a WhatsApp como canal principal hasta fase posterior.
- **Propósito**: enviar confirmación de reserva, recordatorios (RN-14) y avisos de cambio con el link tokenizado de autogestión (RN-18).
- **Tipo**: envío saliente SMTP (**Suposición:** proveedor SMTP transaccional convencional; el proveedor específico **no está elegido** — criterio: simplicidad y plan inicial para un consultorio).
- **Requisitos si se implementa**:
  - Credenciales SMTP (`SMTP_HOST/PORT/USER/PASSWORD`, `MAIL_FROM` — ver `08_arquitectura_propuesta.md`).
  - Dominio remitente con **SPF/DKIM** para entregabilidad (**Suposición:** necesarios; configuración del proveedor).
  - Plantillas de correo (confirmación, recordatorio T-24h, cambio/cancelación) con el link tokenizado.
  - Manejo de rebotes/bajas y registro de estado por envío (`Recordatorio`: PENDIENTE → ENVIADO → ENTREGADO/FALLIDO, RN-15).
  - Opt-out del paciente (RN-16) aplicado al canal email.
- **Riesgos**:
  - **Entregabilidad**: correos a SPAM afectan el objetivo anti-no-show (**Suposición:** riesgo real; mitigable con dominio propio y plantilla simple).
  - Sin confirmación de lectura, la métrica de apertura es indirecta.
  - Pacientes sin email o con email poco monitoreado (**Suposición:** el teléfono sigue siendo el dato más común en el mercado argentino; la reserva pública exigirá al menos teléfono o email).
- **Costo**: **No evidenciado** (sin proveedor elegido; **Suposición:** un plan inicial gratuito resulta suficiente para un consultorio).

## 2. WhatsApp Business API (Meta) — **fuera del MVP**

- **Estado**: **fuera del MVP** (decisión DD-04 / PQ-01 resuelta, 2026-12-02). En la Fase 1a no hay WhatsApp; queda para una **fase posterior cuando haya ingresos o piloto**, reevaluando costo y operación entonces.
- **Propósito futuro**: recordatorios y confirmaciones de turnos por el canal *de facto* del mercado argentino (§C.1), con plantillas aprobadas.
- **Tipo**: REST + webhooks.
- **Requisitos si se integra** (futura):
  - Cuenta Meta Business verificada, número dedicado y proveedor de acceso a la API (**Suposición:** proveedor BSP o Cloud API directa).
  - Plantillas (HSM) aprobadas por Meta para recordatorios; ciclo de aprobación variable (**No evidenciado** el plazo exacto).
  - Webhook firmado para estados de entrega/respuesta y confirmación del paciente.
  - Migración del canal de recordatorios de email a WhatsApp (configurable por consultorio, RN-17) sin romper la cola `Recordatorio`.
- **Riesgos**:
  - **Costo por mensaje y estructura de cuenta: No evidenciado** — ninguna fuente del discovery publica desglose (PQ-01 nació de ahí); el riesgo original que motivó sacarlo del MVP sigue sin cuantificado.
  - Dependencia de Meta (aprobaciones, cambios de política, cierre de cuentas).
  - Fragilidad conocida del mercado: competidores operan con números propios o add-ons caros (§C.3.3).
  - Operador dev solo: mantenimiento de plantillas/webhooks suma carga operativa.
- **Costo**: **No evidenciado** (OCLÜ lo cobra como add-on sin desglose; ninguna fuente publica precio por mensaje).

## 3. Mercado Pago — **fuera del MVP** (PQ-11 resuelta / DD-10)

- **Estado**: **fuera del MVP** — decisión del operador **2026-12-06** (**PQ-11 resuelta**, ver `09_decisiones_y_supuestos.md` **DD-10**): la Fase 1b opera con **caja manual/transferencia**. El change **C-25 se retira del roadmap**; reintegración como futuro post-validación.
- **Propósito previsto**: seña de turno que libera el cupo si no se paga (diferenciador §C.2.2, RN-28) y cobros online.
- **Tipo**: REST / SDK + webhook de pago.
- **Requisitos si se integra** (Fase 1b):
  - Cuenta de Mercado Pago del consultorio con credenciales de API (producción).
  - Preferencias de pago, webhook firmado y conciliación con `MovimientoCaja`.
  - Idempotencia de webhook vía `clave_externa` derivada del identificador del pago (RN-25).
  - UI de link de seña en el flujo del paciente (autogestión por token).
- **Riesgos**:
  - Costo por transacción: **No evidenciado** (sin datos en las fuentes).
  - Dependencia del KYC/estado de la cuenta del consultorio para recibir fondos.
  - RN-28 (liberar turno por seña impaga) requiere webhook confiable; sin integración, la seña se registra manualmente y la liberación automática no aplica.
- **Costo**: **No evidenciado**.

## 4. ARCA (ex AFIP) — facturación electrónica — **fuera del MVP**

- **Estado**: **fuera del MVP** (decisión DD-05 / PQ-02 resuelta, 2026-12-02). La Fase 1b opera con **caja interna** sin comprobantes electrónicos. Reintegación en **futuro post-validación**.
- **Propósito futuro**: emitir comprobantes A/B/C con CAE y QR al cobrar (diferenciador §C.2.1 — solo 2 de 18 sistemas lo demuestran de punta a punta).
- **Tipo**: web service/REST de ARCA + certificados.
- **Requisitos si se integra** (futura):
  - Asesoría tributaria: régimen del consultorio (monotributista vs. responsable inscripto) — decide el espectro de comprobantes (**el operador dev no puede decidirlo solo**, PQ-02).
  - Certificado/firma digital del emisor, acceso al WS de ARCA y homologación previa a producción.
  - Numeración correlativa, guardado de CAE/QR, notas de crédito/débito y manejo de errores del WS.
  - Integración con los flujos de caja/presupuesto (emisión opcional desde el cobro).
- **Riesgos**:
  - Alta complejidad técnica y dependencia de un servicio externo con cambios propios de la normativa.
  - Diferenciador competitivo diferido: el cumplimiento «como producto» (§C.4) pierde fuerza hasta que se integre.
  - Sin asesoría contable, cualquier integración se hace sobre bases incorrectas.
- **Costo**: **No evidenciado** (certificados, homologación y eventuales costos de WS sin dato en las fuentes).

## 5. Obras sociales / prepagas (nomenclador)

- **Estado**: **sin integración automática** en el MVP: cobertura por plan en el paciente + liquidación básica exportable (US-022, Fase 1b).
- **Tipo**: datos precargados (catálogo manual) + proceso manual del consultorio.
- **Requisitos si se amplía** (futuro): nomenclador completo, condiciones por entidad y liquidaciones complejas (§C.2.7, §C.3.4 — solo DentalSoft y Dentidad lo detallan hoy).
- **Riesgos**: catálogo inicial incompleto (**Suposición:** carga manual en onboarding, seed data en `04_modelo_de_datos.md`).
- **Costo**: **No evidenciado**.

## 6. Google Calendar / sitio web / redes sociales (captación) — **futuro**

- **Estado**: **futuro** (diferido de §D.3 y §C.2.9 según `01_vision_y_objetivos.md` y `06_funcionalidades.md`).
- **Propósito futuro**: publicación de disponibilidad, página incluida del consultorio, reseñas y canales de captación de pacientes.
- **Tipo**: integraciones OAuth/iframe/widgets según servicio.
- **Requisitos**: definir alcance de producto (funcionalidad propia o link externo) y políticas de cada plataforma.
- **Riesgos**: alcance impredecible; fuera del camino crítico del MVP.
- **Costo**: **No evidenciado**.

## 7. APIs públicas propias — **futuro**

- **Estado**: **futuro**, explícitamente fuera de alcance (`01_vision_y_objetivos.md`: «API pública para terceros»).
- **Propósito futuro**: integración con laboratorios, call centers y herramientas de automatización (n8n/Make/Zapier — §C.2.4).
- **Tipo**: REST documentada con autenticación por API key (**Suposición:** diseño por definir).
- **Riesgos**: mantener documentación y compatibilidad suma carga; incompatible con la velocidad actual sin equipo.
- **Costo**: **No evidenciado**.

## 8. Agente de IA conversacional (WhatsApp/Instagram) — **futuro**

- **Estado**: **futuro** (§C.2.3, referenciado en `06_funcionalidades.md` sección Futuro).
- **Nota**: depende además de que exista canal WhatsApp/Instagram activo — ver secciones 2 y 6.
- **Costo**: **No evidenciado**.
