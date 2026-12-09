# health-check Specification

## Purpose

Definir el contrato del endpoint de salud del backend: una sonda de liveness sin autenticación que sirve para verificar que la API está operativa en desarrollo, en Docker Compose y como primer check de smoke del proyecto.

## Requirements

### Requirement: Endpoint de salud responde 200
El sistema SHALL exponer `GET /api/health` que responde HTTP 200 cuando el backend está en ejecución.

#### Scenario: Backend operativo responde 200
- **WHEN** se realiza una petición `GET /api/health` contra el backend en ejecución
- **THEN** la respuesta tiene código HTTP 200

#### Scenario: Health sin autenticación
- **WHEN** se realiza una petición `GET /api/health` sin enviar credenciales ni token
- **THEN** la respuesta tiene código HTTP 200 y no es 401 ni 403

### Requirement: Health accesible con PostgreSQL (compose) y backend local levantados
El sistema SHALL responder `GET /api/health` con HTTP 200 cuando PostgreSQL 16 está levantado en Docker Compose y el backend corre en local (`gradlew bootRun`). *(Ajuste de alcance del usuario, 2026-12-04: el backend no corre en compose.)*

#### Scenario: Verificación con compose levantado
- **WHEN** PostgreSQL 16 está levantado en Docker Compose, el backend corre en local y se realiza `GET /api/health`
- **THEN** la respuesta tiene código HTTP 200
