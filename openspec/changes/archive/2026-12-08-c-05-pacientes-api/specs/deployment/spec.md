# Spec Delta

## MODIFIED Requirements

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
