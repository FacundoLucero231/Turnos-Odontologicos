package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.PrestacionAgenda;
import com.globalodontologia.domain.ProfesionalAgenda;
import com.globalodontologia.domain.TurnoRegistrado;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.stereotype.Repository;

/** Acceso a datos de la agenda (C-10): turnos, horarios, bloqueos y catálogos de lectura. */
@Repository
public class TurnoRepository {

  /** Prestación con su estado, para validar al crear. */
  public record PrestacionInfo(long id, int duracionMin, boolean activa) {}

  /** Franja horaria local {@code [desde, hasta)} de un horario o bloqueo. */
  public record Franja(LocalTime desde, LocalTime hasta) {}

  /** Turno activo reducido a su rango, para restar de la disponibilidad. */
  public record Ocupacion(Instant inicio, Instant fin) {}

  private static final String SELECT_TURNO =
      "SELECT t.id, t.paciente_id, p.nombre AS paciente_nombre, p.apellido AS paciente_apellido,"
          + " t.profesional_id, t.prestacion_id, pr.nombre AS prestacion_nombre, pr.duracion_min,"
          + " t.fecha_hora_inicio, t.fecha_hora_fin, t.estado::text AS estado,"
          + " t.origen::text AS origen, t.sobreturno, t.clave_externa, t.notas, t.turno_original_id"
          + " FROM turno t JOIN paciente p ON p.id = t.paciente_id"
          + " JOIN prestacion pr ON pr.id = t.prestacion_id";

  private static final RowMapper<TurnoRegistrado> MAPPER =
      (rs, n) ->
          new TurnoRegistrado(
              rs.getLong("id"),
              rs.getLong("paciente_id"),
              rs.getString("paciente_nombre"),
              rs.getString("paciente_apellido"),
              rs.getLong("profesional_id"),
              rs.getLong("prestacion_id"),
              rs.getString("prestacion_nombre"),
              rs.getInt("duracion_min"),
              rs.getObject("fecha_hora_inicio", OffsetDateTime.class),
              rs.getObject("fecha_hora_fin", OffsetDateTime.class),
              rs.getString("estado"),
              rs.getString("origen"),
              rs.getBoolean("sobreturno"),
              rs.getString("clave_externa"),
              rs.getString("notas"),
              (Long) rs.getObject("turno_original_id"));

  private final JdbcTemplate jdbc;

  public TurnoRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * Serializa la creación por profesional (design D3.1): toma el lock de su fila hasta el fin de la
   * transacción. Devuelve {@code activo}, o vacío si no existe.
   */
  public Optional<Boolean> bloquearProfesional(long id) {
    return jdbc
        .query(
            "SELECT activo FROM profesional WHERE id = ? FOR UPDATE",
            (rs, n) -> rs.getBoolean(1),
            id)
        .stream()
        .findFirst();
  }

  public boolean profesionalActivo(long id) {
    return jdbc
        .query("SELECT activo FROM profesional WHERE id = ?", (rs, n) -> rs.getBoolean(1), id)
        .stream()
        .findFirst()
        .orElse(false);
  }

  /** {@code activo} del paciente, o vacío si no existe. */
  public Optional<Boolean> pacienteActivo(long id) {
    return jdbc
        .query("SELECT activo FROM paciente WHERE id = ?", (rs, n) -> rs.getBoolean(1), id)
        .stream()
        .findFirst();
  }

  public Optional<PrestacionInfo> prestacion(long id) {
    return jdbc
        .query(
            "SELECT id, duracion_min, activa FROM prestacion WHERE id = ?",
            (rs, n) -> new PrestacionInfo(rs.getLong(1), rs.getInt(2), rs.getBoolean(3)),
            id)
        .stream()
        .findFirst();
  }

  public Optional<TurnoRegistrado> porId(long id) {
    return jdbc.query(SELECT_TURNO + " WHERE t.id = ?", MAPPER, id).stream().findFirst();
  }

  /** Lee el turno tomando el lock de su fila (transiciones y reprogramación). */
  public Optional<TurnoRegistrado> porIdBloqueando(long id) {
    return jdbc.query(SELECT_TURNO + " WHERE t.id = ? FOR UPDATE OF t", MAPPER, id).stream()
        .findFirst();
  }

  /** Cambia el estado del turno (la auditoría la hace el servicio). */
  public void actualizarEstado(long id, String estado) {
    jdbc.update(
        "UPDATE turno SET estado = ?::estado_turno, actualizado_en = now() WHERE id = ?",
        estado,
        id);
  }

  public Optional<TurnoRegistrado> porClaveExterna(String clave) {
    return jdbc.query(SELECT_TURNO + " WHERE t.clave_externa = ?", MAPPER, clave).stream()
        .findFirst();
  }

  /** Turno activo con exactamente ese inicio (conflicto detectado por el índice único). */
  public Optional<TurnoRegistrado> activoConInicio(long profesionalId, OffsetDateTime inicio) {
    return jdbc
        .query(
            SELECT_TURNO
                + " WHERE t.profesional_id = ? AND t.fecha_hora_inicio = ?"
                + " AND t.estado IN ('RESERVADO', 'CONFIRMADO')",
            MAPPER,
            profesionalId,
            instante(inicio))
        .stream()
        .findFirst();
  }

  /**
   * Primer turno activo del profesional cuyo rango pisa {@code [inicio, fin)} (design D3.2). Un
   * {@code fecha_hora_fin} NULL se trata de forma conservadora (ocupa desde su inicio).
   */
  public Optional<TurnoRegistrado> activoSolapado(
      long profesionalId, OffsetDateTime inicio, OffsetDateTime fin) {
    return activoSolapadoExcepto(profesionalId, inicio, fin, -1L);
  }

  /** Igual que {@link #activoSolapado} ignorando el turno {@code excluirId} (recuperaciones). */
  public Optional<TurnoRegistrado> activoSolapadoExcepto(
      long profesionalId, OffsetDateTime inicio, OffsetDateTime fin, long excluirId) {
    return jdbc
        .query(
            SELECT_TURNO
                + " WHERE t.profesional_id = ? AND t.estado IN ('RESERVADO', 'CONFIRMADO')"
                + " AND t.fecha_hora_inicio < ?"
                + " AND (t.fecha_hora_fin IS NULL OR t.fecha_hora_fin > ?) AND t.id <> ?"
                + " ORDER BY t.fecha_hora_inicio LIMIT 1",
            MAPPER,
            profesionalId,
            instante(fin),
            instante(inicio),
            excluirId)
        .stream()
        .findFirst();
  }

  public long insertar(
      long pacienteId,
      long profesionalId,
      long prestacionId,
      OffsetDateTime inicio,
      OffsetDateTime fin,
      String claveExterna,
      String notas,
      Long creadoPor,
      boolean sobreturno,
      Long turnoOriginalId) {
    return jdbc.queryForObject(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " fecha_hora_fin, estado, origen, clave_externa, notas, creado_por, sobreturno,"
            + " turno_original_id)"
            + " VALUES (?, ?, ?, ?, ?, 'RESERVADO'::estado_turno, 'ADMIN'::origen_turno, ?, ?, ?,"
            + " ?, ?) RETURNING id",
        Long.class,
        pacienteId,
        profesionalId,
        prestacionId,
        instante(inicio),
        instante(fin),
        claveExterna,
        notas,
        creadoPor,
        sobreturno,
        turnoOriginalId);
  }

  /** Horarios del profesional vigentes en {@code fecha} para el día de semana (0 = domingo). */
  public List<Franja> horarios(long profesionalId, int diaSemana, LocalDate fecha) {
    return jdbc.query(
        "SELECT hora_inicio, hora_fin FROM horario_profesional WHERE profesional_id = ?"
            + " AND dia_semana = ? AND (vigente_desde IS NULL OR vigente_desde <= ?)"
            + " AND (vigente_hasta IS NULL OR vigente_hasta >= ?) ORDER BY hora_inicio",
        (rs, n) -> new Franja(rs.getObject(1, LocalTime.class), rs.getObject(2, LocalTime.class)),
        profesionalId,
        diaSemana,
        java.sql.Date.valueOf(fecha),
        java.sql.Date.valueOf(fecha));
  }

  public List<Franja> bloqueos(long profesionalId, LocalDate fecha) {
    return jdbc.query(
        "SELECT hora_inicio, hora_fin FROM bloqueo_agenda WHERE profesional_id = ? AND fecha = ?"
            + " ORDER BY hora_inicio",
        (rs, n) -> new Franja(rs.getObject(1, LocalTime.class), rs.getObject(2, LocalTime.class)),
        profesionalId,
        java.sql.Date.valueOf(fecha));
  }

  /** Turnos activos que tocan {@code [desde, hasta)}; el fin NULL se completa con la duración. */
  public List<Ocupacion> ocupaciones(long profesionalId, Instant desde, Instant hasta) {
    return jdbc.query(
        "SELECT t.fecha_hora_inicio,"
            + " COALESCE(t.fecha_hora_fin, t.fecha_hora_inicio + pr.duracion_min * interval '1 minute')"
            + " FROM turno t JOIN prestacion pr ON pr.id = t.prestacion_id"
            + " WHERE t.profesional_id = ? AND t.estado IN ('RESERVADO', 'CONFIRMADO')"
            + " AND t.fecha_hora_inicio < ?"
            + " AND COALESCE(t.fecha_hora_fin, t.fecha_hora_inicio + pr.duracion_min * interval '1 minute') > ?",
        (rs, n) ->
            new Ocupacion(
                rs.getObject(1, OffsetDateTime.class).toInstant(),
                rs.getObject(2, OffsetDateTime.class).toInstant()),
        profesionalId,
        new SqlParameterValue(
            Types.TIMESTAMP_WITH_TIMEZONE, hasta.atOffset(java.time.ZoneOffset.UTC)),
        new SqlParameterValue(
            Types.TIMESTAMP_WITH_TIMEZONE, desde.atOffset(java.time.ZoneOffset.UTC)));
  }

  /** Turnos con inicio en {@code [desde, hasta)}, opcionalmente de un solo profesional. */
  public List<TurnoRegistrado> listar(Long profesionalId, Instant desde, Instant hasta) {
    List<Object> args = new ArrayList<>();
    StringBuilder sql = new StringBuilder(SELECT_TURNO).append(" WHERE t.fecha_hora_inicio >= ?");
    args.add(
        new SqlParameterValue(
            Types.TIMESTAMP_WITH_TIMEZONE, desde.atOffset(java.time.ZoneOffset.UTC)));
    sql.append(" AND t.fecha_hora_inicio < ?");
    args.add(
        new SqlParameterValue(
            Types.TIMESTAMP_WITH_TIMEZONE, hasta.atOffset(java.time.ZoneOffset.UTC)));
    if (profesionalId != null) {
      sql.append(" AND t.profesional_id = ?");
      args.add(profesionalId);
    }
    sql.append(" ORDER BY t.fecha_hora_inicio, t.id");
    return jdbc.query(sql.toString(), MAPPER, args.toArray());
  }

  public List<ProfesionalAgenda> profesionalesActivos() {
    return jdbc.query(
        "SELECT p.id, COALESCE(u.nombre, u.email) AS nombre, p.especialidad, p.matricula"
            + " FROM profesional p JOIN usuario u ON u.id = p.usuario_id"
            + " WHERE p.activo ORDER BY nombre, p.id",
        (rs, n) ->
            new ProfesionalAgenda(
                rs.getLong("id"),
                rs.getString("nombre"),
                rs.getString("especialidad"),
                rs.getString("matricula")));
  }

  public List<PrestacionAgenda> prestacionesActivas() {
    return jdbc.query(
        "SELECT id, nombre, duracion_min, precio, requiere_presupuesto FROM prestacion"
            + " WHERE activa ORDER BY nombre, id",
        (rs, n) ->
            new PrestacionAgenda(
                rs.getLong("id"),
                rs.getString("nombre"),
                rs.getInt("duracion_min"),
                rs.getBigDecimal("precio"),
                rs.getBoolean("requiere_presupuesto")));
  }

  private static SqlParameterValue instante(OffsetDateTime valor) {
    return new SqlParameterValue(Types.TIMESTAMP_WITH_TIMEZONE, valor);
  }
}
