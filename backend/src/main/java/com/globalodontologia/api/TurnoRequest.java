package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.TurnoService.CrearTurno;

/**
 * Cuerpo de alta de turno (JSON {@code snake_case}). {@code sobreturno} solo lo acepta el ADMIN
 * (design D2/D8); los campos desconocidos se ignoran.
 */
public record TurnoRequest(
    @JsonProperty("clave_externa") String claveExterna,
    @JsonProperty("paciente_id") Long pacienteId,
    @JsonProperty("profesional_id") Long profesionalId,
    @JsonProperty("prestacion_id") Long prestacionId,
    @JsonProperty("fecha_hora_inicio") String fechaHoraInicio,
    String notas,
    Boolean sobreturno) {

  CrearTurno aEntrada() {
    return new CrearTurno(
        claveExterna,
        pacienteId,
        profesionalId,
        prestacionId,
        fechaHoraInicio,
        notas,
        Boolean.TRUE.equals(sobreturno));
  }
}
