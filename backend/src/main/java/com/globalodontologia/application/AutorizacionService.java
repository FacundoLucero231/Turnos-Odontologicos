package com.globalodontologia.application;

import com.globalodontologia.domain.AccesoDenegadoException;
import com.globalodontologia.domain.Rol;
import com.globalodontologia.domain.UsuarioSesion;
import com.globalodontologia.infrastructure.persistence.AuditoriaAuthRepository;
import org.springframework.stereotype.Service;

/**
 * Estrechamientos de rol que la matriz RBAC no expresa (C-10 design D2): sobreturno y bloqueos son
 * solo ADMIN aunque el recurso Turno sea CRU para el Asistente. Es más restrictivo que la matriz,
 * nunca más permisivo (regla dura 5); el intento queda auditado como {@code ACCESO_DENEGADO}.
 */
@Service
public class AutorizacionService {

  private final AuditoriaAuthRepository auditoria;

  public AutorizacionService(AuditoriaAuthRepository auditoria) {
    this.auditoria = auditoria;
  }

  /**
   * @throws AccesoDenegadoException si el usuario no es ADMIN (tras auditar el intento)
   */
  public void requerirAdmin(UsuarioSesion usuario, String ip, String uri, String operacion) {
    if (usuario != null && usuario.rol() == Rol.ADMIN) {
      return;
    }
    auditoria.registrarAccesoDenegado(
        "TURNO",
        usuario == null ? null : usuario.id(),
        usuario == null ? null : usuario.email(),
        ip,
        uri);
    throw new AccesoDenegadoException(operacion + " es exclusivo del administrador.");
  }
}
