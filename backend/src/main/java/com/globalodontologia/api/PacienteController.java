package com.globalodontologia.api;

import com.globalodontologia.application.PacienteService;
import com.globalodontologia.application.PacienteService.ResultadoAlta;
import com.globalodontologia.domain.ConsentimientoVigente;
import com.globalodontologia.domain.PacienteResumen;
import com.globalodontologia.domain.Pagina;
import com.globalodontologia.domain.UsuarioSesion;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API REST de pacientes (C-05, design D12): búsqueda, alta idempotente, detalle, rectificación,
 * baja lógica, reactivación y texto de consentimiento vigente. La autorización la resuelve el
 * filtro RBAC (recurso {@code PACIENTE}); aquí solo se orquesta.
 */
@RestController
@RequestMapping("/api/pacientes")
public class PacienteController {

  private final PacienteService servicio;

  public PacienteController(PacienteService servicio) {
    this.servicio = servicio;
  }

  @GetMapping
  public Pagina<PacienteResumen> buscar(
      @RequestParam(name = "buscar", required = false) String buscar,
      @RequestParam(name = "pagina", defaultValue = "0") int pagina,
      @RequestParam(name = "tamano", required = false) Integer tamano,
      @RequestParam(name = "incluirInactivos", defaultValue = "false") boolean incluirInactivos,
      Authentication auth,
      HttpServletRequest request) {
    return servicio.buscar(
        usuarioId(auth), request.getRemoteAddr(), buscar, incluirInactivos, pagina, tamano);
  }

  @GetMapping("/consentimiento-vigente")
  public ConsentimientoVigente consentimientoVigente() {
    return servicio.consentimientoVigente();
  }

  @PostMapping
  public ResponseEntity<PacienteDetalleResponse> crear(
      @RequestBody PacienteRequest body, Authentication auth, HttpServletRequest request) {
    ResultadoAlta resultado =
        servicio.crear(
            usuarioId(auth), request.getRemoteAddr(), body.claveExterna(), body.aEntrada());
    HttpStatus estado = resultado.duplicado() ? HttpStatus.OK : HttpStatus.CREATED;
    return ResponseEntity.status(estado)
        .body(PacienteDetalleResponse.desde(resultado.paciente(), resultado.duplicado()));
  }

  @GetMapping("/{id:\\d+}")
  public PacienteDetalleResponse detalle(
      @PathVariable long id, Authentication auth, HttpServletRequest request) {
    return PacienteDetalleResponse.desde(
        servicio.obtener(usuarioId(auth), request.getRemoteAddr(), id), null);
  }

  @PutMapping("/{id:\\d+}")
  public PacienteDetalleResponse actualizar(
      @PathVariable long id,
      @RequestBody PacienteRequest body,
      Authentication auth,
      HttpServletRequest request) {
    return PacienteDetalleResponse.desde(
        servicio.actualizar(usuarioId(auth), request.getRemoteAddr(), id, body.aEntrada()), null);
  }

  @DeleteMapping("/{id:\\d+}")
  public ResponseEntity<Void> baja(
      @PathVariable long id, Authentication auth, HttpServletRequest request) {
    servicio.darDeBaja(usuarioId(auth), request.getRemoteAddr(), id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id:\\d+}/reactivar")
  public PacienteDetalleResponse reactivar(
      @PathVariable long id, Authentication auth, HttpServletRequest request) {
    return PacienteDetalleResponse.desde(
        servicio.reactivar(usuarioId(auth), request.getRemoteAddr(), id), null);
  }

  private static Long usuarioId(Authentication auth) {
    return ((UsuarioSesion) auth.getPrincipal()).id();
  }
}
