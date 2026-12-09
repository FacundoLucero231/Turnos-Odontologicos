# Design

## Context

El repositorio está en fase cero: existe documentación fundacional (KB, `CHANGES.md`, `AGENTS.md`) pero ningún código. Este change crea el monolito desde cero según DD-01 (stack obligatorio: Java 17 + Spring Boot 3 + Gradle, PostgreSQL 16 + Flyway, HTML/CSS/TS vanilla + Vite, Docker Compose local). La motivación completa está en `proposal.md` (Why) y el contrato de comportamiento en los deltas `specs/health-check/spec.md` y `specs/deployment/spec.md`. Restricciones relevantes: sin frameworks JS (regla dura 1), secrets nunca en el repositorio (08 §Seguridad), frontend servido por Spring Boot (SU-05), sin CI/CD en el MVP (SU-04).

## Goals / Non-Goals

**Goals:**

- Scaffolding verificable: `./gradlew build` y `npm run build` pasan; `GET /api/health` → 200 con compose levantado.
- Estructura de paquetes `api/ application/ domain/ infrastructure/` lista para que C-02 (modelo de datos), C-03 (auth) y C-04 (auditoría) escriban sin refactorizar.
- Contrato de configuración limpio: `.env.example` completo, `.env` ignorado por git, sin secrets con defaults.
- Un solo flujo de levantamiento: Docker Compose para PostgreSQL 16 y `gradlew bootRun` para el backend en local.

**Non-Goals:**

- Migraciones Flyway o seed (directorio vacío; llega en C-02).
- Autenticación, RBAC, auditoría, integraciones externas (C-03 en adelante).
- CI/CD en el repo (SU-04 lo excluye del MVP).
- Cifrado en reposo, TLS en dev, rate limiting (fases posteriores; ver DD-06/DD-07 para lo que NO se posterga en cambios posteriores).

## Decisions

1. **Monorepo con `backend/` y `frontend/` en la raíz** — sigue literalmente la estructura de `08_arquitectura_propuesta.md` §Estructura de directorios. Alternativa considerada: repos separados; descartada por un solo dev y porque el roadmap (`CHANGES.md`) asume una sola base para los 3 agentes.
2. **Gradle DSL Groovy (`build.gradle`)** — el KB deja el DSL sin definir (Suposición); se elige Groovy por simplicidad y disponibilidad de ejemplos para un solo dev con prioridad de velocidad. Kotlin DSL queda como alternativa intercambiable sin impacto en specs.
3. **Endpoint de health propio (`api/HealthController`) sin Spring Actuator** — el alcance pide `GET /api/health` → 200; un controlador mínimo evita expponer endpoints de actuator por defecto (superficie de ataque) y su configuración. Alternativa: Actuator, que se puede adoptar más adelante si se necesitan métricas.
4. **Compose solo con PostgreSQL 16; el backend corre en local con Gradle** — *(cambio de decisión del usuario, 2026-12-04: el backend NO se ejecuta en Docker; se elimina el Dockerfile multi-stage del alcance.)* El stack de compose queda únicamente con `postgres`; el backend arranca en local con `gradlew bootRun` (o `bootJar`) apuntando a `DB_URL=localhost:5432`. Los estáticos del frontend compilados (Vite) se copian al classpath de Spring Boot mediante una tarea Gradle (`copyFrontendStatic`), de modo que SU-05 se mantiene: el backend sirve el `index.html` sin servidor web separado. En desarrollo, Vite corre como dev server con `FRONTEND_BASE_URL=http://localhost:5173` (ejemplo de la KB). Decisión anterior (backend en contenedor multi-stage) descartada por el usuario.
5. **`.env.example` versionado + `.env` en `.gitignore`** — secrets management de `08_arquitectura_propuesta.md` (sin gestor de nube, SU-04): los valores reales viven solo en `.env` local y en las env vars de compose.
6. **Flyway en el classpath desde el inicio, sin migraciones** — permite que C-02 agregue `V001__...` sin tocar la configuración; con migraciones ausentes el arranque no falla.

## Risks / Trade-offs

- **[Sin CI/CD (SU-04)] →** la verificación es manual: cada change ejecuta `./gradlew build` y `npm run build` antes de dar por terminado (regla dura 16: formato/lint también antes de marcar el change como terminado).
- **[Versiones de plugins Gradle/Vite sin fijar en la KB] →** se fijan explícitamente en el scaffolding de este change y quedan registradas aquí; actualizarlas es un cambio aparte.
- **[Backend local sin contenedor →]** la reproducibilidad del backend depende del Gradle wrapper y del JDK local (Java 17+); PostgreSQL sí queda contenedorizado. El frontend compilado entra al classpath vía la tarea Gradle `copyFrontendStatic` (caché de capas Docker ya no aplica al backend).
- **[Suposición SU-05 (estáticos en Spring Boot) podría revertirse a nginx]** → intercambiable por diseño: mover los estáticos a otro contenedor no cambia el contrato de comportamiento de las specs.
- **[`AUTH_SECRET` sin uso hasta C-03] →** la variable se declara desde ahora para no romper el `.env.example` después; su consumo real llega con auth.

## Migration Plan

No aplica: es creación de estructura nueva en un repositorio sin código previo. Rollback = eliminar los directorios nuevos (`backend/`, `frontend/`, `docker/`, `.env.example`); no hay datos ni esquema que reversar.

## Open Questions

- Ninguna que afecte specs, enfoque ni desglose de tareas. **PQ-08** (tenant_id) y **PQ-11** (Mercado Pago) son decisiones pendientes de la KB, pero bloquean C-02 y C-25 respectivamente — C-01 no depende de ellas. El DSL de Gradle (Groovy vs. Kotlin) es una Suposición registrada arriba que puede confirmarse al implementar sin cambiar las specs.
