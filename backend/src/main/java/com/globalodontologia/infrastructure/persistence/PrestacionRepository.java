package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.Prestacion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Acceso JDBC a {@code prestacion} (DD-01: sin ORM). */
@Repository
public class PrestacionRepository {

  private static final String SELECT =
      "SELECT id, nombre, duracion_min, precio, requiere_presupuesto, activa FROM prestacion ";

  private static final RowMapper<Prestacion> MAPEADOR =
      (rs, n) ->
          new Prestacion(
              rs.getLong("id"),
              rs.getString("nombre"),
              rs.getInt("duracion_min"),
              rs.getBigDecimal("precio"),
              rs.getBoolean("requiere_presupuesto"),
              rs.getBoolean("activa"));

  private final JdbcTemplate jdbc;

  public PrestacionRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Catálogo ordenado por nombre; {@code activa} {@code null} = sin filtro. */
  public List<Prestacion> listar(Boolean activa) {
    if (activa == null) {
      return jdbc.query(SELECT + "ORDER BY nombre", MAPEADOR);
    }
    return jdbc.query(SELECT + "WHERE activa = ? ORDER BY nombre", MAPEADOR, activa);
  }

  public Optional<Prestacion> buscar(long id) {
    return jdbc.query(SELECT + "WHERE id = ?", MAPEADOR, id).stream().findFirst();
  }

  /** Existe otra prestación con ese nombre ({@code excluirId} = la propia en ediciones). */
  public boolean existeNombre(String nombre, Long excluirId) {
    Long cantidad =
        jdbc.queryForObject(
            "SELECT count(*) FROM prestacion WHERE nombre = ? AND id <> ?",
            Long.class,
            nombre,
            excluirId == null ? -1L : excluirId);
    return cantidad != null && cantidad > 0;
  }

  public long insertar(
      String nombre,
      int duracionMin,
      BigDecimal precio,
      boolean requierePresupuesto,
      boolean activa) {
    return jdbc.queryForObject(
        "INSERT INTO prestacion (nombre, duracion_min, precio, requiere_presupuesto, activa)"
            + " VALUES (?, ?, ?, ?, ?) RETURNING id",
        Long.class,
        nombre,
        duracionMin,
        precio,
        requierePresupuesto,
        activa);
  }

  public void actualizar(
      long id,
      String nombre,
      int duracionMin,
      BigDecimal precio,
      boolean requierePresupuesto,
      boolean activa) {
    jdbc.update(
        "UPDATE prestacion SET nombre = ?, duracion_min = ?, precio = ?, requiere_presupuesto = ?,"
            + " activa = ? WHERE id = ?",
        nombre,
        duracionMin,
        precio,
        requierePresupuesto,
        activa,
        id);
  }
}
