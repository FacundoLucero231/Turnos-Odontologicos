package com.globalodontologia.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Punto único de escritura en {@code auditoria_log} (spec audit-log «Servicio de auditoría con
 * actor y usuario nullable», «Auditoría de transiciones de turno» y «Auditoría de accesos a ficha
 * clínica»; design D2/D3): registra cada evento con {@code actor_tipo} limitado a {@link
 * ActorTipo}, {@code usuario_id} NULL para {@code SISTEMA}/{@code PACIENTE_TOKEN}, {@code fecha}
 * asignada por la base y <b>sin</b> operaciones de UPDATE/DELETE (la superficie es a propósito de
 * solo-escritura — DD-07/RN-31: el privilegio de destrucción lo revoca V003 a nivel de PostgreSQL).
 *
 * <p>Los helpers de dominio {@link #auditarTransicionTurno} y {@link #auditarFicha} garantizan un
 * único shape de {@code detalle} para los consumidores de C-10/C-15 (design D3); el {@code detalle}
 * se serializa con el {@code ObjectMapper} de Spring y se castea {@code ?::jsonb} (patrón de C-03).
 */
@Service
public class AuditService {

  /** Evento de login exitoso (spec auth-rbac). */
  public static final String ACCION_LOGIN = "LOGIN";

  /** Evento de login fallido (email inexistente, contraseña inválida o usuario inactivo). */
  public static final String ACCION_LOGIN_FALLIDO = "LOGIN_FALLIDO";

  /** Evento de cambio de contraseña exitoso (design D6 de C-03). */
  public static final String ACCION_CAMBIO_PASSWORD = "CAMBIO_PASSWORD";

  /**
   * Aplicación de la contraseña inicial de un usuario sembrado desde variable de entorno (decisión
   * 2026-12-09): actor {@code SISTEMA}, recurso {@code AUTH}, sin la contraseña en el detalle.
   */
  public static final String ACCION_PASSWORD_INICIAL = "PASSWORD_INICIAL";

  /** Intento de acceso denegado por RBAC (design D3 de C-03 / RN-30). */
  public static final String ACCION_ACCESO_DENEGADO = "ACCESO_DENEGADO";

  /** Toda transición de estado de un turno (RN-08 / RN-31 — helper para C-10). */
  public static final String ACCION_TURNO_ESTADO = "TURNO_ESTADO";

  /** Alta de un turno (C-10 design D10): distingue «quién creó» de «quién transicionó». */
  public static final String ACCION_TURNO_ALTA = "TURNO_ALTA";

  /** Alta de un bloqueo de agenda (C-10 design D10). */
  public static final String ACCION_BLOQUEO_ALTA = "BLOQUEO_ALTA";

  /** Lectura de una ficha clínica (DD-06 / RN-31 — helper para C-15). */
  public static final String ACCION_FICHA_LEE = "FICHA_LEE";

  /** Modificación de una ficha clínica (DD-06 / RN-31 — helper para C-15). */
  public static final String ACCION_FICHA_EDITA = "FICHA_EDITA";

  /** Recurso de los eventos de autenticación (spec auth-rbac). */
  public static final String RECURSO_AUTH = "AUTH";

  /** Recurso de las transiciones de turno (tabla {@code turno}). */
  public static final String RECURSO_TURNO = "turno";

  /** Recurso de los bloqueos de agenda (tabla {@code bloqueo_agenda}, C-10). */
  public static final String RECURSO_BLOQUEO = "bloqueo_agenda";

  /** Recurso de los accesos a ficha clínica (tabla {@code ficha_clinica}). */
  public static final String RECURSO_FICHA = "ficha_clinica";

  /** Alta de configuración de la agenda: prestación u horario (C-06 D6). */
  public static final String ACCION_CONFIG_ALTA = "CONFIG_ALTA";

  /** Edición de configuración de la agenda: prestación, horario o parámetro (C-06 D6). */
  public static final String ACCION_CONFIG_EDITA = "CONFIG_EDITA";

  /** Recurso de las prestaciones (tabla {@code prestacion}, C-06). */
  public static final String RECURSO_PRESTACION = "prestacion";

  /** Recurso de los horarios de profesional (tabla {@code horario_profesional}, C-06). */
  public static final String RECURSO_HORARIO = "horario_profesional";

  /** Recurso de los parámetros operativos (tabla {@code parametro}, C-06). */
  public static final String RECURSO_PARAMETRO = "parametro";

  /** Recurso de los eventos de pacientes (tabla {@code paciente}, C-05). */
  public static final String RECURSO_PACIENTE = "paciente";

  /** Alta de paciente (C-05 D10). */
  public static final String ACCION_PACIENTE_ALTA = "PACIENTE_ALTA";

  /** Edición/rectificación de paciente. */
  public static final String ACCION_PACIENTE_EDITA = "PACIENTE_EDITA";

  /** Baja lógica de paciente. */
  public static final String ACCION_PACIENTE_BAJA = "PACIENTE_BAJA";

  /** Reactivación de paciente dado de baja. */
  public static final String ACCION_PACIENTE_REACTIVA = "PACIENTE_REACTIVA";

  /** Lectura de datos personales de un paciente. */
  public static final String ACCION_PACIENTE_LEE = "PACIENTE_LEE";

  /** Búsqueda de pacientes (sin el término en el detalle). */
  public static final String ACCION_PACIENTE_BUSCA = "PACIENTE_BUSCA";

  private static final java.util.Set<String> ACCIONES_PACIENTE =
      java.util.Set.of(
          ACCION_PACIENTE_ALTA,
          ACCION_PACIENTE_EDITA,
          ACCION_PACIENTE_BAJA,
          ACCION_PACIENTE_REACTIVA,
          ACCION_PACIENTE_LEE,
          ACCION_PACIENTE_BUSCA);

  /**
   * Actor del evento. Se persiste como literal SQL ({@code ?::text}, la columna es {@code TEXT}; no
   * se binda un enum de Java — gotcha pgjdbc del proyecto).
   */
  public enum ActorTipo {
    /** Miembro del personal autenticado; {@code usuario_id} corresponde al usuario. */
    USUARIO,
    /** Paciente que se autogestiona con token; {@code usuario_id} NULL. */
    PACIENTE_TOKEN,
    /** Evento sin usuario del personal (job, migración); {@code usuario_id} NULL. */
    SISTEMA
  }

  private static final String SQL_INSERT =
      "INSERT INTO auditoria_log (usuario_id, actor_tipo, accion, recurso, recurso_id, ip, detalle)"
          + " VALUES (%s, ?::text, ?, ?, %s, %s, %s)";

  private final JdbcTemplate jdbcTemplate;
  private final ObjectMapper objectMapper;

  public AuditService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
    this.jdbcTemplate = jdbcTemplate;
    this.objectMapper = objectMapper;
  }

  /**
   * Registra un evento de auditoría (único punto de escritura del sistema).
   *
   * @param actor {@link ActorTipo} del evento (persiste como {@code ?::text})
   * @param usuarioId id del usuario del personal o {@code NULL} si el actor es {@code SISTEMA} o
   *     {@code PACIENTE_TOKEN} (rama explícita en el SQL: evita depender de cómo pgjdbc infiere
   *     {@code Types.NULL} en el bind)
   * @param accion nombre de la acción (constantes {@code ACCION_*} de esta clase)
   * @param recurso tabla o recurso de negocio afectado (constantes {@code RECURSO_*})
   * @param recursoId id del recurso o {@code NULL} si no aplica
   * @param ip dirección del cliente o {@code NULL}
   * @param detalle payload JSONB (se serializa con {@code ObjectMapper}; {@code NULL} si es vacío)
   */
  public void registrar(
      ActorTipo actor,
      Long usuarioId,
      String accion,
      String recurso,
      Long recursoId,
      String ip,
      Map<String, Object> detalle) {
    String json = detalle == null ? null : serializar(detalle);
    String sql =
        String.format(
            SQL_INSERT,
            usuarioId == null ? "NULL" : "?",
            recursoId == null ? "NULL" : "?",
            ip == null ? "NULL" : "?",
            json == null ? "NULL" : "?::jsonb");
    List<Object> argumentos = new ArrayList<>();
    if (usuarioId != null) {
      argumentos.add(usuarioId);
    }
    argumentos.add(actor.name());
    argumentos.add(accion);
    argumentos.add(recurso);
    if (recursoId != null) {
      argumentos.add(recursoId);
    }
    if (ip != null) {
      argumentos.add(ip);
    }
    if (json != null) {
      argumentos.add(json);
    }
    jdbcTemplate.update(sql, argumentos.toArray());
  }

  /**
   * Audita una transición de estado de un turno (spec audit-log «Auditoría de transiciones de
   * turno», RN-08/RN-31): {@code accion = TURNO_ESTADO} sobre {@code recurso = turno} con detalle
   * {@code {antes, despues}} — único shape para C-18.
   *
   * @param turnoId id del turno
   * @param estadoAnterior estado previo (p. ej. {@code RESERVADO})
   * @param estadoNuevo estado resultante (p. ej. {@code CONFIRMADO})
   * @param usuarioId usuario del personal que ejecutó la transición; {@code NULL} ⇒ actor {@code
   *     SISTEMA} (para {@code PACIENTE_TOKEN} invocar {@link #registrar} directamente)
   */
  public void auditarTransicionTurno(
      Long turnoId, String estadoAnterior, String estadoNuevo, Long usuarioId) {
    Map<String, Object> detalle = new LinkedHashMap<>();
    detalle.put("antes", estadoAnterior);
    detalle.put("despues", estadoNuevo);
    registrar(
        actorDe(usuarioId), usuarioId, ACCION_TURNO_ESTADO, RECURSO_TURNO, turnoId, null, detalle);
  }

  /**
   * Audita el alta de un turno (C-10 design D10): {@code accion = TURNO_ALTA} sobre {@code recurso
   * = turno}; el detalle lleva {@code origen}, {@code profesional_id} y {@code fecha_hora_inicio}.
   */
  public void auditarAltaTurno(
      Long turnoId, Long usuarioId, String ip, Map<String, Object> detalle) {
    registrar(
        actorDe(usuarioId), usuarioId, ACCION_TURNO_ALTA, RECURSO_TURNO, turnoId, ip, detalle);
  }

  /**
   * Audita el alta de un bloqueo de agenda (C-10 design D10): {@code accion = BLOQUEO_ALTA} sobre
   * {@code recurso = bloqueo_agenda}.
   */
  public void auditarBloqueoAlta(
      Long bloqueoId, Long usuarioId, String ip, Map<String, Object> detalle) {
    registrar(
        actorDe(usuarioId),
        usuarioId,
        ACCION_BLOQUEO_ALTA,
        RECURSO_BLOQUEO,
        bloqueoId,
        ip,
        detalle);
  }

  /**
   * Audita un acceso a una ficha clínica (spec audit-log «Auditoría de accesos a ficha clínica»,
   * DD-06/RN-31 — trazabilidad Ley 25.326): {@code recurso = ficha_clinica}.
   *
   * @param accion {@link #ACCION_FICHA_LEE} o {@link #ACCION_FICHA_EDITA} (únicas válidas)
   * @param fichaId id de la ficha (o del paciente correspondiente)
   * @param usuarioId usuario del personal que accedió; {@code NULL} ⇒ actor {@code SISTEMA}
   * @param ip dirección del cliente o {@code NULL}
   * @throws IllegalArgumentException si la acción no es una de las dos de ficha
   */
  public void auditarFicha(String accion, Long fichaId, Long usuarioId, String ip) {
    if (!ACCION_FICHA_LEE.equals(accion) && !ACCION_FICHA_EDITA.equals(accion)) {
      throw new IllegalArgumentException(
          "Acción de ficha no soportada: " + accion + " (esperaba FICHA_LEE o FICHA_EDITA)");
    }
    registrar(actorDe(usuarioId), usuarioId, accion, RECURSO_FICHA, fichaId, ip, Map.of());
  }

  /**
   * Audita un evento de paciente (C-05 D10): {@code recurso = paciente}; el detalle contiene solo
   * nombres de campos o conteos, nunca valores personales.
   *
   * @throws IllegalArgumentException si la acción no es una de las de paciente
   */
  public void auditarPaciente(
      String accion, Long pacienteId, Long usuarioId, String ip, Map<String, Object> detalle) {
    if (!ACCIONES_PACIENTE.contains(accion)) {
      throw new IllegalArgumentException("Acción de paciente no soportada: " + accion);
    }
    registrar(actorDe(usuarioId), usuarioId, accion, RECURSO_PACIENTE, pacienteId, ip, detalle);
  }

  /**
   * Audita una escritura de configuración de la agenda (C-06 D6): {@code CONFIG_ALTA} o {@code
   * CONFIG_EDITA} sobre prestación, horario o parámetro. Shape del detalle: {@code {antes,
   * despues}} para ediciones, {@code {despues}} para altas y {@code {clave, version}} para
   * parámetros.
   *
   * @throws IllegalArgumentException si la acción o el recurso no son de configuración
   */
  public void auditarConfiguracion(
      String accion, String recurso, Long recursoId, Long usuarioId, Map<String, Object> detalle) {
    if (!ACCION_CONFIG_ALTA.equals(accion) && !ACCION_CONFIG_EDITA.equals(accion)) {
      throw new IllegalArgumentException("Acción de configuración no soportada: " + accion);
    }
    if (!RECURSO_PRESTACION.equals(recurso)
        && !RECURSO_HORARIO.equals(recurso)
        && !RECURSO_PARAMETRO.equals(recurso)) {
      throw new IllegalArgumentException("Recurso de configuración no soportado: " + recurso);
    }
    registrar(actorDe(usuarioId), usuarioId, accion, recurso, recursoId, null, detalle);
  }

  /** Actor derivado: sin usuario del personal ⇒ el evento lo produce el sistema. */
  private static ActorTipo actorDe(Long usuarioId) {
    return usuarioId == null ? ActorTipo.SISTEMA : ActorTipo.USUARIO;
  }

  private String serializar(Map<String, Object> detalle) {
    try {
      return objectMapper.writeValueAsString(detalle);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("No se pudo serializar el detalle de auditoría", e);
    }
  }
}
