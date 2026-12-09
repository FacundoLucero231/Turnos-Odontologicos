package com.globalodontologia.domain;

import java.util.Map;
import java.util.Set;

/**
 * Tabla cerrada de transiciones del turno (RN-08, C-10 design D6). Lógica pura, sin I/O: «mismo
 * estado» no es una transición (el servicio lo trata como reintento idempotente).
 */
public final class TransicionesTurno {

  private static final Map<String, Set<String>> DESTINOS =
      Map.of(
          "RESERVADO", Set.of("CONFIRMADO", "CANCELADO", "AUSENTE"),
          // RESERVADO desde CONFIRMADO = desconfirmación (Suposición KB)
          "CONFIRMADO", Set.of("ATENDIDO", "CANCELADO", "AUSENTE", "RESERVADO"),
          // RESERVADO desde AUSENTE = recuperación (Suposición KB)
          "AUSENTE", Set.of("RESERVADO"),
          "ATENDIDO", Set.of(),
          "CANCELADO", Set.of());

  private static final Set<String> ACTIVOS = Set.of("RESERVADO", "CONFIRMADO");

  private TransicionesTurno() {}

  /** {@code true} si {@code estado} es uno de los cinco valores del enum {@code estado_turno}. */
  public static boolean esEstadoValido(String estado) {
    return estado != null && DESTINOS.containsKey(estado);
  }

  /** Destinos permitidos desde {@code origen}; vacío si es terminal o desconocido. */
  public static Set<String> destinos(String origen) {
    return DESTINOS.getOrDefault(origen, Set.of());
  }

  public static boolean permitida(String origen, String destino) {
    return destinos(origen).contains(destino);
  }

  /** Estados que ocupan agenda (RN-01): RESERVADO y CONFIRMADO. */
  public static boolean esActivo(String estado) {
    return ACTIVOS.contains(estado);
  }
}
