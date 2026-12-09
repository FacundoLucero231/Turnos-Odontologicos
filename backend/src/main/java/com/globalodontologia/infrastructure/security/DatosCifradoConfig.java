package com.globalodontologia.infrastructure.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registra las claves validadas (fail-fast) y el {@link CifradorDatos} único de la app. */
@Configuration
@EnableConfigurationProperties(DatosCifradoProperties.class)
public class DatosCifradoConfig {

  @Bean
  public CifradorDatos cifradorDatos(DatosCifradoProperties propiedades) {
    return new CifradorDatos(propiedades.claveBytes(), propiedades.claveHmacBytes());
  }
}
