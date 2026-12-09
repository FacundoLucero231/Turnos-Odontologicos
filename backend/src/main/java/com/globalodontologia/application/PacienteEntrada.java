package com.globalodontologia.application;

import com.globalodontologia.domain.DatosPacienteInvalidosException;
import com.globalodontologia.domain.Paciente;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/** Datos crudos de alta/edición tal como llegan de la API; {@link #validar()} los normaliza. */
public record PacienteEntrada(
    String nombre,
    String apellido,
    String dni,
    String telefono,
    String email,
    String fechaNacimiento,
    String obraSocial,
    String nroAfiliado,
    boolean consentimientoDatos) {

  /** Valida acumulando todos los campos inválidos (incluida una fecha mal formada). */
  public Paciente validar() {
    List<String> invalidos = new ArrayList<>();
    LocalDate fecha = null;
    if (fechaNacimiento != null && !fechaNacimiento.isBlank()) {
      try {
        fecha = LocalDate.parse(fechaNacimiento.trim());
      } catch (DateTimeParseException e) {
        invalidos.add("fecha_nacimiento");
      }
    }
    try {
      Paciente paciente =
          Paciente.crear(
              nombre,
              apellido,
              dni,
              telefono,
              email,
              fecha,
              obraSocial,
              nroAfiliado,
              consentimientoDatos);
      if (invalidos.isEmpty()) {
        return paciente;
      }
    } catch (DatosPacienteInvalidosException e) {
      e.getCampos().stream().filter(c -> !invalidos.contains(c)).forEach(invalidos::add);
    }
    throw new DatosPacienteInvalidosException(invalidos);
  }
}
