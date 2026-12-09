package com.globalodontologia.application;

import com.globalodontologia.domain.BloqueoAgenda;
import com.globalodontologia.domain.DatosTurnoInvalidosException;
import com.globalodontologia.domain.ReferenciaTurnoNoEncontradaException;
import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.BloqueoAgendaRepository;
import com.globalodontologia.infrastructure.persistence.TurnoRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Bloqueos de agenda (C-10 tasks 4.3/4.4, RN-03): un bloqueo solo restringe reservas futuras, nunca
 * toca turnos existentes. La restricción a ADMIN la aplica el controller vía {@link
 * AutorizacionService}.
 */
@Service
public class BloqueoService {

  /** Datos de alta ya recibidos del cliente (sin validar). */
  public record CrearBloqueo(
      Long profesionalId, String fecha, String horaInicio, String horaFin, String motivo) {}

  private final BloqueoAgendaRepository repo;
  private final TurnoRepository turnos;
  private final AuditService auditoria;
  private final TransactionTemplate tx;

  public BloqueoService(
      BloqueoAgendaRepository repo,
      TurnoRepository turnos,
      AuditService auditoria,
      PlatformTransactionManager tm) {
    this.repo = repo;
    this.turnos = turnos;
    this.auditoria = auditoria;
    this.tx = new TransactionTemplate(tm);
  }

  public BloqueoAgenda crear(Long usuarioId, String ip, CrearBloqueo d) {
    List<String> invalidos = new ArrayList<>();
    if (d.profesionalId() == null) {
      invalidos.add("profesional_id");
    }
    LocalDate fecha = parseFecha(d.fecha(), "fecha", invalidos);
    LocalTime desde = parseHora(d.horaInicio(), "hora_inicio", invalidos);
    LocalTime hasta = parseHora(d.horaFin(), "hora_fin", invalidos);
    if (desde != null && hasta != null && !hasta.isAfter(desde)) {
      invalidos.add("hora_fin");
    }
    if (!invalidos.isEmpty()) {
      throw new DatosTurnoInvalidosException(invalidos);
    }
    return tx.execute(
        estado -> {
          if (!turnos.profesionalActivo(d.profesionalId())) {
            throw new ReferenciaTurnoNoEncontradaException(
                "PROFESIONAL_NO_ENCONTRADO", "El profesional no existe o no está activo.");
          }
          BloqueoAgenda b =
              repo.insertar(d.profesionalId(), fecha, desde, hasta, d.motivo(), usuarioId);
          Map<String, Object> detalle = new LinkedHashMap<>();
          detalle.put("profesional_id", b.profesionalId());
          detalle.put("fecha", b.fecha().toString());
          detalle.put("hora_inicio", b.horaInicio().toString());
          detalle.put("hora_fin", b.horaFin().toString());
          detalle.put("motivo", b.motivo());
          auditoria.auditarBloqueoAlta(b.id(), usuarioId, ip, detalle);
          return b;
        });
  }

  public List<BloqueoAgenda> listar(String fecha, Long profesionalId) {
    List<String> invalidos = new ArrayList<>();
    LocalDate dia = null;
    if (fecha != null && !fecha.isBlank()) {
      dia = parseFecha(fecha, "fecha", invalidos);
    }
    if (!invalidos.isEmpty()) {
      throw new DatosTurnoInvalidosException(invalidos);
    }
    return repo.listar(dia, profesionalId);
  }

  private static LocalDate parseFecha(String valor, String campo, List<String> invalidos) {
    try {
      if (valor == null || valor.isBlank()) {
        throw new DateTimeParseException("vacío", "", 0);
      }
      return LocalDate.parse(valor.trim());
    } catch (DateTimeParseException e) {
      invalidos.add(campo);
      return null;
    }
  }

  private static LocalTime parseHora(String valor, String campo, List<String> invalidos) {
    try {
      if (valor == null || valor.isBlank()) {
        throw new DateTimeParseException("vacío", "", 0);
      }
      return LocalTime.parse(valor.trim());
    } catch (DateTimeParseException e) {
      invalidos.add(campo);
      return null;
    }
  }
}
