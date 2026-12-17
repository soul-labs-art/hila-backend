package co.hila.api.opportunities;

import static co.hila.api.shared.MvpStore.fields;
import co.hila.api.identity.IdentityService;
import co.hila.api.shared.Database;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/needs/{needId}/profile-preferences")
public class OpportunityPreferencesController {
  private final OpportunityService opportunities;
  private final IdentityService identity;
  private final Database db;
  public OpportunityPreferencesController(OpportunityService opportunities,IdentityService identity,Database db) {
    this.opportunities=opportunities;this.identity=identity;this.db=db;
  }
  public record Preferences(
      @Pattern(regexp="EDUCATION|ENVIRONMENT|ANIMALS|CULTURE|INCLUSION|COMMUNITY|WELLBEING") String socialCause,
      @Pattern(regexp="FIELD|TEACHING|PROFESSIONAL") String participationType,
      @Pattern(regexp="OCCASIONAL|RECURRING") String participationFrequency) {}
  @GetMapping
  @Operation(operationId="getOpportunityProfilePreferences")
  public Map<String,Object> get(Authentication actor,@PathVariable UUID needId) {
    var need=opportunities.need(needId);
    opportunities.requireReader(identity.active(actor.getName()),(UUID)need.get("organization_id"));
    return fields(need,"socialCause","participationType","participationFrequency");
  }
  @PutMapping
  @Transactional
  @Operation(operationId="putOpportunityProfilePreferences")
  public Map<String,Object> put(Authentication actor,@PathVariable UUID needId,@Valid @RequestBody Preferences body) {
    opportunities.lockManagedNeed(identity.active(actor.getName()),needId);
    db.jdbc.update("UPDATE needs SET social_cause=?,participation_type=?,participation_frequency=?,updated_at=now() WHERE id=?",
        body.socialCause(),body.participationType(),body.participationFrequency(),needId);
    return get(actor,needId);
  }
}
