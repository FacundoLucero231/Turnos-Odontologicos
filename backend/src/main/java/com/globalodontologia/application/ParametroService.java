package com.globalodontologia.application;

import com.globalodontologia.domain.ParametroValidador;
import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.ParametroRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Parámetros operativos de agenda y recordatorios (spec agenda-config, RN-05/RN-14, PQ-07): lectura
 * de las versiones vigentes y escritura versionada por clave dentro del catálogo cerrado.
 */
@Service
public class ParametroService {

  /** Resultado de una escritura: clave, valor y versión creada. */
  public record Version(String clave, String valor, int version) {}

  private final ParametroRepository repositorio;
  private final AuditService auditoria;

  public ParametroService(ParametroRepository repositorio, AuditService auditoria) {
    this.repositorio = repositorio;
    this.auditoria = auditoria;
  }

  /** Valores vigentes de las claves operativas (excluye el texto legal de consentimiento). */
  @Transactional(readOnly = true)
  public Map<String, String> vigentes() {
    Map<String, String> resultado = new LinkedHashMap<>();
    repositorio
        .vigentes()
        .forEach(
            (clave, valor) -> {
              if (ParametroValidador.claves().contains(clave)) {
                resultado.put(clave, valor);
              }
            });
    return resultado;
  }

  @Transactional
  public Version cambiar(String clave, String valor, long usuarioId) {
    ParametroValidador.validar(clave, valor);
    String anterior = repositorio.valorVigente(clave);
    int version = repositorio.nuevaVersion(clave, valor);
    Map<String, Object> detalle = new LinkedHashMap<>();
    detalle.put("clave", clave);
    detalle.put("version", version);
    detalle.put("antes", anterior);
    detalle.put("despues", valor);
    auditoria.auditarConfiguracion(
        AuditService.ACCION_CONFIG_EDITA, AuditService.RECURSO_PARAMETRO, null, usuarioId, detalle);
    return new Version(clave, valor, version);
  }
}
