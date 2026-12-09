-- V006__seed_asistente.sql — Usuario ASISTENTE inicial (decisión 2026-12-09, repo público)
--
-- Idempotente (ON CONFLICT (email) DO NOTHING): si el asistente ya existe no se modifica.
-- Sin contraseña en el repo: password_hash es el mismo marcador inutilizable que V002 (no es un
-- hash BCrypt y no coincide con ninguna contraseña). La contraseña inicial llega de la variable
-- de entorno ASISTENTE_INITIAL_PASSWORD (ver README) y se aplica al arrancar la app;
-- debe_cambiar_password = TRUE obliga a cambiarla en el primer login.

INSERT INTO usuario (email, password_hash, nombre, rol, activo, debe_cambiar_password)
VALUES (
    'asistente@consultorio.local',
    '!SIN-PASSWORD-USAR-ADMIN_INITIAL_PASSWORD',
    'Asistente',
    'ASISTENTE',
    TRUE,
    TRUE
)
ON CONFLICT (email) DO NOTHING;
