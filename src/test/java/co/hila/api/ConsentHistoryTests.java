package co.hila.api;

import static org.junit.jupiter.api.Assertions.*;

import co.hila.api.identity.IdentityService;
import co.hila.api.profiles.ProfileController;
import co.hila.api.profiles.ProfileService;
import co.hila.api.shared.Database;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;

@SpringBootTest(properties = "hila.outbox-delay=3600000")
class ConsentHistoryTests {
  private static final String PASSWORD = "test-password-for-hila-123";

  @Autowired Database db;
  @Autowired IdentityService identity;
  @Autowired ProfileService profiles;

  @Test
  void opportunityAlertTogglesAppendImmutableEvidenceIncludingRepeatedRequests() {
    String email = "consent-history-" + UUID.randomUUID() + "@example.test";
    identity.register("Consent history", email, PASSWORD, true, identity.policyVersion());
    String encryptedToken = (String) db.one(
        "SELECT payload->>'encryptedToken' AS token FROM email_outbox "
            + "WHERE recipient_email=? AND template_key='EMAIL_VERIFICATION'",
        email).get("token");
    identity.consume(identity.decrypt(encryptedToken), "EMAIL_VERIFICATION", null);
    UUID user = (UUID) db.one("SELECT id FROM users WHERE email=?", email).get("id");
    profiles.saveProfile(user, new ProfileController.ProfileWrite(
        "Volunteer profile", "Teacher", null, "REMOTE"));
    String version = identity.policyVersion();

    profiles.alerts(user, new ProfileController.Alerts(true, version));
    profiles.alerts(user, new ProfileController.Alerts(true, version));
    profiles.alerts(user, new ProfileController.Alerts(false, version));
    profiles.alerts(user, new ProfileController.Alerts(false, version));
    profiles.alerts(user, new ProfileController.Alerts(true, version));

    var events = db.jdbc.queryForList(
        "SELECT user_id,actor_id,previous_enabled,enabled,previous_document_version,"
            + "document_version,occurred_at FROM consent_history WHERE user_id=? "
            + "ORDER BY occurred_at,id",
        user);
    assertEquals(3, events.size());
    assertEquals(user, events.get(0).get("user_id"));
    assertEquals(user, events.get(0).get("actor_id"));
    assertEquals(false, events.get(0).get("previous_enabled"));
    assertEquals(true, events.get(0).get("enabled"));
    assertNull(events.get(0).get("previous_document_version"));
    assertEquals(version, events.get(0).get("document_version"));
    assertEquals(true, events.get(1).get("previous_enabled"));
    assertEquals(false, events.get(1).get("enabled"));
    assertEquals(version, events.get(1).get("previous_document_version"));
    assertEquals(version, events.get(1).get("document_version"));
    assertEquals(false, events.get(2).get("previous_enabled"));
    assertEquals(true, events.get(2).get("enabled"));
    assertNotNull(events.get(2).get("occurred_at"));
    assertThrows(
        DataAccessException.class,
        () -> db.jdbc.update("DELETE FROM consent_history WHERE user_id=?", user));
    assertEquals(3, db.jdbc.queryForObject(
        "SELECT count(*) FROM consent_history WHERE user_id=?", Integer.class, user));
  }
}
