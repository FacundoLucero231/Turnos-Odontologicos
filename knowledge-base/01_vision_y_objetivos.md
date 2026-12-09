# Visión y Objetivos

## Propósito del sistema

**Global_Odontologia** es una aplicación web de gestión odontológica para consultorios de Argentina que digitaliza la reserva de turnos online 24/7, las confirmaciones y recordatorios, y la gestión clínica básica, con el fin de que odontólogos y consultorios dejen de perder pacientes y horas por la agenda telefónica o manual.

El sistema nace para un segmento específico — consultorios y odontólogos en Argentina — donde la agenda se administra mayormente por teléfono o cuaderno, los pacientes no pueden reservar fuera del horario de atención y las ausencias (no-shows) se detectan tarde. La propuesta de valor inicial es simple: **una agenda digital que el paciente puede usar a cualquier hora, con confirmaciones automáticas y una ficha clínica mínima pero suficiente**, sin la complejidad ni el costo de una suite clínica completa.

## Objetivos por actor

| Actor | Objetivo principal | Objetivos secundarios |
|---|---|---|
| **Odontólogo / Administrador** | Administra la agenda del consultorio (turnos, bloqueos, disponibilidad) y atiende a los pacientes con información clínica a mano. | Gestionar la ficha clínica básica; controlar quién accede a qué (RBAC); revisar el estado de turnos y cobros con trazabilidad. |
| **Asistente** | Apoya en la clínica en las tareas operativas diarias (turnos, fichas, seguimiento de pacientes). | Confirmar o reprogramar turnos; actualizar información del paciente; reducir la carga administrativa del odontólogo. |
| **Paciente** | Reservar un turno en cualquier momento (24/7) sin depender de una llamada telefónica. | Recibir recordatorios y confirmar/cancelar/reprogramar su turno de forma autogestada. |

**Nota de diseño**: a diferencia del estándar del mercado argentino (ver `docs/discovery/informe-discovery.md` §C.1), **no existe el rol recepcionista**. Es una decisión explícita del usuario: el odontólogo/administrador administra y atiende, y el asistente apoya en clínica. Ver `03_actores_y_roles.md`.

## Alcance v1.0 (MVP)

El alcance corresponde al **MVP sugerido en `docs/discovery/informe-discovery.md` §D.3**, confirmado por el usuario. **Nota:** §D.3 se entrega en **fases internas 1a y 1b** (PQ-03 resuelta — ver `06_funcionalidades.md`). Incluye:

- **Agenda multi-profesional** con vista diaria/semanal, asignación por sillón/box, duración por prestación, bloqueos, estados de turno y prevención de solapamientos.
- **Turnos online 24/7 por link público** + recordatorio y confirmación por WhatsApp (API, no número personal) con autogestión del paciente (confirmar / cancelar / reprogramar).
- **Ficha clínica con odontograma FDI** (permanente y temporal), anamnesis, evoluciones y adjuntos de fotos/Rx.
- **Presupuesto con planes de pago, caja diaria y cuenta corriente del paciente; seña con Mercado Pago.**
- **Facturación electrónica ARCA (A/B/C con CAE y QR)** y cobertura de obras sociales por plan con liquidación básica.
- **Roles y permisos (RBAC simple), respaldo automático, registro de actividad (auditoría) y exportación íntegra de datos**; cumplimiento de la **Ley 25.326 desde el diseño** (cifrado de datos sensibles, control de acceso, trazabilidad de acceso).
- **Auditoría desde el MVP**: audit trail *append-only* de accesos a fichas y cambios de estado de turnos/cobros, más **idempotencia en cobros y turnos**.
- Reserva pública sin login para el paciente (la reserva online 24/7 es imprescindible del MVP §D.3).

### Diferenciadores incluidos (§D.3)

1. Motor anti-hueco: lista de espera automática que reasigna cancelaciones/ausencias con métrica de turnos rescatados.
2. Ciclo de ausentes completo: recordatorio → confirmación → seña → reasignación → recuperación, medible en panel.
3. Cumplimiento argentino incluido en el plan base (ARCA + obras sociales + consentimientos), sin add-ons.
4. Auditoría y portabilidad visibles para el paciente (log de accesos, exportación en un clic).

## Fuera de alcance (fase 2 en adelante)

- **Suite clínica profunda**: odontograma avanzado más allá del FDI básico, periodontograma, visualizador DICOM 3D, escáneres intraorales, dictado de evoluciones por voz, análisis de radiografías con IA, simulador de sonrisa, ortodoncia especializada.
- **Multi-sede y cadenas** con liquidaciones multi-entidad; comisiones y honorarios avanzados. *El sistema NO es multi-tenant por ahora (decisión confirmada).*
- **Marketplace / directorio de captación de pacientes** y campañas de marketing segmentadas.
- **API pública para terceros**, integraciones con laboratorios y call centers con IA.
- **App nativa iOS/Android** (el MVP es web responsivo).
- **IA de dictado clínico** como función premium.

## Prioridad de calidad

**Decisión confirmada (P5): prioridad de velocidad de entrega.** Se acepta **deuda técnica deliberada** en beneficio de llegar al mercado más rápido. Esto NO afecta las decisiones no negociables: la seguridad de datos sensibles (Ley 25.326), la auditoría desde el MVP y la idempotencia de cobros/turnos se mantienen como mínimo obligatorio; la deuda técnica se acepta en el resto (p. ej. pruebas automatizadas, refactorizaciones, optimizaciones de rendimiento).

## Métricas de éxito

> Los valores numéricos exactos son **Suposición:** — no hay cliente piloto ni datos históricos del consultorio objetivo. Definirlos con un piloto real es una pregunta abierta (ver `10_preguntas_abiertas.md`).

- **Reservas fuera de horario**: proporción de turnos creados vía link público (medible desde el día 1 con la reserva online habilitada).
- **Reducción de llamadas telefónicas** para agenda (encuesta simple al odontólogo/administrador tras el piloto).
- **Tasa de confirmación** de turnos vía recordatorio WhatsApp vs. el estado previo manual.
- **Tasa de ausentismo (no-show)** antes vs. después de recordatorios + seña.
- **Turnos rescatados** por lista de espera automática (métrica del motor anti-hueco).
- **Criterio de éxito inicial**: un consultorio real (1 odontólogo + 1 asistente) completa un mes de operación usando la agenda y las fichas en el sistema, sin volver al cuaderno/agenda telefónica para su operación diaria.
