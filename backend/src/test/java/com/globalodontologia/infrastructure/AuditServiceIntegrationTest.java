package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.AuditService.ActorTipo;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec audit-log — «Servicio de auditoría con actor y usuario nullable», «Auditoría de transiciones
 * de turno» y «Auditoría de accesos a ficha clínica» (design D2/D3): el servicio compartido
 * registra con {@code actor_tipo} limitado a los tres valores del dominio, deja {@code usuario_id}
 * NULL para {@code SISTEMA}/{@code PACIENTE_TOKEN}, asigna la fecha en la base, no expone
 * UPDATE/DELETE y los helpers de turno/ficha producen el shape único que consumirán C-10/C-15.
 *
 * <p>Corre contra PostgreSQL 16 real con {@link DatabaseTestSupport} dentro de la transacción del
 * test (fixtures y filas de auditoría se revierten al terminar).
 */
@SpringBootTest
@Transactional
class AuditServiceIntegrationTest {

  @Autowired private DataSource dataSource;

  @Autowired private AuditService auditoria;

  private DatabaseTestSupport db;

  @BeforeEach
  void preparar() {
    db = new DatabaseTestSupport(dataSource);
  }

  @AfterEach
  void liberar() {
    db.close();
  }

  /** Scenario «Registro con actor USUARIO»: conserva el usuario_id y el detalle enviado. */
  @Test
  void registraConUsuarioConservaUsuarioId() throws SQLException {
    long usuarioId = db.crearUsuario();

    auditoria.registrar(
        ActorTipo.USUARIO,
        usuarioId,
        AuditService.ACCION_LOGIN,
        AuditService.RECURSO_AUTH,
        null,
        "127.0.0.1",
        Map.of("email", "prueba@globalodontologia.test"));

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE usuario_id = ? AND actor_tipo = 'USUARIO' AND accion = ?"
                    + " AND recurso = ? AND ip = ? AND detalle->>'email' = ?"
                    + " AND fecha >= now() - interval '1 minute'",
                usuarioId,
                AuditService.ACCION_LOGIN,
                AuditService.RECURSO_AUTH,
                "127.0.0.1",
                "prueba@globalodontologia.test"))
        .as("la fila USUARIO debe conservar usuario_id, detalle y fecha de la base")
        .isEqualTo(1);
  }

  /** Scenario «Registro con actor SISTEMA»: usuario_id NULL y fecha de registro. */
  @Test
  void registraConSistemaSinUsuarioId() throws SQLException {
    auditoria.registrar(
        ActorTipo.SISTEMA,
        null,
        AuditService.ACCION_TURNO_ESTADO,
        AuditService.RECURSO_TURNO,
        4242L,
        null,
        Map.of("origen", "scheduler"));

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE usuario_id IS NULL AND actor_tipo = 'SISTEMA' AND accion = ?"
                    + " AND recurso = ? AND recurso_id = ?"
                    + " AND fecha >= now() - interval '1 minute'",
                AuditService.ACCION_TURNO_ESTADO,
                AuditService.RECURSO_TURNO,
                4242L))
        .as("la fila SISTEMA debe tener usuario_id NULL y fecha de la base")
        .isEqualTo(1);
  }

  /** Triangulación del actor nullable: PACIENTE_TOKEN también deja usuario_id NULL. */
  @Test
  void registraConPacienteTokenSinUsuarioId() throws SQLException {
    auditoria.registrar(
        ActorTipo.PACIENTE_TOKEN,
        null,
        AuditService.ACCION_TURNO_ESTADO,
        AuditService.RECURSO_TURNO,
        4243L,
        "10.0.0.9",
        Map.of("origen", "publico"));

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE usuario_id IS NULL AND actor_tipo = 'PACIENTE_TOKEN' AND accion = ?"
                    + " AND recurso_id = ? AND ip = ?"
                    + " AND fecha >= now() - interval '1 minute'",
                AuditService.ACCION_TURNO_ESTADO,
                4243L,
                "10.0.0.9"))
        .as("la fila PACIENTE_TOKEN debe tener usuario_id NULL")
        .isEqualTo(1);
  }

  /** Scenario «Sin operación de modificación»: la superficie pública es de solo escritura. */
  @Test
  void noExponeOperacionesDeModificacion() {
    String[] publicas =
        Arrays.stream(AuditService.class.getDeclaredMethods())
            .filter(modo -> Modifier.isPublic(modo.getModifiers()))
            .map(Method::getName)
            .toArray(String[]::new);

    assertThat(publicas)
        .as("el servicio solo debe exponer registrar y los helpers de dominio")
        .contains("registrar", "auditarTransicionTurno", "auditarFicha")
        .noneMatch(
            nombre -> {
              String min = nombre.toLowerCase();
              return min.contains("update")
                  || min.contains("delete")
                  || min.contains("eliminar")
                  || min.contains("modificar");
            });
  }

  /** Scenario «Transición registrada»: RESERVADO → CONFIRMADO con detalle {antes, despues}. */
  @Test
  void auditarTransicionTurnoRegistraEstadoAnteriorYNuevo() throws SQLException {
    long usuarioId = db.crearUsuario();
    long turnoId = 4242L;

    auditoria.auditarTransicionTurno(turnoId, "RESERVADO", "CONFIRMADO", usuarioId);

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE accion = ? AND recurso = ? AND recurso_id = ?"
                    + " AND actor_tipo = 'USUARIO' AND usuario_id = ?"
                    + " AND detalle->>'antes' = 'RESERVADO' AND detalle->>'despues' = 'CONFIRMADO'"
                    + " AND fecha >= now() - interval '1 minute'",
                AuditService.ACCION_TURNO_ESTADO,
                AuditService.RECURSO_TURNO,
                turnoId,
                usuarioId))
        .as("la transición debe quedar como TURNO_ESTADO sobre turno con {antes, despues}")
        .isEqualTo(1);
  }

  /** Scenario «Lectura de ficha auditada»: FICHA_LEE sobre ficha_clinica con su ip. */
  @Test
  void auditarFichaRegistraLectura() throws SQLException {
    long usuarioId = db.crearUsuario();
    long fichaId = 77L;

    auditoria.auditarFicha(AuditService.ACCION_FICHA_LEE, fichaId, usuarioId, "192.168.1.5");

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE accion = ? AND recurso = ? AND recurso_id = ?"
                    + " AND usuario_id = ? AND ip = ?"
                    + " AND fecha >= now() - interval '1 minute'",
                AuditService.ACCION_FICHA_LEE,
                AuditService.RECURSO_FICHA,
                fichaId,
                usuarioId,
                "192.168.1.5"))
        .as("la lectura de ficha debe quedar como FICHA_LEE sobre ficha_clinica")
        .isEqualTo(1);
  }

  /** Scenario «Edición de ficha auditada»: FICHA_EDITA sobre ficha_clinica. */
  @Test
  void auditarFichaRegistraEdicion() throws SQLException {
    long usuarioId = db.crearUsuario();
    long fichaId = 78L;

    auditoria.auditarFicha(AuditService.ACCION_FICHA_EDITA, fichaId, usuarioId, null);

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE accion = ? AND recurso = ? AND recurso_id = ?"
                    + " AND usuario_id = ? AND ip IS NULL"
                    + " AND fecha >= now() - interval '1 minute'",
                AuditService.ACCION_FICHA_EDITA,
                AuditService.RECURSO_FICHA,
                fichaId,
                usuarioId))
        .as("la edición de ficha debe quedar como FICHA_EDITA sobre ficha_clinica")
        .isEqualTo(1);
  }

  /** Contrato D3: auditarFicha solo admite las acciones de ficha del dominio. */
  @Test
  void auditarFichaRechazaAccionInvalida() {
    assertThatThrownBy(() -> auditoria.auditarFicha("FICHA_BORRA", 1L, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("FICHA_LEE");
  }

  /** C-05 D10: helper de pacientes con recurso, recurso_id, usuario y detalle de nombres. */
  @Test
  void auditarPacienteRegistraAltaConDetalleDeCampos() throws SQLException {
    long usuarioId = db.crearUsuario();
    long pacienteId = db.crearPaciente();

    auditoria.auditarPaciente(
        AuditService.ACCION_PACIENTE_ALTA,
        pacienteId,
        usuarioId,
        "10.0.0.1",
        Map.of("campos", java.util.List.of("telefono", "email")));

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'PACIENTE_ALTA'"
                    + " AND recurso = 'paciente' AND recurso_id = ? AND usuario_id = ?"
                    + " AND actor_tipo = 'USUARIO' AND ip = '10.0.0.1'"
                    + " AND detalle->'campos' @> '[\"telefono\"]'::jsonb",
                pacienteId,
                usuarioId))
        .isEqualTo(1);
  }

  /** Triangulación: todas las acciones de paciente existen y un valor ajeno se rechaza. */
  @Test
  void auditarPacienteSoloAdmiteAccionesDePaciente() throws SQLException {
    long pacienteId = db.crearPaciente();
    for (String accion :
        new String[] {
          AuditService.ACCION_PACIENTE_ALTA, AuditService.ACCION_PACIENTE_EDITA,
          AuditService.ACCION_PACIENTE_BAJA, AuditService.ACCION_PACIENTE_REACTIVA,
          AuditService.ACCION_PACIENTE_LEE, AuditService.ACCION_PACIENTE_BUSCA
        }) {
      auditoria.auditarPaciente(accion, pacienteId, null, null, null);
    }
    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log WHERE recurso = 'paciente' AND recurso_id = ?"
                    + " AND actor_tipo = 'SISTEMA'",
                pacienteId))
        .isEqualTo(6);
    assertThatThrownBy(
            () -> auditoria.auditarPaciente("PACIENTE_BORRA", pacienteId, null, null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  /** C-10 task 2.3: el alta de turno queda como TURNO_ALTA (no TURNO_ESTADO) con su detalle. */
  @Test
  void auditarAltaTurnoRegistraTurnoAltaConDetalle() throws SQLException {
    long usuarioId = db.crearUsuario();
    auditoria.auditarAltaTurno(
        987001L, usuarioId, "10.0.0.2", Map.of("origen", "ADMIN", "sobreturno", true));

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'TURNO_ALTA'"
                    + " AND recurso = 'turno' AND recurso_id = 987001 AND usuario_id = ?"
                    + " AND detalle->>'origen' = 'ADMIN' AND (detalle->>'sobreturno')::boolean",
                usuarioId))
        .isEqualTo(1);
  }

  /** C-10 task 2.3: el alta de bloqueo queda como BLOQUEO_ALTA sobre bloqueo_agenda. */
  @Test
  void auditarBloqueoAltaRegistraRecursoBloqueo() throws SQLException {
    long usuarioId = db.crearUsuario();
    auditoria.auditarBloqueoAlta(
        987002L, usuarioId, "10.0.0.3", Map.of("motivo", "Congreso", "hora_inicio", "09:00"));
    auditoria.auditarBloqueoAlta(987003L, usuarioId, null, Map.of("motivo", "Feriado"));

    assertThat(AuditService.ACCION_BLOQUEO_ALTA).isEqualTo("BLOQUEO_ALTA");
    assertThat(AuditService.RECURSO_BLOQUEO).isEqualTo("bloqueo_agenda");
    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'BLOQUEO_ALTA'"
                    + " AND recurso = 'bloqueo_agenda' AND recurso_id IN (987002, 987003)"
                    + " AND usuario_id = ? AND actor_tipo = 'USUARIO'",
                usuarioId))
        .isEqualTo(2);
  }
}
