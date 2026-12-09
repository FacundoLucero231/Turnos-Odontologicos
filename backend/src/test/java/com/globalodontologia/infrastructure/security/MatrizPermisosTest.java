package com.globalodontologia.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.globalodontologia.domain.Rol;
import com.globalodontologia.infrastructure.security.MatrizPermisos.Accion;
import com.globalodontologia.infrastructure.security.MatrizPermisos.Actor;
import com.globalodontologia.infrastructure.security.MatrizPermisos.Recurso;
import java.util.Collections;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

/**
 * Verificación de la tarea 4.1 (design D3): la matriz declarativa recurso+acción → roles es una
 * tabla literal derivada de {@code knowledge-base/03_actores_y_roles.md} y se comporta con
 * denegación por defecto (RN-30).
 *
 * <p>Cada celda se recorre completa (acción por acción) para que cualquier divergencia con la KB
 * falle el test; además se cubren las reglas duras: caja solo ADMIN (RN-24), ficha vedada al
 * paciente (RN-21) y exactamente 3 actores sin recepcionista (DD-02).
 */
class MatrizPermisosTest {

  /** Recorre todas las acciones de la celda y exige coincidencia exacta con lo esperado. */
  private static void assertAcciones(Actor actor, Recurso recurso, Accion... esperadas) {
    EnumSet<Accion> esperado = EnumSet.noneOf(Accion.class);
    Collections.addAll(esperado, esperadas);
    for (Accion accion : Accion.values()) {
      assertThat(MatrizPermisos.permite(actor, recurso, accion))
          .as("%s + %s + %s", actor, recurso, accion)
          .isEqualTo(esperado.contains(accion));
    }
  }

  /** DD-02 / regla dura 5: exactamente ADMIN, ASISTENTE y PACIENTE; nunca recepcionista. */
  @Test
  void laMatrizCubreExactamenteTresActoresSinRecepcionista() {
    assertThat(Actor.values()).containsExactly(Actor.ADMIN, Actor.ASISTENTE, Actor.PACIENTE);
  }

  /** Fila Odontólogo/Administrador de la matriz KB, recurso por recurso. */
  @Test
  void permisosDelAdminCoincidenConLaMatriz() {
    assertAcciones(
        Actor.ADMIN, Recurso.TURNO, Accion.CREAR, Accion.LEER, Accion.MODIFICAR, Accion.ELIMINAR);
    assertAcciones(
        Actor.ADMIN,
        Recurso.RESERVA_ONLINE,
        Accion.CREAR,
        Accion.LEER,
        Accion.MODIFICAR,
        Accion.ELIMINAR);
    assertAcciones(
        Actor.ADMIN,
        Recurso.FICHA_CLINICA,
        Accion.CREAR,
        Accion.LEER,
        Accion.MODIFICAR,
        Accion.ELIMINAR);
    assertAcciones(
        Actor.ADMIN,
        Recurso.PRESUPUESTO,
        Accion.CREAR,
        Accion.LEER,
        Accion.MODIFICAR,
        Accion.ELIMINAR);
    assertAcciones(
        Actor.ADMIN,
        Recurso.MOVIMIENTO_CAJA,
        Accion.CREAR,
        Accion.LEER,
        Accion.MODIFICAR,
        Accion.ELIMINAR);
    assertAcciones(Actor.ADMIN, Recurso.FACTURACION_ARCA, Accion.CREAR, Accion.LEER);
    assertAcciones(
        Actor.ADMIN, Recurso.USUARIO, Accion.CREAR, Accion.LEER, Accion.MODIFICAR, Accion.ELIMINAR);
    assertAcciones(Actor.ADMIN, Recurso.REPORTES, Accion.LEER);
    assertAcciones(Actor.ADMIN, Recurso.AUDITORIA, Accion.LEER);
    assertAcciones(
        Actor.ADMIN,
        Recurso.CONFIGURACION,
        Accion.CREAR,
        Accion.LEER,
        Accion.MODIFICAR,
        Accion.ELIMINAR);
  }

  /** Fila Asistente de la matriz KB: clínica y agenda acotadas, sin caja ni administración. */
  @Test
  void permisosDelAsistenteCoincidenConLaMatriz() {
    assertAcciones(Actor.ASISTENTE, Recurso.TURNO, Accion.CREAR, Accion.LEER, Accion.MODIFICAR);
    assertAcciones(
        Actor.ASISTENTE, Recurso.RESERVA_ONLINE, Accion.CREAR, Accion.LEER, Accion.MODIFICAR);
    assertAcciones(
        Actor.ASISTENTE, Recurso.FICHA_CLINICA, Accion.CREAR, Accion.LEER, Accion.MODIFICAR);
    assertAcciones(Actor.ASISTENTE, Recurso.PRESUPUESTO, Accion.CREAR, Accion.LEER);
    assertAcciones(Actor.ASISTENTE, Recurso.MOVIMIENTO_CAJA);
    assertAcciones(Actor.ASISTENTE, Recurso.FACTURACION_ARCA);
    assertAcciones(Actor.ASISTENTE, Recurso.USUARIO);
    assertAcciones(Actor.ASISTENTE, Recurso.REPORTES, Accion.LEER);
    assertAcciones(Actor.ASISTENTE, Recurso.AUDITORIA);
    assertAcciones(Actor.ASISTENTE, Recurso.CONFIGURACION);
  }

  /** Fila Paciente de la matriz KB: sin login; autogestión por link y reserva pública. */
  @Test
  void permisosDelPacienteCoincidenConLaMatriz() {
    assertAcciones(Actor.PACIENTE, Recurso.TURNO, Accion.LEER, Accion.MODIFICAR);
    assertAcciones(Actor.PACIENTE, Recurso.RESERVA_ONLINE, Accion.CREAR);
    assertAcciones(Actor.PACIENTE, Recurso.FICHA_CLINICA);
    assertAcciones(Actor.PACIENTE, Recurso.PRESUPUESTO);
    assertAcciones(Actor.PACIENTE, Recurso.MOVIMIENTO_CAJA);
    assertAcciones(Actor.PACIENTE, Recurso.FACTURACION_ARCA, Accion.LEER);
    assertAcciones(Actor.PACIENTE, Recurso.USUARIO);
    assertAcciones(Actor.PACIENTE, Recurso.REPORTES);
    assertAcciones(Actor.PACIENTE, Recurso.AUDITORIA, Accion.LEER);
    assertAcciones(Actor.PACIENTE, Recurso.CONFIGURACION);
  }

  /** RN-24 (regla dura 5): MovimientoCaja es exclusiva del ADMIN; el Asistente tiene X. */
  @Test
  void cajaEsExclusivaDelAdmin() {
    for (Accion accion : Accion.values()) {
      assertThat(MatrizPermisos.permite(Actor.ASISTENTE, Recurso.MOVIMIENTO_CAJA, accion))
          .as("Asistente + caja + %s", accion)
          .isFalse();
      assertThat(MatrizPermisos.permite(Actor.ADMIN, Recurso.MOVIMIENTO_CAJA, accion))
          .as("Admin + caja + %s", accion)
          .isTrue();
    }
  }

  /** RN-21 (regla dura 5): la ficha clínica está vedada al paciente en cualquier acción. */
  @Test
  void fichaClinicaVedadaAlPaciente() {
    for (Accion accion : Accion.values()) {
      assertThat(MatrizPermisos.permite(Actor.PACIENTE, Recurso.FICHA_CLINICA, accion))
          .as("Paciente + ficha + %s", accion)
          .isFalse();
    }
    assertThat(MatrizPermisos.permite(Actor.ADMIN, Recurso.FICHA_CLINICA, Accion.LEER)).isTrue();
  }

  /** RN-30: una acción fuera de la celda declarada queda denegada por defecto. */
  @Test
  void accionNoListadaEnLaMatrizSeDeniegaPorDefecto() {
    // Reportes es solo lectura (R) para todos: crear/modificar/eliminar no están listados.
    assertThat(MatrizPermisos.permite(Actor.ADMIN, Recurso.REPORTES, Accion.CREAR)).isFalse();
    assertThat(MatrizPermisos.permite(Actor.ADMIN, Recurso.REPORTES, Accion.MODIFICAR)).isFalse();
    assertThat(MatrizPermisos.permite(Actor.ADMIN, Recurso.REPORTES, Accion.ELIMINAR)).isFalse();
    assertThat(MatrizPermisos.permite(Actor.ADMIN, Recurso.REPORTES, Accion.LEER)).isTrue();

    // Asistente: presupuesto es C R (sin U ni D) y turno es C R U (sin D).
    assertThat(MatrizPermisos.permite(Actor.ASISTENTE, Recurso.PRESUPUESTO, Accion.MODIFICAR))
        .isFalse();
    assertThat(MatrizPermisos.permite(Actor.ASISTENTE, Recurso.PRESUPUESTO, Accion.ELIMINAR))
        .isFalse();
    assertThat(MatrizPermisos.permite(Actor.ASISTENTE, Recurso.TURNO, Accion.ELIMINAR)).isFalse();
  }

  /** RN-30: recurso (o actor) sin entrada en la tabla se deniega, nunca asume permiso. */
  @Test
  void recursoNoListadoSeDeniegaPorDefecto() {
    assertThat(MatrizPermisos.permite(Actor.ADMIN, null, Accion.LEER)).isFalse();
    assertThat(MatrizPermisos.permite((Actor) null, Recurso.TURNO, Accion.LEER)).isFalse();
    assertThat(MatrizPermisos.permite((Actor) null, null, null)).isFalse();
    assertThat(MatrizPermisos.permite((Rol) null, Recurso.TURNO, Accion.LEER)).isFalse();
  }

  /** C-05 design D7: fila PACIENTE = ADMIN CRUD · ASISTENTE CRU · PACIENTE sin accesos. */
  @Test
  void filaPacienteCoincideConElDiseno() {
    assertAcciones(
        Actor.ADMIN,
        Recurso.PACIENTE,
        Accion.CREAR,
        Accion.LEER,
        Accion.MODIFICAR,
        Accion.ELIMINAR);
    assertAcciones(Actor.ASISTENTE, Recurso.PACIENTE, Accion.CREAR, Accion.LEER, Accion.MODIFICAR);
    assertAcciones(Actor.PACIENTE, Recurso.PACIENTE);
  }

  /** El asistente no puede eliminar (baja/reactivación) pacientes; el admin sí. */
  @Test
  void soloAdminEliminaPacientes() {
    assertThat(MatrizPermisos.permite(Rol.ASISTENTE, Recurso.PACIENTE, Accion.ELIMINAR)).isFalse();
    assertThat(MatrizPermisos.permite(Rol.ADMIN, Recurso.PACIENTE, Accion.ELIMINAR)).isTrue();
  }
}
