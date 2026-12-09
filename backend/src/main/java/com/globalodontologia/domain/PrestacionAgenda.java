package com.globalodontologia.domain;

import java.math.BigDecimal;

/** Prestación activa del catálogo de solo lectura bajo el recurso TURNO. */
public record PrestacionAgenda(
    long id, String nombre, int duracionMin, BigDecimal precio, boolean requierePresupuesto) {}
