ALTER TABLE need_skills DROP CONSTRAINT need_skills_minimum_proficiency_check;
ALTER TABLE need_skills ADD CONSTRAINT need_skills_minimum_proficiency_check
 CHECK(minimum_proficiency IN ('BASIC','INTERMEDIATE','ADVANCED','EXPERT','A1','A2','B1','B2','C1','C2'));
