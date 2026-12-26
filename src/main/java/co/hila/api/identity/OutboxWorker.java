package co.hila.api.identity;

import co.hila.api.notifications.MailContent;
import co.hila.api.notifications.NotificationService.Event;
import co.hila.api.shared.Database;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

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

  private MimeMessage message(Map<String, Object> row) throws MessagingException {
    String template = (String) row.get("template_key");
    if (template.startsWith("PQR_"))
      return compose((String) row.get("recipient_email"), support(template, row));
    if ("EMAIL_VERIFICATION".equals(template) || "PASSWORD_RESET".equals(template))
      return compose((String) row.get("recipient_email"), account(template, row));
    Event event = Event.valueOf(template);
    UUID user = UUID.fromString((String) row.get("recipient_id"));
    UUID resource = UUID.fromString((String) row.get("resource_id"));
    var recipients =
        db.jdbc.queryForList(
            """
            SELECT email FROM users WHERE id=? AND status='ACTIVE' AND email_verified_at IS NOT NULL
            """,
            String.class,
            user);
    if (recipients.isEmpty() || !stillApplies(event, resource, user)) return null;
    return compose(recipients.get(0), notice(event, resource, user));
  }

  private MimeMessage compose(String to, MailContent content) throws MessagingException {
    if (content == null) return null;
    var message = mail.createMimeMessage();
    content.writeTo(message, from, to);
    return message;
  }

  private MailContent support(String template, Map<String, Object> row) {
    UUID id = UUID.fromString((String) row.get("resource_id"));
    var details = Map.of("Radicado", id.toString());
    if ("PQR_TEAM".equals(template))
      return new MailContent(
          "Nueva solicitud en Hila",
          "Llegó una solicitud",
          "Hay una petición, queja o reclamo por atender en la bandeja de PQR.",
          details,
          "Abrir la bandeja",
          origin + "/admin/pqr",
          List.of(),
          null);
    String token = identity.decrypt((String) row.get("token"));
    if (db.jdbc.queryForObject(
            """
            SELECT count(*) FROM support_requests WHERE id=? AND token_hash=? AND token_expires_at>now()
            """,
            Integer.class,
            id,
            identity.hash(token))
        == 0) return null;
    boolean received = "PQR_RECEIVED".equals(template);
    return new MailContent(
        received ? "Recibimos tu solicitud en Hila" : "Tu solicitud en Hila tiene una actualización",
        received ? "Recibimos tu solicitud" : "Tu solicitud tiene novedades",
        received
            ? "Ya está en manos del equipo de Hila. Puedes consultar su estado cuando quieras."
            : "El equipo de Hila actualizó tu solicitud. Consulta el estado y la respuesta.",
        details,
        "Consultar mi solicitud",
        origin + "/pqr/seguimiento#token=" + token,
        List.of(
            "El enlace es privado y vence en 30 días. No lo compartas y usa siempre el del correo más"
                + " reciente.",
            "Si no hiciste esta solicitud, ignora el mensaje."),
        null);
  }

  private MailContent account(String template, Map<String, Object> row) {
    String token = identity.decrypt((String) row.get("token"));
    if ("EMAIL_VERIFICATION".equals(template))
      return new MailContent(
          "Verifica tu correo en Hila",
          "Confirma tu correo",
          "Solo falta un paso para activar tu cuenta en Hila: confirmar que este correo es tuyo.",
          Map.of(),
          "Verificar mi correo",
          origin + "/verificar-correo#token=" + token,
          List.of(
              "El enlace vence en 24 horas.",
              "Si no creaste una cuenta en Hila, ignora este mensaje."),
          null);
    return new MailContent(
        "Recupera tu acceso a Hila",
        "Crea una contraseña nueva",
        "Recibimos una solicitud para recuperar el acceso a tu cuenta.",
        Map.of(),
        "Cambiar mi contraseña",
        origin + "/restablecer-acceso#token=" + token,
        List.of(
            "El enlace vence en 30 minutos y sirve una sola vez.",
            "Si no lo solicitaste, ignora este mensaje: tu contraseña sigue igual."),
        null);
  }

  /** Comprueba de nuevo, justo antes de enviar, los avisos que pueden perder vigencia en la cola. */
  private boolean stillApplies(Event event, UUID resource, UUID user) {
    if (event == Event.NEW_OPPORTUNITY)
      return db.jdbc.queryForObject(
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
              resource,
              user)
          > 0;
    if (event == Event.COMMITMENT_REMINDER)
      return db.jdbc.queryForObject(
              """
              SELECT count(*) FROM applications a JOIN needs n ON n.id=a.need_id
              JOIN causes c ON c.id=n.cause_id JOIN organizations o ON o.id=c.organization_id
              WHERE a.id=? AND a.volunteer_id=? AND a.commitment_status='CONFIRMED'
                AND n.status='PUBLISHED' AND n.starts_at>now() AND o.verification_status='APPROVED'
              """,
              Long.class,
              resource,
              user)
          > 0;
    return true;
  }

  private record Copy(String text, String action, String path) {}

  private MailContent notice(Event event, UUID resource, UUID user) {
    var facts = facts(event, resource);
    boolean volunteer = user.equals(facts.get("volunteer_id"));
    String mine = "/actividad/" + resource;
    String team =
        facts.isEmpty()
            ? "/mis-organizaciones"
            : "/organizaciones/" + facts.get("organization_id") + "/necesidades/" + facts.get("need_id")
                + "/postulaciones?postulacion=" + resource;
    var copy =
        switch (event) {
          case APPLICATION_RECEIVED ->
              new Copy(
                  "Una persona quiere sumarse a esta actividad. Revisa su postulación y respóndele.",
                  "Revisar la postulación",
                  team);
          case APPLICATION_DECIDED ->
              new Copy("La organización ya respondió a tu postulación.", "Ver la respuesta", mine);
          case COMMITMENT_CONFIRMED ->
              new Copy(
                  "Una persona confirmó su participación y su cupo quedó reservado.",
                  "Ver el compromiso",
                  team);
          case COMMITMENT_REMINDER ->
              new Copy(
                  "Tu actividad comienza pronto. Revisa el horario y las indicaciones. Si no puedes"
                      + " participar, cancela tu compromiso para liberar el cupo.",
                  "Ver mi actividad",
                  mine);
          case COMMITMENT_CANCELLED ->
              volunteer
                  ? new Copy("Se canceló tu compromiso con esta actividad.", "Ver el detalle", mine)
                  : new Copy(
                      "Una persona canceló su participación en esta actividad y su cupo quedó libre.",
                      "Ver el detalle",
                      team);
          case NEED_UPDATED ->
              new Copy(
                  "La organización cambió los datos de esta actividad. Revisa que todavía puedas"
                      + " participar.",
                  "Ver mi actividad",
                  "/actividad");
          case NEED_CANCELLED ->
              new Copy(
                  "La organización canceló esta actividad, así que ya no se realizará.",
                  "Ver mi actividad",
                  "/actividad");
          case NEED_CLOSED ->
              new Copy(
                  "La organización cerró esta actividad. Consulta en tu historial cómo quedó tu"
                      + " participación.",
                  "Ver mi historial",
                  "/actividad?vista=historial");
          case ORGANIZATION_REVIEWED ->
              new Copy(
                  "El equipo de Hila revisó la información de tu organización. Consulta el resultado y"
                      + " lo que sigue.",
                  "Ver mi organización",
                  "/organizaciones/" + resource + "/editar");
          case NEW_OPPORTUNITY ->
              new Copy(
                  "Encontramos una actividad que podría encajar con tu perfil.",
                  "Ver la oportunidad",
                  "/explorar/" + resource);
          case PARTICIPATION_RECORDED, PARTICIPATION_VERIFIED ->
              new Copy(
                  "Consulta el registro de tu participación.",
                  "Ver mi historial",
                  "/actividad?vista=historial");
        };
    var details = new LinkedHashMap<String, String>();
    if (facts.get("title") != null) details.put("Actividad", (String) facts.get("title"));
    if (facts.get("organization") != null)
      details.put("Organización", (String) facts.get("organization"));
    if (facts.get("starts_at") != null)
      details.put(
          "Cuándo",
          StringUtils.capitalize(
              when.format(
                  ((Timestamp) facts.get("starts_at"))
                      .toInstant()
                      .atZone(ZoneId.of((String) facts.get("timezone"))))));
    return new MailContent(
        event.title,
        event.title,
        copy.text(),
        details,
        copy.action(),
        origin + copy.path(),
        List.of(),
        event == Event.NEW_OPPORTUNITY
            ? new MailContent.Link(
                "Cambiar o desactivar estos avisos", origin + "/mi-cuenta/privacidad")
            : null);
  }

  private static final DateTimeFormatter when =
      DateTimeFormatter.ofPattern("EEEE d 'de' MMMM, HH:mm", Locale.forLanguageTag("es-CO"));

  /** Datos públicos de la actividad u organización. Queda vacío si ya no existe. */
  private Map<String, Object> facts(Event event, UUID resource) {
    String need =
        """
        SELECT n.id AS need_id,n.title,n.starts_at,n.timezone,o.id AS organization_id,o.name AS organization
        """;
    String joins = " FROM needs n JOIN causes c ON c.id=n.cause_id JOIN organizations o ON o.id=c.organization_id";
    String sql =
        switch (event.resource) {
          case "APPLICATION" -> need + ",a.volunteer_id" + joins + " JOIN applications a ON a.need_id=n.id WHERE a.id=?";
          case "NEED" -> need + joins + " WHERE n.id=?";
          case "ORGANIZATION" -> "SELECT o.name AS organization FROM organizations o WHERE o.id=?";
          default -> null;
        };
    if (sql == null) return Map.of();
    var rows = db.jdbc.queryForList(sql, resource);
    return rows.isEmpty() ? Map.of() : rows.get(0);
  }
}
