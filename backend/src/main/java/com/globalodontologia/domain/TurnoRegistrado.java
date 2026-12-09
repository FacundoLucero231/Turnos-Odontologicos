package com.globalodontologia.domain;

import java.time.OffsetDateTime;

/** Turno persistido con los datos enriquecidos que necesita la agenda (C-10). */
public record TurnoRegistrado(
    long id,
    long pacienteId,
    String pacienteNombre,
    String pacienteApellido,
    long profesionalId,
    long prestacionId,
    String prestacionNombre,
    int duracionMin,
    OffsetDateTime fechaHoraInicio,
    OffsetDateTime fechaHoraFin,
    String estado,
    String origen,
    boolean sobreturno,
    String claveExterna,
    String notas,
    Long turnoOriginalId) {}
