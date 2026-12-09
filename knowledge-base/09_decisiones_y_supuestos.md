# Decisiones y Supuestos

> Registro de las **decisiones confirmadas** por el usuario (fechadas) y de los **supuestos inferidos** durante la fundación de la KB. Toda decisión cambia la KB en los archivos indicados; todo supuesto debe poder validarse o reemplazarse sin rehacer el diseño.

## Decisiones documentadas

### DD-01 — Stack tecnológico obligatorio
**Fecha**: 2026-12-02 · **Decisión**: Frontend **HTML + CSS + TypeScript vanilla** responsivo (sin frameworks JS, bundler **Vite**) · Backend **Java 17 + Spring Boot + Gradle** · **PostgreSQL 16** · despliegue local/Docker (**Suposición:** sin cloud obligatoria).
**Contexto**: había que fijar la tecnología sin evaluación de alternativas para arrancar con un solo dev.
**Alternativas consideradas**: stacks con frameworks JS (React/Vue), Node/Python en backend, Otras BD — descartados de entrada.
**Justificación**: decisión explícita del usuario; el stack es obligatorio, no se evalúa.
**Trade-offs aceptados**: sin las productividades de un framework JS en frontend; más código manual y testing UI a mano.
**Detalle**: `02_descripcion_general.md`, `08_arquitectura_propuesta.md`.

### DD-02 — Actores: sin rol recepcionista
**Fecha**: 2026-12-02 · **Decisión**: el sistema tiene **3 actores** (Odontólogo/Administrador · Asistente · Paciente); **no existe recepcionista**.
**Contexto**: el estándar del mercado argentino sí incluye «recepción» (discovery §C.1), pero el consultorio objetivo opera distinto.
**Alternativas consideradas**: RBAC con 4 roles incluyendo recepción.
**Justificación**: decisión explícita del usuario; simplifica RBAC y onboarding (velocidad).
**Trade-offs aceptados**: si un piloto real necesita un perfil de recepción puro, habrá que extender el RBAC (PQ-10 queda abierta como evolución).
**Detalle**: `03_actores_y_roles.md`.

### DD-03 — MVP en fases internas 1a / 1b
**Fecha**: 2026-12-02 · **Decisión**: el alcance §D.3 del discovery se entrega en **fases internas**: **1a** = agenda/turnos + reserva pública + recordatorios/confirmaciones + ficha básica + RBAC + auditoría + respaldo/exportación (Ley 25.326) · **1b** = caja/cobros + presupuestos.
**Contexto**: §D.3 completo es inviable para un dev solo con prioridad de velocidad (IN-02 del `10_preguntas_abiertas.md`).
**Alternativas consideradas**: entregar §D.3 completo de una vez.
**Justificación**: mismo producto final, secuenciado para llegar antes a algo usable.
**Trade-offs aceptados**: diferenciadores avanzados llegan más tarde; el diferenciador «ciclo de ausentes completo» queda armado pieza por pieza.
**Detalle**: `06_funcionalidades.md` (PQ-03 resuelta).

### DD-04 — Sin WhatsApp Business API en la Fase 1a (PQ-01 resuelta)
**Fecha**: 2026-12-02 · **Decisión**: en la **Fase 1a el canal de recordatorios es email**. **WhatsApp Business API queda fuera de la Fase 1a** y pasa a una **fase posterior** (cuando haya ingresos o piloto).
**Contexto**: costo y operatividad de la WhatsApp Business API para un dev solo sin datos de costo verificables (PQ-01); el canal WhatsApp es el *de facto* del mercado (§C.1) pero no se pudo verificar viabilidad.
**Alternativas consideradas**: incluir WhatsApp desde 1a; SMS como canal.
**Justificación**: decisión explícita del usuario; el email permite arrancar 1a sin costo ni aprobación de plantillas.
**Trade-offs aceptados**: menor tasa de confirmación esperada vs. WhatsApp (**Suposición:**); se pierde el canal *de facto* hasta la fase posterior.
**Detalle**: `06_funcionalidades.md` (US-007), `07_flujos_principales.md` (flujo 2), `11_integraciones_externas.md`.

### DD-05 — Facturación ARCA fuera del MVP (PQ-02 resuelta)
**Fecha**: 2026-12-02 · **Decisión**: **ARCA queda fuera del MVP**; la Fase 1b opera con **caja interna** (sin comprobantes electrónicos). La reintegración es **futuro post-validación**.
**Contexto**: integración técnica costosa (certificados, WS, homologación) y dependiente de asesoría tributaria; el operador no puede decidir el régimen solo.
**Alternativas consideradas**: variante acotada en 1b (solo Factura C); espectro completo desde 1a.
**Justificación**: decisión explícita del usuario; quita la dependencia crítica más pesada del camino crítico.
**Trade-offs aceptados**: se difiere un diferenciador real verificado en el mercado (solo 2 de 18 sistemas lo demuestran — §C.2.1).
**Detalle**: `06_funcionalidades.md` (US-021), `07_flujos_principales.md` (flujo 4), `11_integraciones_externas.md`.

### DD-06 — Ley 25.326 desde el diseño
**Fecha**: 2026-12-02 · **Decisión**: cumplimiento de la **Ley 25.326** (datos sensibles) como requisito de arquitectura desde el MVP: cifrado, control de acceso y trazabilidad de acceso.
**Contexto**: datos de salud de pacientes; el compliance no es opcional ni fase posterior.
**Alternativas consideradas**: postergar compliance a una fase posterior.
**Justificación**: decisión confirmada; riesgo legal y de confianza inaceptable.
**Trade-offs aceptados**: fricción adicional de diseño (audit trail, consentimientos versionados).
**Detalle**: `05_reglas_de_negocio.md` (dominio Seguridad), RN-29, RN-37.

### DD-07 — Auditoría append-only e idempotencia desde el MVP
**Fecha**: 2026-12-02 · **Decisión**: `AuditoriaLog` **append-only** (sin UPDATE/DELETE para nadie) e **idempotencia** de cobros y creación de turno (RN-13, RN-25) son **mínimo obligatorio, exentos de deuda técnica**.
**Contexto**: la prioridad de velocidad acepta deuda técnica, pero no en las bases de la confianza del producto.
**Alternativas consideradas**: auditoría e idempotencia como mejoras posteriores.
**Justificación**: decisión confirmada; sin esto, la exportación/auditoría exigidas por la ley y los cobros no son confiables.
**Trade-offs aceptados**: esfuerzo inicial en constraints de BD y claves de idempotencia.
**Detalle**: `05_reglas_de_negocio.md` (excepciones globales), `08_arquitectura_propuesta.md`.

### DD-08 — Prioridad: velocidad de entrega
**Fecha**: 2026-12-02 · **Decisión**: **prioridad de velocidad** con **deuda técnica deliberada**; operador **dev solo, sin piloto**.
**Contexto**: producto en fase cero, sin cliente piloto ni equipo.
**Alternativas consideradas**: calidad máxima desde el día 1; múltiples fases de pulido.
**Justificación**: decisión confirmada (P5 de la entrevista de fundación); llegar al mercado rápido.
**Trade-offs aceptados**: deuda técnica en pruebas automatizadas, refactorizaciones y rendimiento — **sin tocar** seguridad, auditoría ni idempotencia (DD-06, DD-07).
**Detalle**: `01_vision_y_objetivos.md` (Prioridad de calidad).

### DD-09 — Single-tenant puro, sin `tenant_id` en el esquema (PQ-08 resuelta)
**Fecha**: 2026-12-04 · **Decisión**: el modelo de datos **no anticipa `tenant_id`** — single-tenant puro desde la primera migración (una cuenta por consultorio, sin campo de aislamiento por tenant en tablas ni queries).
**Contexto**: PQ-08 era el gate de C-02; la decisión «no multi-tenant por ahora» ya estaba confirmada, faltaba definir si se anticipaba el campo.
**Alternativas consideradas**: anticipar `tenant_id` con valor fijo en todas las tablas (migración futura barata, complejidad menor en el MVP); diferir la pregunta.
**Justificación**: decisión explícita del usuario; simplicidad para el MVP (DD-08) y regla de no agregar `tenant_id` por cuenta propia.
**Trade-offs aceptados**: si aparece un piloto/uso multi-sede real, la migración tardía toca todas las tablas y consultas — riesgo alto con datos de salud; queda documentado como costo aceptado y PQ-08 puede reabrirse entonces.
**Detalle**: `04_modelo_de_datos.md` (nota multi-tenant), `10_preguntas_abiertas.md` (PQ-08 resuelta).

### DD-10 — Caja manual/transferencia en la Fase 1b, Mercado Pago fuera del MVP (PQ-11 resuelta)
**Fecha**: 2026-12-06 · **Decisión**: la Fase 1b opera con **caja manual** (efectivo, transferencia y tarjeta **registrados a mano** en `MovimientoCaja`); **Mercado Pago queda fuera del MVP** y el change **C-25 se retira del roadmap**.
**Contexto**: PQ-11 era la única decisión pendiente de la KB; el operador la resolvió como «caja manual / transferencia».
**Alternativas consideradas**: integrar Mercado Pago en 1b (preferencia de pago + webhook firmado con idempotencia por `clave_externa` + liberación de turno por seña impaga).
**Justificación**: sin cuenta con credenciales de producción, sin cliente piloto y sin validación de demanda de pagos online, la integración agrega riesgo operativo (KYC, webhook confiable) a cambio de poco valor hoy.
**Trade-offs aceptados**: **RN-28** (liberación automática del turno por seña impaga) **no aplica en el MVP** — la seña se registra manualmente en C-21 y su liberación queda como proceso manual/futuro; **US-018** queda diferida. Si se integra más adelante, entra como change futuro que depende de C-13 y C-21.
**Detalle**: `10_preguntas_abiertas.md` (PQ-11 resuelta), `11_integraciones_externas.md` §3, `06_funcionalidades.md` (US-016/US-018).

### Decisiones pendientes (no confundir con supuestos)

_Sin decisiones pendientes — PQ-11 resuelta el 2026-12-06 (DD-10)._

## Supuestos inferidos

> Agrupados por dominio. Origen: documentos `01`–`08` y `11` de esta KB donde están marcados como **Suposición:**. Ninguno está confirmado por usuario/piloto.

### Herramientas y plataforma

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-01 | Bundler de frontend = **Vite** | `02_descripcion_general.md` | Bajo: es un cambio de herramienta sin tocar reglas de negocio | Probar el build inicial; cambiar a esbuild u otro si falla |
| SU-02 | **Java 17 LTS** exacto | `02_descripcion_general.md` | Bajo: Spring Boot 3.x soporta 17+ | Confirmar compatibilidad al crear el proyecto Gradle |
| SU-03 | **PostgreSQL 16** exacto (mínimo declarado 14+) | `02_descripcion_general.md`, `04_modelo_de_datos.md` | Bajo | Usar la imagen Docker oficial 16; reglas aplicables desde 14 |
| SU-04 | Despliegue **local/Docker Compose**, sin cloud obligatoria; sin CI/CD en el MVP | `02_descripcion_general.md`, `08_arquitectura_propuesta.md` | Medio: si el despliegue real necesita servidor/cloud, sumar operación no planificada | Definir dónde correrá el primer consultorio piloto |
| SU-05 | Migraciones de esquema con **Flyway**; frontend estático servido por el propio Spring Boot | `08_arquitectura_propuesta.md` | Bajo: intercambiables (Liquibase, nginx) | Decisión técnica al iniciar el desarrollo |

### Seguridad y acceso

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-06 | Autenticación con **JWT o sesión server-side** (sin definir aún) | `08_arquitectura_propuesta.md` | Medio: afecta flujo de login, expiración y logout (flujo 1 de `07_flujos_principales.md`) | Elegir al iniciar el backend con criterio de simplicidad |
| SU-07 | **Cifrado en reposo** de campos/tablas sensibles (anamnesis, adjuntos) | RN-29 (`05_reglas_de_negocio.md`) | Alto: requisito de Ley 25.326; si no aplica, reevaluar alcance de compliance | Consultar enfoque viable (pgcrypto / cifrado a nivel de tabla) con datos de prueba |
| SU-08 | Hash de contraseñas **BCrypt/Argon2** y rate limiting básico de login | RN-33 (`05_reglas_de_negocio.md`) | Bajo: buena práctica estándar de Spring Security | Definir en la implementación de auth |
| SU-09 | Token de paciente ≥ **128 bits**, un solo turno, con expiración | RN-32 (`05_reglas_de_negocio.md`) | Bajo | Revisar generación de tokens al implementar |
| SU-10 | Medidas anti-abuso de la reserva pública: rate limiting y **captcha opcional** | RN-34 (`03_actores_y_roles.md`) | Medio: sin ellas, la reserva 24/7 es abusable | Observar tráfico tras lanzamiento público |

### Agenda y turnos

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-11 | Zona horaria del consultorio = `America/Argentina/Buenos_Aires` | RN-06 | Medio: turnos corridos si el consultorio opera en otra zona | Configurable por consultorio al implementar |
| SU-12 | Parámetros de recordatorio: **24 h** (y opcional 3 h) antes, configurables | RN-14 | Bajo: son configurables por diseño | Validar con piloto (PQ-07) |
| SU-13 | Anticipación mínima, ventana de cancelación, tolerancia de gracia y límite de reprogramaciones = valores por defecto configurables | RN-05, RN-10, RN-11 (PQ-07) | Medio: reglas mal calibradas afectan no-show y experiencia del paciente | Consultar/ajustar con un consultorio real |
| SU-14 | Asignación por **sillón/box** entra completa en Fase 1a (si no, anti-solapamiento solo por profesional) | RN-07 | Medio: alcance de 1a puede crecer o recortarse | Definir al planificar 1a |

### Recordatorios y notificaciones

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-15 | Cola de recordatorios interna con job programado, sin broker externo | `04_modelo_de_datos.md` (Recordatorio) | Bajo: suficiente para un consultorio | Cargar volumen real y medir |
| SU-16 | Proveedor de **email SMTP** para la Fase 1a (**no elegido**; dominio con SPF/DKIM) | `11_integraciones_externas.md` | Medio: entregabilidad de recordatorios afecta el objetivo anti-no-show | Elegir proveedor al iniciar 1a y probar entrega |
| SU-17 | Un fallo de envío no bloquea el turno; queda `FALLIDO` visible en panel | RN-15 | Bajo | Revisar comportamiento en panel |

### Clínica

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-18 | Anamnesis como **JSONB flexible** en el MVP (migración normalizada después) | `04_modelo_de_datos.md` | Medio: consultas estructuradas difíciles si crece | Evaluar tras uso real |
| SU-19 | Nivel exacto de edición del Asistente en el odontograma (puede anotar evoluciones, no cerrar estados) | RN-20 | Medio: definir frontera clínica mal afecta el RBAC | Validar con odontólogo (sin piloto aún) |
| SU-20 | Redacción inicial del consentimiento (Ley 25.326) a revisar con asesor | `04_modelo_de_datos.md` (seed) | Alto: texto legal defectuoso invalida el consentimiento | Revisión legal antes del primer uso real |

### Caja y presupuestos (Fase 1b)

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-21 | Planes de pago en cuotas **manuales, sin intereses** | `04_modelo_de_datos.md`, US-019 | Bajo | Validar con consultorio |
| SU-22 | Ventana de seña de **24 h** antes de liberar el turno | RN-28 | Medio: ventana mal calibrada afecta reservas y no-show | Configurable; validar con piloto |
| SU-23 | Cierre de caja sin anulación en el MVP (solo ajustes) | RN-26 | Medio: error de cierre requiere ajuste manual auditado | Validar con operación real |
| SU-24 | Seed data (prestaciones, horarios 09:00–18:00, catálogo de obras sociales) = valores de ejemplo | `04_modelo_de_datos.md` | Bajo: es configurable por el admin | Carga manual en onboarding |

### Paciente

| ID | Supuesto | Origen | Riesgo si es falso | Cómo validar |
|---|---|---|---|---|
| SU-25 | Paciente **sin login**: autogestión solo por link tokenizado (PQ-09 con supuesto actual) | `03_actores_y_roles.md` | Medio: si se pide cuenta, cambia modelo de datos y flujos | Decidir antes de una fase posterior |
| SU-26 | Al menos un dato de contacto (`telefono` o `email`) obligatorio para reservar | `04_modelo_de_datos.md` | Medio: sin email, el recordatorio de Fase 1a no llega (**ver DD-04**) | Definir validación en la reserva pública |

---

**Regla de mantenimiento**: cada vez que un supuesto se confirme, se mueve a *Decisiones documentadas* con su fecha; cada nueva decisión del usuario se agrega aquí y se refleja en los archivos afectados (ver `README.md`).
