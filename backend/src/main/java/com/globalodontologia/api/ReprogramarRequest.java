package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.TurnoService.ReprogramarTurno;

/**
 * Cuerpo de {@code POST /api/turnos/{id}/reprogramar} (JSON {@code snake_case}). Profesional,
 * prestación y notas son opcionales y se heredan del turno original.
 */
public record ReprogramarRequest(
    @JsonProperty("clave_externa") String claveExterna,
    @JsonProperty("fecha_hora_inicio") String fechaHoraInicio,
    @JsonProperty("profesional_id") Long profesionalId,
    @JsonProperty("prestacion_id") Long prestacionId,
    String notas) {

  ReprogramarTurno aEntrada() {
    return new ReprogramarTurno(claveExterna, fechaHoraInicio, profesionalId, prestacionId, notas);
  }
}
