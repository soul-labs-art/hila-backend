package co.hila.api.support;

import static co.hila.api.shared.MvpStore.*;

import co.hila.api.identity.IdentityService;
import co.hila.api.profiles.ProfileService;
import co.hila.api.shared.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupportService {
  private final MvpStore store;
  private final Database db;
  private final IdentityService identity;
  private final ProfileService profiles;
  private final String inbox;

  public SupportService(MvpStore store, IdentityService identity, ProfileService profiles,
      @Value("${hila.support.inbox:contact+hila@soul-labs.art}") String inbox) {
    this.store = store;
    this.db = store.db;
    this.identity = identity;
    this.profiles = profiles;
    this.inbox = inbox;
  }

  private String newToken() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private void mail(String email, String template, UUID id, String token) {
    db.jdbc.update("""
        INSERT INTO email_outbox(recipient_email,template_key,payload)
        VALUES (?,?,jsonb_build_object('resourceId',?::text,'encryptedToken',?::text))
        """, email, template, id, token == null ? null : identity.encrypt(token));
  }

  @Transactional
  public Map<String, Object> submit(SupportController.Submission body) {
    identity.policy(body.policyVersion());
    var email = identity.normalize(body.email());
    var token = newToken();
    var inserted = db.jdbc.queryForList("""
        INSERT INTO support_requests(request_key,kind,contact_email,description,policy_version,
          token_hash,token_expires_at)
        VALUES (?,?,?,?,?,?,now()+interval '30 days') ON CONFLICT(request_key) DO NOTHING
        RETURNING id,created_at
        """, body.requestKey(), body.kind(), email, body.description().strip(),
        body.policyVersion(), identity.hash(token));
    if (inserted.isEmpty()) {
      var same = db.jdbc.queryForList("""
          SELECT id,created_at FROM support_requests WHERE request_key=? AND kind=?
            AND contact_email=? AND description=? AND policy_version=?
          """, body.requestKey(), body.kind(), email, body.description().strip(), body.policyVersion());
      if (same.isEmpty()) throw transition("La solicitud anterior ya se envió. Inicia otra solicitud.");
      return fields(same.get(0), "id", "createdAt");
    }
    var row = inserted.get(0);
    UUID id = db.id(row, "id");
    mail(email, "PQR_RECEIVED", id, token);
    mail(inbox, "PQR_TEAM", id, null);
    db.audit(null, "PQR_CREATED", "SUPPORT_REQUEST", id);
    return fields(row, "id", "createdAt");
  }

  // The public receipt number is not an access credential.
  public Map<String, Object> track(String token) {
    return summary(db.one("""
        SELECT id,kind,status,created_at,updated_at,due_on,extension_reason,answer
        FROM support_requests WHERE token_hash=? AND token_expires_at>now()
        """, identity.hash(token)));
  }

  private Map<String, Object> summary(Map<String, Object> row) {
    return fields(row, "id", "kind", "status", "createdAt", "updatedAt", "dueOn",
        "extensionReason", "answer");
  }

  private Map<String, Object> detail(Map<String, Object> row) {
    var result = summary(row);
    result.putAll(fields(row, "description", "contactEmail", "revision", "handledBy"));
    return result;
  }

  public Map<String, Object> list(UUID actor, String status, int page, int size) {
    profiles.admin(actor);
    filterValue(status, "OPEN", "IN_PROGRESS", "CLOSED");
    return store.page(new Filter("SELECT * FROM support_requests").when("status=?", status),
        "created_at DESC,id DESC", page, size, this::detail);
  }

  @Transactional
  public Map<String, Object> update(UUID actor, UUID id, SupportController.Update body) {
    profiles.admin(actor);
    var row = db.one("SELECT * FROM support_requests WHERE id=? FOR UPDATE", id);
    if ("CLOSED".equals(row.get("status")) || !body.revision().equals(row.get("revision")))
      throw transition("Esta solicitud cambió. Actualiza la bandeja antes de continuar.");
    boolean close = "CLOSED".equals(body.status());
    if (close && (body.answer() == null || body.answer().isBlank()))
      throw ApiFailure.invalid("Escribe una respuesta antes de cerrar la solicitud.");
    var previous = (java.sql.Date) row.get("due_on");
    var due = close ? previous : body.dueOn() == null ? null : java.sql.Date.valueOf(body.dueOn());
    if (!close && (due == null || due.toLocalDate().isBefore(LocalDate.now(ZoneId.of("America/Bogota")))))
      throw ApiFailure.invalid("Indica una fecha de respuesta a partir de hoy.");
    String reason = (String) row.get("extension_reason");
    if (previous != null && due.after(previous)) {
      if (body.extensionReason() == null || body.extensionReason().isBlank())
        throw ApiFailure.invalid("Explica el motivo de la prórroga.");
      reason = body.extensionReason().strip();
    }
    String token = newToken();
    var changed = db.one("""
        UPDATE support_requests SET status=?, handled_by=?, updated_at=now(), due_on=?,
          extension_reason=?, answer=?, revision=revision+1, token_hash=?,
          token_expires_at=now()+interval '30 days' WHERE id=? RETURNING *
        """, body.status(), actor, due, reason, close ? body.answer().strip() : null,
        identity.hash(token), id);
    mail((String) row.get("contact_email"), "PQR_UPDATED", id, token);
    db.audit(actor, close ? "PQR_CLOSED" : "PQR_UPDATED", "SUPPORT_REQUEST", id);
    return detail(changed);
  }
}
