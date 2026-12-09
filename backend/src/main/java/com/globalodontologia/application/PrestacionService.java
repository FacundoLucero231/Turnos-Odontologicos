package com.globalodontologia.application;

import com.globalodontologia.domain.ConfiguracionConflictoException;
import com.globalodontologia.domain.ConfiguracionInvalidaException;
import com.globalodontologia.domain.ConfiguracionNoEncontradaException;
import com.globalodontologia.domain.Prestacion;
import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.PrestacionRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de prestaciones (spec agenda-config, RN-02). La baja es lógica ({@code activa=false}).
 *
 * <p>Editar {@code duracion_min} no recalcula turnos ya creados: {@code fecha_hora_fin} se deriva
 * al crear el turno (C-10) y el histórico no se muta (design Risks).
 */
@Service
public class PrestacionService {

  private final PrestacionRepository repositorio;
  private final AuditService auditoria;

  public PrestacionService(PrestacionRepository repositorio, AuditService auditoria) {
    this.repositorio = repositorio;
    this.auditoria = auditoria;
  }

  @Transactional(readOnly = true)
  public List<Prestacion> listar(Boolean activa) {
    return repositorio.listar(activa);
  }

  @Transactional
  public Prestacion crear(
      String nombre,
      Integer duracionMin,
      BigDecimal precio,
      Boolean requierePresupuesto,
      Boolean activa,
      long usuarioId) {
    String limpio = validar(nombre, duracionMin, precio);
    verificarNombreLibre(limpio, null);
    boolean requiere = requierePresupuesto != null && requierePresupuesto;
    boolean activaFinal = activa == null || activa;
    long id;
    try {
      id = repositorio.insertar(limpio, duracionMin, precio, requiere, activaFinal);
    } catch (DuplicateKeyException e) {
      throw duplicada(limpio);
    }
    Prestacion creada = repositorio.buscar(id).orElseThrow();
    auditoria.auditarConfiguracion(
        AuditService.ACCION_CONFIG_ALTA,
        AuditService.RECURSO_PRESTACION,
        id,
        usuarioId,
        Map.of("despues", snapshot(creada)));
    return creada;
  }

  @Transactional
  public Prestacion editar(
      long id,
      String nombre,
      Integer duracionMin,
      BigDecimal precio,
      Boolean requierePresupuesto,
      Boolean activa,
      long usuarioId) {
    Prestacion actual =
        repositorio
            .buscar(id)
            .orElseThrow(() -> new ConfiguracionNoEncontradaException("Prestación inexistente."));
    String limpio = validar(nombre, duracionMin, precio);
    verificarNombreLibre(limpio, id);
    boolean requiere =
        requierePresupuesto == null ? actual.requierePresupuesto() : requierePresupuesto;
    boolean activaFinal = activa == null ? actual.activa() : activa;
    try {
      repositorio.actualizar(id, limpio, duracionMin, precio, requiere, activaFinal);
    } catch (DuplicateKeyException e) {
      throw duplicada(limpio);
    }
    Prestacion nueva = repositorio.buscar(id).orElseThrow();
    Map<String, Object> detalle = new LinkedHashMap<>();
    detalle.put("antes", snapshot(actual));
    detalle.put("despues", snapshot(nueva));
    auditoria.auditarConfiguracion(
        AuditService.ACCION_CONFIG_EDITA, AuditService.RECURSO_PRESTACION, id, usuarioId, detalle);
    return nueva;
  }

  private static String validar(String nombre, Integer duracionMin, BigDecimal precio) {
    if (nombre == null || nombre.isBlank()) {
      throw new ConfiguracionInvalidaException("El nombre de la prestación es obligatorio.");
    }
    if (duracionMin == null || duracionMin <= 0) {
      throw new ConfiguracionInvalidaException("La duración debe ser mayor que 0 minutos.");
    }
    if (precio != null && precio.signum() < 0) {
      throw new ConfiguracionInvalidaException("El precio no puede ser negativo.");
    }
    return nombre.strip();
  }

  private void verificarNombreLibre(String nombre, Long excluirId) {
    if (repositorio.existeNombre(nombre, excluirId)) {
      throw duplicada(nombre);
    }
  }

  private static ConfiguracionConflictoException duplicada(String nombre) {
    return new ConfiguracionConflictoException(
        ConfiguracionConflictoException.PRESTACION_DUPLICADA,
        "Ya existe una prestación con el nombre indicado.",
        List.of());
  }

  private static Map<String, Object> snapshot(Prestacion p) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("nombre", p.nombre());
    m.put("duracion_min", p.duracionMin());
    m.put("precio", p.precio());
    m.put("requiere_presupuesto", p.requierePresupuesto());
    m.put("activa", p.activa());
    return m;
  }
}
