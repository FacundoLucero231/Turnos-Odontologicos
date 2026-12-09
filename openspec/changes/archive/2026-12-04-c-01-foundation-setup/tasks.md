# Tasks

## 1. Backend — Spring Boot 3 + Gradle

- [x] 1.1 Crear `backend/` con Spring Boot 3 + Java 17, Gradle wrapper incluido (DSL Groovy) y verificar que `./gradlew build` compila sin errores
- [x] 1.2 Definir la estructura de paquetes `api/ application/ domain/ infrastructure/` y `application.yml` leído desde variables de entorno; verificar que el proyecto sigue compilando con `./gradlew build`
- [x] 1.3 Implementar `GET /api/health` en `api/` y verificar con un test (MockMvc o equivalente) que responde HTTP 200 sin requerir autenticación
- [x] 1.4 Agregar Flyway al classpath con el directorio `src/main/resources/db/migration/` vacío; verificar que `./gradlew build` pasa y la aplicación arranca sin migraciones

## 2. Frontend — Vite + TypeScript vanilla

- [x] 2.1 Crear `frontend/` con Vite + TypeScript vanilla (sin frameworks JS); verificar que `npm install` y `npm run build` compilan a estáticos
- [x] 2.2 Crear `index.html` y la estructura `src/{views,components,services,api-client,shared}`; verificar que `npm run build` genera los estáticos en el directorio de salida

## 3. Docker Compose

- [x] 3.1 Crear `docker/docker-compose.yml` con **solo PostgreSQL 16** (el backend corre en local con Gradle — ajuste de alcance del usuario, 2026-12-04; sin Dockerfile de backend); verificar que `docker compose up -d` levanta la base sin errores

## 4. Configuración y secrets

- [x] 4.1 Crear `.env.example` en la raíz con las 12 variables (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_PORT`, `AUTH_SECRET`, `FRONTEND_BASE_URL`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `MAIL_FROM`, `BACKUP_DIR`); verificar que las sensibles (`DB_PASSWORD`, `AUTH_SECRET`, `SMTP_USER`, `SMTP_PASSWORD`) están sin valor y que todas las variables están listadas
- [x] 4.2 Crear `.gitignore` en la raíz que excluya `.env`, `node_modules/`, `build/`, `.atl/` y `.active-orchestrator-state.json` (regla 17, para cuando se inicialice git); verificar con una búsqueda en el archivo que `.env` y `.active-orchestrator-state.json` están incluidos

## 5. Formato y lint (regla dura 16)

- [x] 5.1 Configurar Spotless en Gradle (formato Java) y verificar que `./gradlew spotlessCheck` pasa
- [x] 5.2 Configurar Prettier + ESLint en `frontend/` y verificar que el comando de lint/formato definido en `package.json` pasa sin errores

## 6. Verificación de integración

- [x] 6.1 Ejecutar `./gradlew build` (incluye Spotless) y `npm run build` (incluye lint) y verificar que ambos pasan de extremo a extremo
- [x] 6.2 Levantar PostgreSQL con Docker Compose y el backend en local (`gradlew bootRun`) y verificar que `GET /api/health` responde HTTP 200 con PostgreSQL 16 corriendo
- [x] 6.3 Verificar que los estáticos compilados del frontend se sirven desde Spring Boot en local (raíz del backend responde el `index.html`, sin servidor web separado)
