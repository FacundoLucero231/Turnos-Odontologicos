package com.globalodontologia.api;

import com.globalodontologia.application.ParametroService;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Parámetros operativos vigentes y su cambio versionado (spec agenda-config); solo ADMIN. */
@RestController
@RequestMapping("/api/parametros")
public class ParametroController {

  private final ParametroService servicio;

  public ParametroController(ParametroService servicio) {
    this.servicio = servicio;
  }

  @GetMapping
  public Map<String, String> vigentes() {
    return servicio.vigentes();
  }

  @PutMapping("/{clave}")
  public ParametroResponse cambiar(
      @PathVariable String clave, @RequestBody ParametroRequest r, Authentication auth) {
    return ParametroResponse.desde(
        servicio.cambiar(clave, r.valor(), PrestacionController.usuarioId(auth)));
  }
}
