package co.hila.api;
import org.junit.jupiter.api.Test;
import co.hila.api.shared.MvpRequests.SkillsUpdate;
import tools.jackson.databind.json.JsonMapper;
class ProfileRequestCompatibilityTests {
 @Test void originalSkillsPayloadRemainsValid() {
  JsonMapper.builder().enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES).build().readValue("""
   {"items":[{"skillId":"00000000-0000-0000-0000-000000000001","proficiency":"ADVANCED","yearsExperience":3}]}
   """,SkillsUpdate.class);
 }
}
