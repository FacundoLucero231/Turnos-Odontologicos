<!-- active-stack:agent-instruction -->
# Global_Odontologia — Instrucciones para Agentes

> Este archivo es lo PRIMERO que todo agente lee al entrar al repo.
> Generado a partir de `knowledge-base/` y `CHANGES.md` (fundación, fase `agents`, variante `generate`).
> No editar a mano sin re-sincronizar ambos archivos.

---

## Identidad del proyecto

**Global_Odontologia**: sistema de **gestión odontológica para consultorios de Argentina** — agenda/turnos con reserva online 24/7, clínica básica (ficha, odontograma FDI, evoluciones) y caja/presupuestos. Operador: **dev solo/a, sin cliente piloto**; prioridad de velocidad de entrega. **Estado actual: fase cero, sin código** — la KB y este roadmap son la documentación fundacional previa al desarrollo. Idioma del proyecto: español.

---

## Stack Tecnológico

Stack **obligatorio** (DD-01) — no se evalúan alternativas:

| Capa | Tecnologías | Detalle / versión |
|---|---|---|
| **Frontend** | HTML + CSS + **TypeScript vanilla**, diseño responsivo (mobile-first) | **Sin frameworks JS** (sin React/Vue/Angular). Bundler liviano: **Vite** (SU-01) |
| **Backend** | **Java 17** + **Spring Boot** 3.x | API REST, monolito en capas (`api/ application/ domain/ infrastructure/`) |
| **Construcción** | **Gradle** | Wrapper incluido en el repo |
| **Base de datos** | **PostgreSQL 16** (mínimo declarado 14+) | JDBC; migraciones con Flyway (SU-05) |
| **Despliegue** | Local / **Docker Compose** | App + Postgres; frontend estático servido por Spring Boot (SU-04/SU-05) |

Detalle completo: [knowledge-base/02_descripcion_general.md](knowledge-base/02_descripcion_general.md)

---

## Base de Conocimiento

La fuente de verdad del dominio vive en `knowledge-base/`. **Leé el archivo relevante ANTES de implementar.**

| Archivo | Cuándo leerlo |
|---------|---------------|
| [README.md](knowledge-base/README.md) | Índice, resumen ejecutivo y reglas de mantenimiento de la KB |
| [01_vision_y_objetivos.md](knowledge-base/01_vision_y_objetivos.md) | Propósito, objetivos por actor, alcance MVP v1.0 y prioridad de calidad |
| [02_descripcion_general.md](knowledge-base/02_descripcion_general.md) | Stack tecnológico obligatorio, arquitectura de dos capas, API REST |
| [03_actores_y_roles.md](knowledge-base/03_actores_y_roles.md) | Actores (3, sin recepcionista), matriz RBAC y rutas públicas |
| [04_modelo_de_datos.md](knowledge-base/04_modelo_de_datos.md) | Dominios, ERD, entidades, máquina de estados del turno y seed data |
| [05_reglas_de_negocio.md](knowledge-base/05_reglas_de_negocio.md) | Reglas codificadas RN-01…RN-37 con su origen (decidida vs. Suposición) |
| [06_funcionalidades.md](knowledge-base/06_funcionalidades.md) | Historias US-001…US-022 en 7 épicas, fases internas 1a/1b y futuro |
| [07_flujos_principales.md](knowledge-base/07_flujos_principales.md) | 5 flujos E2E con casos de error (auth, reserva, agenda, caja, auditoría) |
| [08_arquitectura_propuesta.md](knowledge-base/08_arquitectura_propuesta.md) | Patrones, estructura de directorios, seguridad, idempotencia, env vars, testing, Docker |
| [09_decisiones_y_supuestos.md](knowledge-base/09_decisiones_y_supuestos.md) | Decisiones DD-01…DD-09, pendiente PQ-11 y supuestos SU-01…SU-26 |
| [10_preguntas_abiertas.md](knowledge-base/10_preguntas_abiertas.md) | ⚠️ Inconsistencias IN-01/IN-02 y preguntas PQ-01…PQ-11 antes de codear |
| [11_integraciones_externas.md](knowledge-base/11_integraciones_externas.md) | Email, WhatsApp, Mercado Pago, ARCA, obras sociales: estado, riesgos y costo |

> ⚠️ Antes de arrancar el primer change: revisar `10_preguntas_abiertas.md` — **todas las decisiones bloqueantes resueltas** (PQ-08 single-tenant 2026-12-04; **PQ-11 caja manual 2026-12-06 → C-25 retirado**). Siguen abiertas PQ-05/06/07/09/10 (ninguna bloquea un change de la Fase 1a).

---

## Skills Disponibles

Fuente de verdad: [.atl/skill-registry.md](.atl/skill-registry.md) (15 skills indexadas). Cargá la skill correspondiente al contexto ANTES de escribir código.

| Flujo / Agente | Rol | Skills que carga |
|--------|-----|------------------|
| **Fundación / OPSX** | Orquestación, KB, roadmap, instrucciones, gestión de skills | `active-orchestrator`, `discovery-research` (+ `web-scraper`), `kb-creator`, `roadmap-generator`, `agent-instruction`, `find-skill`, `skill-registry`, `skill-creator` |
| **Backend Core** (Java 17 + Spring Boot + Gradle + PostgreSQL 16) | Controllers, validación/ProblemDetail, config, RestClient; modelo de datos y acceso a datos | `java-springboot`, `jpa-patterns` |
| **Backend Aux / seguridad** | Auth, RBAC, compliance, integraciones | *gap: sin skill dedicado instalado aún* (ver nota abajo) |
| **Frontend** (HTML/CSS/TS vanilla + Vite) | Código TypeScript al editar cualquier `.ts`/`.tsx` | `typescript-best-practices` |
| **Diseño visual** | Identidad y polish de UI (fase `visual-design`: **deferred**) | `design-system`, `design-taste-frontend-v1`, `emil-design-eng` |
| **Calidad** | Evals y benchmarks de las skills mismas | `skill-creator` |

> Los compact rules de cada skill los resuelve el orquestador desde `.atl/skill-registry.md` (generado por `skill-registry`; versionado en el repo desde 2026-12-09). Esta tabla solo mapea skill→rol.

> **14 recomendaciones de `find-skill` siguen sin instalar** (8 de fit alto, 5 medio, 1 bajo — entre ellas `springboot-security`, `springboot-tdd`, `postgresql-code-review`, `security-and-hardening`, `code-review-and-quality`, `database-migrations`, `gradle-best-practices`). El detalle completo está en **`.active-orchestrator-state.json` → `skills.recommended`** (solo-lectura). Instalar con `find-skill` cuando el flujo lo requiera y regenerar el registro con `skill-registry`.

---

## Roadmap de Changes

El plan de implementación completo está en [CHANGES.md](CHANGES.md). Resumen:

- **Total**: **25 changes** (C-01…C-25) en **6 fases** (FASE 0 cimientos → FASE 5 caja/presupuestos).
- **Camino crítico** (12): `C-01 → C-02 → C-03 → C-04 → C-05 → C-10 → C-12 → C-13 → C-14 → C-20 → C-21 → C-23`.
- **Primer change**: `C-01 foundation-setup` — scaffolding del monolito según DD-01 (backend Spring Boot + frontend Vite + Docker Compose + Flyway + health check).
- **Gate de fase**: `C-20 caja-presupuestos-modelos` no arranca hasta que la **Fase 1a esté completa** (GATE 9) — **DD-03**.
- **Bloqueos**: `C-02` quedó **desbloqueado** con la resolución de **PQ-08** (2026-12-04, single-tenant puro); `C-25` (seña Mercado Pago) queda bloqueado por **PQ-11**.
- **Plan de 3 agentes**: A (Backend Core) · B (Backend Aux) · C (Frontend) — paralelismo por gates detallado en CHANGES.md.

**Antes de iniciar un item**: leé [CHANGES.md](CHANGES.md), identificá las dependencias del change y los archivos de "Leer antes".

---

## Reglas Duras (específicas del proyecto)

Son contrato; romperlas es un defecto. Cada regla cita su fuente confirmada (DD-xx / RN-xx / decisión). Ante conflicto con la KB, estas reglas prevalecen.

1. **Stack obligatorio — NUNCA introducir frameworks JS ni otro runtime** → frontend solo HTML + CSS + TypeScript vanilla (bundler Vite); backend solo Java 17 + Spring Boot + Gradle; base solo PostgreSQL 16; despliegue local/Docker. Sin React/Vue/Angular, sin Node/Python en backend, sin otra BD. — *Fuente: **DD-01**.*
2. **Ley 25.326 desde el diseño — NUNCA postergar el compliance a una fase posterior** → cifrado de datos sensibles, control de acceso por rol y trazabilidad de acceso implementados desde el MVP; consentimiento del paciente versionado antes de la primera ficha; derechos del titular (acceso/rectificación/eliminación) operativos con registro en auditoría. — *Fuente: **DD-06**, **RN-29**, **RN-23**, **RN-37**.*
3. **Auditoría append-only — NUNCA permitir UPDATE ni DELETE sobre `AuditoriaLog` (para nadie, incluido el admin)** → privilegio revocado a nivel PostgreSQL; aplica a accesos a FichaClínica y a toda transición de Turno y MovimientoCaja (auditar es el default). — *Fuente: **DD-07**, **RN-31**, excepciones globales de `05_reglas_de_negocio.md`.*
4. **Idempotencia desde el MVP — NUNCA crear un turno ni registrar un cobro sin `clave_externa`** → un reintento con la misma clave devuelve el registro existente en lugar de duplicar; exento de deuda técnica. — *Fuente: **DD-07**, **RN-13**, **RN-25**.*
5. **RBAC simple de 3 actores — NUNCA crear un rol «recepcionista» ni ampliar roles sin decisión nueva** → solo Odontólogo/Administrador, Asistente y Paciente; autorización rol→permisos con **denegación por defecto**; caja (`MovimientoCaja`) **exclusiva del ADMIN** (Asistente sin acceso); el paciente **no** accede a la ficha clínica (solo autogestión de su turno por token). — *Fuente: **DD-02**, **RN-30**, **RN-24**, **RN-21**, matriz de `03_actores_y_roles.md`.*
6. **MVP en fases 1a/1b — NUNCA iniciar la Fase 1b antes de cerrar la 1a** → 1a = agenda/turnos + reserva pública + recordatorios + ficha básica + RBAC + auditoría + respaldo/exportación; 1b = caja/cobros + presupuestos; el gate es `C-20` (GATE 9). — *Fuente: **DD-03**, gate de fase de `CHANGES.md`.*
7. **Recordatorios por email en la Fase 1a — NUNCA integrar WhatsApp Business API en 1a** → el canal de recordatorios/confirmaciones de 1a es **email**; WhatsApp queda para una fase posterior (cuando haya ingresos o piloto). — *Fuente: **DD-04** (PQ-01 resuelta).*
8. **ARCA fuera del MVP — NUNCA bloquear el plan en facturación electrónica** → la Fase 1b opera con **caja interna** (sin comprobantes A/B/C); la reintegración es futuro post-validación con asesoría tributaria. — *Fuente: **DD-05** (PQ-02 resuelta).*
9. **Pagos condicionados — NUNCA implementar `C-25` ni asumir Mercado Pago** → **PQ-11 RESUELTA (2026-12-06, DD-10): caja manual/transferencia**; Mercado Pago queda **fuera del MVP** y **C-25 está retirado del roadmap**. La seña se registra manualmente en C-21 (RN-28 no aplica en el MVP). Reintegración solo con decisión nueva. — *Fuente: **DD-10** / **PQ-11** resuelta (`09_decisiones_y_supuestos.md`).*
10. **Single-tenant — NUNCA agregar `tenant_id` ni lógica multi-sede por cuenta propia** → «no multi-tenant por ahora» está confirmado y **PQ-08 resuelta (2026-12-04): single-tenant puro, sin `tenant_id` en el esquema**; la anticipación del campo solo se reevalúa si aparece un uso multi-sede real. — *Fuente: **PQ-08** resuelta / **DD-09** (`09_decisiones_y_supuestos.md`).*
11. **Velocidad con deuda deliberada — NUNCA sacrificar seguridad, auditoría ni idempotencia por rapidez** → la deuda técnica aceptada (pruebas automatizadas, refactorizaciones, rendimiento) **no toca** DD-06 ni DD-07. — *Fuente: **DD-08** (con **DD-06**/**DD-07** como excepción explícita).*
12. **Anti-solapamiento en el servidor — NUNCA validar disponibilidad/solapamiento solo en el frontend** → la validación es **atómica en el servidor** en creación y edición de turnos (dos turnos activos del mismo profesional no pueden superponerse). — *Fuente: **RN-01** (decidida).*
13. **Commits convencionales — NUNCA commitear sin convención ni con co-autoría IA** → usar Conventional Commits (`feat:`, `fix:`, `chore:`), sin co-autoría de IA en los mensajes. — *Fuente: confirmada por el usuario (2026-12-02, promovida de «propuestas»).*
14. **Build/test/commit solo bajo pedido — NUNCA buildear, testear ni commitear cambios no solicitados** → esperar instrucción explícita del usuario. — *Fuente: confirmada por el usuario (2026-12-02, promovida de «propuestas»).*
15. **Naming y estructura — NUNCA romper las convenciones del stack** → backend: paquetes en inglés, `camelCase` (métodos/variables), `PascalCase` (clases); frontend: `camelCase`, `any` **prohibido**, `tsconfig` en modo estricto; nombres de entidades/BD alineados a `04_modelo_de_datos.md`. — *Fuente: confirmada por el usuario (2026-12-02), derivada de **DD-01**.*
16. **Formato y lint — NUNCA dar por completo un change sin pasar las herramientas de formato** → Spotless/Checkstyle en Gradle y Prettier/ESLint en TS, ejecutados antes de marcar el change como terminado. — *Fuente: confirmada por el usuario (2026-12-02, promovida de «propuestas»).*
17. **Control de versiones — NUNCA versionar secretos ni artefactos locales** → `.env` y los artefactos de build quedan en `.gitignore`. **Excepción (decisión del usuario, 2026-12-09):** `.atl/` y `.active-orchestrator-state.json` **sí se versionan**, porque la entrega del proyecto exige mostrar la evidencia de la fundación (no contienen secretos). — *Fuente: confirmada por el usuario (2026-12-02); excepción decidida por el usuario (2026-12-09).*
18. **Parámetros operativos configurables — NUNCA hardcodear valores operativos como si fueran ley** → duraciones, anticipación, tolerancias, frecuencia de recordatorios y ventana de seña se implementan **configurables**, porque su valor es **Suposición** hasta validar con piloto (**PQ-07**). — *Fuente: confirmada por el usuario (2026-12-02); origen Suposición en la KB.*

---

## Reglas propuestas — histórico

> Las 6 reglas que estaban acá fueron **confirmadas por el usuario y promovidas a Reglas Duras (13–18)** el 2026-12-02. No quedan reglas propuestas pendientes.

---

## Flujo de Trabajo

```
1. Leer la KB relevante (knowledge-base/)        → entender el dominio
2. Identificar el change en CHANGES.md           → respetar dependencias y "Leer antes"
3. Acordar alcance y criterios de aceptación
4. Implementar y verificar aplicando las Reglas Duras de este archivo
5. Registrar la evidencia y marcar el checkbox en CHANGES.md
```

Aplicar TODAS las reglas duras en cada paso. Ante conflicto entre la KB y este archivo, las reglas duras prevalecen; ante conflicto con una decisión pendiente (PQ-11), **no avanzar** hasta resolverla y registrarla en la KB.
<!-- /active-stack:agent-instruction -->
