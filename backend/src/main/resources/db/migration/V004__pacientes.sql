-- C-05 pacientes-api (design D5): esquema de paciente para la API de pacientes.
--   * Columnas de baja lógica, consentimiento versionado, índice ciego del DNI
--     (HMAC-SHA256), clave de idempotencia del alta y columnas de búsqueda normalizada.
--   * dni, telefono, email, fecha_nacimiento y nro_afiliado pasan a guardar texto CIFRADO
--     por la aplicación (AES-256-GCM, formato 'v1:...'; Ley 25.326 / DD-06).
--   * Las filas preexistentes son fixtures de test (en claro): no se cifran por SQL porque
--     la clave no está en la base.

ALTER TABLE paciente
    ADD COLUMN dni_hash TEXT,
    ADD COLUMN clave_externa TEXT,
    ADD COLUMN activo BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN dado_de_baja_en TIMESTAMPTZ,
    ADD COLUMN consentimiento_version INTEGER,
    ADD COLUMN apellido_busqueda TEXT,
    ADD COLUMN nombre_busqueda TEXT;

-- Aloja el valor cifrado (texto); los INSERT con literal de fecha siguen siendo válidos.
ALTER TABLE paciente
    ALTER COLUMN fecha_nacimiento TYPE TEXT USING fecha_nacimiento::text;

-- El índice sobre el DNI (ahora cifrado) no sirve: se reemplaza por el índice ciego único.
DROP INDEX idx_paciente_dni;

-- NULL no colisiona: varios pacientes sin DNI / sin clave externa conviven.
CREATE UNIQUE INDEX uq_paciente_dni_hash ON paciente (dni_hash);
CREATE UNIQUE INDEX uq_paciente_clave_externa ON paciente (clave_externa);

-- Búsqueda por prefijo (LIKE 'termino%') sin acentos sobre las columnas normalizadas.
CREATE INDEX idx_paciente_apellido_busqueda ON paciente (apellido_busqueda text_pattern_ops);
CREATE INDEX idx_paciente_nombre_busqueda ON paciente (nombre_busqueda text_pattern_ops);
-- Listado por defecto (solo activos), orden apellido, nombre, id.
CREATE INDEX idx_paciente_activos_orden
    ON paciente (apellido_busqueda, nombre_busqueda, id) WHERE activo;

COMMENT ON COLUMN paciente.dni IS 'Texto cifrado AES-256-GCM (v1:...) - nunca en claro';
COMMENT ON COLUMN paciente.dni_hash IS 'Indice ciego HMAC-SHA256 (hex) del DNI normalizado';
COMMENT ON COLUMN paciente.telefono IS 'Texto cifrado AES-256-GCM (v1:...) - nunca en claro';
COMMENT ON COLUMN paciente.email IS 'Texto cifrado AES-256-GCM (v1:...) - nunca en claro';
COMMENT ON COLUMN paciente.fecha_nacimiento IS 'Texto cifrado AES-256-GCM (v1:...) - nunca en claro';
COMMENT ON COLUMN paciente.nro_afiliado IS 'Texto cifrado AES-256-GCM (v1:...) - nunca en claro';
COMMENT ON COLUMN paciente.clave_externa IS 'Clave de idempotencia del alta (RN-13 / DD-07)';
