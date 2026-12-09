package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec agenda-data-integrity — Máquina de estados del turno en la BD (RN-08) y origen de reserva
 * restringido: los enums nativos {@code estado_turno} y {@code origen_turno} rechazan cualquier
 * valor fuera del dominio.
 */
@SpringBootTest
@Transactional
class TurnoStateConstraintIntegrationTest {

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

  /** Escenario "Estado inválido rechazado": 'REPROGRAMADO' no pertenece al enum (RN-08). */
  @Test
  void estadoReprogramadoEsRechazado() throws SQLException {
    SQLException excepcion =
        db.esperarViolacion(
            "turno con estado = 'REPROGRAMADO'",
            "22P02",
            () -> insertarTurno("REPROGRAMADO", "ADMIN"));

    assertThat(excepcion.getMessage()).contains("estado_turno");
  }

  /** Triangulación: otro estado fuera del dominio también es rechazado. */
  @Test
  void estadoFueraDeDominioEsRechazado() throws SQLException {
    long antes = db.contar("SELECT count(*) FROM turno");
    SQLException excepcion =
        db.esperarViolacion(
            "turno con estado = 'PAGADO'", "22P02", () -> insertarTurno("PAGADO", "ADMIN"));

    assertThat(excepcion.getMessage()).contains("estado_turno");
    assertThat(db.contar("SELECT count(*) FROM turno")).isEqualTo(antes);
  }

  /** Escenario "Origen inválido rechazado": fuera de ADMIN|PUBLICO|LISTA_ESPERA. */
  @Test
  void origenFueraDeLosTresValoresEsRechazado() throws SQLException {
    SQLException excepcion =
        db.esperarViolacion(
            "turno con origen = 'WEB'", "22P02", () -> insertarTurno("RESERVADO", "WEB"));

    assertThat(excepcion.getMessage()).contains("origen_turno");
  }

  /** Escenario "Estado válido aceptado": 'RESERVADO' entra sin problemas. */
  @Test
  void estadoReservadoEsAceptado() throws SQLException {
    long turnoId = insertarTurno("RESERVADO", "ADMIN");

    assertThat(turnoId).isPositive();
    assertThat(db.texto("SELECT estado FROM turno WHERE id = ?", turnoId)).isEqualTo("RESERVADO");
  }

  /** Triangulación: el resto de estados y orígenes admitidos también entran. */
  @Test
  void estadosYOrigenesValidosSonAceptados() throws SQLException {
    long antes = db.contar("SELECT count(*) FROM turno");
    long confirmado = insertarTurno("CONFIRMADO", "PUBLICO");
    long ausente = insertarTurno("AUSENTE", "LISTA_ESPERA");

    assertThat(db.texto("SELECT estado FROM turno WHERE id = ?", confirmado))
        .isEqualTo("CONFIRMADO");
    assertThat(db.texto("SELECT origen FROM turno WHERE id = ?", ausente))
        .isEqualTo("LISTA_ESPERA");
    assertThat(db.contar("SELECT count(*) FROM turno")).isEqualTo(antes + 2);
  }

  private long insertarTurno(String estado, String origen) throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();
    return db.insertar(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " estado, origen)"
            + " VALUES (?, ?, ?, ?, ?::estado_turno, ?::origen_turno)",
        pacienteId,
        profesionalId,
        prestacionId,
        OffsetDateTime.now().plusDays(6).truncatedTo(ChronoUnit.MINUTES),
        estado,
        origen);
  }
}
