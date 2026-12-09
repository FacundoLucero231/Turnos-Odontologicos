package com.globalodontologia.api;

/** Cuerpo de {@code PUT /api/parametros/{clave}}: el valor se valida según la clave. */
public record ParametroRequest(String valor) {}
