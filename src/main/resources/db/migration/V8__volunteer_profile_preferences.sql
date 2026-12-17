ALTER TABLE volunteer_profiles
    ADD COLUMN cause_interests TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN weekly_hours SMALLINT CHECK (weekly_hours BETWEEN 1 AND 168),
    ADD COLUMN participation_frequency VARCHAR(16) CHECK (participation_frequency IN ('OCCASIONAL','RECURRING')),
    ADD COLUMN participation_types TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN unavailable_from DATE,
    ADD COLUMN unavailable_until DATE,
    ADD CONSTRAINT ck_volunteer_unavailable_dates CHECK (
      (unavailable_from IS NULL AND unavailable_until IS NULL) OR
      (unavailable_from IS NOT NULL AND unavailable_until IS NOT NULL AND unavailable_until >= unavailable_from));

INSERT INTO skills(slug,name,category) VALUES
 ('programacion','Programación','Tecnología'),
 ('diseno-web','Diseño web','Tecnología'),
 ('soporte-tecnico','Soporte técnico','Tecnología'),
 ('analisis-de-datos','Análisis de datos','Tecnología'),
 ('inteligencia-artificial','Inteligencia artificial','Tecnología'),
 ('ciberseguridad','Ciberseguridad','Tecnología'),
 ('ingles','Inglés','Idiomas'),
 ('frances','Francés','Idiomas'),
 ('portugues','Portugués','Idiomas'),
 ('ingenieria-informatica','Ingeniería informática','Áreas profesionales'),
 ('artes','Artes','Creatividad'),
 ('cuidado-animal','Cuidado animal','Cuidado animal'),
 ('promocion-salud','Promoción de hábitos saludables','Bienestar')
ON CONFLICT(slug) DO NOTHING;
INSERT INTO resources(slug,name,category) VALUES
 ('vehiculo-carga','Vehículo de carga','Transporte')
ON CONFLICT(slug) DO NOTHING;
ALTER TABLE volunteer_skills ADD COLUMN language_level VARCHAR(2) CHECK(language_level IN ('A1','A2','B1','B2','C1','C2')),
 ADD COLUMN professional_status VARCHAR(16) CHECK(professional_status IN ('STUDENT','GRADUATE','PRACTICING')),
 ADD COLUMN willing_to_use BOOLEAN NOT NULL DEFAULT true,
 ADD COLUMN willing_to_teach BOOLEAN NOT NULL DEFAULT false,
 ADD COLUMN wants_to_learn BOOLEAN NOT NULL DEFAULT false,
 ADD COLUMN certification VARCHAR(280);
ALTER TABLE volunteer_resources ADD COLUMN transport_uses TEXT[] NOT NULL DEFAULT '{}';
ALTER TABLE volunteer_skills DROP CONSTRAINT volunteer_skills_proficiency_check;
ALTER TABLE volunteer_skills ADD CONSTRAINT volunteer_skills_proficiency_check CHECK(proficiency IN ('BASIC','INTERMEDIATE','ADVANCED','EXPERT'));
ALTER TABLE need_skills DROP CONSTRAINT need_skills_minimum_proficiency_check;
ALTER TABLE need_skills ADD CONSTRAINT need_skills_minimum_proficiency_check CHECK(minimum_proficiency IN ('BASIC','INTERMEDIATE','ADVANCED','EXPERT'));
