package co.hila.api.volunteer;

import static co.hila.api.shared.MvpStore.view;
import co.hila.api.shared.*;
import co.hila.api.profiles.ProfileService;
import co.hila.api.identity.IdentityService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/profile-preferences")
public class ProfilePreferencesController {
  private final Database db;
  private final IdentityService identity;
  private final ProfileService profiles;
  public ProfilePreferencesController(Database db, IdentityService identity, ProfileService profiles) {
    this.db = db; this.identity = identity; this.profiles = profiles;
  }
  public record Preferences(
      @NotNull @Size(max=12) List<@Pattern(regexp="EDUCATION|ENVIRONMENT|ANIMALS|CULTURE|INCLUSION|COMMUNITY|WELLBEING") String> causes,
      @Min(1) @Max(168) Integer weeklyHours,
      @Pattern(regexp="OCCASIONAL|RECURRING") String frequency,
      @NotNull @Size(max=3) List<@Pattern(regexp="FIELD|TEACHING|PROFESSIONAL") String> types,
      LocalDate unavailableFrom, LocalDate unavailableUntil) {}

  @GetMapping
  @Operation(operationId="getMyProfilePreferences")
  public Map<String,Object> get(Authentication auth) {
    UUID user = identity.active(auth.getName()); profiles.profile(user);
    var row = db.one("""
        SELECT to_json(cause_interests)::text AS causes,weekly_hours,participation_frequency,
        to_json(participation_types)::text AS types,unavailable_from,unavailable_until
        FROM volunteer_profiles WHERE user_id=?
        """,user);
    // Text arrays are returned through JDBC with a stable JSON representation.
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    return view("causes", json.readTree((String)row.get("causes")),
        "weeklyHours",row.get("weekly_hours"),"frequency",row.get("participation_frequency"),
        "types",json.readTree((String)row.get("types")),
        "unavailableFrom",row.get("unavailable_from"),"unavailableUntil",row.get("unavailable_until"));
  }
  @PutMapping
  @Transactional
  @Operation(operationId="putMyProfilePreferences")
  public Map<String,Object> put(Authentication auth,@Valid @RequestBody Preferences body) {
    UUID user = identity.active(auth.getName());
    db.lockActiveUser(user);
    profiles.profile(user);
    if ((body.unavailableFrom()==null)!=(body.unavailableUntil()==null)
        || (body.unavailableFrom()!=null && body.unavailableUntil().isBefore(body.unavailableFrom())))
      throw ApiFailure.invalid("Indica una fecha inicial y final válidas para la excepción.");
    if (new HashSet<>(body.causes()).size()!=body.causes().size()
        || new HashSet<>(body.types()).size()!=body.types().size())
      throw ApiFailure.invalid("No repitas preferencias.");
    db.jdbc.update("""
        UPDATE volunteer_profiles SET cause_interests=?::text[],weekly_hours=?,participation_frequency=?,
        participation_types=?::text[],unavailable_from=?,unavailable_until=? WHERE user_id=?
        ""","{"+String.join(",",body.causes())+"}",body.weeklyHours(),body.frequency(),
        "{"+String.join(",",body.types())+"}",body.unavailableFrom(),body.unavailableUntil(),user);
    return get(auth);
  }
}
