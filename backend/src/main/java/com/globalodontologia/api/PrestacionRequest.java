package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * Cuerpo de {@code POST/PUT /api/prestaciones}. La validación de negocio (nombre, duración {@code >
 * 0}) la hace {@code PrestacionService}; {@code activa} ausente conserva el valor actual (PUT) o
 * queda {@code true} (POST).
 */
public record PrestacionRequest(
    @JsonProperty("nombre") String nombre,
    @JsonProperty("duracion_min") Integer duracionMin,
    @JsonProperty("precio") BigDecimal precio,
    @JsonProperty("requiere_presupuesto") Boolean requierePresupuesto,
    @JsonProperty("activa") Boolean activa) {}
