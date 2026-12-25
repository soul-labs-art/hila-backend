package co.hila.api.opportunities;

import static co.hila.api.shared.MvpStore.view;

import co.hila.api.identity.IdentityService;
import co.hila.api.profiles.ProfileService;
import co.hila.api.shared.Database;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/biography-affinity")
public class AffinityController {
  private final IdentityService identity;
  private final ProfileService profiles;
  private final Database db;
  private final BiographyAffinity affinity;

  public AffinityController(IdentityService identity, ProfileService profiles, Database db, BiographyAffinity affinity) {
    this.identity = identity;
    this.profiles = profiles;
    this.db = db;
    this.affinity = affinity;
  }

  public record Preference(@NotNull Boolean enabled) {}

  @GetMapping
  @Operation(operationId = "getBiographyAffinity")
  public Map<String, Object> get(Authentication authentication) {
    return preference(identity.active(authentication.getName()));
  }

  @PutMapping
  @Transactional
  @Operation(operationId = "putBiographyAffinity")
  public Map<String, Object> put(Authentication authentication, @Valid @RequestBody Preference body) {
    UUID actor = identity.active(authentication.getName());
    db.lockActiveUser(actor);
    profiles.profile(actor);
    int changed = db.jdbc.update("""
        UPDATE volunteer_profiles SET biography_affinity_enabled=?
        WHERE user_id=? AND biography_affinity_enabled<>?
        """, body.enabled(), actor, body.enabled());
    if (changed != 0)
      db.audit(actor, body.enabled() ? "BIOGRAPHY_AFFINITY_ENABLED" : "BIOGRAPHY_AFFINITY_DISABLED",
          "VOLUNTEER_PROFILE", actor);
    return preference(actor);
  }

  private Map<String, Object> preference(UUID actor) {
    profiles.profile(actor);
    boolean enabled = Boolean.TRUE.equals(db.jdbc.queryForObject(
        "SELECT biography_affinity_enabled FROM volunteer_profiles WHERE user_id=?", Boolean.class, actor));
    return view("available", affinity.available(), "enabled", enabled);
  }
}
