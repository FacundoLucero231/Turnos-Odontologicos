# Reglas de Negocio

Cada regla tiene un código único `RN-NN` para trazabilidad. Origen de cada regla: **decidida** (confirmada por el usuario / discovery verificado) o **Suposición:** (inferida, sin piloto que la valide — ver PQ-07).

> Prioridad de calidad: velocidad de entrega con deuda técnica deliberada, **excepto** seguridad (Ley 25.326), auditoría append-only e idempotencia de cobros/turnos, que son mínimo obligatorio (`01_vision_y_objetivos.md`).

## Dominio: Agenda (RN-01 … RN-07)

- **RN-01 — Solapamiento prohibido**: no puede existir dos turnos activos (`RESERVADO` o `CONFIRMADO`) del mismo profesional en franjas horarias que se superpongan, ni en el mismo sillón/box si se usa asignación por sillón. La validación es atómica en el servidor (creación y edición). — *Origen: decidida (estándar de mercado §C.1, imprescindible del MVP §D.3).*
- **RN-02 — Duración variable por prestación**: la duración de un turno la define la prestación elegida (`Prestacion.duracion_min`), no un valor fijo. El admin configura duraciones y precios. — *Origen: decidida (§D.3); valores por defecto de seed = **Suposición:** (PQ-07).*
- **RN-03 — Bloqueos de agenda**: los bloques (franjas no disponibles) se cargan por profesional y fecha; impiden reservas nuevas en esa franja pero **no** alteran turnos ya existentes (esos se cancelan o reprograman de forma explícita con trazabilidad). — *Origen: decidida (§C.1).*
- **RN-04 — Sobreturno**: solo el Odontólogo/Administrador puede crear un turno que exceda la disponibilidad regular (sobrecupo); el turno queda marcado como sobreturno en el registro y genera auditoría. El Asistente no puede sobreturnar. — *Origen: **Suposición:** (no confirmado con piloto; decisión de diseño coherente con PQ-04).*
- **RN-05 — Anticipación mínima y ventana de cancelación**: existe una anticipación mínima para reservar por link público y una ventana de cancelación sin costo para el paciente. Ambas son **parámetros configurables** por el admin, no valores hardcodeados. — *Origen: **Suposición:** (PQ-07; valores por defecto a validar con piloto).*
- **RN-06 — Horario del consultorio**: la disponibilidad pública se calcula en la zona horaria del consultorio (**Suposición:** America/Argentina/Buenos_Aires), respetando `HorarioProfesional` y `BloqueoAgenda`. — *Origen: **Suposición:**.*
- **RN-07 — Asignación por sillón/box**: cuando hay más de un sillón, la disponibilidad y el anti-solapamiento consideran sillón además del profesional. — *Origen: decidida como estándar (§C.1); **Suposición:** que entra completa en fase 1a — de lo contrario, el MVP 1a valida solapamiento solo por profesional y el sillón queda como columna informativa.*

## Dominio: Turnos (RN-08 … RN-13)

- **RN-08 — Máquina de estados**: los estados válidos son `RESERVADO → CONFIRMADO → ATENDIDO`, con transiciones a `CANCELADO` y `AUSENTE` según la máquina documentada en `04_modelo_de_datos.md`. Toda transición es auditada. — *Origen: decidida (estados estándar §C.1); transiciones exactas = **Suposición:**.*
- **RN-09 — Confirmación del turno**: el paciente confirma desde el link tokenizado (autogestión) o el admin manualmente. La confirmación cambia `RESERVADO → CONFIRMADO` y registra fecha/hora de confirmación. — *Origen: decidida (§D.3: autogestión confirmar/cancelar/reprogramar).*
- **RN-10 — Ausente (no-show)**: si al vencer la ventana de gracia (**Suposición:** fin de la jornada del día anterior + tolerancia configurable) el turno no está confirmado ni atendido, pasa a `AUSENTE`; si el paciente se presentó y no se atendió, el clínico lo marca manualmente. — *Origen: **Suposición:** (PQ-07; política exacta a validar).*
- **RN-11 — Reprogramación**: el paciente puede reprogramar su turno por link hasta la anticipación mínima; **Suposición:** se admite un máximo de N reprogramaciones por turno (N configurable, por defecto 2) para evitar abuso. Crea un turno nuevo con trazabilidad al original. — *Origen: **Suposición:** (PQ-07).*
- **RN-12 — Lista de espera**: al liberarse un cupo (cancelación o ausente), los pacientes en lista de espera para esa prestación/profesional son notificados por orden de ingreso. **Suposición:** en el MVP la notificación es simple (aviso de disponibilidad); el *motor anti-hueco* con reasignación automática en tiempo real es diferenciador de fase posterior (ver `06_funcionalidades.md`, Futuro). — *Origen: decidida como diferenciador (§D.3.1) — alcance acotado en el MVP = **Suposición:**.*
- **RN-13 — Idempotencia de creación de turno**: toda creación de turno acepta una `clave_externa`; un reintento con la misma clave devuelve el turno existente en lugar de duplicar. — *Origen: decidida (idempotencia en cobros y turnos desde el MVP, exenta de deuda técnica).*

## Dominio: Automatización (RN-14 … RN-17)

- **RN-14 — Recordatorio automático**: a cada turno `RESERVADO`/`CONFIRMADO` se le programa al menos un recordatorio antes de la fecha/hora (**Suposición:** 24 h antes y, opcionalmente, 3 h antes; parámetros configurables). — *Origen: decidida como funcionalidad (§D.3: recordatorio por WhatsApp); frecuencia = **Suposición:**.*
- **RN-15 — Estados de envío**: cada envío queda registrado en `Recordatorio` con estado `PENDIENTE → ENVIADO → ENTREGADO/FALLIDO`; un fallo no bloquea el turno, solo queda visible en el panel. — *Origen: **Suposición:** (buena práctica operativa).*
- **RN-16 — Opt-out del paciente**: si el paciente responde baja/STOP o solicita no recibir mensajes, se marca `OPT_OUT` y no se le envían más recordatorios (se mantiene el registro mínimo para operar su turno). — *Origen: **Suposición:** (consentimiento, coherente con Ley 25.326).*
- **RN-17 — Canal de respaldo**: si WhatsApp no está disponible o su costo/viabilidad (PQ-01) no se resuelve, el recordatorio se envía por email (canal alternativo). El canal por defecto es configurable. — *Origen: **Suposición:** (estrategia de contingencia ante PQ-01).*
- **RN-18 — Confirmación del paciente vía link**: el enlace de autogestión del recordatorio permite confirmar / cancelar / reprogramar sin login; el token es de un solo turno y expira (**Suposición:** al finalizar el turno + ventana de gracia). — *Origen: decidida (§D.3, autogestión); detalle de expiración = **Suposición:**.*

## Dominio: Clínica (RN-19 … RN-23)

- **RN-19 — Acceso a la ficha solo personal clínico**: la `FichaClinica`, odontograma, evoluciones y adjuntos son inaccesibles sin autenticación; solo los roles ADMIN y ASISTENTE acceden, y **cada acceso y modificación genera registro en `AuditoriaLog`**. — *Origen: decidida (Ley 25.326 + RBAC confirmado).*
- **RN-20 — Separación clínica ADMIN/ASISTENTE**: el Asistente puede registrar datos operativos y evoluciones; el diagnóstico y el odontograma definitivo (estado definitivo por diente) competen al Odontólogo. **Suposición:** el nivel exacto de edición del asistente en el odontograma se define en implementación (p. ej. puede anotar evoluciones pero no cerrar estados). — *Origen: decidida como principio (`03_actores_y_roles.md`); detalle = **Suposición:**.*
- **RN-21 — Sin acceso del paciente a la ficha**: el paciente no tiene login ni ruta a la ficha clínica; su autogestión se limita a su turno (confirmar/cancelar/reprogramar) vía token. — *Origen: decidida (PQ-09 supuesta actual: sin login).*
- **RN-22 — Versionado del odontograma**: cada guardado del odontograma crea una versión con autor y fecha; no se pisa el historial silenciosamente. — *Origen: decidida (diferenciador §C.2.5; ya contemplada en el audit trail del MVP).*
- **RN-23 — Consentimiento de datos**: el paciente registra consentimiento para tratamiento de datos sensibles (Ley 25.326) antes de la primera ficha; el texto queda versionado. — *Origen: decidida (compliance desde el diseño); forma exacta de captura = **Suposición:**.*

## Dominio: Caja (RN-24 … RN-28) — fase 1b

- **RN-24 — Caja solo Odontólogo/Administrador**: el Asistente **no** tiene acceso a `MovimientoCaja` (ni crear ni consultar). Caja es exclusiva del rol ADMIN. — *Origen: **decidida** (PQ-04 resuelta por el usuario).*
- **RN-25 — Idempotencia de cobros**: todo cobro/seña se registra con `clave_externa` obligatoria y única; reintentos de red, doble click o reenvío de webhook con la misma clave no generan un movimiento duplicado (devuelven el existente). — *Origen: decidida (idempotencia desde el MVP, exenta de deuda técnica).*
- **RN-26 — Cierre de caja diario**: existe cierre de caja por fecha, generado solo por ADMIN, que congela el resumen del día; los movimientos posteriores al cierre quedan registrados con auditoría (**Suposición:** sin anulación de cierre en el MVP, solo ajustes). — *Origen: **Suposición:** (práctica estándar §C.1 «caja diaria»).*
- **RN-27 — Cuenta corriente del paciente**: los cobros y señas vinculados a un paciente impactan su cuenta corriente; el saldo es derivado de los movimientos (no un campo editable a mano). — *Origen: decidida (§D.3 «cuenta corriente del paciente»).*
- **RN-28 — Seña libera turno**: cuando aplica seña con Mercado Pago, el turno queda sujeto al pago dentro de una ventana (**Suposición:** 24 h); si no se paga, el turno se libera y entra al ciclo de reasignación. — *Origen: decidida (diferenciador §C.2.2); ventana = **Suposición:**. Estado: condicionada a viabilidad de Mercado Pago (integración prevista §D.3).*

## Dominio: Seguridad (RN-29 … RN-34)

- **RN-29 — Ley 25.326 desde el diseño**: cifrado de datos sensibles (TLS en tránsito; **Suposición:** cifrado en reposo de campos sensibles o de tablas clínicas), control de acceso por rol y trazabilidad de acceso implementados desde el MVP, no como fase posterior. — *Origen: decidida (compliance confirmado).*
- **RN-30 — RBAC simple rol → permisos**: toda petición autenticada se autoriza contra la matriz de `03_actores_y_roles.md`; por defecto el acceso está **denegado** si el recurso/acción no está en la matriz. — *Origen: decidida (RBAC simple confirmado).*
- **RN-31 — Auditoría append-only**: `AuditoriaLog` no admite UPDATE ni DELETE por nadie (incluido el admin); el privilegio se revoca a nivel de base de datos. Aplica a accesos a fichas y cambios de estado de turnos y cobros. — *Origen: decidida (auditoría desde el MVP, exenta de deuda técnica).*
- **RN-32 — Token de paciente**: los links de autogestión usan tokens aleatorios de alta entropía (**Suposición:** ≥ 128 bits), un solo turno, con expiración; no se usan identificadores incrementales adivinables. — *Origen: decidida como mecanismo (link tokenizado); parámetros = **Suposición:**.*
- **RN-33 — Sesiones de personal**: login con contraseña hasheada (algoritmo fuerte, p. ej. BCrypt/Argon2 — **Suposición:**), expiración de sesión y logout; reintentos de login limitados (**Suposición:** rate limiting básico). — *Origen: **Suposición:** (buena práctica; no confirmado en detalle).*
- **RN-34 — Reserva pública protegida**: el endpoint público de reserva tiene medidas anti-abuso ligeras (rate limiting, validación de datos, **Suposición:** captcha opcional) sin exigir login. — *Origen: decidida como accesible sin login (§D.3); medidas = **Suposición:**.*

## Dominio: Datos (RN-35 … RN-37)

- **RN-35 — Respaldo automático**: backup automático periódico de la base de datos (**Suposición:** diario, retenido 30 días), verificable con restauración de prueba. — *Origen: decidida como imprescindible (§D.3); frecuencia/retención = **Suposición:**.*
- **RN-36 — Exportación íntegra**: ADMIN puede exportar los datos del consultorio (pacientes, turnos, fichas, caja, presupuestos) en formato estándar legible (CSV/JSON + adjuntos); la exportación genera auditoría. — *Origen: decidida (§D.3, exportación íntegra desde el MVP).*
- **RN-37 — Derechos del titular de datos**: ante solicitud del paciente, el admin habilita acceso, rectificación o eliminación de sus datos conforme Ley 25.326; la eliminación respeta la retención clínica/legal (**Suposición:** mecanismo manual en el MVP, con registro en auditoría). — *Origen: decidida (Ley 25.326); procedimiento = **Suposición:**.*

## Dominio: Excepciones globales

- **Toda operación sensible es idempotente o reintentable**: creación de turno (RN-13) y cobros (RN-25) usan `clave_externa`; el resto de operaciones admiten reintentos sin efectos duplicados cuando haya escritura. — *Origen: decidida.*
- **Toda transición de estado y acceso a ficha auditan**: incluso si una regla anterior no lo menciona, `AUDITORIA` es el default para Turno, MovimientoCaja y FichaClínica. — *Origen: decidida.*
- **Configurable > hardcodeado**: parámetros operativos (duraciones, anticipación, tolerancias, frecuencia de recordatorios, ventana de seña) son configurables por el admin porque no hay piloto que valide valores fijos (PQ-07). — *Origen: **Suposición:** derivada de PQ-07.*
