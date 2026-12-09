# Descripción General

## Stack tecnológico

Stack **obligatorio** confirmado por el usuario (entrevista P4) — no se evalúan alternativas:

| Capa | Tecnologías | Detalle / versión mínima |
|---|---|---|
| **Frontend** | HTML + CSS + **TypeScript vanilla**, diseño responsivo | Sin frameworks JS (sin React/Vue/Angular). Compilación de TS con un bundler liviano (p. ej. Vite o esbuild) — **Suposición:** Vite, decisión a confirmar en `08_arquitectura_propuesta.md`. |
| **Backend** | **Java con Spring Boot** | API REST. Versión mínima: Spring Boot 3.x (soporte LTS de Java 17+). **Suposición:** Java 17 LTS. |
| **Construcción** | **Gradle** | Wrapper incluido en el repo. |
| **Base de datos** | **PostgreSQL** | Versión mínima 14+. **Suposición:** 16 LTS estable. |
| **Despliegue** | Local / Docker | **Suposición:** despliegue local con Docker Compose (app + Postgres) al inicio; no hay cloud obligatoria. |

## Arquitectura general

Aplicación web clásica de dos capas con frontend estático:

```
┌──────────────────────────────┐
│  Navegador (desktop/móvil)   │
│  Frontend estático           │
│  HTML + CSS + TS vanilla     │
│  (responsivo, mobile-first)  │
└──────────────┬───────────────┘
               │  HTTPS / JSON (API REST)
               ▼
┌──────────────────────────────┐
│  Backend Spring Boot (Java)  │
│  REST API + lógica de        │
│  negocio + RBAC + auditoría  │
└──────────────┬───────────────┘
               │  JDBC
               ▼
┌──────────────────────────────┐
│  PostgreSQL                  │
│  (datos clínicos sensibles)  │
└──────────────────────────────┘

Integraciones externas (fuera del proceso):
  WhatsApp Business API · Mercado Pago · ARCA (facturación electrónica)
```

**Justificación de las decisiones de alto nivel** (detalles en `08_arquitectura_propuesta.md`):

- **Frontend estático servido aparte o por Spring**: al no usar framework JS, el frontend es HTML/CSS/TS compilado a estáticos que consumen la API REST en JSON. Es simple de desplegar y de auditarse.
- **Monolito Spring Boot**: adecuado para un equipo pequeño (<50 personas) y un producto en fase cero; evita la complejidad de microservicios sin justificación.
- **Auditoría y seguridad desde el diseño**: los datos de salud son sensibles (Ley 25.326), por lo que cifrado de datos sensibles, control de acceso y trazabilidad de acceso son requisitos de arquitectura, no complementos.

## Integraciones externas previstas

| Servicio | Propósito | Tipo | Estado en el MVP |
|---|---|---|---|
| **WhatsApp Business API** (Meta) | Recordatorios y confirmaciones de turnos con plantillas aprobadas | REST + webhooks | Imprescindible del MVP §D.3 (API, no número personal). **Costo/viabilidad para dev solo: pregunta abierta P0** — ver `10_preguntas_abiertas.md`. |
| **Mercado Pago** | Seña de turno y cobros | REST / SDK | Imprescindible del MVP §D.3 (seña que libera el turno). |
| **ARCA** (ex AFIP) — facturación electrónica | Comprobantes A/B/C con CAE y QR | REST / web service | Imprescindible del MVP §D.3. **Alcance exacto en el MVP: pregunta abierta P0** — ver `10_preguntas_abiertas.md`. |
| Obras sociales / prepagas (nomenclador) | Cobertura por plan y liquidación básica | Datos precargados + proceso manual | MVP: cobertura por plan con liquidación básica. |

> **Detalle de integraciones**: ver el archivo extra **`11_integraciones_externas.md`** (lote 3 de la KB) para credenciales, flujos, costos y estrategia de sandbox/producción de cada servicio.

## API REST

Resumen de endpoints previstos (detalle en `06_funcionalidades.md` y `08_arquitectura_propuesta.md`) — agrupados por recurso:

- **`/api/auth`** — login, refresh/logout de sesiones (roles: admin, asistente).
- **`/api/turnos`** — CRUD de turnos, estados (programado/confirmado/atendido/ausente/cancelado/reprogramado), bloqueos, disponibilidad, prevención de solapamientos.
- **`/api/reservas`** — flujo público de reserva online sin login (consulta disponibilidad, creación de turno, autogestión por link tokenizado).
- **`/api/pacientes`** — CRUD de pacientes y búsqueda.
- **`/api/fichas`** — ficha clínica, odontograma FDI, anamnesis, evoluciones, adjuntos (acceso auditado).
- **`/api/presupuestos`** — presupuestos y planes de pago.
- **`/api/caja`** — movimientos de caja, cuenta corriente, señas/cobros (idempotencia obligatoria).
- **`/api/facturacion`** — emisión de comprobantes ARCA (CAE/QR).
- **`/api/recordatorios`** — envío/estado de recordatorios WhatsApp (webhook de confirmación del paciente).
- **`/api/usuarios`** — gestión de usuarios y roles (RBAC).
- **`/api/auditoria`** — consulta del registro de actividad (append-only).

## Estado actual del proyecto

- **Fase cero: sin código.** El proyecto no tiene implementación todavía; esta KB es su documentación fundacional.
- Insumos disponibles: `docs/discovery/informe-discovery.md` (investigación competitiva de 18 sistemas, análisis de mercado y MVP en §D) y las respuestas confirmadas de la entrevista de fundación (actores, stack, compliance, prioridad de velocidad).
- Operador: **dev solo/a, sin cliente piloto** — las reglas de negocio se documentan con base en el discovery y se marcan como **Suposición:** donde no haya confirmación.
