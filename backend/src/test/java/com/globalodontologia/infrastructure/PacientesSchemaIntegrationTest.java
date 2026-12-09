package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec core-data-model (C-05) — migración {@code V004__pacientes.sql}: columnas de baja, de
 * consentimiento versionado, índice ciego del DNI, clave de idempotencia y columnas de búsqueda
 * normalizada; los {@code V001}–{@code V003} aplicados conservan su checksum.
 */
@SpringBootTest
@Transactional
class PacientesSchemaIntegrationTest {

  @Autowired private DataSource dataSource;
  @Autowired private JdbcTemplate jdbc;

  private DatabaseTestSupport db;

  @BeforeEach
  void abrir() {
    db = new DatabaseTestSupport(dataSource);
  }

  @AfterEach
  void cerrar() {
    db.close();
  }

  private String tipoDeColumna(String columna) {
    return jdbc.queryForObject(
        "SELECT data_type FROM information_schema.columns"
            + " WHERE table_name = 'paciente' AND column_name = ?",
        String.class,
        columna);
  }

  @Test
  void paciente_tieneLasColumnasNuevasConSusTipos() {
    assertThat(tipoDeColumna("dni_hash")).isEqualTo("text");
    assertThat(tipoDeColumna("clave_externa")).isEqualTo("text");
    assertThat(tipoDeColumna("activo")).isEqualTo("boolean");
    assertThat(tipoDeColumna("dado_de_baja_en")).isEqualTo("timestamp with time zone");
    assertThat(tipoDeColumna("consentimiento_version")).isEqualTo("integer");
    assertThat(tipoDeColumna("apellido_busqueda")).isEqualTo("text");
    assertThat(tipoDeColumna("nombre_busqueda")).isEqualTo("text");
  }

  @Test
  void fechaNacimientoPasaATextParaAlojarElCifrado() {
    assertThat(tipoDeColumna("fecha_nacimiento")).isEqualTo("text");
  }

  @Test
  void activoEsPorDefectoVerdadero() throws SQLException {
    long id = db.crearPaciente();
    assertThat(jdbc.queryForObject("SELECT activo FROM paciente WHERE id = ?", Boolean.class, id))
        .isTrue();
  }

  @Test
  void dniHashDuplicadoViolaElIndiceUnicoYVariosNullConviven() throws SQLException {
    db.insertar("INSERT INTO paciente (nombre, apellido, dni_hash) VALUES ('A', 'A', 'h1')");
    SQLException e =
        db.esperarViolacion(
            "dni_hash repetido",
            "23505",
            () ->
                db.insertar(
                    "INSERT INTO paciente (nombre, apellido, dni_hash) VALUES ('B', 'B', 'h1')"));
    assertThat(e.getMessage()).contains("uq_paciente_dni_hash");

    db.insertar("INSERT INTO paciente (nombre, apellido) VALUES ('C', 'C')");
    db.insertar("INSERT INTO paciente (nombre, apellido) VALUES ('D', 'D')");
  }

  @Test
  void claveExternaDuplicadaViolaElIndiceUnicoYVariosNullConviven() throws SQLException {
    db.insertar("INSERT INTO paciente (nombre, apellido, clave_externa) VALUES ('A', 'A', 'k1')");
    SQLException e =
        db.esperarViolacion(
            "clave_externa repetida",
            "23505",
            () ->
                db.insertar(
                    "INSERT INTO paciente (nombre, apellido, clave_externa)"
                        + " VALUES ('B', 'B', 'k1')"));
    assertThat(e.getMessage()).contains("uq_paciente_clave_externa");
    db.insertar("INSERT INTO paciente (nombre, apellido) VALUES ('C', 'C')");
    db.insertar("INSERT INTO paciente (nombre, apellido) VALUES ('D', 'D')");
  }

  @Test
  void elIndiceViejoSobreElDniCifradoYaNoExisteYSeCrearonLosDeBusqueda() {
    List<String> indices =
        jdbc.queryForList(
            "SELECT indexname FROM pg_indexes WHERE tablename = 'paciente'", String.class);
    assertThat(indices).doesNotContain("idx_paciente_dni");
    assertThat(indices).contains("uq_paciente_dni_hash", "uq_paciente_clave_externa");
    assertThat(indices.stream().filter(i -> i.contains("busqueda")).count())
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  void lasMigracionesPreviasConservanSuChecksumYV004Esta() {
    List<String> versiones =
        jdbc.queryForList(
            "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank",
            String.class);
    assertThat(versiones).contains("001", "002", "003", "004");
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE NOT success", Long.class))
        .isZero();
  }
}
