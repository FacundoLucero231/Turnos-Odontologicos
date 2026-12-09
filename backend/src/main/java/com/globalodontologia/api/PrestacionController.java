package com.globalodontologia.api;

import com.globalodontologia.application.PrestacionService;
import com.globalodontologia.domain.UsuarioSesion;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catálogo de prestaciones (spec agenda-config). La autorización (lectura ADMIN/ASISTENTE,
 * escritura solo ADMIN) la resuelve el filtro RBAC antes de llegar aquí (design D3).
 */
@RestController
@RequestMapping("/api/prestaciones")
public class PrestacionController {

  private final PrestacionService servicio;

  public PrestacionController(PrestacionService servicio) {
    this.servicio = servicio;
  }

  @GetMapping
  public List<PrestacionResponse> listar(
      @RequestParam(name = "activa", required = false) Boolean activa) {
    return servicio.listar(activa).stream().map(PrestacionResponse::desde).toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public PrestacionResponse crear(@RequestBody PrestacionRequest r, Authentication auth) {
    return PrestacionResponse.desde(
        servicio.crear(
            r.nombre(),
            r.duracionMin(),
            r.precio(),
            r.requierePresupuesto(),
            r.activa(),
            usuarioId(auth)));
  }

  @PutMapping("/{id}")
  public PrestacionResponse editar(
      @PathVariable long id, @RequestBody PrestacionRequest r, Authentication auth) {
    return PrestacionResponse.desde(
        servicio.editar(
            id,
            r.nombre(),
            r.duracionMin(),
            r.precio(),
            r.requierePresupuesto(),
            r.activa(),
            usuarioId(auth)));
  }

  static long usuarioId(Authentication auth) {
    return ((UsuarioSesion) auth.getPrincipal()).id();
  }
}
