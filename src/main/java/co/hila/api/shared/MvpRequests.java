package co.hila.api.shared;

import jakarta.validation.Valid;
import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.Set;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Request types for the additional MVP operations. */
public final class MvpRequests {
  private MvpRequests() {}

  public record AccountStatusUpdate(
      @NotNull @Pattern(regexp = "^(?:ACTIVE|SUSPENDED)$") String status,
      @NotNull @NotBlank @Size(max = 1000) String reason) {}

  public record ApplicationCreate(@Size(max = 1200) String message) {}

  public record ApplicationDecision(
      @NotNull @Pattern(regexp = "^(?:ACCEPTED|REJECTED)$") String decision,
      @Size(max = 1000) String reason) {}

  public record Availability(
      @NotNull @Pattern(regexp = "^(?:America/Bogota)$") String timezone,
      @NotNull @Size(max = 100) List<@NotNull @Valid AvailabilitySlot> items) {}

  public record AvailabilitySlot(
      @NotNull @Min(1) @Max(7) Integer weekday,
      @NotNull @Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][0-9]$") String startsAt,
      @NotNull @Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][0-9]$") String endsAt) {}

  public record CauseWrite(
      @NotNull @NotBlank @Size(max = 180) String title,
      @NotNull @NotBlank @Size(max = 500) String summary,
      @Size(max = 10000) String description,
      @NotNull @Pattern(regexp = "^(?:DRAFT|ACTIVE|ARCHIVED)$") String status) {}

  public record CloseNeedRequest(
      @NotNull @Pattern(regexp = "^(?:FULFILLED|PARTIAL|NOT_FULFILLED)$") String outcomeStatus,
      @NotNull @NotBlank @Size(max = 2000) String summary) {}

  public record CommitmentCancellationRequest(@Size(max = 1000) String reason) {}

  public record FeedbackCreate(
      @NotNull @Min(1) @Max(5) Integer rating, @Size(max = 1200) String comment) {}

  public record MembershipCreate(
      @NotNull @NotBlank @Email @Size(max = 320) String email,
      @NotNull @Pattern(regexp = "^(?:ORG_OWNER|ORG_COORDINATOR)$") String role) {}

  public record MembershipUpdate(
      @NotNull @Pattern(regexp = "^(?:ORG_OWNER|ORG_COORDINATOR)$") String role,
      @NotNull @Pattern(regexp = "^(?:ACTIVE|REVOKED)$") String status) {}

  public record NeedResourceInput(
      @NotNull UUID resourceId, @NotNull Boolean required, @Size(max = 280) String details) {}

  public record NeedSkillInput(
      @NotNull UUID skillId,
      @NotNull Boolean required,
      @Pattern(regexp = "^(?:BASIC|INTERMEDIATE|ADVANCED|EXPERT|A1|A2|B1|B2|C1|C2)$") String minimumProficiency) {}

  public record NeedWrite(
      @NotNull @NotBlank @Size(max = 180) String title,
      @NotNull @NotBlank @Size(max = 500) String summary,
      @NotNull @NotBlank @Size(max = 10000) String description,
      @NotNull @NotBlank @Size(max = 1000) String expectedOutcome,
      @NotNull @Pattern(regexp = "^(?:IN_PERSON|REMOTE|HYBRID)$") String modality,
      @NotNull @Pattern(regexp = "^(?:LOW|MODERATE)$") String riskLevel,
      @NotNull OffsetDateTime startsAt,
      @NotNull OffsetDateTime endsAt,
      @NotNull @Pattern(regexp = "^(?:America/Bogota)$") String timezone,
      UUID territoryId,
      @Size(max = 180) String publicLocationLabel,
      @Size(max = 10000) String conditions,
      @NotNull @Min(1) @Max(32767) Integer slotsRequired,
      @Size(max = 1000) String privateLocationInstructions,
      @NotNull @Size(max = 100) List<@NotNull @Valid NeedSkillInput> skills,
      @NotNull @Size(max = 100) List<@NotNull @Valid NeedResourceInput> resources) {}

  public record NotificationRead(@NotNull @AssertTrue Boolean read) {}

  public record ParticipationVerification(
      @NotNull @Pattern(regexp = "^(?:VERIFIED|DISPUTED)$") String decision,
      @Size(max = 1200) String reason) {}

  public record ParticipationWrite(
      @DecimalMin("0") @DecimalMax("999.99") @Digits(integer = 3, fraction = 2)
          BigDecimal actualHours,
      @Size(max = 1200) String notes,
      @NotNull @Pattern(regexp = "^(?:COMPLETED|NO_SHOW)$") String attendance) {}

  public record ReasonRequest(@NotNull @NotBlank @Size(max = 1000) String reason) {}

  public record ResourceWrite(
      @NotNull @NotBlank @Size(max = 100) @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$")
          String slug,
      @NotNull @NotBlank @Size(max = 140) String name,
      @NotNull @NotBlank @Size(max = 100) String category,
      @NotNull Boolean active) {}

  public record ResourcesUpdate(
      @NotNull @Size(max = 100) List<@NotNull @Valid VolunteerResourceInput> items) {}

  public record ServiceAreasUpdate(@NotNull @Size(max = 100) List<@NotNull UUID> territoryIds) {}

  public record SkillWrite(
      @NotNull @NotBlank @Size(max = 100) @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$")
          String slug,
      @NotNull @NotBlank @Size(max = 140) String name,
      @NotNull @NotBlank @Size(max = 100) String category,
      @NotNull Boolean active) {}

  public record SkillsUpdate(
      @NotNull @Size(max = 100) List<@NotNull @Valid VolunteerSkillInput> items) {}

  public record TerritoryWrite(
      @NotNull @NotBlank @Size(max = 100) @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$")
          String slug,
      @NotNull @NotBlank @Size(max = 140) String name,
      @NotNull @Pattern(regexp = "^(?:VALLEY|MUNICIPALITY|COMMUNE|NEIGHBORHOOD)$") String type,
      UUID parentId,
      @NotNull Boolean active) {}

  public record VolunteerResourceInput(@NotNull UUID resourceId, @Size(max = 280) String details,
      @Size(max=4) List<@Pattern(regexp="PEOPLE|FOOD|DONATIONS|ANIMALS") String> transportUses) {
    @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
    public static VolunteerResourceInput from(JsonNode node) {
      checkFields(node,Set.of("resourceId","details"),Set.of("transportUses"));
      var uses=node.get("transportUses");
      if(uses!=null && !uses.isNull() && !uses.isArray()) throw new IllegalArgumentException("transportUses");
      return new VolunteerResourceInput(value(node,"resourceId",UUID.class),value(node,"details",String.class),
          uses==null || uses.isNull()?null:java.util.stream.StreamSupport.stream(uses.spliterator(),false)
            .map(item->JsonMapper.builder().build().treeToValue(item,String.class)).toList());
    }
  }

  public record VolunteerSkillInput(
      @NotNull UUID skillId,
      @Pattern(regexp = "^(?:BASIC|INTERMEDIATE|ADVANCED|EXPERT)$") String proficiency,
      @Min(0) @Max(100) Integer yearsExperience,
      @Pattern(regexp="A1|A2|B1|B2|C1|C2") String languageLevel,
      @Pattern(regexp="STUDENT|GRADUATE|PRACTICING") String professionalStatus,
      Boolean willingToUse, Boolean willingToTeach, Boolean wantsToLearn,
      @Size(max=280) String certification) {
    @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
    public static VolunteerSkillInput from(JsonNode node) {
      checkFields(node,Set.of("skillId","proficiency","yearsExperience"),
          Set.of("languageLevel","professionalStatus","willingToUse","willingToTeach","wantsToLearn","certification"));
      return new VolunteerSkillInput(value(node,"skillId",UUID.class),value(node,"proficiency",String.class),
          value(node,"yearsExperience",Integer.class),value(node,"languageLevel",String.class),
          value(node,"professionalStatus",String.class),value(node,"willingToUse",Boolean.class),
          value(node,"willingToTeach",Boolean.class),value(node,"wantsToLearn",Boolean.class),
          value(node,"certification",String.class));
    }
  }
  private static void checkFields(JsonNode node,Set<String> required,Set<String> optional) {
    if(!node.isObject() || required.stream().anyMatch(key->!node.has(key))
        || node.properties().stream().anyMatch(entry->!required.contains(entry.getKey()) && !optional.contains(entry.getKey())))
      throw new IllegalArgumentException("Campos de capacidad inválidos");
  }
  private static <T> T value(JsonNode node,String key,Class<T> type) {
    var value=node.get(key);
    return value==null || value.isNull()?null:JsonMapper.builder().build().treeToValue(value,type);
  }
}
