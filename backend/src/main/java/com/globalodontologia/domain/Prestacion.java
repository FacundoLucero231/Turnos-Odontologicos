package com.globalodontologia.domain;

import java.math.BigDecimal;

/** Prestación del catálogo del consultorio (tabla {@code prestacion}, RN-02). */
public record Prestacion(
    long id,
    String nombre,
    int duracionMin,
    BigDecimal precio,
    boolean requierePresupuesto,
    boolean activa) {}
