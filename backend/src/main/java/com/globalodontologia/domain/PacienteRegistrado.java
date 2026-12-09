package com.globalodontologia.domain;

import java.time.OffsetDateTime;

/** Paciente persistido: datos en claro + estado de baja, consentimiento y marcas de tiempo. */
public record PacienteRegistrado(
    long id,
    Paciente datos,
    String claveExterna,
    boolean activo,
    OffsetDateTime dadoDeBajaEn,
    Consentimiento consentimiento,
    OffsetDateTime creadoEn,
    OffsetDateTime actualizadoEn) {}
