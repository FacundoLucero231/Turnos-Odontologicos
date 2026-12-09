package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * C-10 tasks 1.1 y 1.3 — garantías de esquema de V005 (spec core-data-model «Columnas de sobreturno
 * y trazabilidad»; design D5): columnas, índice único parcial y FK autocíclica.
 */
@SpringBootTest
@Transactional
class AgendaTurnosSchemaIntegrationTest {

  @Autowired private DataSource dataSource;
  @Autowired private JdbcTemplate jdbc;

  private DatabaseTestSupport db;

  @BeforeEach
  void preparar() {
    db = new DatabaseTestSupport(dataSource);
  }

  @AfterEach
  void liberar() {
    db.close();
  }

  @Test
  void sobreturnoEsBooleanoNoNuloConDefaultFalse() {
    Map<String, Object> col =
        jdbc.queryForMap(
            "SELECT data_type, is_nullable, column_default FROM information_schema.columns"
                + " WHERE table_name = 'turno' AND column_name = 'sobreturno'");
    assertThat(col.get("data_type")).isEqualTo("boolean");
    assertThat(col.get("is_nullable")).isEqualTo("NO");
    assertThat(String.valueOf(col.get("column_default"))).isEqualTo("false");
  }

  @Test
  void turnoOriginalIdEsBigintNullable() {
    Map<String, Object> col =
        jdbc.queryForMap(
            "SELECT data_type, is_nullable FROM information_schema.columns"
                + " WHERE table_name = 'turno' AND column_name = 'turno_original_id'");
    assertThat(col.get("data_type")).isEqualTo("bigint");
    assertThat(col.get("is_nullable")).isEqualTo("YES");
  }

  @Test
  void indiceUnicoParcialSoloCubreTurnosActivos() {
    String def =
        jdbc.queryForObject(
            "SELECT indexdef FROM pg_indexes WHERE indexname = 'uq_turno_profesional_inicio_activo'",
            String.class);
    assertThat(def)
        .contains("CREATE UNIQUE INDEX")
        .contains("(profesional_id, fecha_hora_inicio)")
        .contains("RESERVADO")
        .contains("CONFIRMADO")
        .doesNotContain("CANCELADO");
  }

  @Test
  void elConstraintUnicoTotalDeV001FueReemplazado() {
    Integer total =
        jdbc.queryForObject(
            "SELECT count(*) FROM pg_constraint WHERE conname = 'uq_turno_profesional_inicio'",
            Integer.class);
    assertThat(total).isZero();
  }

  @Test
  void existeElIndiceDeTrazabilidadDeReprogramacion() {
    Integer total =
        jdbc.queryForObject(
            "SELECT count(*) FROM pg_indexes WHERE indexname = 'idx_turno_original'",
            Integer.class);
    assertThat(total).isEqualTo(1);
  }

  @Test
  void altaNormalTomaLosDefaults() throws SQLException {
    long id = insertar(null, "RESERVADO", 0);
    assertThat(jdbc.queryForObject("SELECT sobreturno FROM turno WHERE id = ?", Boolean.class, id))
        .isFalse();
    assertThat(
            jdbc.queryForObject("SELECT turno_original_id FROM turno WHERE id = ?", Long.class, id))
        .isNull();
  }

  @Test
  void reprogramacionConFkResueltaSeAcepta() throws SQLException {
    long original = insertar(null, "CANCELADO", 0);
    long nuevo = insertar(original, "RESERVADO", 1);
    assertThat(
            jdbc.queryForObject(
                "SELECT turno_original_id FROM turno WHERE id = ?", Long.class, nuevo))
        .isEqualTo(original);
  }

  @Test
  void turnoOriginalInexistenteSeRechazaConFkViolation() throws SQLException {
    SQLException e =
        db.esperarViolacion(
            "turno_original_id inexistente", "23503", () -> insertar(-77L, "RESERVADO", 2));
    assertThat(e.getMessage()).contains("turno_turno_original_id_fkey");
  }

  @Test
  void dosActivosConElMismoInicioSeRechazanPeroTrasCancelarSePuedeReagendar() throws SQLException {
    long usuario = db.crearUsuario();
    long prof = db.crearProfesional(usuario);
    long pac = db.crearPaciente();
    long pres = db.crearPrestacion();
    OffsetDateTime inicio = OffsetDateTime.now().plusDays(9).truncatedTo(ChronoUnit.MINUTES);
    long primero = turno(pac, prof, pres, inicio, "RESERVADO");
    SQLException e =
        db.esperarViolacion(
            "segundo activo con mismo inicio",
            "23505",
            () -> turno(pac, prof, pres, inicio, "CONFIRMADO"));
    assertThat(e.getMessage()).contains("uq_turno_profesional_inicio_activo");
    db.ejecutar("UPDATE turno SET estado = 'CANCELADO'::estado_turno WHERE id = ?", primero);
    assertThat(turno(pac, prof, pres, inicio, "RESERVADO")).isPositive();
  }

  private long turno(long pac, long prof, long pres, OffsetDateTime inicio, String estado)
      throws SQLException {
    return db.insertar(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " estado, origen) VALUES (?, ?, ?, ?, ?::estado_turno, 'ADMIN'::origen_turno)",
        pac,
        prof,
        pres,
        inicio,
        estado);
  }

  private long insertar(Long originalId, String estado, int offsetDias) throws SQLException {
    long pac = db.crearPaciente();
    long prof = db.crearProfesional(db.crearUsuario());
    long pres = db.crearPrestacion();
    return db.insertar(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " estado, origen, turno_original_id)"
            + " VALUES (?, ?, ?, ?, ?::estado_turno, 'ADMIN'::origen_turno, ?)",
        pac,
        prof,
        pres,
        OffsetDateTime.now().plusDays(20L + offsetDias).truncatedTo(ChronoUnit.MINUTES),
        estado,
        originalId);
  }
}
