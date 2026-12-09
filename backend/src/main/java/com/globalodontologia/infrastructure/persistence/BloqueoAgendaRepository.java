package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.BloqueoAgenda;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Acceso a datos de los bloqueos de agenda (C-10 tasks 4.3/4.4). */
@Repository
public class BloqueoAgendaRepository {

  private static final RowMapper<BloqueoAgenda> MAPPER =
      (rs, n) ->
          new BloqueoAgenda(
              rs.getLong("id"),
              rs.getLong("profesional_id"),
              rs.getObject("fecha", LocalDate.class),
              rs.getObject("hora_inicio", LocalTime.class),
              rs.getObject("hora_fin", LocalTime.class),
              rs.getString("motivo"));

  private final JdbcTemplate jdbc;

  public BloqueoAgendaRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public BloqueoAgenda insertar(
      long profesionalId,
      LocalDate fecha,
      LocalTime desde,
      LocalTime hasta,
      String motivo,
      Long creadoPor) {
    return jdbc.queryForObject(
        "INSERT INTO bloqueo_agenda (profesional_id, fecha, hora_inicio, hora_fin, motivo,"
            + " creado_por) VALUES (?, ?, ?, ?, ?, ?)"
            + " RETURNING id, profesional_id, fecha, hora_inicio, hora_fin, motivo",
        MAPPER,
        profesionalId,
        fecha,
        desde,
        hasta,
        motivo,
        creadoPor);
  }

  /** Bloqueos filtrados por fecha y/o profesional (ambos opcionales), ordenados por franja. */
  public List<BloqueoAgenda> listar(LocalDate fecha, Long profesionalId) {
    StringBuilder sql =
        new StringBuilder(
            "SELECT id, profesional_id, fecha, hora_inicio, hora_fin, motivo FROM bloqueo_agenda"
                + " WHERE TRUE");
    List<Object> args = new ArrayList<>();
    if (fecha != null) {
      sql.append(" AND fecha = ?");
      args.add(fecha);
    }
    if (profesionalId != null) {
      sql.append(" AND profesional_id = ?");
      args.add(profesionalId);
    }
    sql.append(" ORDER BY fecha, hora_inicio, id");
    return jdbc.query(sql.toString(), MAPPER, args.toArray());
  }
}
