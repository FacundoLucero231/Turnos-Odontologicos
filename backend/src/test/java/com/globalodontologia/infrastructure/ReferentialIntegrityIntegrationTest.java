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
 * Spec core-data-model — Integridad referencial según el ERD de {@code 04_modelo_de_datos.md}: toda
 * FK del ERD rechaza referencias inexistentes y la relación 1:1 paciente → ficha_clinica admite una
 * sola ficha por paciente.
 */
@SpringBootTest
@Transactional
class ReferentialIntegrityIntegrationTest {

  private static final long ID_INEXISTENTE = 987_654_321L;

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

  /** Escenario "Turno referencial inválido rechazado": paciente_id inexistente. */
  @Test
  void turnoConPacienteInexistenteEsRechazado() throws SQLException {
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();

    SQLException excepcion =
        db.esperarViolacion(
            "turno con paciente_id inexistente",
            "23503",
            () -> insertarTurno(ID_INEXISTENTE, profesionalId, prestacionId, null));

    assertThat(excepcion.getMessage()).contains("fk");
  }

  /** Escenario "Turno referencial inválido rechazado": profesional_id inexistente. */
  @Test
  void turnoConProfesionalInexistenteEsRechazado() throws SQLException {
    long pacienteId = db.crearPaciente();
    long prestacionId = db.crearPrestacion();

    SQLException excepcion =
        db.esperarViolacion(
            "turno con profesional_id inexistente",
            "23503",
            () -> insertarTurno(pacienteId, ID_INEXISTENTE, prestacionId, null));

    assertThat(excepcion.getMessage()).contains("fk");
  }

  /** Escenario "Turno referencial inválido rechazado": prestacion_id inexistente. */
  @Test
  void turnoConPrestacionInexistenteEsRechazado() throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());

    SQLException excepcion =
        db.esperarViolacion(
            "turno con prestacion_id inexistente",
            "23503",
            () -> insertarTurno(pacienteId, profesionalId, ID_INEXISTENTE, null));

    assertThat(excepcion.getMessage()).contains("fk");
  }

  /** Triangulación: las demás FKs del ERD también rechazan referencias inexistentes. */
  @Test
  void referenciasInexistentesEnElRestoDelErdSonRechazadas() throws SQLException {
    long usuarioId = db.crearUsuario();
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(usuarioId);
    OffsetDateTime ahora = OffsetDateTime.now();

    db.esperarViolacion(
        "profesional con usuario_id inexistente",
        "23503",
        () -> db.ejecutar("INSERT INTO profesional (usuario_id) VALUES (?)", ID_INEXISTENTE));

    db.esperarViolacion(
        "horario con profesional_id inexistente",
        "23503",
        () ->
            db.ejecutar(
                "INSERT INTO horario_profesional (profesional_id, dia_semana, hora_inicio, hora_fin)"
                    + " VALUES (?, 1, '09:00', '18:00')",
                ID_INEXISTENTE));

    db.esperarViolacion(
        "bloqueo con profesional_id inexistente",
        "23503",
        () ->
            db.ejecutar(
                "INSERT INTO bloqueo_agenda (profesional_id, fecha, hora_inicio, hora_fin)"
                    + " VALUES (?, '2026-12-31', '10:00', '11:00')",
                ID_INEXISTENTE));

    db.esperarViolacion(
        "turno con creado_por inexistente",
        "23503",
        () -> insertarTurno(pacienteId, profesionalId, db.crearPrestacion(), ID_INEXISTENTE));

    db.esperarViolacion(
        "recordatorio con turno_id inexistente",
        "23503",
        () ->
            db.ejecutar(
                "INSERT INTO recordatorio (turno_id, programado_para) VALUES (?, ?)",
                ID_INEXISTENTE,
                ahora));

    db.esperarViolacion(
        "auditoría con usuario_id inexistente",
        "23503",
        () ->
            db.ejecutar(
                "INSERT INTO auditoria_log (usuario_id, actor_tipo, accion, recurso)"
                    + " VALUES (?, 'USUARIO', 'LOGIN', 'usuario')",
                ID_INEXISTENTE));

    db.esperarViolacion(
        "odontograma con paciente_id inexistente",
        "23503",
        () ->
            db.ejecutar(
                "INSERT INTO odontograma_estado (paciente_id, version, estado_dientes)"
                    + " VALUES (?, 1, '{}')",
                ID_INEXISTENTE));

    db.esperarViolacion(
        "evolución con profesional_id inexistente",
        "23503",
        () ->
            db.ejecutar(
                "INSERT INTO evolucion (paciente_id, profesional_id, detalle)"
                    + " VALUES (?, ?, 'Detalle')",
                pacienteId,
                ID_INEXISTENTE));
  }

  /** Triangulación: con referencias válidas el turno y la ficha clínica se insertan. */
  @Test
  void turnoYFichaClinicaConReferenciasValidasSeInsertan() throws SQLException {
    long pacienteId = db.crearPaciente();
    long profesionalId = db.crearProfesional(db.crearUsuario());
    long prestacionId = db.crearPrestacion();

    long turnoId = insertarTurno(pacienteId, profesionalId, prestacionId, null);
    long fichas = insertarFichaClinica(pacienteId);

    assertThat(turnoId).isPositive();
    assertThat(fichas).isEqualTo(1);
  }

  /** Escenario "Segunda ficha clínica para el mismo paciente": la relación 1:1 lo rechaza. */
  @Test
  void segundaFichaClinicaParaElMismoPacienteEsRechazada() throws SQLException {
    long pacienteId = db.crearPaciente();
    insertarFichaClinica(pacienteId);

    SQLException excepcion =
        db.esperarViolacion(
            "segunda ficha_clinica para el mismo paciente",
            "23505",
            () -> insertarFichaClinica(pacienteId));

    assertThat(excepcion.getMessage()).contains("ficha_clinica_pkey");
    assertThat(db.contar("SELECT count(*) FROM ficha_clinica WHERE paciente_id = ?", pacienteId))
        .isEqualTo(1);
  }

  /** Triangulación: la ficha clínica también exige que el paciente exista (FK de la PK). */
  @Test
  void fichaClinicaConPacienteInexistenteEsRechazada() throws SQLException {
    SQLException excepcion =
        db.esperarViolacion(
            "ficha_clinica con paciente_id inexistente",
            "23503",
            () -> insertarFichaClinica(ID_INEXISTENTE));

    assertThat(excepcion.getMessage()).contains("fk");
  }

  private long insertarTurno(long pacienteId, long profesionalId, long prestacionId, Long creadoPor)
      throws SQLException {
    return db.insertar(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " estado, origen, creado_por)"
            + " VALUES (?, ?, ?, ?, 'RESERVADO', 'ADMIN', ?)",
        pacienteId,
        profesionalId,
        prestacionId,
        OffsetDateTime.now().plusDays(5).truncatedTo(ChronoUnit.MINUTES),
        creadoPor);
  }

  private long insertarFichaClinica(long pacienteId) throws SQLException {
    return db.ejecutar(
        "INSERT INTO ficha_clinica (paciente_id, anamnesis) VALUES (?, '{}')", pacienteId);
  }
}
