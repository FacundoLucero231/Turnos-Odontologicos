# Spec Delta

## MODIFIED Requirements

### Requirement: Auditoría de accesos de login
El sistema SHALL registrar los eventos `LOGIN` y `LOGIN_FALLIDO` en `auditoria_log` mediante el servicio de auditoría compartido (C-04), con el detalle del intento y sin persistir nunca la contraseña.

#### Scenario: Login exitoso
- **WHEN** un login concluye correctamente
- **THEN** existe una fila `accion = LOGIN` con el `usuario_id` correspondiente

#### Scenario: Login fallido con email inexistente
- **WHEN** un login falla porque el email no existe
- **THEN** existe una fila `accion = LOGIN_FALLIDO` con `usuario_id` NULL y el detalle sin la contraseña
