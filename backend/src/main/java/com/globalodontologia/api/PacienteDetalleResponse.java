package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.domain.PacienteRegistrado;
import java.time.OffsetDateTime;

/** Detalle de paciente en claro (JSON {@code snake_case}); los valores nulos se omiten. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PacienteDetalleResponse(
    long id,
    String nombre,
    String apellido,
    String dni,
    String telefono,
    String email,
    @JsonProperty("fecha_nacimiento") String fechaNacimiento,
    @JsonProperty("obra_social") String obraSocial,
    @JsonProperty("nro_afiliado") String nroAfiliado,
    @JsonProperty("consentimiento_datos") boolean consentimientoDatos,
    @JsonProperty("consentimiento_fecha") OffsetDateTime consentimientoFecha,
    @JsonProperty("consentimiento_version") Integer consentimientoVersion,
    boolean activo,
    @JsonProperty("dado_de_baja_en") OffsetDateTime dadoDeBajaEn,
    @JsonProperty("creado_en") OffsetDateTime creadoEn,
    @JsonProperty("actualizado_en") OffsetDateTime actualizadoEn,
    Boolean duplicado) {

  static PacienteDetalleResponse desde(PacienteRegistrado r, Boolean duplicado) {
    var d = r.datos();
    return new PacienteDetalleResponse(
        r.id(),
        d.nombre(),
        d.apellido(),
        d.dni(),
        d.telefono(),
        d.email(),
        d.fechaNacimiento() == null ? null : d.fechaNacimiento().toString(),
        d.obraSocial(),
        d.nroAfiliado(),
        r.consentimiento().otorgado(),
        r.consentimiento().fecha(),
        r.consentimiento().version(),
        r.activo(),
        r.dadoDeBajaEn(),
        r.creadoEn(),
        r.actualizadoEn(),
        duplicado);
  }
}
