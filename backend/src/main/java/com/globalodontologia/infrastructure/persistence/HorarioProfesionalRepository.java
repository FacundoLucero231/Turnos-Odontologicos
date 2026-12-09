package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.HorarioProfesional;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Acceso JDBC a {@code horario_profesional}. El anti-solapamiento lo decide el servicio dentro de
 * una transacción que serializa por profesional con {@link #bloquearProfesional(long)} (design D4).
 */
@Repository
public class HorarioProfesionalRepository {

  private static final String SELECT =
      "SELECT id, profesional_id, dia_semana, hora_inicio, hora_fin, vigente_desde, vigente_hasta"
          + " FROM horario_profesional ";

  private static final RowMapper<HorarioProfesional> MAPEADOR =
      (rs, n) ->
          new HorarioProfesional(
              rs.getLong("id"),
              rs.getLong("profesional_id"),
              rs.getInt("dia_semana"),
              rs.getObject("hora_inicio", LocalTime.class),
              rs.getObject("hora_fin", LocalTime.class),
              rs.getObject("vigente_desde", LocalDate.class),
              rs.getObject("vigente_hasta", LocalDate.class));

  private final JdbcTemplate jdbc;

  public HorarioProfesionalRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Horarios ordenados; {@code profesionalId} {@code null} = de todos. */
  public List<HorarioProfesional> listar(Long profesionalId) {
    String orden = "ORDER BY profesional_id, dia_semana, hora_inicio, id";
    if (profesionalId == null) {
      return jdbc.query(SELECT + orden, MAPEADOR);
    }
    return jdbc.query(SELECT + "WHERE profesional_id = ? " + orden, MAPEADOR, profesionalId);
  }

  public Optional<HorarioProfesional> buscar(long id) {
    return jdbc.query(SELECT + "WHERE id = ?", MAPEADOR, id).stream().findFirst();
  }

  /** Horarios del profesional en ese día de la semana (candidatos a solapamiento). */
  public List<HorarioProfesional> delDia(long profesionalId, int diaSemana) {
    return jdbc.query(
        SELECT + "WHERE profesional_id = ? AND dia_semana = ? ORDER BY id",
        MAPEADOR,
        profesionalId,
        diaSemana);
  }

  /**
   * {@code SELECT … FOR UPDATE} sobre el profesional: serializa las altas/ediciones concurrentes
   * del mismo profesional hasta el fin de la transacción. {@code false} si no existe.
   */
  public boolean bloquearProfesional(long profesionalId) {
    return !jdbc.queryForList(
            "SELECT id FROM profesional WHERE id = ? FOR UPDATE", Long.class, profesionalId)
        .isEmpty();
  }

  public long insertar(
      long profesionalId,
      int diaSemana,
      LocalTime inicio,
      LocalTime fin,
      LocalDate desde,
      LocalDate hasta) {
    return jdbc.queryForObject(
        "INSERT INTO horario_profesional (profesional_id, dia_semana, hora_inicio, hora_fin,"
            + " vigente_desde, vigente_hasta) VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
        Long.class,
        profesionalId,
        diaSemana,
        Time.valueOf(inicio),
        Time.valueOf(fin),
        desde == null ? null : Date.valueOf(desde),
        hasta == null ? null : Date.valueOf(hasta));
  }

  public void actualizar(
      long id,
      long profesionalId,
      int diaSemana,
      LocalTime inicio,
      LocalTime fin,
      LocalDate desde,
      LocalDate hasta) {
    jdbc.update(
        "UPDATE horario_profesional SET profesional_id = ?, dia_semana = ?, hora_inicio = ?,"
            + " hora_fin = ?, vigente_desde = ?, vigente_hasta = ? WHERE id = ?",
        profesionalId,
        diaSemana,
        Time.valueOf(inicio),
        Time.valueOf(fin),
        desde == null ? null : Date.valueOf(desde),
        hasta == null ? null : Date.valueOf(hasta),
        id);
  }
}
