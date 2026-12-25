package co.hila.api.identity;

import co.hila.api.notifications.NotificationService.Event;
import co.hila.api.shared.Database;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxWorker {
  final Database db;
  final IdentityService identity;
  final JavaMailSender mail;
  final String origin;
  final String from;

  public OutboxWorker(
      Database db,
      IdentityService identity,
      JavaMailSender mail,
      @Value("${hila.web-origin}") String origin,
      @Value("${hila.mail.from}") String from) {
    this.db = db;
    this.identity = identity;
    this.mail = mail;
    this.origin = origin.replaceAll("/+$", "");
    this.from = from;
  }

  @Scheduled(fixedDelayString = "${hila.outbox-delay:3000}")
  @Transactional
  public void deliver() {
    for (var row :
        db.jdbc.queryForList(
            """
            SELECT id,recipient_email,template_key,payload->>'encryptedToken' AS token,
                   payload->>'userId' AS recipient_id,payload->>'resourceId' AS resource_id
            FROM email_outbox WHERE status='PENDING' AND available_at<=now()
            ORDER BY created_at,id LIMIT 10 FOR UPDATE SKIP LOCKED
            """)) {
      try {
        var message = message(row);
        if (message == null) {
          db.jdbc.update(
              "UPDATE email_outbox SET status='FAILED',payload='{}',last_error='Delivery"
                  + " suppressed' WHERE id=?",
              row.get("id"));
          continue;
        }
        mail.send(message);
        db.jdbc.update(
            "UPDATE email_outbox SET"
                + " status='SENT',sent_at=now(),payload='{}'::jsonb,last_error=NULL WHERE id=?",
            row.get("id"));
      } catch (Exception e) {
        db.jdbc.update(
            "UPDATE email_outbox SET attempt_count=attempt_count+1,status=CASE WHEN"
                + " attempt_count>=4 THEN 'FAILED' ELSE 'PENDING' END,available_at=now()+interval"
                + " '1 minute'*(attempt_count+1),last_error='Delivery failed' WHERE id=?",
            row.get("id"));
      }
    }
  }

  private SimpleMailMessage message(Map<String, Object> row) {
    String template = (String) row.get("template_key");
    var message = new SimpleMailMessage();
    message.setFrom(from);
    if (template.startsWith("PQR_")) {
      UUID id = UUID.fromString((String) row.get("resource_id"));
      message.setTo((String) row.get("recipient_email"));
      if ("PQR_TEAM".equals(template)) {
        message.setSubject("Nueva solicitud en Hila");
        message.setText("Radicado " + id + "\nAbre la bandeja de atención en " + origin + "/admin/pqr");
      } else {
        String token = identity.decrypt((String) row.get("token"));
        if (db.jdbc.queryForObject("""
            SELECT count(*) FROM support_requests WHERE id=? AND token_hash=? AND token_expires_at>now()
            """, Integer.class, id, identity.hash(token)) == 0) return null;
        message.setSubject("PQR_RECEIVED".equals(template)
            ? "Recibimos tu solicitud en Hila" : "Tu solicitud en Hila tiene una actualización");
        message.setText("Radicado " + id + "\nConsulta tu solicitud con este enlace privado:\n"
            + origin + "/pqr/seguimiento#token=" + token
            + "\nEl enlace vence en 30 días. Usa siempre el correo más reciente y no lo compartas."
            + "\nSi no hiciste esta solicitud, ignora el mensaje.");
      }
      return message;
    }
    if ("EMAIL_VERIFICATION".equals(template) || "PASSWORD_RESET".equals(template)) {
      String token = identity.decrypt((String) row.get("token"));
      boolean verify = "EMAIL_VERIFICATION".equals(template);
      message.setTo((String) row.get("recipient_email"));
      message.setSubject(verify ? "Verifica tu correo en Hila" : "Recupera tu acceso a Hila");
      message.setText(
          "Abre este enlace para continuar:\n"
              + origin
              + (verify ? "/verificar-correo" : "/restablecer-acceso")
              + "#token="
              + token
              + "\nSi no solicitaste este correo, puedes ignorarlo.");
      return message;
    }
    Event event = Event.valueOf(template);
    UUID user = UUID.fromString((String) row.get("recipient_id"));
    var recipients =
        db.jdbc.queryForList(
            """
            SELECT email FROM users WHERE id=? AND status='ACTIVE' AND email_verified_at IS NOT NULL
            """,
            String.class,
            user);
    if (recipients.isEmpty()) return null;
    if (event == Event.NEW_OPPORTUNITY
        && db.jdbc.queryForObject(
                """
                SELECT count(*) FROM volunteer_profiles p JOIN consents c ON c.user_id=p.user_id
                JOIN needs n ON n.id=? JOIN causes a ON a.id=n.cause_id JOIN organizations o ON o.id=a.organization_id
                WHERE p.user_id=? AND p.email_opportunity_alerts AND c.consent_type='OPPORTUNITY_ALERTS'
                  AND c.revoked_at IS NULL AND n.status='PUBLISHED' AND a.status='ACTIVE'
                  AND o.verification_status='APPROVED'
                  AND n.slots_required > (SELECT count(*) FROM applications ap WHERE ap.need_id=n.id
                    AND ap.commitment_status IN ('CONFIRMED','COMPLETED','NO_SHOW'))
                  AND n.starts_at>now()
                """,
                Long.class,
                UUID.fromString((String) row.get("resource_id")),
                user)
            == 0) return null;
    if (event == Event.COMMITMENT_REMINDER
        && db.jdbc.queryForObject("""
            SELECT count(*) FROM applications a JOIN needs n ON n.id=a.need_id
            JOIN causes c ON c.id=n.cause_id JOIN organizations o ON o.id=c.organization_id
            WHERE a.id=? AND a.volunteer_id=? AND a.commitment_status='CONFIRMED'
              AND n.status='PUBLISHED' AND n.starts_at>now() AND o.verification_status='APPROVED'
            """, Long.class, UUID.fromString((String) row.get("resource_id")), user) == 0) return null;
    String resourceId = (String) row.get("resource_id");
    String targetPath =
        switch (event) {
          case APPLICATION_RECEIVED,
              APPLICATION_DECIDED,
              COMMITMENT_CONFIRMED,
              COMMITMENT_REMINDER,
              COMMITMENT_CANCELLED ->
              "/actividad/" + resourceId;
          case NEW_OPPORTUNITY -> "/explorar/" + resourceId;
          case ORGANIZATION_REVIEWED -> "/organizaciones/" + resourceId + "/editar";
          default -> "/mi-actividad";
        };
    String footer =
        event == Event.NEW_OPPORTUNITY
            ? "\n\nSi prefieres cambiar o desactivar estos avisos:\n" + origin + "/mi-cuenta/privacidad"
            : "";
    message.setTo(recipients.get(0));
    message.setSubject(event.title);
    message.setText(
        event.title + ". Consulta los detalles en Hila:\n" + origin + targetPath + footer);
    return message;
  }
}
