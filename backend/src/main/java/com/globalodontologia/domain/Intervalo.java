package com.globalodontologia.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Semidominio {@code [inicio, fin)} de tiempo (C-10 design D3/D9): los intervalos contiguos NO se
 * solapan. Lógica pura, sin dependencias de infraestructura.
 */
public record Intervalo(Instant inicio, Instant fin) {

  public Intervalo {
    if (!fin.isAfter(inicio)) {
      throw new IllegalArgumentException("fin debe ser posterior a inicio");
    }
  }

  /** {@code true} si los rangos comparten algún instante (contiguos: {@code false}). */
  public boolean solapa(Intervalo otro) {
    return inicio.isBefore(otro.fin) && otro.inicio.isBefore(fin);
  }

  /** Solapamiento tolerante a {@code fecha_hora_fin} NULL: ante la duda, ocupa (conservador). */
  public static boolean solapaConservador(Intervalo nuevo, Instant inicioExistente, Instant fin) {
    if (fin == null) {
      return inicioExistente.isBefore(nuevo.fin);
    }
    return inicioExistente.isBefore(nuevo.fin) && nuevo.inicio.isBefore(fin);
  }

  /** Resta los {@code ocupados} de los intervalos {@code base}; devuelve los huecos libres. */
  public static List<Intervalo> restar(List<Intervalo> base, List<Intervalo> ocupados) {
    List<Intervalo> orden = new ArrayList<>(ocupados);
    orden.sort(Comparator.comparing(Intervalo::inicio));
    List<Intervalo> libres = new ArrayList<>();
    for (Intervalo b : base) {
      Instant cursor = b.inicio;
      for (Intervalo o : orden) {
        if (!o.solapa(b) || !o.fin.isAfter(cursor)) {
          continue;
        }
        if (o.inicio.isAfter(cursor)) {
          libres.add(new Intervalo(cursor, o.inicio));
        }
        cursor = o.fin.isAfter(cursor) ? o.fin : cursor;
      }
      if (cursor.isBefore(b.fin)) {
        libres.add(new Intervalo(cursor, b.fin));
      }
    }
    return libres;
  }

  /**
   * Divide cada hueco en slots consecutivos de {@code duracion}; descarta el resto que no entra.
   */
  public static List<Intervalo> trocear(List<Intervalo> libres, Duration duracion) {
    List<Intervalo> slots = new ArrayList<>();
    for (Intervalo l : libres) {
      Instant cursor = l.inicio;
      while (!cursor.plus(duracion).isAfter(l.fin)) {
        slots.add(new Intervalo(cursor, cursor.plus(duracion)));
        cursor = cursor.plus(duracion);
      }
    }
    return slots;
  }
}
