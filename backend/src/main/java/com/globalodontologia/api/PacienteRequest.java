package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.PacienteEntrada;

/**
 * Cuerpo de alta/edición de paciente (JSON {@code snake_case}). Los campos {@code activo}, {@code
 * consentimiento_fecha} y {@code consentimiento_version} que envíe el cliente se ignoran (los sella
 * el servidor, design D8/D9).
 */
public record PacienteRequest(
    @JsonProperty("clave_externa") String claveExterna,
    String nombre,
    String apellido,
    String dni,
    String telefono,
    String email,
    @JsonProperty("fecha_nacimiento") String fechaNacimiento,
    @JsonProperty("obra_social") String obraSocial,
    @JsonProperty("nro_afiliado") String nroAfiliado,
    @JsonProperty("consentimiento_datos") Boolean consentimientoDatos) {

  PacienteEntrada aEntrada() {
    return new PacienteEntrada(
        nombre,
        apellido,
        dni,
        telefono,
        email,
        fechaNacimiento,
        obraSocial,
        nroAfiliado,
        Boolean.TRUE.equals(consentimientoDatos));
  }
}
