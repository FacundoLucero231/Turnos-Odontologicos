package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec agenda-data-integrity — constraints únicos e índices de la Fase 1a: idempotencia de creación
 * de turno (RN-13), token de autogestión único (RN-32), defensa anti-solapamiento (RN-01) e índices
 * de consulta.
 */
@SpringBootTest
@Transactional
class AgendaIntegrityIntegrationTest {

  /** Índices de consulta que la spec core-data-model exige tras la migración. */
  private static final List<String> INDICES_DE_CONSULTA =
      List.of(
          "(email)",
          // C-05 (V004): el índice sobre dni (texto cifrado) se reemplazó por el índice ciego
          "(dni_hash)",
          "(apellido)",
          "(paciente_id, fecha_hora_inicio)",
          "(estado, fecha_hora_inicio)",
          "(estado, programado_para)",
          "(recurso, recurso_id)",
          "btree (fecha)",
          "(usuario_id, fecha)");

  @Autowired private DataSource dataSource;

  private DatabaseTestSupport db;

  @BeforeEach
  void preparar() {
    db = new DatabaseTestSupport(dataSource);
  }

  @AfterEach
  void liberar() {
    db.close();
  }

  /** Escenario "Reintento con la misma clave": el email duplicado del usuario es rechazado. */
  @Test
  void usuarioConEmailDuplicadoEsRechazado() throws SQLException {
    long usuarioId = db.crearUsuario();
    String email = db.texto("SELECT email FROM usuario WHERE id = ?", usuarioId);

    SQLException excepcion =
        db.esperarViolacion(
            "segundo usuario con el mismo email",
            "23505",
            () ->
                db.ejecutar(
                    "INSERT INTO usuario (email, password_hash, rol) VALUES (?, 'x', 'ADMIN')",
                    email));

    assertThat(excepcion.getMessage()).contains("uq_usuario_email");
  }

  /**
   * Escenario "Reintento con la misma clave": la clave_externa duplicada del turno es rechazada.
   */
  @Test
  void claveExternaDuplicadaNoCreaSegundoTurno() throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();
    OffsetDateTime inicio = OffsetDateTime.now().plusDays(1).truncatedTo(ChronoUnit.MINUTES);
    String clave = "reintento-" + inicio.toEpochSecond();

    long primero = insertarTurno(pacienteId, profesionalId, prestacionId, inicio, clave, null);

    SQLException excepcion =
        db.esperarViolacion(
            "reintento con la misma clave_externa",
            "23505",
            () -> insertarTurno(pacienteId, profesionalId, prestacionId, inicio, clave, null));

    assertThat(excepcion.getMessage()).contains("uq_turno_clave_externa");
    assertThat(db.contar("SELECT count(*) FROM turno WHERE clave_externa = ?", clave))
        .as("el reintento no duplica el turno")
        .isEqualTo(1);
    assertThat(primero).isPositive();
  }

  /**
   * Escenario "Turno sin clave externa": la alta manual del admin se acepta (NULL no colisiona).
   */
  @Test
  void turnoSinClaveExternaSeInserta() throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();
    OffsetDateTime inicio = OffsetDateTime.now().plusDays(2).truncatedTo(ChronoUnit.MINUTES);

    long turnoId = insertarTurno(pacienteId, profesionalId, prestacionId, inicio, null, null);

    assertThat(turnoId).isPositive();
    assertThat(db.contar("SELECT count(*) FROM turno WHERE id = ?", turnoId)).isEqualTo(1);
    assertThat(db.texto("SELECT clave_externa FROM turno WHERE id = ?", turnoId)).isNull();
  }

  /** Escenario "Dos turnos no comparten token": el token_autogestion duplicado es rechazado. */
  @Test
  void tokenAutogestionDuplicadoEsRechazado() throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();
    OffsetDateTime inicio = OffsetDateTime.now().plusDays(3).truncatedTo(ChronoUnit.MINUTES);
    String token = "token-de-prueba-alta-entropia-123";

    insertarTurno(pacienteId, profesionalId, prestacionId, inicio, null, token);

    SQLException excepcion =
        db.esperarViolacion(
            "segundo turno con el mismo token_autogestion",
            "23505",
            () -> insertarTurno(pacienteId, profesionalId, prestacionId, inicio, null, token));

    assertThat(excepcion.getMessage()).contains("uq_turno_token_autogestion");
    assertThat(db.contar("SELECT count(*) FROM turno WHERE token_autogestion = ?", token))
        .isEqualTo(1);
  }

  /** Escenario "Mismo profesional, mismo inicio rechazado": índice único anti-solapamiento. */
  @Test
  void mismoProfesionalMismoInicioEsRechazado() throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();
    OffsetDateTime inicio = OffsetDateTime.now().plusDays(4).truncatedTo(ChronoUnit.MINUTES);

    insertarTurno(pacienteId, profesionalId, prestacionId, inicio, null, null);

    SQLException excepcion =
        db.esperarViolacion(
            "segundo turno del mismo profesional con la misma fecha_hora_inicio",
            "23505",
            () -> insertarTurno(pacienteId, profesionalId, prestacionId, inicio, null, null));

    assertThat(excepcion.getMessage()).contains("uq_turno_profesional_inicio");
    assertThat(
            db.contar(
                "SELECT count(*) FROM turno WHERE profesional_id = ? AND fecha_hora_inicio = ?",
                profesionalId,
                inicio))
        .isEqualTo(1);
  }

  /** Escenario "Índices disponibles tras la migración": cada índice de consulta existe. */
  @Test
  void indicesDeConsultaExisten() throws SQLException {
    for (String indice : INDICES_DE_CONSULTA) {
      long encontrados =
          db.contar(
              "SELECT count(*) FROM pg_indexes"
                  + " WHERE schemaname = 'public' AND indexdef LIKE ?",
              "%" + indice);
      assertThat(encontrados)
          .as("existe un índice público con la firma %s", indice)
          .isGreaterThanOrEqualTo(1);
    }
    // El índice único anti-solapamiento también está en pg_indexes (firma completa, en ese orden)
    assertThat(
            db.contar(
                "SELECT count(*) FROM pg_indexes"
                    + " WHERE schemaname = 'public' AND tablename = 'turno'"
                    + " AND indexdef LIKE '%(profesional_id, fecha_hora_inicio)%'"
                    + " AND indexdef LIKE 'CREATE UNIQUE INDEX%'"))
        .as("el índice anti-solapamiento es ÚNICO (RN-01)")
        .isEqualTo(1);
  }

  private long insertarTurno(
      long pacienteId,
      long profesionalId,
      long prestacionId,
      OffsetDateTime inicio,
      String claveExterna,
      String token)
      throws SQLException {
    return db.insertar(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " estado, origen, clave_externa, token_autogestion)"
            + " VALUES (?, ?, ?, ?, 'RESERVADO', 'ADMIN', ?, ?)",
        pacienteId,
        profesionalId,
        prestacionId,
        inicio,
        claveExterna,
        token);
  }
}
