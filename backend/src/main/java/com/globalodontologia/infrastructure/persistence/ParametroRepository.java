package com.globalodontologia.infrastructure.persistence;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Acceso JDBC a {@code parametro} (PK {@code (clave, version)} + flag {@code vigente}).
 *
 * <p>La unicidad de la versión vigente por clave la garantiza la transacción de {@link
 * #nuevaVersion(String, String)} (bloqueo de la fila vigente); no hay índice único parcial para no
 * agregar migración (design D5): con un solo admin escribiendo el riesgo de carrera es remoto.
 */
@Repository
public class ParametroRepository {

  private final JdbcTemplate jdbc;

  public ParametroRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Valor de la versión vigente de cada clave. */
  public Map<String, String> vigentes() {
    Map<String, String> mapa = new LinkedHashMap<>();
    jdbc.query(
        "SELECT clave, valor FROM parametro WHERE vigente ORDER BY clave",
        rs -> {
          mapa.put(rs.getString("clave"), rs.getString("valor"));
        });
    return mapa;
  }

  /** Valor vigente de una clave, o {@code null} si no tiene versión vigente. */
  public String valorVigente(String clave) {
    List<String> valores =
        jdbc.queryForList(
            "SELECT valor FROM parametro WHERE clave = ? AND vigente", String.class, clave);
    return valores.isEmpty() ? null : valores.get(0);
  }

  /**
   * Crea la versión siguiente como vigente y deja sin vigencia la anterior (histórico preservado).
   *
   * @return número de la versión creada
   */
  public int nuevaVersion(String clave, String valor) {
    // Serializa escritores concurrentes de la misma clave hasta el fin de la transacción.
    jdbc.queryForList(
        "SELECT version FROM parametro WHERE clave = ? AND vigente FOR UPDATE",
        Integer.class,
        clave);
    Integer maxima =
        jdbc.queryForObject(
            "SELECT COALESCE(max(version), 0) FROM parametro WHERE clave = ?",
            Integer.class,
            clave);
    int version = (maxima == null ? 0 : maxima) + 1;
    jdbc.update(
        "UPDATE parametro SET vigente = false, actualizado_en = now() WHERE clave = ? AND vigente",
        clave);
    jdbc.update(
        "INSERT INTO parametro (clave, version, valor, vigente) VALUES (?, ?, ?, true)",
        clave,
        version,
        valor);
    return version;
  }
}
