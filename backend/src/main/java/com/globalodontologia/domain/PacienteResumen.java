package com.globalodontologia.domain;

/** Fila de listado/búsqueda de pacientes (lo que necesita un selector de agenda). */
public record PacienteResumen(
    long id,
    String nombre,
    String apellido,
    String dni,
    String telefono,
    String email,
    boolean activo) {}
