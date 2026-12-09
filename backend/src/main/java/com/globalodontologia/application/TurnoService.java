package com.globalodontologia.application;

import com.globalodontologia.domain.ClaveExternaRequeridaException;
import com.globalodontologia.domain.DatosTurnoInvalidosException;
import com.globalodontologia.domain.Intervalo;
import com.globalodontologia.domain.PrestacionAgenda;
import com.globalodontologia.domain.ProfesionalAgenda;
import com.globalodontologia.domain.ReferenciaTurnoNoEncontradaException;
import com.globalodontologia.domain.TransicionesTurno;
import com.globalodontologia.domain.TurnoRechazadoException;
import com.globalodontologia.domain.TurnoRegistrado;
import com.globalodontologia.domain.TurnoSolapadoException;
import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.TurnoRepository;
import com.globalodontologia.infrastructure.persistence.TurnoRepository.Franja;
import com.globalodontologia.infrastructure.persistence.TurnoRepository.PrestacionInfo;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Casos de uso de la agenda (C-10, tramo mínimo): consulta del día, disponibilidad calculada en el
 * servidor y alta idempotente de turnos con anti-solapamiento atómico (design D3/D4/D9).
 * Reutilizable por C-13 (reserva pública) para heredar atomicidad e idempotencia.
 */
@Service
public class TurnoService {

  /** Zona del consultorio (RN-06). */
  public static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

  /** Datos de alta ya recibidos del cliente (sin validar). */
  public record CrearTurno(
      String claveExterna,
      Long pacienteId,
      Long profesionalId,
      Long prestacionId,
      String fechaHoraInicio,
      String notas,
      boolean sobreturno) {}

  /** Datos de reprogramación (D7): lo no informado se hereda del turno original. */
  public record ReprogramarTurno(
      String claveExterna,
      String fechaHoraInicio,
      Long profesionalId,
      Long prestacionId,
      String notas) {}

  /** Resultado del alta: {@code duplicado = true} si fue un reintento idempotente. */
  public record ResultadoAlta(TurnoRegistrado turno, boolean duplicado) {}

  /** Huecos libres de un día; {@code duracionMin} es null si no se pidió prestación. */
  public record Disponibilidad(
      LocalDate fecha,
      long profesionalId,
      Long prestacionId,
      Integer duracionMin,
      List<Intervalo> huecos) {}

  private static final String UQ_CLAVE = "uq_turno_clave_externa";
  private static final String UQ_INICIO = "uq_turno_profesional_inicio_activo";

  private final TurnoRepository repo;
  private final AuditService auditoria;
  private final TransactionTemplate tx;
  private final TransactionTemplate txNueva;

  public TurnoService(TurnoRepository repo, AuditService auditoria, PlatformTransactionManager tm) {
    this.repo = repo;
    this.auditoria = auditoria;
    this.tx = new TransactionTemplate(tm);
    this.txNueva = new TransactionTemplate(tm);
    this.txNueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  // ---------------------------------------------------------------- alta

  /** Alta idempotente con lock por profesional (design D3/D4). */
  public ResultadoAlta crear(Long usuarioId, String ip, CrearTurno datos) {
    String clave = claveObligatoria(datos.claveExterna());
    OffsetDateTime inicio = validar(datos);
    return idempotente(
        clave,
        datos.profesionalId(),
        inicio,
        () -> crearEnTransaccion(usuarioId, ip, clave, datos, inicio));
  }

  /**
   * Reprogramación atómica (design D7): cancela el original y crea el nuevo con trazabilidad, todo
   * en una transacción con las validaciones completas de creación.
   */
  public ResultadoAlta reprogramar(Long usuarioId, String ip, long originalId, ReprogramarTurno d) {
    String clave = claveObligatoria(d.claveExterna());
    OffsetDateTime inicio = parseInicio(d.fechaHoraInicio());
    Long profesionalPedido = d.profesionalId();
    TurnoRegistrado previo = tx.execute(estado -> repo.porId(originalId).orElse(null));
    if (previo == null) {
      throw turnoNoEncontrado();
    }
    long profesionalId = profesionalPedido != null ? profesionalPedido : previo.profesionalId();
    return idempotente(
        clave,
        profesionalId,
        inicio,
        () -> reprogramarEnTransaccion(usuarioId, ip, originalId, clave, inicio, profesionalId, d));
  }

  /** Cambio de estado según la tabla de transiciones (design D6). */
  public TurnoRegistrado cambiarEstado(Long usuarioId, long id, String destino) {
    if (!TransicionesTurno.esEstadoValido(destino)) {
      throw new DatosTurnoInvalidosException(List.of("estado"));
    }
    try {
      return tx.execute(estado -> cambiarEstadoEnTransaccion(usuarioId, id, destino));
    } catch (DuplicateKeyException e) {
      if (String.valueOf(e.getMessage()).contains(UQ_INICIO)) {
        throw new TurnoSolapadoException(null);
      }
      throw e;
    }
  }

  private TurnoRegistrado cambiarEstadoEnTransaccion(Long usuarioId, long id, String destino) {
    TurnoRegistrado visto = repo.porId(id).orElseThrow(TurnoService::turnoNoEncontrado);
    // orden de locks fijo (profesional → turno) para no cruzarse con crear/reprogramar
    repo.bloquearProfesional(visto.profesionalId());
    TurnoRegistrado actual = repo.porIdBloqueando(id).orElseThrow(TurnoService::turnoNoEncontrado);
    if (actual.estado().equals(destino)) {
      return actual; // reintento idempotente: sin cambios ni auditoría
    }
    if (!TransicionesTurno.permitida(actual.estado(), destino)) {
      throw new TurnoRechazadoException(
          "TRANSICION_INVALIDA", "No se puede pasar de " + actual.estado() + " a " + destino + ".");
    }
    if (TransicionesTurno.esActivo(destino) && !TransicionesTurno.esActivo(actual.estado())) {
      // recuperar un AUSENTE vuelve a ocupar agenda: RN-01 sigue siendo absoluta
      OffsetDateTime fin =
          actual.fechaHoraFin() != null
              ? actual.fechaHoraFin()
              : actual.fechaHoraInicio().plusMinutes(actual.duracionMin());
      repo.activoSolapadoExcepto(actual.profesionalId(), actual.fechaHoraInicio(), fin, id)
          .ifPresent(
              conflicto -> {
                throw new TurnoSolapadoException(conflicto);
              });
    }
    repo.actualizarEstado(id, destino);
    auditoria.auditarTransicionTurno(id, actual.estado(), destino, usuarioId);
    return repo.porId(id).orElseThrow();
  }

  private ResultadoAlta reprogramarEnTransaccion(
      Long usuarioId,
      String ip,
      long originalId,
      String clave,
      OffsetDateTime inicio,
      long profesionalId,
      ReprogramarTurno d) {
    boolean activo = bloquearProfesionalActivo(profesionalId);
    TurnoRegistrado previo = repo.porClaveExterna(clave).orElse(null);
    if (previo != null) {
      return new ResultadoAlta(previo, true);
    }
    if (!activo) {
      throw profesionalNoActivo();
    }
    TurnoRegistrado original =
        repo.porIdBloqueando(originalId).orElseThrow(TurnoService::turnoNoEncontrado);
    if (!TransicionesTurno.esActivo(original.estado())) {
      throw new TurnoRechazadoException(
          "TURNO_NO_REPROGRAMABLE",
          "Solo se reprograman turnos RESERVADO o CONFIRMADO (estado actual: "
              + original.estado()
              + ").");
    }
    long prestacionId = d.prestacionId() != null ? d.prestacionId() : original.prestacionId();
    String notas = d.notas() != null ? d.notas() : original.notas();
    // las validaciones corren antes de escribir (el original se ignora en el chequeo de rangos,
    // pues se cancela en el mismo paso); así un rechazo no deja escrituras a medias
    TurnoRegistrado nuevo =
        insertarValidado(
            usuarioId,
            ip,
            clave,
            original.pacienteId(),
            profesionalId,
            prestacionId,
            inicio,
            notas,
            false,
            originalId,
            () -> {
              repo.actualizarEstado(originalId, "CANCELADO");
              auditoria.auditarTransicionTurno(
                  originalId, original.estado(), "CANCELADO", usuarioId);
            });
    return new ResultadoAlta(nuevo, false);
  }

  /** Envoltorio común de idempotencia: captura de 23505 sobre clave o índice parcial (D4.6). */
  private ResultadoAlta idempotente(
      String clave, Long profesionalId, OffsetDateTime inicio, Supplier<ResultadoAlta> operacion) {
    try {
      return tx.execute(estado -> operacion.get());
    } catch (DuplicateKeyException e) {
      String mensaje = String.valueOf(e.getMessage());
      if (mensaje.contains(UQ_CLAVE)) {
        return txNueva.execute(
            estado -> new ResultadoAlta(repo.porClaveExterna(clave).orElseThrow(), true));
      }
      if (mensaje.contains(UQ_INICIO)) {
        TurnoRegistrado conflicto =
            txNueva.execute(estado -> repo.activoConInicio(profesionalId, inicio).orElse(null));
        throw new TurnoSolapadoException(conflicto);
      }
      throw e;
    }
  }

  private static String claveObligatoria(String clave) {
    if (clave == null || clave.isBlank()) {
      throw new ClaveExternaRequeridaException();
    }
    return clave.trim();
  }

  private static ReferenciaTurnoNoEncontradaException turnoNoEncontrado() {
    return new ReferenciaTurnoNoEncontradaException("TURNO_NO_ENCONTRADO", "El turno no existe.");
  }

  private static ReferenciaTurnoNoEncontradaException profesionalNoActivo() {
    return new ReferenciaTurnoNoEncontradaException(
        "PROFESIONAL_NO_ENCONTRADO", "El profesional no está activo.");
  }

  /** Lock del profesional (D3.1); devuelve si está activo o lanza 404 si no existe. */
  private boolean bloquearProfesionalActivo(long profesionalId) {
    return repo.bloquearProfesional(profesionalId)
        .orElseThrow(
            () ->
                new ReferenciaTurnoNoEncontradaException(
                    "PROFESIONAL_NO_ENCONTRADO", "El profesional no existe."));
  }

  private static OffsetDateTime validar(CrearTurno d) {
    List<String> invalidos = new ArrayList<>();
    if (d.pacienteId() == null) {
      invalidos.add("paciente_id");
    }
    if (d.profesionalId() == null) {
      invalidos.add("profesional_id");
    }
    if (d.prestacionId() == null) {
      invalidos.add("prestacion_id");
    }
    OffsetDateTime inicio = null;
    try {
      inicio = parseInicio(d.fechaHoraInicio());
    } catch (DatosTurnoInvalidosException e) {
      invalidos.add("fecha_hora_inicio");
    }
    if (!invalidos.isEmpty()) {
      throw new DatosTurnoInvalidosException(invalidos);
    }
    return inicio;
  }

  private static OffsetDateTime parseInicio(String valor) {
    if (valor == null || valor.isBlank()) {
      throw new DatosTurnoInvalidosException(List.of("fecha_hora_inicio"));
    }
    try {
      return OffsetDateTime.parse(valor.trim());
    } catch (DateTimeParseException e) {
      throw new DatosTurnoInvalidosException(List.of("fecha_hora_inicio"));
    }
  }

  private ResultadoAlta crearEnTransaccion(
      Long usuarioId, String ip, String clave, CrearTurno d, OffsetDateTime inicio) {
    // D3.1: serializa por profesional; la 2.ª creación del mismo profesional espera aquí
    boolean activo = bloquearProfesionalActivo(d.profesionalId());
    // D4.3: el reintento idempotente no re-evalúa disponibilidad
    TurnoRegistrado previo = repo.porClaveExterna(clave).orElse(null);
    if (previo != null) {
      return new ResultadoAlta(previo, true);
    }
    if (!activo) {
      throw profesionalNoActivo();
    }
    TurnoRegistrado nuevo =
        insertarValidado(
            usuarioId,
            ip,
            clave,
            d.pacienteId(),
            d.profesionalId(),
            d.prestacionId(),
            inicio,
            d.notas(),
            d.sobreturno(),
            null,
            null);
    return new ResultadoAlta(nuevo, false);
  }

  /**
   * Pipeline común de alta (creación y reprogramación): referencias, horario/bloqueo (salvo
   * sobreturno ADMIN, D8), anti-solapamiento (siempre, RN-01), INSERT y {@code TURNO_ALTA}. Se
   * ejecuta con el lock del profesional ya tomado.
   */
  private TurnoRegistrado insertarValidado(
      Long usuarioId,
      String ip,
      String clave,
      long pacienteId,
      long profesionalId,
      long prestacionId,
      OffsetDateTime inicio,
      String notas,
      boolean sobreturno,
      Long originalId,
      Runnable antesDeInsertar) {
    boolean pacienteActivo =
        repo.pacienteActivo(pacienteId)
            .orElseThrow(
                () ->
                    new ReferenciaTurnoNoEncontradaException(
                        "PACIENTE_NO_ENCONTRADO", "El paciente no existe."));
    PrestacionInfo prestacion =
        repo.prestacion(prestacionId)
            .orElseThrow(
                () ->
                    new ReferenciaTurnoNoEncontradaException(
                        "PRESTACION_NO_ENCONTRADA", "La prestación no existe."));
    if (!pacienteActivo) {
      throw new TurnoRechazadoException("PACIENTE_INACTIVO", "El paciente está dado de baja.");
    }
    if (!prestacion.activa()) {
      throw new TurnoRechazadoException("PRESTACION_INACTIVA", "La prestación no está activa.");
    }

    OffsetDateTime fin = inicio.plusMinutes(prestacion.duracionMin());
    Intervalo pedido = new Intervalo(inicio.toInstant(), fin.toInstant());
    if (!sobreturno) {
      verificarHorarioYBloqueos(profesionalId, inicio, pedido);
    }

    repo.activoSolapadoExcepto(profesionalId, inicio, fin, originalId == null ? -1L : originalId)
        .ifPresent(
            conflicto -> {
              throw new TurnoSolapadoException(conflicto);
            });

    if (antesDeInsertar != null) {
      antesDeInsertar.run();
    }
    long id =
        repo.insertar(
            pacienteId,
            profesionalId,
            prestacionId,
            inicio,
            fin,
            clave,
            notas,
            usuarioId,
            sobreturno,
            originalId);
    Map<String, Object> detalle = new LinkedHashMap<>();
    detalle.put("origen", "ADMIN");
    detalle.put("profesional_id", profesionalId);
    detalle.put("fecha_hora_inicio", inicio.toString());
    if (sobreturno) {
      detalle.put("sobreturno", true);
    }
    if (originalId != null) {
      detalle.put("reprogramado_de", originalId);
    }
    auditoria.auditarAltaTurno(id, usuarioId, ip, detalle);
    return repo.porId(id).orElseThrow();
  }

  private void verificarHorarioYBloqueos(
      long profesionalId, OffsetDateTime inicio, Intervalo pedido) {
    LocalDate fecha = inicio.atZoneSameInstant(ZONA).toLocalDate();
    boolean dentro =
        franjas(repo.horarios(profesionalId, diaSemana(fecha), fecha), fecha).stream()
            .anyMatch(h -> !pedido.inicio().isBefore(h.inicio()) && !pedido.fin().isAfter(h.fin()));
    if (!dentro) {
      throw new TurnoRechazadoException(
          "FUERA_DE_HORARIO", "El turno queda fuera del horario del profesional.");
    }
    boolean bloqueado =
        franjas(repo.bloqueos(profesionalId, fecha), fecha).stream().anyMatch(pedido::solapa);
    if (bloqueado) {
      throw new TurnoRechazadoException(
          "TURNO_EN_BLOQUEO", "El turno cae dentro de un bloqueo de agenda.");
    }
  }

  // ------------------------------------------------------------ consultas

  /** Turnos con inicio en el día (o los 7 días siguientes si {@code semanal}). */
  public List<TurnoRegistrado> agenda(String fecha, Long profesionalId, String vista) {
    List<String> invalidos = new ArrayList<>();
    LocalDate dia = parseFecha(fecha, invalidos);
    int dias = 1;
    if (vista != null && !vista.isBlank()) {
      switch (vista.trim().toLowerCase(java.util.Locale.ROOT)) {
        case "diaria" -> dias = 1;
        case "semanal" -> dias = 7;
        default -> invalidos.add("vista");
      }
    }
    if (!invalidos.isEmpty()) {
      throw new DatosTurnoInvalidosException(invalidos);
    }
    final int rango = dias;
    final Instant desde = dia.atStartOfDay(ZONA).toInstant();
    final Instant hasta = dia.plusDays(rango).atStartOfDay(ZONA).toInstant();
    return tx.execute(estado -> repo.listar(profesionalId, desde, hasta));
  }

  /** Huecos libres del día: horario − bloqueos − turnos activos (design D9). */
  public Disponibilidad disponibilidad(String fecha, Long profesionalId, Long prestacionId) {
    List<String> invalidos = new ArrayList<>();
    LocalDate dia = parseFecha(fecha, invalidos);
    if (profesionalId == null) {
      invalidos.add("profesional_id");
    }
    if (!invalidos.isEmpty()) {
      throw new DatosTurnoInvalidosException(invalidos);
    }
    return tx.execute(
        estado -> {
          if (!repo.profesionalActivo(profesionalId)) {
            throw new ReferenciaTurnoNoEncontradaException(
                "PROFESIONAL_NO_ENCONTRADO", "El profesional no existe o no está activo.");
          }
          PrestacionInfo prestacion = null;
          if (prestacionId != null) {
            prestacion =
                repo.prestacion(prestacionId)
                    .orElseThrow(
                        () ->
                            new ReferenciaTurnoNoEncontradaException(
                                "PRESTACION_NO_ENCONTRADA", "La prestación no existe."));
            if (!prestacion.activa()) {
              throw new TurnoRechazadoException(
                  "PRESTACION_INACTIVA", "La prestación no está activa.");
            }
          }
          List<Intervalo> base = franjas(repo.horarios(profesionalId, diaSemana(dia), dia), dia);
          List<Intervalo> ocupados =
              new ArrayList<>(franjas(repo.bloqueos(profesionalId, dia), dia));
          repo.ocupaciones(
                  profesionalId,
                  dia.atStartOfDay(ZONA).toInstant(),
                  dia.plusDays(1).atStartOfDay(ZONA).toInstant())
              .forEach(o -> ocupados.add(new Intervalo(o.inicio(), o.fin())));
          List<Intervalo> libres = Intervalo.restar(base, ocupados);
          Integer duracion = prestacion == null ? null : prestacion.duracionMin();
          List<Intervalo> huecos =
              duracion == null ? libres : Intervalo.trocear(libres, Duration.ofMinutes(duracion));
          return new Disponibilidad(dia, profesionalId, prestacionId, duracion, huecos);
        });
  }

  public List<ProfesionalAgenda> profesionales() {
    return repo.profesionalesActivos();
  }

  public List<PrestacionAgenda> prestaciones() {
    return repo.prestacionesActivas();
  }

  // -------------------------------------------------------------- helpers

  private static LocalDate parseFecha(String fecha, List<String> invalidos) {
    if (fecha == null || fecha.isBlank()) {
      invalidos.add("fecha");
      return null;
    }
    try {
      return LocalDate.parse(fecha.trim());
    } catch (DateTimeParseException e) {
      invalidos.add("fecha");
      return null;
    }
  }

  /** Convención de la base: 0 = domingo … 6 = sábado. */
  private static int diaSemana(LocalDate fecha) {
    return fecha.getDayOfWeek().getValue() % 7;
  }

  private static List<Intervalo> franjas(List<Franja> franjas, LocalDate fecha) {
    List<Intervalo> resultado = new ArrayList<>();
    for (Franja f : franjas) {
      if (f.hasta().isAfter(f.desde())) {
        resultado.add(
            new Intervalo(
                fecha.atTime(f.desde()).atZone(ZONA).toInstant(),
                fecha.atTime(f.hasta()).atZone(ZONA).toInstant()));
      }
    }
    return resultado;
  }
}
