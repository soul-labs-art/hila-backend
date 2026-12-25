package co.hila.api.config;

import co.hila.api.shared.Database;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
public class ApplicationConfiguration {
  @Bean
  @Profile("prod")
  @org.springframework.core.annotation.Order(100)
  ApplicationRunner archivePolicies(Database db, co.hila.api.identity.IdentityService identity,
      @Value("${hila.policy.published-at}") String publishedAt) {
    return args -> {
      var date = java.sql.Timestamp.from(java.time.Instant.parse(publishedAt.strip()));
      int saved = db.jdbc.update("""
          INSERT INTO policy_publications(version,content,alerts_content,published_at) VALUES (?,?,?,?)
          ON CONFLICT(version) DO UPDATE SET version=excluded.version
          WHERE policy_publications.content=excluded.content
            AND policy_publications.alerts_content=excluded.alerts_content
            AND policy_publications.published_at=excluded.published_at
          """, identity.policyVersion(), identity.policyContent(), identity.alertsContent(), date);
      if (saved == 0) throw new IllegalStateException("Policy changed without a new version.");
    };
  }

  @Configuration
  @EnableScheduling
  @ConditionalOnWebApplication
  static class WebScheduling {}

  @Bean
  @org.springframework.core.annotation.Order(10)
  ApplicationRunner bootstrap(
      Database db,
      Environment env,
      @Value("${hila.admin-bootstrap.email:}") String email,
      @Value("${hila.outbox-key}") String key) {
    return args -> {
      if (env.matchesProfiles("prod")) {
        String version = env.getProperty("hila.policy.version", "").strip().toLowerCase(Locale.ROOT);
        String policy = env.getProperty("hila.policy.content", "").strip().toLowerCase(Locale.ROOT);
        String alerts =
            env.getProperty("hila.policy.alerts-content", "").strip().toLowerCase(Locale.ROOT);
        if (version.isEmpty() || version.length() > 40
            || version.startsWith("dev")
            || version.matches("(test|demo|mock|pilot|piloto)([-_. ].*)?")
            || policy.isEmpty()
            || policy.startsWith("entorno local")
            || alerts.isEmpty()
            || policy.contains("[responsable") || policy.contains("borrador para revisión")
            || policy.contains("pendiente de revisión") || alerts.contains("[responsable")
            || alerts.startsWith("avisos del entorno")
            || env.getProperty("hila.policy.published-at", "").isBlank())
          throw new IllegalStateException(
              "Production requires published policy texts, a release version and a publication date.");
        if (key.strip().length() < 32
            || key.equals("development-only-replace-before-real-data")
            || !env.getProperty("hila.storage.provider", "local").equals("r2"))
          throw new IllegalStateException("Production requires an encryption key and R2 storage.");
      }
      if (!email.isBlank()) {
        var users =
            db.jdbc.queryForList(
                "SELECT id FROM users WHERE lower(email)=? AND status='ACTIVE'",
                email.trim().toLowerCase(java.util.Locale.ROOT));
        if (users.size() != 1)
          throw new IllegalStateException("Bootstrap requires an existing verified account.");
        db.jdbc.update(
            "INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE scope='PLATFORM'"
                + " AND code='ADMIN' ON CONFLICT DO NOTHING",
            users.get(0).get("id"));
        db.audit(
            (java.util.UUID) users.get(0).get("id"),
            "ADMIN_GRANTED",
            "USER",
            (java.util.UUID) users.get(0).get("id"));
      }
    };
  }
}
