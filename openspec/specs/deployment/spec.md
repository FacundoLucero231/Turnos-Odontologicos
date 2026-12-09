# deployment Specification

## Purpose

Definir el despliegue local del sistema (Docker Compose con PostgreSQL 16 + backend, frontend estático servido por Spring Boot) y su configuración por variables de entorno, de modo que los secrets nunca vivan en el repositorio y cualquier entorno arranque con el mismo contrato de configuración.

## Requirements

### Requirement: Despliegue local con Docker Compose
El sistema SHALL desplegar PostgreSQL 16 en local mediante Docker Compose y el backend SHALL ejecutarse en local con Gradle (`gradlew bootRun`), sin cloud ni servicios externos (SU-04). *(Ajuste de alcance del usuario, 2026-12-04: el backend NO corre en Docker; compose queda solo para la base de datos.)*

#### Scenario: PostgreSQL levantado con compose
- **WHEN** se ejecuta el levantamiento del stack de Docker Compose (solo PostgreSQL)
- **THEN** PostgreSQL 16 queda ejecutándose

#### Scenario: Backend local responde health con la BD levantada
- **WHEN** PostgreSQL 16 está levantado en compose, el backend corre en local (`gradlew bootRun`) y se realiza `GET /api/health`
- **THEN** la respuesta tiene código HTTP 200

### Requirement: Frontend estático servido por Spring Boot
El sistema SHALL servir el frontend compilado (HTML/CSS/JS estáticos) desde el propio Spring Boot, sin un servidor web separado en el despliegue (SU-05).

#### Scenario: Estáticos servidos por el backend
- **WHEN** el frontend ha sido compilado y el stack está levantado
- **THEN** los estáticos del frontend se obtienen a través del backend y no requieren un proceso nginx u otro servidor aparte

### Requirement: Configuración por variables de entorno
El sistema SHALL leer su configuración de variables de entorno (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_PORT`, `AUTH_SECRET`, `FRONTEND_BASE_URL`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `MAIL_FROM`, `BACKUP_DIR`, `DATA_ENCRYPTION_KEY`, `DATA_HMAC_KEY`) y el repositorio MUST NO contener valores por defecto de secrets.

#### Scenario: Puerto de la aplicación configurable
- **WHEN** la variable `APP_PORT` está definida con un valor distinto al por defecto
- **THEN** el backend escucha en el puerto indicado por `APP_PORT`

#### Scenario: Secrets sin valores por defecto en el repo
- **WHEN** se revisa `.env.example` y los archivos de configuración versionados
- **THEN** las variables sensibles (`DB_PASSWORD`, `AUTH_SECRET`, `SMTP_USER`/`SMTP_PASSWORD`, `DATA_ENCRYPTION_KEY`, `DATA_HMAC_KEY`) no tienen valores por defecto hardcodeados

#### Scenario: Plantilla de entorno documentada
- **WHEN** se revisa `.env.example` en la raíz del repositorio
- **THEN** lista todas las variables de entorno requeridas para levantar el sistema

#### Scenario: Claves de cifrado de datos requeridas
- **WHEN** el backend arranca sin `DATA_ENCRYPTION_KEY` o sin `DATA_HMAC_KEY`, o con una clave de longitud inválida
- **THEN** el arranque falla indicando la variable faltante o inválida, sin usar una clave por defecto
