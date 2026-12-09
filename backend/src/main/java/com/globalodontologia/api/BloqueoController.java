package com.globalodontologia.api;

import com.globalodontologia.application.AutorizacionService;
import com.globalodontologia.application.BloqueoService;
import com.globalodontologia.domain.DatosTurnoInvalidosException;
import com.globalodontologia.domain.UsuarioSesion;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bloqueos de agenda (C-10): el filtro RBAC los ampara en el recurso Turno y {@link
 * AutorizacionService} los estrecha a ADMIN en el servidor (design D2).
 */
@RestController
@RequestMapping("/api/bloqueos")
public class BloqueoController {

  private final BloqueoService servicio;
  private final AutorizacionService autorizacion;

  public BloqueoController(BloqueoService servicio, AutorizacionService autorizacion) {
    this.servicio = servicio;
    this.autorizacion = autorizacion;
  }

  @PostMapping
  public ResponseEntity<BloqueoResponse> crear(
      @RequestBody BloqueoRequest body, Authentication auth, HttpServletRequest request) {
    UsuarioSesion usuario = (UsuarioSesion) auth.getPrincipal();
    autorizacion.requerirAdmin(
        usuario, request.getRemoteAddr(), request.getRequestURI(), "Crear bloqueos de agenda");
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            BloqueoResponse.desde(
                servicio.crear(usuario.id(), request.getRemoteAddr(), body.aEntrada())));
  }

  @GetMapping
  public List<BloqueoResponse> listar(
      @RequestParam(name = "fecha", required = false) String fecha,
      @RequestParam(name = "profesional_id", required = false) String profesionalId,
      Authentication auth,
      HttpServletRequest request) {
    autorizacion.requerirAdmin(
        (UsuarioSesion) auth.getPrincipal(),
        request.getRemoteAddr(),
        request.getRequestURI(),
        "Consultar bloqueos de agenda");
    Long prof = null;
    if (profesionalId != null && !profesionalId.isBlank()) {
      try {
        prof = Long.valueOf(profesionalId.trim());
      } catch (NumberFormatException e) {
        throw new DatosTurnoInvalidosException(List.of("profesional_id"));
      }
    }
    return servicio.listar(fecha, prof).stream().map(BloqueoResponse::desde).toList();
  }
}
