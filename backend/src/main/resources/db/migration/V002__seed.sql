-- V002__seed.sql — C-02 core-models-1a — Datos de arranque idempotentes del consultorio
--
-- Re-ejecutable sin duplicar: cada INSERT usa ON CONFLICT DO NOTHING apuntado a un constraint
-- único con nombre (design.md decisión 1; spec initial-seed-data «Seed idempotente»). La tarea
-- 2.4 verifica que una segunda ejecución no cambia ningún conteo de filas sembradas.
-- Todos los valores son Suposición (PQ-07): el admin los reconfigura después del arranque, sin
-- redeploy (spec initial-seed-data). Fuente: knowledge-base/04_modelo_de_datos.md §Seed data.

-- ---------------------------------------------------------------------------
-- Usuario ADMIN provisorio + roles + profesional por defecto (design.md decisión 4)
--   * Sin contraseña en el repo (público): password_hash es un marcador inutilizable que no es
--     un hash BCrypt y no coincide con ninguna contraseña. La contraseña inicial llega de la
--     variable de entorno ADMIN_INITIAL_PASSWORD (ver README; decisión 2026-12-09).
--   * debe_cambiar_password = TRUE: C-03 obliga al cambio en el primer login.
--   * El enum de roles (ADMIN/ASISTENTE) se crea en V001; aquí solo se usa.
-- ---------------------------------------------------------------------------

INSERT INTO usuario (email, password_hash, nombre, rol, activo, debe_cambiar_password)
VALUES (
    'admin@consultorio.local',
    '!SIN-PASSWORD-USAR-ADMIN_INITIAL_PASSWORD',
    'Administrador',
    'ADMIN',
    TRUE,
    TRUE
)
ON CONFLICT (email) DO NOTHING;

-- Profesional por defecto vinculado al usuario ADMIN: horario_profesional exige
-- profesional_id y el rol de negocio del admin es «Odontólogo/Administrador» (KB §Usuario).
-- Se desactiva/elimina cuando se cargue el profesional real.
INSERT INTO profesional (usuario_id, matricula, especialidad, activo)
SELECT u.id, NULL, 'Odontología general', TRUE
FROM usuario u
WHERE u.email = 'admin@consultorio.local'
ON CONFLICT (usuario_id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Prestaciones base (KB §Seed data — Suposición PQ-07: duraciones y precios típicos,
-- editables por el admin; duracion_min > 0 exigido por spec initial-seed-data)
-- ---------------------------------------------------------------------------

INSERT INTO prestacion (nombre, duracion_min, precio, requiere_presupuesto, activa)
VALUES
    ('Control', 30, 15000.00, FALSE, TRUE),
    ('Limpieza', 45, 25000.00, FALSE, TRUE),
    ('Obturación', 40, 30000.00, FALSE, TRUE),
    ('Extracción', 60, 35000.00, FALSE, TRUE),
    ('Endodoncia', 90, 60000.00, FALSE, TRUE),
    ('Ortodoncia (control)', 30, 20000.00, TRUE, TRUE)
ON CONFLICT (nombre) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Horarios por defecto del profesional por defecto (Suposición PQ-07):
--   lunes a viernes (dia_semana 1-5) 09:00-18:00 y sábado (6) 09:00-13:00.
--   Convención dia_semana: 0 = domingo (estilo EXTRACT(DOW) de PostgreSQL).
--   Sin vigencia acotada (vigente_desde/hasta NULL): el admin la acota en C-06 si hace falta.
--   Un solo horario por día => por construcción no se solapan entre sí.
-- ---------------------------------------------------------------------------

INSERT INTO horario_profesional (profesional_id, dia_semana, hora_inicio, hora_fin)
SELECT p.id, dias.dia_semana, dias.hora_inicio, dias.hora_fin
FROM profesional p
JOIN usuario u ON u.id = p.usuario_id
CROSS JOIN (VALUES
    (1, TIME '09:00', TIME '18:00'),
    (2, TIME '09:00', TIME '18:00'),
    (3, TIME '09:00', TIME '18:00'),
    (4, TIME '09:00', TIME '18:00'),
    (5, TIME '09:00', TIME '18:00'),
    (6, TIME '09:00', TIME '13:00')
) AS dias (dia_semana, hora_inicio, hora_fin)
WHERE u.email = 'admin@consultorio.local'
ON CONFLICT (profesional_id, dia_semana, hora_inicio) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Parámetros de agenda (RN-05, RN-14, «Configurable > hardcodeado», PQ-07):
-- valores por defecto Suposición, configurables por el admin desde la UI sin redeploy.
-- ---------------------------------------------------------------------------

INSERT INTO parametro (clave, version, valor, vigente)
VALUES
    ('agenda.anticipacion_minima_horas', 1, '2', TRUE),
    ('agenda.ventana_cancelacion_horas', 1, '24', TRUE),
    ('agenda.tolerancia_gracia_minutos', 1, '15', TRUE),
    ('agenda.cierre_caja_hora', 1, '18:00', TRUE),
    ('recordatorio.primer_aviso_horas', 1, '24', TRUE),
    ('recordatorio.segundo_aviso_horas', 1, '3', TRUE)
ON CONFLICT (clave, version) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Consentimiento de datos sensibles — Ley 25.326 (DD-06, RN-23): texto versionado y
-- vigente hasta que el admin cargue una versión nueva. Redacción inicial (Suposición:
-- a revisar con asesor legal antes de producción — KB §Seed data inicial).
-- ---------------------------------------------------------------------------

INSERT INTO parametro (clave, version, valor, vigente)
VALUES (
    'consentimiento.ley_25326',
    1,
    'Yo, paciente, autorizo a este consultorio a tratar mis datos personales y mis datos sensibles de salud con la finalidad de brindarme atención odontológica, en conformidad con la Ley 25.326 de Protección de Datos Personales. Se me informa que mis datos serán tratados con confidencialidad y que puedo ejercer los derechos de acceso, rectificación, actualización y supresión, así como oponerme a su tratamiento, mediante solicitud dirigida al consultorio. El tratamiento de mis datos sensibles tiene carácter necesario para mi atención y la autorización puede ser revocada en cualquier momento. Texto inicial sujeto a revisión legal.',
    TRUE
)
ON CONFLICT (clave, version) DO NOTHING;
