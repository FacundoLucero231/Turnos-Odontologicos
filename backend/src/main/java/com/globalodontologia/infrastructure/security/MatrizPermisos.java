package com.globalodontologia.infrastructure.security;

import com.globalodontologia.domain.Rol;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mapa declarativo recurso+acción → roles (design D3): la matriz RBAC centralizada derivada de
 * {@code knowledge-base/03_actores_y_roles.md}, en una sola tabla literal reviewable contra la KB.
 * Es la fuente de verdad de autorización; el filtro de C-03 la consume y todo lo no listado queda
 * <b>denegado por defecto</b> (RN-30).
 *
 * <p>Celdas exactas de la matriz KB (C = crear · R = leer · U = modificar · D = eliminar · X = sin
 * acceso, que se modela como ausencia en la tabla):
 *
 * <ul>
 *   <li><b>Turno</b>: ADMIN CRUD · ASISTENTE CRU · PACIENTE R+U (autogestión por link).
 *   <li><b>Reserva online</b>: ADMIN CRUD · ASISTENTE CRU · PACIENTE C (público).
 *   <li><b>FichaClínica</b>: ADMIN CRUD · ASISTENTE CRU (acceso auditado) · PACIENTE X (RN-21).
 *   <li><b>Presupuesto</b>: ADMIN CRUD · ASISTENTE CR · PACIENTE X.
 *   <li><b>MovimientoCaja</b>: ADMIN CRUD · ASISTENTE X · PACIENTE X (RN-24).
 *   <li><b>Facturación ARCA</b>: ADMIN CR · ASISTENTE X · PACIENTE R (comprobante propio).
 *   <li><b>Usuario</b>: ADMIN CRUD · ASISTENTE X · PACIENTE X.
 *   <li><b>Reportes</b>: ADMIN R · ASISTENTE R (agendamiento) · PACIENTE X.
 *   <li><b>Auditoría</b>: ADMIN R (append-only) · ASISTENTE X · PACIENTE R (fase 2).
 *   <li><b>Configuración</b>: ADMIN CRUD · ASISTENTE X · PACIENTE X.
 *   <li><b>Paciente</b> (C-05, sin fila propia en la matriz KB): ADMIN CRUD · ASISTENTE CRU ·
 *       PACIENTE X.
 * </ul>
 *
 * <p>Exactamente 3 actores, sin rol recepcionista (DD-02 / regla dura 5).
 */
public final class MatrizPermisos {

  /** Recursos de negocio de la matriz KB. */
  public enum Recurso {
    TURNO,
    RESERVA_ONLINE,
    FICHA_CLINICA,
    PRESUPUESTO,
    MOVIMIENTO_CAJA,
    FACTURACION_ARCA,
    USUARIO,
    REPORTES,
    AUDITORIA,
    CONFIGURACION,
    PACIENTE
  }

  /** Acciones CRUD de la matriz KB. */
  public enum Accion {
    CREAR,
    LEER,
    MODIFICAR,
    ELIMINAR
  }

  /** Los exactamente 3 actores del sistema (DD-02); no existe recepcionista. */
  public enum Actor {
    ADMIN,
    ASISTENTE,
    PACIENTE;

    /**
     * Autoridad Spring Security equivalente al rol de sesión (misma convención que {@link Rol}).
     */
    public String autoridad() {
      return "ROLE_" + name();
    }
  }

  /**
   * Tabla literal: recurso → actor → acciones permitidas. Una acción ausente de la celda está «no
   * listada» ⇒ denegada por defecto (RN-30).
   */
  private static final Map<Recurso, Map<Actor, EnumSet<Accion>>> MATRIZ = construirMatriz();

  private MatrizPermisos() {}

  /**
   * ¿Está la acción listada para ese actor en la matriz?
   *
   * <p>Denegación por defecto (RN-30): recurso sin fila, actor sin celda o acción sin listar ⇒
   * {@code false}. Nunca asume permiso por omisión.
   */
  public static boolean permite(Actor actor, Recurso recurso, Accion accion) {
    if (actor == null || recurso == null || accion == null) {
      return false;
    }
    Map<Actor, EnumSet<Accion>> porActor = MATRIZ.get(recurso);
    if (porActor == null) {
      return false;
    }
    EnumSet<Accion> acciones = porActor.get(actor);
    return acciones != null && acciones.contains(accion);
  }

  /**
   * Versión desde un rol de sesión: los roles soportados son exactamente los de la matriz; un rol
   * fuera de ellos queda denegado (spec «Rol no soportado»).
   */
  public static boolean permite(Rol rol, Recurso recurso, Accion accion) {
    if (rol == null) {
      return false;
    }
    return permite(Actor.valueOf(rol.name()), recurso, accion);
  }

  /**
   * Mapea la autoridad de sesión ({@code ROLE_*}) al actor de la matriz; vacío si no es un rol
   * soportado. <b>Solo ADMIN y ASISTENTE tienen cuenta de sesión</b> (PQ-09: el paciente accede por
   * link tokenizado, no por login): {@code ROLE_PACIENTE} u otra autoridad desconocida ⇒ vacío ⇒
   * denegación por defecto (spec «Rol no soportado», RN-30).
   */
  public static Optional<Actor> actorPorAutoridad(String autoridad) {
    return ACTORES_DE_SESION.stream()
        .filter(actor -> actor.autoridad().equals(autoridad))
        .findFirst();
  }

  /** Roles con sesión en el MVP: los dos de la columna de login de la matriz KB. */
  private static final List<Actor> ACTORES_DE_SESION = List.of(Actor.ADMIN, Actor.ASISTENTE);

  private static Map<Recurso, Map<Actor, EnumSet<Accion>>> construirMatriz() {
    Map<Recurso, Map<Actor, EnumSet<Accion>>> tabla = new EnumMap<>(Recurso.class);
    tabla.put(Recurso.TURNO, celda(CRUD(), CRU(), acciones(Accion.LEER, Accion.MODIFICAR)));
    tabla.put(Recurso.RESERVA_ONLINE, celda(CRUD(), CRU(), acciones(Accion.CREAR)));
    tabla.put(Recurso.FICHA_CLINICA, celda(CRUD(), CRU(), sinAccesos()));
    // C-05 D7: datos demográficos del paciente (la matriz KB no tiene fila propia)
    tabla.put(Recurso.PACIENTE, celda(CRUD(), CRU(), sinAccesos()));
    tabla.put(
        Recurso.PRESUPUESTO, celda(CRUD(), acciones(Accion.CREAR, Accion.LEER), sinAccesos()));
    tabla.put(Recurso.MOVIMIENTO_CAJA, celda(CRUD(), sinAccesos(), sinAccesos()));
    tabla.put(
        Recurso.FACTURACION_ARCA,
        celda(acciones(Accion.CREAR, Accion.LEER), sinAccesos(), acciones(Accion.LEER)));
    tabla.put(Recurso.USUARIO, celda(CRUD(), sinAccesos(), sinAccesos()));
    tabla.put(Recurso.REPORTES, celda(acciones(Accion.LEER), acciones(Accion.LEER), sinAccesos()));
    tabla.put(Recurso.AUDITORIA, celda(acciones(Accion.LEER), sinAccesos(), acciones(Accion.LEER)));
    tabla.put(Recurso.CONFIGURACION, celda(CRUD(), sinAccesos(), sinAccesos()));
    return Map.copyOf(tabla);
  }

  /** Arma la celda de un recurso en el orden de actores ADMIN · ASISTENTE · PACIENTE. */
  private static Map<Actor, EnumSet<Accion>> celda(
      EnumSet<Accion> admin, EnumSet<Accion> asistente, EnumSet<Accion> paciente) {
    Map<Actor, EnumSet<Accion>> porActor = new EnumMap<>(Actor.class);
    porActor.put(Actor.ADMIN, admin);
    porActor.put(Actor.ASISTENTE, asistente);
    porActor.put(Actor.PACIENTE, paciente);
    return porActor;
  }

  private static EnumSet<Accion> acciones(Accion... acciones) {
    EnumSet<Accion> conjunto = EnumSet.noneOf(Accion.class);
    Collections.addAll(conjunto, acciones);
    return conjunto;
  }

  private static EnumSet<Accion> CRUD() {
    return acciones(Accion.CREAR, Accion.LEER, Accion.MODIFICAR, Accion.ELIMINAR);
  }

  private static EnumSet<Accion> CRU() {
    return acciones(Accion.CREAR, Accion.LEER, Accion.MODIFICAR);
  }

  private static EnumSet<Accion> sinAccesos() {
    return EnumSet.noneOf(Accion.class);
  }
}
