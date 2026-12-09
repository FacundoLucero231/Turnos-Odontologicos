package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.AutorizacionService;
import com.globalodontologia.application.TurnoService;
import com.globalodontologia.application.TurnoService.ResultadoAlta;
import com.globalodontologia.domain.DatosTurnoInvalidosException;
import com.globalodontologia.domain.PrestacionAgenda;
import com.globalodontologia.domain.ProfesionalAgenda;
import com.globalodontologia.domain.TurnoRegistrado;
import com.globalodontologia.domain.UsuarioSesion;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API REST de agenda (C-10, tramo mínimo): agenda del día, disponibilidad, alta idempotente y
 * catálogos de lectura. La autorización la resuelve el filtro RBAC (recurso {@code TURNO}).
 */
@RestController
@RequestMapping("/api/turnos")
public class TurnoController {

  /** Prestación del catálogo (JSON {@code snake_case}). */
  public record PrestacionDto(
      long id,
      String nombre,
      @JsonProperty("duracion_min") int duracionMin,
      BigDecimal precio,
      @JsonProperty("requiere_presupuesto") boolean requierePresupuesto) {}

  private final TurnoService servicio;
  private final AutorizacionService autorizacion;

  public TurnoController(TurnoService servicio, AutorizacionService autorizacion) {
    this.servicio = servicio;
    this.autorizacion = autorizacion;
  }

  @GetMapping
  public List<TurnoResponse> agenda(
      @RequestParam(name = "fecha", required = false) String fecha,
      @RequestParam(name = "profesional_id", required = false) String profesionalId,
      @RequestParam(name = "vista", required = false) String vista) {
    return servicio.agenda(fecha, idOpcional(profesionalId), vista).stream()
        .map(t -> TurnoResponse.desde(t, null))
        .toList();
  }

  @GetMapping("/disponibilidad")
  public DisponibilidadResponse disponibilidad(
      @RequestParam(name = "fecha", required = false) String fecha,
      @RequestParam(name = "profesional_id", required = false) String profesionalId,
      @RequestParam(name = "prestacion_id", required = false) String prestacionId) {
    return DisponibilidadResponse.desde(
        servicio.disponibilidad(fecha, idOpcional(profesionalId), idOpcional(prestacionId)));
  }

  @GetMapping("/profesionales")
  public List<ProfesionalAgenda> profesionales() {
    return servicio.profesionales();
  }

  @GetMapping("/prestaciones")
  public List<PrestacionDto> prestaciones() {
    return servicio.prestaciones().stream().map(TurnoController::dto).toList();
  }

  @PostMapping
  public ResponseEntity<TurnoResponse> crear(
      @RequestBody TurnoRequest body, Authentication auth, HttpServletRequest request) {
    if (Boolean.TRUE.equals(body.sobreturno())) {
      // D2: el sobreturno se estrecha a ADMIN antes de tocar la base
      autorizacion.requerirAdmin(
          (UsuarioSesion) auth.getPrincipal(),
          request.getRemoteAddr(),
          request.getRequestURI(),
          "El sobreturno");
    }
    ResultadoAlta r = servicio.crear(usuarioId(auth), request.getRemoteAddr(), body.aEntrada());
    return respuestaAlta(r);
  }

  @PatchMapping("/{id}/estado")
  public TurnoResponse cambiarEstado(
      @PathVariable("id") long id, @RequestBody EstadoRequest body, Authentication auth) {
    TurnoRegistrado t = servicio.cambiarEstado(usuarioId(auth), id, body.estado());
    return TurnoResponse.desde(t, null);
  }

  @PostMapping("/{id}/reprogramar")
  public ResponseEntity<TurnoResponse> reprogramar(
      @PathVariable("id") long id,
      @RequestBody ReprogramarRequest body,
      Authentication auth,
      HttpServletRequest request) {
    return respuestaAlta(
        servicio.reprogramar(usuarioId(auth), request.getRemoteAddr(), id, body.aEntrada()));
  }

  private static ResponseEntity<TurnoResponse> respuestaAlta(ResultadoAlta r) {
    HttpStatus estado = r.duplicado() ? HttpStatus.OK : HttpStatus.CREATED;
    return ResponseEntity.status(estado).body(TurnoResponse.desde(r.turno(), r.duplicado()));
  }

  private static PrestacionDto dto(PrestacionAgenda p) {
    return new PrestacionDto(
        p.id(), p.nombre(), p.duracionMin(), p.precio(), p.requierePresupuesto());
  }

  private static Long idOpcional(String valor) {
    if (valor == null || valor.isBlank()) {
      return null;
    }
    try {
      return Long.valueOf(valor.trim());
    } catch (NumberFormatException e) {
      throw new DatosTurnoInvalidosException(List.of("id"));
    }
  }

  private static Long usuarioId(Authentication auth) {
    return ((UsuarioSesion) auth.getPrincipal()).id();
  }
}
