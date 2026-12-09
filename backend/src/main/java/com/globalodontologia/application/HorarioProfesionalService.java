package com.globalodontologia.application;

import com.globalodontologia.domain.ConfiguracionConflictoException;
import com.globalodontologia.domain.ConfiguracionInvalidaException;
import com.globalodontologia.domain.ConfiguracionNoEncontradaException;
import com.globalodontologia.domain.HorarioProfesional;
import com.globalodontologia.domain.HorarioSolapamiento;
import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.HorarioProfesionalRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Horarios semanales por profesional con vigencia (spec agenda-config, RN-06). El anti-solapamiento
 * es atómico en el servidor (regla dura 12): la transacción serializa por profesional con {@code
 * FOR UPDATE} y valida horas {@code [inicio, fin)} + vigencia ({@link HorarioSolapamiento}).
 */
@Service
public class HorarioProfesionalService {

  private static final Pattern HORA = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

  private final HorarioProfesionalRepository repositorio;
  private final AuditService auditoria;

  public HorarioProfesionalService(
      HorarioProfesionalRepository repositorio, AuditService auditoria) {
    this.repositorio = repositorio;
    this.auditoria = auditoria;
  }

  @Transactional(readOnly = true)
  public List<HorarioProfesional> listar(Long profesionalId) {
    return repositorio.listar(profesionalId);
  }

  @Transactional
  public HorarioProfesional crear(
      Long profesionalId,
      Integer diaSemana,
      String horaInicio,
      String horaFin,
      String vigenteDesde,
      String vigenteHasta,
      long usuarioId) {
    Datos d = validar(profesionalId, diaSemana, horaInicio, horaFin, vigenteDesde, vigenteHasta);
    exigirProfesionalYBloquear(d.profesionalId());
    verificarSinSolapamiento(d, null);
    long id;
    try {
      id =
          repositorio.insertar(
              d.profesionalId(), d.dia(), d.inicio(), d.fin(), d.desde(), d.hasta());
    } catch (DuplicateKeyException e) {
      throw solapado(List.of());
    }
    HorarioProfesional creado = repositorio.buscar(id).orElseThrow();
    auditoria.auditarConfiguracion(
        AuditService.ACCION_CONFIG_ALTA,
        AuditService.RECURSO_HORARIO,
        id,
        usuarioId,
        Map.of("despues", snapshot(creado)));
    return creado;
  }

  @Transactional
  public HorarioProfesional editar(
      long id,
      Long profesionalId,
      Integer diaSemana,
      String horaInicio,
      String horaFin,
      String vigenteDesde,
      String vigenteHasta,
      long usuarioId) {
    HorarioProfesional actual =
        repositorio
            .buscar(id)
            .orElseThrow(() -> new ConfiguracionNoEncontradaException("Horario inexistente."));
    Datos d = validar(profesionalId, diaSemana, horaInicio, horaFin, vigenteDesde, vigenteHasta);
    exigirProfesionalYBloquear(d.profesionalId());
    verificarSinSolapamiento(d, id);
    try {
      repositorio.actualizar(
          id, d.profesionalId(), d.dia(), d.inicio(), d.fin(), d.desde(), d.hasta());
    } catch (DuplicateKeyException e) {
      throw solapado(List.of());
    }
    HorarioProfesional nuevo = repositorio.buscar(id).orElseThrow();
    Map<String, Object> detalle = new LinkedHashMap<>();
    detalle.put("antes", snapshot(actual));
    detalle.put("despues", snapshot(nuevo));
    auditoria.auditarConfiguracion(
        AuditService.ACCION_CONFIG_EDITA, AuditService.RECURSO_HORARIO, id, usuarioId, detalle);
    return nuevo;
  }

  private void exigirProfesionalYBloquear(long profesionalId) {
    if (!repositorio.bloquearProfesional(profesionalId)) {
      throw new ConfiguracionNoEncontradaException("Profesional inexistente.");
    }
  }

  /** Mismo día, horas [inicio, fin) y vigencias solapadas, o mismo inicio (unicidad de tabla). */
  private void verificarSinSolapamiento(Datos d, Long excluirId) {
    List<Long> choques =
        repositorio.delDia(d.profesionalId(), d.dia()).stream()
            .filter(h -> excluirId == null || h.id() != excluirId)
            .filter(
                h ->
                    h.horaInicio().equals(d.inicio())
                        || (HorarioSolapamiento.horasSolapan(
                                h.horaInicio(), h.horaFin(), d.inicio(), d.fin())
                            && HorarioSolapamiento.vigenciasSolapan(
                                h.vigenteDesde(), h.vigenteHasta(), d.desde(), d.hasta())))
            .map(HorarioProfesional::id)
            .toList();
    if (!choques.isEmpty()) {
      throw solapado(choques);
    }
  }

  private static ConfiguracionConflictoException solapado(List<Long> ids) {
    return new ConfiguracionConflictoException(
        ConfiguracionConflictoException.HORARIO_SOLAPADO,
        "El horario se solapa con otro del mismo profesional.",
        ids);
  }

  private record Datos(
      long profesionalId,
      int dia,
      LocalTime inicio,
      LocalTime fin,
      LocalDate desde,
      LocalDate hasta) {}

  private static Datos validar(
      Long profesionalId,
      Integer diaSemana,
      String horaInicio,
      String horaFin,
      String vigenteDesde,
      String vigenteHasta) {
    if (profesionalId == null) {
      throw new ConfiguracionInvalidaException("El profesional es obligatorio.");
    }
    if (diaSemana == null || diaSemana < 0 || diaSemana > 6) {
      throw new ConfiguracionInvalidaException("El día de la semana debe estar entre 0 y 6.");
    }
    LocalTime inicio = hora(horaInicio, "hora_inicio");
    LocalTime fin = hora(horaFin, "hora_fin");
    if (!fin.isAfter(inicio)) {
      throw new ConfiguracionInvalidaException("hora_fin debe ser posterior a hora_inicio.");
    }
    LocalDate desde = fecha(vigenteDesde, "vigente_desde");
    LocalDate hasta = fecha(vigenteHasta, "vigente_hasta");
    if (desde != null && hasta != null && hasta.isBefore(desde)) {
      throw new ConfiguracionInvalidaException(
          "vigente_hasta no puede ser anterior a vigente_desde.");
    }
    return new Datos(profesionalId, diaSemana, inicio, fin, desde, hasta);
  }

  private static LocalTime hora(String valor, String campo) {
    if (valor == null || !HORA.matcher(valor).matches()) {
      throw new ConfiguracionInvalidaException(campo + " debe tener formato HH:MM.");
    }
    return LocalTime.parse(valor);
  }

  private static LocalDate fecha(String valor, String campo) {
    if (valor == null || valor.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(valor);
    } catch (DateTimeParseException e) {
      throw new ConfiguracionInvalidaException(campo + " debe tener formato AAAA-MM-DD.");
    }
  }

  private static Map<String, Object> snapshot(HorarioProfesional h) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("profesional_id", h.profesionalId());
    m.put("dia_semana", h.diaSemana());
    m.put("hora_inicio", h.horaInicio().toString());
    m.put("hora_fin", h.horaFin().toString());
    m.put("vigente_desde", h.vigenteDesde() == null ? null : h.vigenteDesde().toString());
    m.put("vigente_hasta", h.vigenteHasta() == null ? null : h.vigenteHasta().toString());
    return m;
  }
}
