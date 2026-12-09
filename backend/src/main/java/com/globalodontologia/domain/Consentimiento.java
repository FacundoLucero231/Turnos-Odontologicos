package com.globalodontologia.domain;

import java.time.OffsetDateTime;

/**
 * Estado del consentimiento Ley 25.326 de un paciente (versión y fecha selladas por el servidor).
 */
public record Consentimiento(boolean otorgado, Integer version, OffsetDateTime fecha) {}
