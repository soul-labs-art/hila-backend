ALTER TABLE needs ADD COLUMN social_cause VARCHAR(16)
 CHECK(social_cause IN ('EDUCATION','ENVIRONMENT','ANIMALS','CULTURE','INCLUSION','COMMUNITY','WELLBEING')),
 ADD COLUMN participation_type VARCHAR(16) CHECK(participation_type IN ('FIELD','TEACHING','PROFESSIONAL')),
 ADD COLUMN participation_frequency VARCHAR(16) CHECK(participation_frequency IN ('OCCASIONAL','RECURRING'));
