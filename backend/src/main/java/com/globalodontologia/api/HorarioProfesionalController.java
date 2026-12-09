package com.globalodontologia.api;

import com.globalodontologia.application.HorarioProfesionalService;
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

/** Horarios de profesional con vigencia (spec agenda-config); solo ADMIN vía el filtro RBAC. */
@RestController
@RequestMapping("/api/horarios")
public class HorarioProfesionalController {

  private final HorarioProfesionalService servicio;

  public HorarioProfesionalController(HorarioProfesionalService servicio) {
    this.servicio = servicio;
  }

  @GetMapping
  public List<HorarioResponse> listar(
      @RequestParam(name = "profesional_id", required = false) Long profesionalId) {
    return servicio.listar(profesionalId).stream().map(HorarioResponse::desde).toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public HorarioResponse crear(@RequestBody HorarioRequest r, Authentication auth) {
    return HorarioResponse.desde(
        servicio.crear(
            r.profesionalId(),
            r.diaSemana(),
            r.horaInicio(),
            r.horaFin(),
            r.vigenteDesde(),
            r.vigenteHasta(),
            PrestacionController.usuarioId(auth)));
  }

  @PutMapping("/{id}")
  public HorarioResponse editar(
      @PathVariable long id, @RequestBody HorarioRequest r, Authentication auth) {
    return HorarioResponse.desde(
        servicio.editar(
            id,
            r.profesionalId(),
            r.diaSemana(),
            r.horaInicio(),
            r.horaFin(),
            r.vigenteDesde(),
            r.vigenteHasta(),
            PrestacionController.usuarioId(auth)));
  }
}
