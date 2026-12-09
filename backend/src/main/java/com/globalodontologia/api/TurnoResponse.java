package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.TurnoService;
import com.globalodontologia.domain.TurnoRegistrado;
import java.time.OffsetDateTime;

/** Turno para la agenda (JSON {@code snake_case}); horas en la zona del consultorio. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TurnoResponse(
    long id,
    PacienteRef paciente,
    @JsonProperty("profesional_id") long profesionalId,
    PrestacionRef prestacion,
    @JsonProperty("fecha_hora_inicio") OffsetDateTime fechaHoraInicio,
    @JsonProperty("fecha_hora_fin") OffsetDateTime fechaHoraFin,
    String estado,
    String origen,
    boolean sobreturno,
    @JsonProperty("clave_externa") String claveExterna,
    String notas,
    @JsonProperty("turno_original_id") Long turnoOriginalId,
    Boolean duplicado) {

  /** Paciente reducido (sin datos sensibles). */
  public record PacienteRef(long id, String nombre, String apellido) {}

  /** Prestación reducida. */
  public record PrestacionRef(
      long id, String nombre, @JsonProperty("duracion_min") int duracionMin) {}

  static TurnoResponse desde(TurnoRegistrado t, Boolean duplicado) {
    return new TurnoResponse(
        t.id(),
        new PacienteRef(t.pacienteId(), t.pacienteNombre(), t.pacienteApellido()),
        t.profesionalId(),
        new PrestacionRef(t.prestacionId(), t.prestacionNombre(), t.duracionMin()),
        local(t.fechaHoraInicio()),
        local(t.fechaHoraFin()),
        t.estado(),
        t.origen(),
        t.sobreturno(),
        t.claveExterna(),
        t.notas(),
        t.turnoOriginalId(),
        duplicado);
  }

  static OffsetDateTime local(OffsetDateTime valor) {
    return valor == null ? null : valor.atZoneSameInstant(TurnoService.ZONA).toOffsetDateTime();
  }
}
