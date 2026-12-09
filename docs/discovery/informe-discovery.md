# Discovery — Investigación competitiva de sistemas de gestión odontológica con agenda y turnos

**Proyecto:** Global_Odontologia
**Fase:** Discovery (variante *competitors* — investigación competitiva exhaustiva)
**Alcance confirmado por el brief:** Argentina (prioridad), Latinoamérica, y soluciones internacionales relevantes.
**Fecha de consulta de todas las fuentes listadas en «Fuentes»:** 2026-12-02 (verificación posterior: 2026-12-09, ver «Verificación de fuentes»).
**Idioma y criterio:** español formal, criterio crítico.

---

## Nota metodológica (cómo leer este documento)

1. **Separación estricta entre funcionalidad comprobada y afirmación comercial.** Toda afirmación de un proveedor que no pudo verificarse en su sitio oficial, documentación pública o marketplace verificable queda marcada como **«No evidenciado»**. Las cifras de clientes, ahorros y porcentajes de reducción de ausentismo (p. ej. «−90 % de inasistencias») se consignan **como afirmación del proveedor**, nunca como hecho.
2. **Cobertura parcial aceptada.** Donde el proveedor no publica precio, condiciones o seguridad, la celda dice «No publicado / a cotizar» o «No evidenciado»; completar huecos con suposiciones habría vulnerado el encargo.
3. **Sistema de citas:** `[S#]` remite a la sección **Fuentes**, donde cada entrada incluye URL y fecha de consulta (2026-12-02).
4. **Orden de la tabla A:** relevancia para Argentina (producto con foco local, cumplimiento local y canal de venta local primero; productos internacionales al final).
5. **Alcance de la búsqueda de candidatos del brief:** de los nombres sugeridos en el encargo, solo algunos resultaron verificables como sistemas con agenda para odontología (ver §A.3 «Candidatos evaluados sin evidencia suficiente»).

---

## A. Tabla comparativa de sistemas (18 sistemas, ordenados por relevancia para Argentina)

> Columnas condensadas por legibilidad; el detalle por sistema (segmento, operación, seguridad y cumplimiento, fortalezas/limitaciones, evidencia de adopción) está en §A.1. «NE» = **No evidenciado**.

### A.1 Tabla comparativa principal

| # | Sistema · proveedor · país | Modalidad | Agenda y turnos (comprobado en fuente oficial) | Turnos digitales y automatización | Clínica odontológica | Administración · integraciones locales | Precio publicado (consulta 2026-12-02) |
|---|---|---|---|---|---|---|---|
| 1 | **DentalSoft** · La Plata/Rosario, AR [S1] | SaaS / nube (navegador) | Vista diaria, semanal y mensual con *drag & drop*, bloqueos, sobreturnos, urgencias, filtro por profesional o sucursal | Reserva online con disponibilidad real; confirmar/cancelar desde el link del recordatorio; recordatorios por WhatsApp y email; asistente virtual con IA que agenda 24 h [S1] | Historia clínica con odontograma interactivo (permanente, temporal, mixta); ortodoncia | Caja, cuenta corriente, obras sociales con cobertura y liquidaciones, reportes en PDF; Mercado Pago; WhatsApp; **facturación ARCA: NE** | **No publicado** (demo sin tarjeta); fuente secundaria indica ARS 30.000/60.000 [S24] — *no verificado en sitio oficial* |
| 2 | **Denteo** (Datasoluciones) · AR [S15][S16] | SaaS / nube | Agenda con 6 estados de turno; multi-profesional desde el plan básico; **sincronización bidireccional con Google Calendar** e importación de eventos | Recordatorios por **WhatsApp Business con plantillas aprobadas** (7 mensajes incluidos); turnos online NE; cancelación/reprogramación NE pública | Odontograma digital, evolución por sesión, adjuntos (Rx, fotos), recetas y consentimientos, trazado cefalométrico (Enterprise) | **Factura electrónica ARCA (A/B/C, CAE, QR)**; presupuestos con planes de pago; roles y permisos; reportes CSV/PDF; migración asistida desde Bilog | Publicado: prueba 15 días; **Basic ARS 30.000/mes · Professional 45.000 · Enterprise 80.000** [S16] |
| 3 | **Dentidad** (Solvianweb) · Río Tercero, AR [S3] | SaaS / nube | Vista día y semana con 5 estados; multi-sede con agenda/caja/permisos por sede; bloqueos por franja | Link público de reserva; recordatorios WhatsApp con link de confirmación/ausencia que actualiza el estado solo; **seña con Mercado Pago** que libera el turno si no se paga; portal del paciente sin contraseña y ficha previa por QR | Odontograma (doble vista inicial/actual, 5 caras, 8 procedimientos), anamnesis adulto y odontopediátrica, evoluciones ancladas a pieza y cara, galería de fotos/Rx/informes | Caja diaria por medio de pago, presupuestos con cuotas, nomenclador y comisiones, 70+ obras sociales argentinas precargadas, **Factura C electrónica ARCA con CAE y QR** (plan Multi-sede) | Publicado: 14 días gratis; **Esencial ARS 25.000/mes · Clínica 42.500 · Multi-sede 150.000** (IVA incl., promo 50 % 3 meses) [S3] |
| 4 | **OCLÜ** · AR/ES/LatAm [S17] | SaaS / nube + app iOS/Android | Agenda en día, semana y mes (web y app); multi-box y multi-sede; permisos por usuario con registro de cambios | **Autoagenda** (link de reserva) como add-on; recordatorios con botones, presupuestos y reprogramación por WhatsApp como add-on; portal del paciente, registro online, link de actualización de ficha, consultas virtuales | Odontograma, **periodontograma**, evoluciones, multimedia 3D, **visualizador DICOM** (add-on), smile design y armonización facial (add-ons), dictado de evoluciones por voz | Tesorería, presupuestos, seguros médicos, honorarios, laboratorio, stock; **facturación electrónica AFIP/ARCA como add-on**; **API pública REST** (n8n, Make, Zapier); WhatsApp como add-on (costo por mensaje lo paga Meta) | Publicado: **desde ARS 35.000 + IVA o USD 25/mes**; CORE 35.000 · STUDIO 55.000 · SIGNATURE 80.000 + IVA; add-ons aparte; registro gratis [S17] |
| 5 | **Bilog** · AR [S7][S8] | SaaS / nube + App Web y App Mobile | Agenda diaria y semanal (la semanal solo en Lite/Premium), estados de turno, horarios personalizados por profesional, confirmaciones, alta por QR | Agenda online y turnos para pacientes nuevos (pack incluido en Lite/Premium), cancelación y consulta de turnos por el paciente, recordatorios por WhatsApp (individual) | Historia clínica digital, odontograma interactivo, anamnesis (acceso completo en Premium), dictado por IA (iAngela), consentimientos con firma electrónica | Caja, bancos, proveedores, **liquidaciones a profesionales, a obras sociales y a laboratorios**, KPI e indicadores; Mercado Pago NE; **facturación ARCA: NE**; app mobile | Publicado: **Freemium gratis (1 profesional, hasta 50 pacientes)**; Lite y Premium **a cotizar por usuario** [S8] |
| 6 | **FLAP** (Tu WebMaster) · AR [S5][S6] | SaaS / nube | Agenda por profesional con especialidades, box, duración y disponibilidad; bloqueos; estados de turno, seña y cobro visibles; analíticas de agenda; lista de espera y turnos recuperados | Turnero 24/7 desde la web propia, señas, confirmación automática, check-in por DNI desde QR/tótem, reseñas de Google, **Google Calendar y Meet** | Historia clínica digital con versiones, **odontograma FDI** (piezas, superficies, eventos), ortodoncia y evoluciones | Señas y cobros con Mercado Pago; tesorería/caja/cuenta corriente y liquidación de honorarios **solo en plan Profesional**; web con SEO; **WhatsApp vía packs adicionales**; facturación ARCA NE | Publicado: **Plan Gratis (30 turnos/mes) · Personal ARS 12.000 · Equipo 39.900 · Profesional 68.900/mes**; 0 % comisión [S6] |
| 7 | **Odonto.ar** · AR [S4] | SaaS / nube | Agenda de todo el equipo en día, semana o mes; cada turno con su duración y motivo de consulta | Link público de turnos online con reglas de anticipación, cancelación y reprogramación definidas por el profesional; recordatorios NE | Odontograma e historia clínica con registro de quién modificó y cuándo; radiografías y estudios; presupuestos y tratamientos | Obras sociales y coberturas; panel de finanzas; nomenclador personalizable; importación desde Excel; Mercado Pago como medio de pago de la suscripción; integraciones NE | Publicado: **30 días gratis**; **Individual USD 29/mes · Profesional USD 49 · Clínica USD 79** (pago en ARS por Mercado Pago) [S4] |
| 8 | **Elbi** · Córdoba, AR [S9] | SaaS / nube (100 % web, sin app) | Bloques de mañana/tarde, duración por prestación, varios odontólogos con vistas unificadas; evita solapamientos y cupos fuera de bloques | Recordatorio por WhatsApp 24 h antes desde el número del asistente (sin WhatsApp Business del consultorio); reserva sin registro y sin app; precios publicables o «Variable» | **NE** — es un turnero, no un sistema clínico (no hay ficha ni odontograma) | Caja/facturación NE; sin comisiones por reserva; web/canal propio del consultorio | Publicado: **plan único Premium ARS 30.000/mes por profesional**, 10 días de prueba [S9] |
| 9 | **OdontoGRAMA** (SolSoftware / J. Santolo) · AR [S10][S11] | SaaS / nube | Agendas de turnos personalizables con control de asistencia; uso por PC, tablet y celular | Turnos online NE; recordatorios NE; alta y seguimiento de pacientes | Ficha con imágenes, tratamientos, diagnósticos y motivos de consulta; odontograma; historia clínica | Caja, cuentas corrientes, facturación a prepagas/obras sociales, gastos y egresos, estadísticas; Mercado Pago y ARCA NE | Prueba gratuita declarada («creá una cuenta GRATIS»); **precios publicados: NE** [S11] |
| 10 | **Odonthia** (Genera Impacto) · AR [S18] | SaaS / nube | Agenda de turnos, reserva online, sincronización con calendario, ficha por QR, portal del paciente, sedes y roles | Recordatorios por WhatsApp (incluido en plan Pro), campañas de email, página web del consultorio, asistente de IA y notas clínicas con IA (créditos) | Odontograma FDI con temporales, **periodontograma digital**, fichas de ortodoncia, endodoncia e implantes, visor 3D de escaneos, simulador de sonrisa, radiografías con IA | Caja y reportes, obras sociales y prepagas, comisiones y liquidaciones, laboratorio, técnicos; **facturación ARCA NE**; conexión con Claude/ChatGPT | Publicado: **gestión gratis y sin límite de pacientes**; Odonthia Pro **ARS 161.500/mes** (USD 97 fuera de AR) con IA y WhatsApp automático [S18] |
| 11 | **Nexo Reserva** (Fluxtec) · AR [S19] | SaaS / nube (web, instalable en pantalla de inicio) | Tratamientos con duración real, agenda por odontólogo y por **sillón como recurso reservable**, urgencias manuales, sin superposición; equipo, permisos y comisiones | Link y QR de reservas 24/7, confirmación por email con enlace de autogestión, **WhatsApp 24 h y 2 h antes**, cancelación que libera el cupo, Google Calendar | **NE explícito:** «No incluye odontograma ni historia clínica; no reemplaza a un software dental» [S19] | Reportes de reservas e ingresos y cálculo de comisiones; caja/facturación NE; sin comisión por reserva | Publicado: **Inicial ARS 14.900/mes · Profesional 29.900 · Multi-agenda 49.900**; 30 días gratis [S19] |
| 12 | **AgendaPro** · CL (origen), presencia AR [S12] | SaaS / nube + apps iOS/Android | Agenda por odontólogo, práctica y **sillón**; duración por práctica; recordatorios por WhatsApp; Google Calendar; **reservas desde Google Maps (Google Reserve)** | Turnos online 24/7, seña o pago total con Mercado Pago, agente IA «Alex» en WhatsApp/Instagram/Messenger que agenda 24/7, campañas segmentadas, recuperación de pacientes | Historia clínica con anamnesis y evoluciones, consentimiento con firma electrónica; **odontograma propio: ambiguo** (la página tiene una sección «Historia clínica · Odontograma», pero el texto habla de adjuntar odontogramas y radiografías externas) | Caja, presupuestos, cuotas con Mercado Pago, honorarios por profesional, reportes multisede, facturación electrónica (AR), directorio/marketplace | Publicado: **desde ARS 13.900/mes**; prueba 14 días sin tarjeta [S12] |
| 13 | **Dentalink** (HealthAtom/Engenis) · CL, landing AR [S13] | SaaS / nube | Agenda **diaria, semanal y global** por profesional y sillón; **sobrecupos en carril propio**; estados de cita; confirmación desde panel lateral; filtros y reprogramación masiva | Recordatorios por WhatsApp o correo; **Contact Center con IA** que responde WhatsApp y agenda con disponibilidad real 24 h (add-on); campañas y encuestas | Odontograma, presupuestos, módulo de ortodoncia (plan Titanium), dictado por voz y simulador de sonrisa (IA incluida en todos los planes con tokens); análisis de RX con IA como add-on | Control de pagos y deuda desde la cita, comisiones y multicentro, inventario, informes; **API pública como add-on**; facturación ARCA: NE (artículo guía, no funcionalidad) | **No publicado** — «Solicitá tu cotización»; planes Esencial/Pro/Titanium; sin permanencia [S13] |
| 14 | **Clinic Cloud** (Doctoralia) · ES [S14] | SaaS / nube | Agendas múltiples con límite por plan (1/3/5/ilimitadas), +10 EUR por agenda extra; reserva online 24/7 | Recordatorios de cita, reserva online 24/7 y recordatorios por WhatsApp **vía integración Doctoralia**; campañas de marketing | Odontograma y periodontograma **solo en plan Max (79 EUR/mes)**; historial clínico, firma digital de consentimientos, recetas REMPe | Caja, presupuestos, liquidaciones, facturación electrónica (Verifactu/TicketBai — régimen español), TPV, control de jornada; Mercado Pago/ARCA/obras sociales argentinas: **NE** | Publicado: **Mini 29 € · Pro 49 € · Max 79 € /mes + IVA**; Enterprise a convenir; alta gratuita [S14] |
| 15 | **AgendaDental** · MX [S20] | SaaS / nube | Agenda **por sillón y por doctor**, usuarios ilimitados, todo incluido | Confirmación de citas por WhatsApp **desde el número del consultorio**; recuperación de pacientes; reportes; expediente con odontograma y consentimientos | Expediente, odontograma y consentimientos (alcance profundo NE en la página de precios) | Caja, cobros y corte del día; migración de agenda sin costo; facturación mexicana (CFDI) implícita en el mercado, **ARCA/MP: NE** | Publicado: **MXN 550/mes (hasta 4 sillones) o 730 (5+)**; anual equivalente a 500/667; 30 días gratis, IVA incluido [S20] |
| 16 | **Dentrix** (Henry Schein One) · US [S21] | Híbrido: Dentrix on-premise y **Ascend** (nube) | Programación de citas con online scheduling y recordatorios automatizados; analítica multi-ubicación | Reserva online, recordatorios y *two-way texting*; reputación y sitios web; IA clínica (detección en radiografías) | Charting e imagen integrados, IA clínica, documentación sin manos | Seguros dentales (elegibilidad, reclamos), facturación y cobros del modelo US; **Mercado Pago/ARCA/obras sociales argentinas: NE**; API Exchange de terceros | **No publicado** (venta por paquetes/suites con asesor); modelo US [S21] |
| 17 | **Open Dental** · US [S22] | Instalación local (Windows) + **Open Dental Cloud** | Agenda configurable multi-proveedor, portal del paciente, eReminders, eClipboard | Reserva y portal web, eReminders por email; API pública (precios de la API no encontrados en las páginas revisadas el 2026-12-09) | Odontograma completo, imagen integrada, planes de tratamiento y seguros (modelo US) | Facturación y seguros US; autoalojamiento (control del dato); Mercado Pago/ARCA: NE | Publicado: **USD 199/mes por sede/oficina** (contrato 12 meses, hasta 3 profesionales; luego tarifa reducida USD 149) + servicios aparte [S22] |
| 18 | **Eaglesoft** (Patterson/Vera) · US [S23] | Instalación local (on-premise) | Programación de citas multi-profesional; recordatorios; portal del paciente | Confirmaciones y recordatorios; reservas online (alcance NE) | Charting, imagen, planes de tratamiento | Seguros US, HIPAA; sin evidencia local para Argentina | **No publicado** (venta por contacto comercial) [S23] |

### A.2 Detalle por sistema (segmento, operación, seguridad, fortalezas/limitaciones y adopción)

**1. DentalSoft (AR)** — *Segmento:* consultorio individual y clínicas con varios profesionales y sucursales. *Modalidad:* 100 % nube, demo con datos de ejemplo sin tarjeta. *Operación:* multi-sucursal, roles configurables (administrador, secretaría, odontólogo). *Seguridad/cumplimiento:* declara privacidad, «eliminación de datos» y datos separados por clínica; **adecuación declarada a la Ley 25.326/26.529: NE**. *Fortalezas:* amplitud módulos (agenda + clínica + obras sociales + WhatsApp IA) y enfoque explícito en la realidad argentina (DNI, obras sociales, Mercado Pago). *Limitaciones:* precio no publicado; factura electrónica ARCA no evidenciada. *Adopción:* **afirmación de proveedor** — «hecho en Argentina», testimonios en sitio; cifra de clientes NE en la página consultada.

**2. Denteo (AR)** — *Segmento:* consultorios y clínicas; **también laboratorios (Denteo Lab)**. *Modalidad:* nube, datos en servidor propio en Argentina, imágenes y backups cifrados en Cloudflare R2, copia diaria. *Operación:* roles granulares, multi-profesional desde el plan básico, exportación a CSV/PDF. *Seguridad:* declara hosting en Argentina y enlace a **Ley 25.326** en su pie de página; registro de auditoría NE. *Fortalezas:* integración más profunda con **ARCA** (CAE, QR, numeración correlativa) y **Google Calendar bidireccional**; importador específico desde Bilog. *Limitaciones:* turnos online públicos y lista de espera **NE**; límites duros de pacientes y facturas por plan. *Adopción:* NE publicada.

**3. Dentidad (AR)** — *Segmento:* odontólogo independiente y consultorios con equipo (hasta 3 dentistas en el plan Clínica; sedes ilimitadas en Multi-sede). *Modalidad:* nube, multi-dispositivo con sincronización en vivo. *Operación:* sedes con agenda, caja, reportes y permisos separados; importación desde Excel/CSV con vista previa; migración asistida. *Seguridad:* backup automático declarado, roles y permisos; **adecuación legal declarada: NE** (publica términos y privacidad). *Fortalezas:* transparencia total de precios en ARS, seña por Mercado Pago con liberación automática del cupo, Factura C con CAE. *Limitaciones:* producto joven (promo de lanzamiento 50 %); apps nativas **NE** (web). *Adopción:* NE publicada («promo de lanzamiento» sugiere etapa temprana).

**4. OCLÜ (AR/ES)** — *Segmento:* consultorio (1 box) a clínica grande y multi-sede; también España. *Modalidad:* nube + apps iOS/Android nativas complementarias. *Operación:* permisos por combinación por puesto, registro de quién hizo cada cambio y cuándo (trazabilidad), chat interno por sede, migración asistida con validación. *Seguridad:* control de acceso granular y auditoría explícita; **adecuación a Ley argentina: parcialmente declarada** (facturación AFIP/ARCA y Ley 25.326 no citada en la home; los comprobantes sí están parametrizados por país). *Fortalezas:* profundidad clínica (periodontograma, DICOM, 3D), API pública y modelo de add-ons. *Limitaciones:* **arquitectura de precios por add-ons** — WhatsApp, autoagenda, facturación y API se pagan aparte, lo que encarece el caso completo; IVA adicionado. *Adopción:* NE publicada.

**5. Bilog (AR)** — *Segmento:* consultorio con 1 profesional (Freemium) hasta clínicas con varias sedes (Premium). *Modalidad:* nube + app iOS/Android + App Web. *Operación:* roles y permisos personalizados, control de acciones; liquidaciones por profesional, obra social y laboratorio; capacitación y puesta en marcha sin cargo; soporte local. *Seguridad:* «seguridad de información sensible» y control de accesos declarados; auditoría y exportación masiva **NE**. *Fortalezas:* módulo de **liquidaciones** el más completo del panel argentino; IA (iAngela) con apoyo en lectura de radiografías (con disclaimer clínico). *Limitaciones:* precios de Lite/Premium **a cotizar**; packs por volumen (turnos online, recetas, galería) que opacan el costo final; ARCA/Mercado Pago NE. *Adopción:* lista de clínicas en el sitio (APO, MB odontólogos, Ryes, Dental Centro, García Linemann, Marión) — **afirmación de proveedor sin verificación externa**.

**6. FLAP (AR)** — *Segmento:* odontólogo independiente, clínicas y cadenas; es una plataforma multi-rubro con vertical odontológica. *Modalidad:* nube, web pública con reservas. *Operación:* sucursales (1 en planes publicados), roles y permisos, recursos reservables (boxes), configuración inicial y capacitación sin cargo. *Seguridad:* acuerdo de tratamiento de datos, política de subprocesadores y eliminación de datos publicados. *Fortalezas:* plan gratis real (30 turnos/mes), lista de espera, check-in por QR, reseñas de Google, sin comisión. *Limitaciones:* **WhatsApp solo con packs adicionales**; tesorería y liquidaciones solo en el plan más caro; una sola sucursal en todos los planes publicados. *Adopción:* casos publicados en «nuestros clientes» (sin cifra verificable).

**7. Odonto.ar (AR)** — *Segmento:* odontólogo independiente y equipos de hasta 10 personas. *Modalidad:* nube. *Operación:* permisos por persona, mensajería interna, importación desde Excel. *Seguridad:* declara cifrado/respaldo en FAQ y pregunta «¿pierdo mis datos si dejo de pagar?»; texto legal publicado. *Fortalezas:* **precios en USD publicados con equivalente en ARS**, todas las funciones en todos los planes, trazabilidad de quién modificó el odontograma. *Limitaciones:* automatización/WhatsApp **NE**; administración profunda (liquidaciones, obras sociales con liquidación) NE. *Adopción:* NE publicada.

**8. Elbi (AR)** — *Segmento:* odontólogos y centros (también estética y médicos); **no es software clínico**. *Modalidad:* 100 % web, sin app ni registro del paciente. *Operación:* varios profesionales con roles (administrador/colaborador). *Seguridad:* política de privacidad publicada; trazabilidad clínica NE (no aplica). *Fortalezas:* simplicidad, duración real por prestación, recordatorio por WhatsApp sin necesidad de WhatsApp Business, plan único publicado. *Limitaciones:* **sin ficha, odontograma, caja ni facturación**; un solo canal de aviso. *Adopción:* testimonios en sitio (sin cifra).

**9. OdontoGRAMA (AR)** — *Segmento:* profesionales independientes, consultorios con varios profesionales y clínicas. *Modalidad:* nube (evolución desde PC y red local). *Operación:* uso por asociados y asistentes; respaldo gestionado declarado. *Seguridad:* «datos protegidos y disponibles 24×7»; detalle técnico NE. *Fortalezas:* facturación a prepagas/obras sociales y cuentas corrientes; prueba gratuita. *Limitaciones:* interfaz y sitio con evidencia de desactualización (copyright 2023); turnos online, WhatsApp y precios **NE**. *Adopción:* «muchos ya lo han hecho» — sin cifra.

**10. Odonthia (AR)** — *Segmento:* consultorio odontológico (independiente y con equipo); también laboratorio técnico. *Modalidad:* nube 100 % web. *Operación:* roles y permisos, sedes, importación de datos, mensajería interna, conexión con Claude/ChatGPT. *Seguridad:* **registro de actividad visible** (quién cambió ficha/evolución), documentos firmados con fecha, hora, IP y dispositivo; respaldo declarado; página propia de Seguridad y Privacidad. *Fortalezas:* **precio cero estructural** para gestión (monetización vía IA), profundidad clínica (periodontograma, fichas por especialidad, visor 3D). *Limitaciones:* el plan gratis no incluye recordatorios por WhatsApp; facturación ARCA **NE**; Pro en ARS 161.500/mes es de los más caros del mercado local. *Adopción:* **dato publicado:** «5.017 registrados» (consultorios con cuenta) — **afirmación del proveedor** [S18].

**11. Nexo Reserva (AR)** — *Segmento:* odontólogos y consultorios (además de rubros de servicios). *Modalidad:* nube web. *Operación:* equipo, permisos y comisiones; múltiples agendas independientes. *Seguridad:* política de privacidad y términos publicados; trazabilidad clínica no aplica. *Fortalezas:* turnero con sillón como recurso, demo interactiva, precios publicados, sin comisiones. *Limitaciones:* **no reemplaza a un sistema dental** (sin clínica ni administración). *Adopción:* NE publicada.

**12. AgendaPro (CL/AR)** — *Segmento:* consultorios y clínicas dentales, también centros multidisciplinarios y cadenas (multi-sede). *Modalidad:* nube + apps de negocio y de pacientes + marketplace/directorio. *Operación:* migración gratuita declarada en menos de 24 h, soporte 24/7, academia y centro de ayuda. *Seguridad:* **afirmación del proveedor:** servidores AWS, cifrado, respaldos automáticos y acceso restringido, «en línea con la Ley 25.326 y 26.529» [S12] — certificación externa NE. *Fortalezas:* capa de IA conversacional en el canal del paciente, seña con Mercado Pago, canal de captación (Google/directorio). *Limitaciones:* **sin odontograma propio evidenciado** (adjunta archivos); dependencia de WhatsApp/IA y costos por mensajes de Meta; contenido fuertemente comercial. *Adopción:* **afirmaciones de proveedor:** +30.000 clínicas en LatAm, 135.000 profesionales, 4,8★ con +1.200 reseñas en Capterra/GetApp/Software Advice [S12].

**13. Dentalink (CL/AR)** — *Segmento:* clínicas odontológicas desde un profesional hasta cadenas (planes Esencial/Pro/Titanium, multicentro). *Modalidad:* nube (AWS). *Operación:* sucursales con acceso por usuario, migración asistida, soporte por chat/email/teléfono, sin contratos. *Seguridad:* **publicado:** infraestructura AWS, permisos por usuario, «si te vas, recuperás tus datos», Política General de Seguridad de la Información y Acuerdo de procesamiento de datos [S13]. *Fortalezas:* la **agenda** es el módulo más pulido del mercado comparado (vistas diaria/semanal/global, sobrecupos en carril propio) y Contact Center con IA. *Limitaciones:* **no publica precios**; la IA, la API, la receta electrónica y el análisis de RX son adicionales; facturación ARCA **NE** como producto. *Adopción:* NE en la página consultada (pertenece al grupo HealthAtom, con Medilink y Gerty).

**14. Clinic Cloud (ES)** — *Segmento:* clínicas y centros multidisciplinarios; odontología como vertical. *Modalidad:* nube, integrada a Doctoralia. *Operación:* permisos por niveles, control de jornada, llamador de sala de espera, franquicias (Enterprise). *Seguridad:* **ISO/IEC 27001 declarada y RGPD** [S14]. *Fortalezas:* integración con el canal Doctoralia (visibilidad + reseñas), certificación ISO. *Limitaciones:* **el odontograma/periodontograma está solo en el plan Max**; precios en EUR y facturación española; sin Mercado Pago, obras sociales argentinas ni ARCA (NE). *Adopción:* **afirmación:** «recomendado por más de 3.000 consultas y clínicas en España», valoración 4,0 [S14].

**15. AgendaDental (MX)** — *Segmento:* consultorios por sillón (hasta 4 o más). *Modalidad:* nube. *Operación:* usuarios ilimitados, migración de agenda sin costo, soporte por WhatsApp. *Seguridad:* aviso de privacidad y términos publicados; certificaciones NE. *Fortalezas:* **modelo de precio por sillón, todo incluido, transparente**; WhatsApp desde el propio número. *Limitaciones:* orientado a México (precios MXN, CFDI); profundidad clínica poco detallada en su página de precios. *Adopción:* NE publicada.

**16. Dentrix (US)** — *Segmento:* consultorios y cadenas (DSO) en EE. UU./Canadá. *Modalidad:* híbrida (on-premise Dentrix + nube Ascend). *Operación:* multi-ubicación, analítica, consultoría y capacitación, licencias transferibles. *Seguridad:* cumplimiento HIPAA, monitoreo de ciberamenazas MDR y backup como servicio. *Fortalezas:* profundidad en imagen con IA y facturación de seguros; ecosistema de terceros (API Exchange). *Limitaciones:* **sin factores argentinos** (obras sociales, ARCA, Mercado Pago, WhatsApp local), precio no publicado, curva y costo de implantación altos. *Adopción:* **reseñas verificadas en Capterra AR:** Dentrix 4,3 (378 opiniones); Ascend by Dentrix 4,1 (235) [S23].

**17. Open Dental (US)** — *Segmento:* consultorios independientes y grupos; fuerte en clínicas multi-sede. *Modalidad:* instalación local u Open Dental Cloud. *Operación:* conversión desde casi cualquier PMS, foro y comunidad, capacitación de pago aparte. *Seguridad:* control total de los datos por parte del usuario (autoalojamiento), HIPAA. *Fortalezas:* **el más asequible de los completos en EE. UU.**, API pública con precios publicados, transparencia de tarifas. *Limitaciones:* sin localización para Argentina (seguros US, sin ARCA/MP), interfaz antigua, soporte telefónico en inglés. *Adopción:* **reseñas verificadas en Capterra AR:** 4,6 (90 opiniones) [S23]; precio USD 199/mes por sede publicado [S22].

**18. Eaglesoft (US)** — *Segmento:* consultorios dentales en EE. UU. *Modalidad:* instalación local. *Operación:* gestión de planes de tratamiento, registros y saldos. *Seguridad:* HIPAA declarado. *Fortalezas:* madurez de producto y ecosistema de imagen. *Limitaciones:* sin localización argentina; **el sitio oficial eaglesoft.com no pudo verificarse en esta consulta** (la URL redirigió a un tercero ajeno al producto) — los datos provienen de Capterra. *Adopción:* **reseñas verificadas en Capterra AR:** 4,1 (157 opiniones) [S23].

### A.3 Candidatos del encargo evaluados sin evidencia suficiente

| Candidato | Resultado de la verificación (2026-12-02) |
|---|---|
| **DoctorSys / Doctor System** | No se encontró producto argentino homónimo verificable; aparece **doctoriasystem.com.br** (Brasil, en portugués, con agenda, odontograma y WhatsApp). Relevancia para AR no demostrada → **fuera de la tabla**. |
| **Dentalia** | Es una **cadena de clínicas dentales en México** (agendamiento de citas en citas.dentalia.com), no un software de gestión para terceros → **fuera de la tabla**. |
| **Pacient** | No se identificó un sistema dental con agenda verificable en fuentes oficiales → **No evidenciado**. |
| **TurnosLab** | Los resultados corresponden a **sitios de turnos de laboratorios clínicos argentinos** (turnoslab.ar), no a un sistema de gestión odontológica → **fuera de la tabla**. |
| **AgendaPlus** | Corresponde a **AgendaPlus Suiza/Unomed** (software dental alemán-suízo, sin presencia argentina verificada) → **fuera de la tabla**. |
| **Carestream / Planmeca Romexis / DentalOfficeManager** | Se trata de software de **imagen/radiología o de gestión genérica** sin evidencia pública de módulo de agenda y turnos para odontología en Argentina en esta consulta → **No evidenciado**. |
| **Dentalia, iDental, Dentalix** | Sin evidencia de producto de gestión con agenda aplicable al mercado argentino en esta consulta → **No evidenciado**. |

---

## B. Matriz de puntuación (0–5, criterio ponderado)

**Pesos indicados por el encargo:** Gestión de turnos y automatización **25 %** · Funcionalidad odontológica clínica **20 %** · Integraciones locales y WhatsApp **15 %** · Administración, cobros y facturación **15 %** · Experiencia del paciente **10 %** · Seguridad, exportación y trazabilidad **10 %** · Precio y facilidad de adopción **5 %**.
**Escala:** 0 = ausente/no evidenciado · 3 = estándar de mercado comprobado · 5 = referente comprobado. El total es la suma ponderada (máximo 5,00).

| Sistema | Turnos y automatización (25 %) | Clínica odontológica (20 %) | Integraciones locales y WhatsApp (15 %) | Administración, cobros y facturación (15 %) | Experiencia del paciente (10 %) | Seguridad, exportación y trazabilidad (10 %) | Precio y adopción (5 %) | **TOTAL** |
|---|---|---|---|---|---|---|---|---|
| **OCLÜ** | 4,5 | 5,0 | 4,5 | 4,5 | 4,5 | 5,0 | 3,5 | **4,60** |
| **Dentidad** | 4,5 | 4,5 | 5,0 | 4,5 | 5,0 | 4,0 | 4,0 | **4,55** |
| **DentalSoft** | 5,0 | 4,5 | 4,5 | 4,5 | 4,5 | 4,0 | 3,5 | **4,53** |
| **AgendaPro** | 5,0 | 3,5 | 5,0 | 4,5 | 5,0 | 4,5 | 4,0 | **4,53** |
| **Dentalink** | 5,0 | 4,5 | 4,0 | 4,5 | 4,5 | 4,5 | 2,5 | **4,45** |
| **Denteo** | 4,0 | 4,5 | 5,0 | 5,0 | 3,5 | 4,5 | 4,0 | **4,40** |
| **Odonthia** | 4,0 | 5,0 | 3,5 | 4,0 | 5,0 | 4,0 | 5,0 | **4,28** |
| **Bilog** | 4,0 | 4,5 | 3,5 | 5,0 | 4,0 | 4,0 | 3,5 | **4,15** |
| **FLAP** | 4,5 | 4,0 | 4,0 | 3,5 | 5,0 | 4,0 | 4,0 | **4,15** |
| **AgendaDental (MX)** | 4,5 | 4,0 | 3,5 | 4,0 | 4,0 | 3,0 | 5,0 | **4,00** |
| **Open Dental (US)** | 4,0 | 5,0 | 3,0 | 4,0 | 3,5 | 4,0 | 3,5 | **3,98** |
| **Dentrix (US)** | 4,5 | 5,0 | 2,5 | 3,5 | 4,0 | 4,0 | 2,0 | **3,93** |
| **Clinic Cloud (ES)** | 4,0 | 3,5 | 3,5 | 4,5 | 4,0 | 4,0 | 3,0 | **3,85** |
| **Odonto.ar** | 4,0 | 4,0 | 3,0 | 4,0 | 4,0 | 3,5 | 4,0 | **3,80** |
| **Eaglesoft (US)** | 4,0 | 4,5 | 3,0 | 4,0 | 3,5 | 4,0 | 2,0 | **3,80** |
| **OdontoGRAMA** | 3,5 | 4,0 | 2,0 | 4,0 | 2,5 | 3,0 | 3,5 | **3,30** |
| **Nexo Reserva** | 4,5 | 0,5 | 4,0 | 1,5 | 5,0 | 2,5 | 4,0 | **3,00** |
| **Elbi** | 4,5 | 1,0 | 3,0 | 1,0 | 5,0 | 2,5 | 4,5 | **2,90** |

**Criterios de desempate aplicados:** (i) los productos que facturan en ARS y emiten comprobantes argentinos superan a los que solo «resuelven agenda»; (ii) los turneros puros (Elbi, Nexo Reserva) puntúan alto en experiencia del paciente pero casi nulo en clínica/administración; (iii) los sistemas internacionales rinden bien en profundidad clínica y fallan en integraciones locales, que es justamente el 15 % del ponderado; (iv) donde el precio no está publicado, «Precio y adopción» no supera 3,5 por falta de evidencia.

---

## C. Análisis competitivo

### C.1 Funcionalidades que ya son estándar de mercado (comprobadas en ≥ 2/3 de los sistemas argentinos)

- **Agenda multi-profesional con vista diaria y semanal**, estados de turno (programado, confirmado, atendido, ausente, cancelado, reprogramado) y bloqueos por franja.
- **Duración variable por prestación** y prevención de solapamientos; en los productos maduros, **asignación por sillón/box** (Dentalink, AgendaPro, Denteo, Nexo Reserva, FLAP).
- **Recordatorios automáticos por WhatsApp** (presente en prácticamente todos los actores argentinos; es el canal *de facto*).
- **Turnos online 24/7 por link público** y confirmación/cancelación autogestada por el paciente.
- **Odontograma digital con notación FDI** (incluidos dientes temporales) y ficha clínica con anamnesis, evoluciones y adjuntos de imágenes/radiografías.
- **Presupuestos y planes de pago**, caja diaria, cuenta corriente del paciente y reportes exportables (PDF/CSV).
- **Roles y permisos** por perfil (administrador, recepción, odontólogo) y **backup automático en la nube**.
- **Migración asistida** desde Excel o desde el sistema anterior, y prueba gratuita sin tarjeta.

### C.2 Funcionalidades diferenciadoras reales (comprobadas, no son promesa de marketing)

1. **Facturación electrónica ARCA integrada al cobro** (Denteo con CAE/QR/numeración correlativa; Dentidad con Factura C real). Es escaso y muy valorado localmente.
2. **Seña obligatoria con Mercado Pago que libera el turno si no se paga** (Dentidad, AgendaPro): ataca el no-show con dinero, no solo con mensajes.
3. **Agente de IA conversacional en WhatsApp/Instagram** que agenda con disponibilidad real (AgendaPro «Alex», Dentalink Contact Center IA, DentalSoft asistente virtual).
4. **API pública documentada** (OCLÜ hacia n8n/Make/Zapier; Open Dental con tarifario público) — habilita automatización sin vender todo el producto.
5. **Trazabilidad clínica fina**: registro de quién modificó cada dato del odontograma, versiones de evolución, firma con fecha/hora/IP (Odonthia, OCLÜ, Dentidad, FLAP).
6. **Profundidad diagnóstica**: periodontograma, DICOM 3D, visor de escaneos, dictado de evoluciones por voz (OCLÜ, Odonthia).
7. **Liquidaciones complejas**: a obras sociales, a profesionales y a laboratorios con condiciones por entidad (Bilog, DentalSoft).
8. **Reserva sin fricción**: ficha previa por QR, portal del paciente sin contraseña, check-in por DNI (Dentidad, Odonthia, FLAP, Bilog).
9. **Canal de captación**: página web incluida, reseñas de Google, marketplace/directorio propio (FLAP, DentalSoft, AgendaPro).

### C.3 Vacíos frecuentes del mercado argentino (oportunidades sin cubrir)

1. **Publicación de precios y de condiciones comerciales:** 5 de 18 no publican nada (DentalSoft, Dentalink, Dentrix, Eaglesoft, OdontoGRAMA) y otros encarecen por add-ons (OCLÜ) o por packs por volumen (Bilog). La opacidad es la norma.
2. **Facturación ARCA completa:** solo 2 de 18 la demuestran de punta a punta; el resto la menciona en blogs o la omite.
3. **WhatsApp Business API con plantillas y control de costos por mensaje:** varios «tienen WhatsApp» pero con números de asistente propios (Elbi), packs adicionales (FLAP) o cobro a cargo de la clínica sin desglose (OCLÜ).
4. **Integración con obras sociales y prepagas argentinas:** solo DentalSoft y Dentidad la detallan (cobertura por plan, liquidación); el resto la declara genéricamente o no la tiene.
5. **Prevención de solapamientos a nivel sillón + lista de espera + recuperación de ausentes** en el mismo flujo: cada producto resuelve una parte; el ciclo completo (recordar → confirmar → cobrar seña → reasignar cupo → recuperar al ausente) está disperso.
6. **Control de auditoría/exportación real:** pocos publican log de auditoría, exportación íntegra de datos y borrado certificado (DentalSoft publica «eliminación de datos»; Odonthia, registro de actividad).
7. **Estándares de seguridad certificados:** solo Clinic Cloud declara ISO 27001 y los US declaran HIPAA; **nadie en el panel argentino publica certificación ISO 27701/27001 ni un SOC 2**.
8. **Precio predecible en pesos** con inflación y controles de cambio: hay precios en USD (Odonto.ar), en ARS actualizables (Odonthia, Denteo, OCLÜ) y cotizaciones cerradas (Bilog, Dentalink) — ninguna solución resuelve la previsibilidad.
9. **Interoperabilidad con equipos de radiología y escáneres intraorales** (DICOM real) en soluciones locales: solo OCLÜ lo ofrece, y como add-on de pago.
10. **Canales de captación propios:** fuera de AgendaPro (marketplace/directorio) y Doctoralia (Clinic Cloud), nadie aporta pacientes; los sistemas son solo de gestión.

### C.4 Oportunidades de innovación para un nuevo sistema de gestión odontológica

- **Motor de agenda «anti-hueco»**: cálculo de duración real por prestación + asignación por sillón + lista de espera automática que rellena cancelaciones en segundos, con reasignación activa. Hoy solo fracciones de esto existen en cada producto.
- **Cumplimiento argentino como producto, no como apéndice:** Factura A/B/C con CAE y QR, nomenclador de obras sociales precargado con liquidación, y **consentimientos y firmas con respaldo legal local** incluidos en el plan base.
- **WhatsApp API con panel de costos y reglas** (cuándo gratis, cuándo pago, cuándo escala a humano), incluyendo flujos de recuperación de ausentes y de control periódico, con métrica de «turnos rescatados».
- **Precios publicados en ARS con cláusula de actualización transparente** y plan gratuito funcional (no *freemium* recortado): ataca directamente la mayor debilidad competitiva detectada.
- **Trayectoria de tratamiento como línea de tiempo**: odontograma + presupuesto aprobado + avance financiero + próximo control en una sola vista, con avance automático del cobro (los presupuestos hoy están desconectados del cobro en varios productos).
- **Auditoría y portabilidad visibles para el paciente**: QR con su historial, exportación íntegra y log de accesos — diferencial de confianza en salud, ausente en la mayoría.
- **IA con propósito clínico acotado** (dictado de evoluciones, avance de consentimientos, resumen de ficha) con disclaimer y trazabilidad, en lugar de chatbots genéricos: la mayoría vende «IA» sin evidenciar caso de uso odontológico específico.
- **API pública desde el día uno** para integrar con sistemas de laboratorio, call centers y herramientas de marketing, evitando el modelo de add-ons caros que hoy frustra al comprador.

---

## D. Recomendación final

### D.1 Cinco competidores prioritarios a analizar mediante demo

| Prioridad | Competidor | Por qué conviene verlo en demo |
|---|---|---|
| 1 | **OCLÜ** (AR) | Líder de la matriz (4,60): la profundidad clínica y de seguridad más alta del panel argentino; hay que observar el modelo de add-ons (WhatsApp, autoagenda, facturación, API) y cuánto cuesta el «caso completo». |
| 2 | **DentalSoft** (AR) | El benchmark de turnos y automatización (5,0 en la dimensión con mayor peso): asistente IA en WhatsApp, obras sociales y multi-sucursal. Ver en demo la facturación ARCA, que no está publicada. |
| 3 | **Dentidad** (AR) | El benchmark de experiencia del paciente y transparencia de precios: seña con Mercado Pago, portal sin contraseña, Factura C. Ver madurez del producto y capacidad multi-sede. |
| 4 | **AgendaPro** (CL/AR) | El benchmark de canal e IA conversacional (marketplace, Google Reserve, agente en WhatsApp/Instagram). Ver qué tan profunda es la ficha clínica sin odontograma propio. |
| 5 | **Dentalink** (CL/AR) | El benchmark de agenda multi-sillón con sobrecupos en carril propio y Contact Center IA, presente en Argentina con planes claros. Ver política de precios «a cotizar» y costos de los adicionales. |

*Reservas (segunda ronda):* **Denteo** (por ARCA + Google Calendar) y **Bilog** (por liquidaciones).

### D.2 Tres productos de referencia para experiencia de usuario

1. **Dentidad (AR)** — coherencia de interfaz, precios visibles y fricción mínima de alta (14 días, sin tarjeta, migración incluida): referencia para onboarding y transparencia.
2. **AgendaPro (AR)** — flujo conversacional del paciente (WhatsApp/Instagram → turno → seña → recordatorio) y panel con métricas: referencia para la capa de automatización percibida por el usuario.
3. **Nexo Reserva (AR)** — demo interactiva de reserva y lenguaje simple («una agenda clara»): referencia para la experiencia de reserva pública y la demostración de valor antes del registro.

### D.3 MVP sugerido para un nuevo sistema de gestión odontológica (Argentina)

**Funcionalidades imprescindibles (MVP — sin esto no se entra al mercado):**
- Agenda multi-profesional con vista diaria/semanal, asignación por sillón/box, duración por prestación, bloqueos, estados de turno y **prevención de solapamientos**.
- Turnos online 24/7 por link + **recordatorio y confirmación por WhatsApp** (API, no número personal) con opción de autogestión (confirmar/cancelar/reprogramar).
- Ficha clínica con **odontograma FDI** (permanente y temporal), anamnesis, evoluciones y adjuntos de fotos/Rx.
- Presupuesto con planes de pago, caja diaria y cuenta corriente del paciente; **seña con Mercado Pago**.
- **Facturación electrónica ARCA (A/B/C con CAE y QR)** y cobertura de obras sociales por plan con liquidación básica.
- Roles y permisos, respaldo automático, registro de actividad (quién hizo qué y cuándo) y **exportación íntegra de datos**; cumplimiento declarado de Ley 25.326 y 26.529.
- Precios publicados en ARS y prueba gratuita sin tarjeta; migración asistida desde Excel y desde el sistema anterior.

**Diferenciadores (lo que hace que nos elijan a nosotros):**
1. **Motor anti-hueco**: lista de espera automática que reasigna cancelaciones y ausencias en tiempo real, con métrica de turnos rescatados.
2. **Ciclo de ausentes completo**: recordatorio → confirmación → seña → reasignación → recuperación, todo medible en un panel.
3. **Cumplimiento argentino incluido en el plan base** (ARCA + obras sociales + consentimientos firmados), sin add-ons ni paquetes por volumen.
4. **Precio transparente y previsible en pesos**, con una sola función premium opcional (IA de dictado) en lugar de cinco add-ons.
5. **Auditoría y portabilidad visibles para el paciente** (QR con historial, log de accesos, exportación en un clic).

**A dejar para etapas posteriores:**
- Multi-sede y cadenas con liquidaciones multi-entidad; comisiones y honorarios avanzados.
- IA de dictado clínico, análisis de radiografías, simulador de sonrisa y periodontograma avanzado.
- Visualizador DICOM 3D, escáneres intraorales y armonización facial.
- Marketplace/directorio de captación de pacientes y campañas de marketing segmentadas.
- API pública para terceros, integraciones con laboratorios y call centers con IA.
- App nativa iOS/Android (el MVP es web *mobile-first*).

---

## Verificación de fuentes (2026-12-09)

Se revisaron nuevamente las páginas oficiales de los 18 sistemas.

- **Verificados manualmente (sistemas 1 a 11 de la tabla A.1):** DentalSoft, Denteo, Dentidad, OCLÜ, Bilog, FLAP, Odonto.ar, Elbi, OdontoGRAMA/SolSoftware, Odonthia y Nexo Reserva. Coinciden con el relevamiento del 2026-12-02; se mantienen los datos originales.
- **Verificados con lectura automatizada de las páginas oficiales (sistemas 12 a 17):** AgendaPro, Dentalink, Clinic Cloud, AgendaDental, Dentrix y Open Dental. Coinciden en funcionalidades principales y precios; se actualizaron en la tabla A.1 los matices encontrados: odontograma de AgendaPro (evidencia ambigua), IA de Dentalink, y tarifa reducida y API de Open Dental.
- **No verificado:** Eaglesoft — la página oficial del proveedor bloquea el acceso automatizado (HTTP 403) y la fuente original (Capterra, S23) también; se mantienen los datos del 2026-12-02.

## Fuentes

Todas consultadas el **02-12-2026** (fecha de ejecución de esta investigación). Se distinguieron: **sitios oficiales del proveedor**, **documentación/páginas de precios oficiales**, **marketplaces con reseñas verificadas** y **fuentes secundarias** (marcadas como tales, usadas solo para señalar datos no publicados por el proveedor).

| # | Fuente | URL | Tipo | Fecha de consulta |
|---|---|---|---|---|
| S1 | DentalSoft — Software odontológico en Argentina (funcionalidades, agenda, obras sociales, WhatsApp) | https://dentalsoft.com.ar/software-odontologico-argentina | Oficial | 2026-12-02 |
| S2 | DentalSoft — demo pública de clínica (evidencia de producto de web + turnero) | https://dentalsoft.com.ar/precios | Oficial (demo) | 2026-12-02 |
| S3 | Dentidad — funcionalidades, planes y precios | https://www.dentidad.com/ | Oficial | 2026-12-02 |
| S4 | Odonto.ar — funcionalidades y precios en USD | https://odonto.ar | Oficial | 2026-12-02 |
| S5 | FLAP — vertical Odontología (agenda, odontograma, señas, WhatsApp) | https://flap.com.ar/odontologos | Oficial | 2026-12-02 |
| S6 | FLAP — planes y precios publicados | https://flap.com.ar/precios | Oficial | 2026-12-02 |
| S7 | Bilog — funcionalidades por área | https://bilog.com.ar/funcionalidades | Oficial | 2026-12-02 |
| S8 | Bilog — planes y comparativa (Freemium/Lite/Premium) | https://bilog.com.ar/planes | Oficial | 2026-12-02 |
| S9 | Elbi — agenda de turnos para odontólogos y precio publicado | https://elbi.com.ar/odontologos | Oficial | 2026-12-02 |
| S10 | SolSoftware — módulos de OdontoGRAMA | https://solsoftware.com.ar/odontograma/ | Oficial | 2026-12-02 |
| S11 | OdontoGRAMA — sitio del producto (agendas, caja, facturación a obras sociales) | https://odontograma.com.ar/ | Oficial | 2026-12-02 |
| S12 | AgendaPro — software odontológico con IA para Argentina (funcionalidades, seguridad, precios desde ARS 13.900, reseñas) | https://agendapro.com/ar/dental/software-odontologico | Oficial | 2026-12-02 |
| S13 | Dentalink Argentina — módulo de agenda (vistas, sobrecupos, IA, seguridad y planes) | https://www.softwaredentalink.com/ar/experiencia-de-pacientes/agenda | Oficial | 2026-12-02 |
| S14 | Clinic Cloud — tarifas y comparativa de planes (29/49/79 €, ISO 27001, odontograma en plan Max) | https://clinic-cloud.com/tarifas | Oficial | 2026-12-02 |
| S15 | Denteo Clínica — funcionalidades (ARCA, WhatsApp Business, Google Calendar, seguridad) | https://denteo.com.ar/clinica.html | Oficial | 2026-12-02 |
| S16 | Denteo — precios publicados (ARS 30.000/45.000/80.000) | https://denteo.com.ar/precios.html | Oficial | 2026-12-02 |
| S17 | OCLÜ — funcionalidades, add-ons, precios y seguridad | https://www.oclucrm.com/ | Oficial | 2026-12-02 |
| S18 | Odonthia — funcionalidades, plan gratis y Odonthia Pro (ARS 161.500) | https://odonthia.com | Oficial | 2026-12-02 |
| S19 | Nexo Reserva — turnero para odontólogos, precios y límites declarados | https://nexoreserva.com.ar/turnos-odontologos | Oficial | 2026-12-02 |
| S20 | AgendaDental (México) — precios por sillón y comparativa de mercado | https://agendadental.mx/precios | Oficial | 2026-12-02 |
| S21 | Dentrix (Henry Schein One) — soluciones de gestión, imagen, IA y seguridad | https://www.dentrix.com/products | Oficial | 2026-12-02 |
| S22 | Open Dental — página de contratación (USD 199/mes por sede, alcance del soporte) | https://opendental.com/site/order.html | Oficial | 2026-12-02 |
| S23 | Capterra Argentina — directorio «Software para dentistas» (54 productos; reseñas verificadas de Dentrix 4,3/378, Ascend 4,1/235, Eaglesoft 4,1/157, Open Dental 4,6/90, Curve 4,4/285, Denticon 4,5/118, iDentalSoft 4,6/61) | https://www.capterra.com.ar/directory/20027/dental/software | Marketplace con reseñas verificadas | 2026-12-02 |
| S24 | Blog de Odonthia — «Mejores software odontológicos en Argentina 2026» (fuente **secundaria y competidora**; única referencia para el precio no publicado de DentalSoft) | https://odonthia.com/blog/mejores-software-odontologicos-argentina-2026 | Secundaria (competidor) | 2026-12-02 |
| S25 | Software Advice — ficha de DentalSoft («Pricing not available», conflicto con S24) | https://www.softwareadvice.com/product/777539-DentalSoft/ | Marketplace | 2026-12-02 |
| S26 | Dentalia — agenda de citas de la cadena (evidencia de que es clínica, no software) | https://citas.dentalia.com/ | Oficial (no es software) | 2026-12-02 |
| S27 | Doctor System (Brasil) — evidencia del candidato «DoctorSys» en portugués | https://doctoriasystem.com.br/ | Oficial (Brasil) | 2026-12-02 |

### Advertencias sobre fuentes

- **eaglesoft.com** no pudo verificarse en esta consulta (la URL consultada redirigió a un sitio ajeno al producto dental); los datos de Eaglesoft provienen exclusivamente de **S23 (Capterra AR)**.
- **S24** es un blog de un competidor directo (Odonthia); su cifra de precios de DentalSoft **no está confirmada por el proveedor** y se publica aquí marcada como no verificada.
- Las cifras de adopción de AgendaPro (S12), Clinic Cloud (S14), Odonthia (S18) y Bilog (S7) son **afirmaciones de los propios proveedores**; las reseñas de Capterra (S23) son la única evidencia externa verificable de volumen de usuarios.
