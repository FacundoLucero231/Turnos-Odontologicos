# Proposal

## Why

El proyecto está en fase cero, sin código: la KB y el roadmap (`CHANGES.md`) existen pero no hay ningún artefacto ejecutable. **C-01 foundation-setup** es el primer change del camino crítico (GATE 1) — sin el scaffolding del monolito (backend + frontend + Docker + Flyway), `C-02 core-models-1a` y todo el MVP no pueden arrancar. El stack quedó fijado como obligatorio (DD-01), por lo que no hay decisión técnica pendiente que bloquee este arranque.

## What Changes

- **`backend/`**: proyecto nuevo Spring Boot 3 + Java 17 con Gradle wrapper incluido; estructura de paquetes `api/ application/ domain/ infrastructure/`; endpoint `GET /api/health` → 200; Flyway inicializado en `src/main/resources/db/migration/` (directorio vacío, sin migraciones).
- **`frontend/`**: proyecto nuevo Vite + TypeScript vanilla (sin frameworks JS); `index.html` y `src/{views,components,services,api-client,shared}`; `npm run build` compila a estáticos.
- **`docker/docker-compose.yml`**: orquestación de **PostgreSQL 16** (el backend corre en local con Gradle — ajuste de alcance del usuario, 2026-12-04); el frontend estático es servido por el propio Spring Boot (SU-05).
- **`.env.example`** en la raíz con `DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_PORT`, `AUTH_SECRET`, `FRONTEND_BASE_URL`, `SMTP_HOST/PORT/USER/PASSWORD`, `MAIL_FROM`, `BACKUP_DIR` — secrets **sin defaults hardcodeados**.
- **Verificación**: `./gradlew build` y `npm run build` pasan; `GET /api/health` responde 200 con PostgreSQL 16 (compose) y el backend local (`gradlew bootRun`) levantados.

No hay breaking changes: es creación de estructura nueva sobre un repositorio vacío de código.

## Capabilities

### New Capabilities

- `health-check`: contrato del endpoint de salud de la API — `GET /api/health` responde 200 con el backend operativo, usable como sonda de liveness para compose y verificación manual.
- `deployment`: despliegue local con Docker Compose (PostgreSQL 16 + backend, frontend estático servido por Spring Boot) y configuración por variables de entorno — el sistema MUST leer su configuración de env vars y los secrets MUST NO tener defaults hardcodeados en el repositorio.

### Modified Capabilities

- Ninguna — el proyecto no tiene specs previos (`openspec list --specs` vacío); todos los specs son nuevos.

## Impact

- **Código**: creación de los directorios `backend/`, `frontend/`, `docker/` y `.env.example`; no se modifica código existente porque no lo hay.
- **APIs**: nueva superficie mínima `GET /api/health` (único endpoint del change; la API REST real empieza en C-03).
- **Dependencias**: Gradle (Spring Boot 3.x, Flyway, driver JDBC PostgreSQL), npm (Vite, TypeScript), Docker Compose. Se incluye el Gradle wrapper en el repo.
- **Sistemas**: ningún sistema externo se integra en este change (email, Mercado Pago, ARCA quedan para más adelante; ver `11_integraciones_externas.md`).
- **Roadmap**: desbloquea `C-02 core-models-1a` (GATE 1); governance BAJO, sin dependencias previas.
