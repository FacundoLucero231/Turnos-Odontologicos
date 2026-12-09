-- C-10 agenda-turnos-api (design D5): columnas de sobreturno y trazabilidad de reprogramación
-- + reemplazo del constraint único total de (profesional_id, fecha_hora_inicio) por un índice
-- único PARCIAL que aplica solo a turnos activos (RN-01): un cupo cancelado puede reagendarse.
-- Sin extensiones ni superuser (post-V003 el rol de la aplicación no lo es).

ALTER TABLE turno ADD COLUMN sobreturno BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE turno ADD COLUMN turno_original_id BIGINT;

ALTER TABLE turno
    ADD CONSTRAINT turno_turno_original_id_fkey
    FOREIGN KEY (turno_original_id) REFERENCES turno (id);

CREATE INDEX idx_turno_original ON turno (turno_original_id);

ALTER TABLE turno DROP CONSTRAINT uq_turno_profesional_inicio;

-- Última línea de defensa del anti-solapamiento (el chequeo de rangos lo hace el servicio
-- bajo lock por profesional, design D3).
CREATE UNIQUE INDEX uq_turno_profesional_inicio_activo
    ON turno (profesional_id, fecha_hora_inicio)
    WHERE estado IN ('RESERVADO', 'CONFIRMADO');
