package com.globalodontologia.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Datos editables de un paciente, ya validados y normalizados (C-05, spec pacientes). Registro
 * inmutable: se construye solo con {@link #crear}, que acumula los campos inválidos y lanza {@link
 * DatosPacienteInvalidosException}.
 */
public record Paciente(
    String nombre,
    String apellido,
    String dni,
    String telefono,
    String email,
    LocalDate fechaNacimiento,
    String obraSocial,
    String nroAfiliado,
    boolean consentimientoDatos) {

  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final Pattern DNI = Pattern.compile("^\\d{7,8}$");

  /** Valida y normaliza; el DNI queda solo con dígitos o {@code null} si viene vacío. */
  public static Paciente crear(
      String nombre,
      String apellido,
      String dni,
      String telefono,
      String email,
      LocalDate fechaNacimiento,
      String obraSocial,
      String nroAfiliado,
      boolean consentimientoDatos) {
    List<String> invalidos = new ArrayList<>();
    String nombreN = limpiar(nombre);
    String apellidoN = limpiar(apellido);
    String telefonoN = limpiar(telefono);
    String emailN = limpiar(email);
    String dniDigitos = dni == null ? "" : dni.replaceAll("[\\s.\\-]", "");
    String dniN = dniDigitos.isEmpty() ? null : dniDigitos;

    if (nombreN == null) {
      invalidos.add("nombre");
    }
    if (apellidoN == null) {
      invalidos.add("apellido");
    }
    if (telefonoN == null && emailN == null) {
      invalidos.add("contacto");
    }
    if (emailN != null && !EMAIL.matcher(emailN).matches()) {
      invalidos.add("email");
    }
    if (dniN != null && !DNI.matcher(dniN).matches()) {
      invalidos.add("dni");
    }
    if (fechaNacimiento != null && fechaNacimiento.isAfter(LocalDate.now())) {
      invalidos.add("fecha_nacimiento");
    }
    if (!invalidos.isEmpty()) {
      throw new DatosPacienteInvalidosException(invalidos);
    }
    return new Paciente(
        nombreN,
        apellidoN,
        dniN,
        telefonoN,
        emailN,
        fechaNacimiento,
        limpiar(obraSocial),
        limpiar(nroAfiliado),
        consentimientoDatos);
  }

  private static String limpiar(String valor) {
    if (valor == null) {
      return null;
    }
    String recortado = valor.trim();
    return recortado.isEmpty() ? null : recortado;
  }
}
