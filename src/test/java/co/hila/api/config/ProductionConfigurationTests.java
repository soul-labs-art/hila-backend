package co.hila.api.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionConfigurationTests {
  private final ApplicationConfiguration config = new ApplicationConfiguration();
  private static final String TEST_KEY = "test-only-key-with-more-than-32-characters";

  @Test
  void productionRejectsPilotPolicyAndMissingPublicationDate() {
    MockEnvironment env = configuredProduction();
    env.setProperty("hila.policy.version", " Piloto-1 ");
    assertThatThrownBy(() -> config.bootstrap(null, env, "", TEST_KEY).run(null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("published policy texts");

    env.setProperty("hila.policy.version", "2026.1");
    env.setProperty("hila.policy.published-at", "");
    assertThatThrownBy(() -> config.bootstrap(null, env, "", TEST_KEY).run(null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("publication date");
  }

  @Test
  void productionAcceptsConfiguredPolicyAndDevelopmentCanKeepItsDefaults() {
    assertThatCode(() -> config.bootstrap(null, configuredProduction(), "", TEST_KEY).run(null))
        .doesNotThrowAnyException();
    assertThatCode(() -> config.bootstrap(null, new MockEnvironment(), "", "").run(null))
        .doesNotThrowAnyException();
  }

  private MockEnvironment configuredProduction() {
    MockEnvironment env =
        new MockEnvironment()
            .withProperty("hila.policy.version", "2026.1")
            .withProperty("hila.policy.content", "Texto de la política para esta prueba.")
            .withProperty("hila.policy.alerts-content", "Texto de avisos para esta prueba.")
            .withProperty("hila.policy.published-at", "2026-01-01T00:00:00Z")
            .withProperty("hila.storage.provider", "r2");
    env.setActiveProfiles("prod");
    return env;
  }
}
