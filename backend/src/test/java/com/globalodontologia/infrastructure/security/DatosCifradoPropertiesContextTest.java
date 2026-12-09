package com.globalodontologia.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/**
 * Tarea 3.3 (design D4): validación fail-fast de las claves de cifrado. Se usa {@link
 * ApplicationContextRunner} (sin base de datos) para aislar el binding de {@code
 * app.datos.cifrado.*}.
 */
class DatosCifradoPropertiesContextTest {

  @Configuration
  @EnableConfigurationProperties(DatosCifradoProperties.class)
  static class Config {}

  private static String b64(int bytes) {
    return Base64.getEncoder().encodeToString(new byte[bytes]);
  }

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Config.class);

  @Test
  void contextoLevantaConClavesValidas() {
    runner
        .withPropertyValues(
            "app.datos.cifrado.clave=" + b64(32), "app.datos.cifrado.clave-hmac=" + b64(32))
        .run(
            ctx -> {
              assertThat(ctx).hasNotFailed();
              DatosCifradoProperties props = ctx.getBean(DatosCifradoProperties.class);
              assertThat(props.claveBytes()).hasSize(32);
              assertThat(props.claveHmacBytes()).hasSize(32);
            });
  }

  @Test
  void contextoLevantaConClaveHmacMasLargaDe32Bytes() {
    runner
        .withPropertyValues(
            "app.datos.cifrado.clave=" + b64(32), "app.datos.cifrado.clave-hmac=" + b64(48))
        .run(ctx -> assertThat(ctx).hasNotFailed());
  }

  @Test
  void fallaSinClaveNombrandoLaPropiedad() {
    runner
        .withPropertyValues("app.datos.cifrado.clave-hmac=" + b64(32))
        .run(
            ctx -> {
              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasStackTraceContaining("clave");
            });
  }

  @Test
  void fallaSinClaveHmacNombrandoLaPropiedad() {
    runner
        .withPropertyValues("app.datos.cifrado.clave=" + b64(32))
        .run(
            ctx -> {
              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasStackTraceContaining("clave-hmac");
            });
  }

  @Test
  void fallaConClaveNoBase64() {
    runner
        .withPropertyValues(
            "app.datos.cifrado.clave=esto no es base64!!",
            "app.datos.cifrado.clave-hmac=" + b64(32))
        .run(
            ctx -> {
              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasStackTraceContaining("Base64");
            });
  }

  @Test
  void fallaConClaveDeLongitudDistintaDe32Bytes() {
    runner
        .withPropertyValues(
            "app.datos.cifrado.clave=" + b64(16), "app.datos.cifrado.clave-hmac=" + b64(32))
        .run(
            ctx -> {
              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasStackTraceContaining("32 bytes");
            });
  }

  @Test
  void fallaConClaveHmacDeMenosDe32Bytes() {
    runner
        .withPropertyValues(
            "app.datos.cifrado.clave=" + b64(32), "app.datos.cifrado.clave-hmac=" + b64(16))
        .run(ctx -> assertThat(ctx).hasFailed());
  }

  /** Carga el application.yml PRINCIPAL (no el de test) para probar el binding de producción. */
  private ApplicationContextRunner runnerConYmlPrincipal() {
    return new ApplicationContextRunner()
        .withUserConfiguration(Config.class)
        .withInitializer(
            ctx -> {
              // Hermético: ignora las variables de entorno reales de la máquina/CI
              ctx.getEnvironment()
                  .getPropertySources()
                  .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
              try {
                List<PropertySource<?>> fuentes =
                    new YamlPropertySourceLoader()
                        .load("main", new ClassPathResource("application.yml"));
                fuentes.forEach(f -> ctx.getEnvironment().getPropertySources().addFirst(f));
              } catch (IOException e) {
                throw new UncheckedIOException(e);
              }
            });
  }

  /** Spec deployment «Claves de cifrado de datos requeridas»: sin env var, no arranca. */
  @Test
  void configuracionPrincipalSinVariablesDeEntornoNoArranca() {
    runnerConYmlPrincipal()
        .run(
            ctx -> {
              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasStackTraceContaining("DATA_ENCRYPTION_KEY");
            });
  }

  @Test
  void configuracionPrincipalSoloSinClaveHmacNoArranca() {
    runnerConYmlPrincipal()
        .withSystemProperties("DATA_ENCRYPTION_KEY=" + b64(32))
        .run(
            ctx -> {
              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasStackTraceContaining("DATA_HMAC_KEY");
            });
  }

  /** Las variables de entorno se ligan a app.datos.cifrado.* desde el yml principal. */
  @Test
  void configuracionPrincipalLigaLasVariablesDeEntorno() {
    runnerConYmlPrincipal()
        .withSystemProperties("DATA_ENCRYPTION_KEY=" + b64(32), "DATA_HMAC_KEY=" + b64(32))
        .run(ctx -> assertThat(ctx).hasNotFailed());
  }
}
