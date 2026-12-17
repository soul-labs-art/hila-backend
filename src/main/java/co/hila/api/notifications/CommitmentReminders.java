package co.hila.api.notifications;

import co.hila.api.shared.Database;
import java.util.List;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommitmentReminders {
  private final Database db;
  private final NotificationService notifications;

  public CommitmentReminders(Database db, NotificationService notifications) {
    this.db = db;
    this.notifications = notifications;
  }

  @Scheduled(fixedDelayString = "${hila.reminder-delay:60000}", initialDelayString = "${hila.reminder-delay:60000}")
  @Transactional
  public void queueUpcoming() {
    var candidates = db.jdbc.queryForList("""
        WITH due AS (
          SELECT a.id FROM applications a JOIN needs n ON n.id=a.need_id
          JOIN causes c ON c.id=n.cause_id JOIN organizations o ON o.id=c.organization_id
          JOIN users u ON u.id=a.volunteer_id
          WHERE a.commitment_status='CONFIRMED' AND a.reminder_queued_at IS NULL
            AND n.status='PUBLISHED' AND o.verification_status='APPROVED'
            AND u.status='ACTIVE' AND u.email_verified_at IS NOT NULL
            AND n.starts_at>now() AND n.starts_at<=now()+interval '24 hours'
          ORDER BY n.starts_at,a.id LIMIT 100 FOR UPDATE OF a SKIP LOCKED
        )
        UPDATE applications a SET reminder_queued_at=now()
        FROM due WHERE a.id=due.id RETURNING a.id,a.volunteer_id
        """);
    for (var candidate : candidates) {
      notifications.emit(List.of((UUID) candidate.get("volunteer_id")),
          NotificationService.Event.COMMITMENT_REMINDER, (UUID) candidate.get("id"),
          "Tu actividad comienza dentro de las próximas 24 horas. Consulta el horario en Mi actividad.");
    }
  }
}
