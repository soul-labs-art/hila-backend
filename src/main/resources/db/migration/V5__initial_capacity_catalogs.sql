INSERT INTO skills (slug, name, category) VALUES
  ('lectura-en-voz-alta', 'Lectura en voz alta', 'Educación y cultura'),
  ('acompanamiento-educativo', 'Acompañamiento educativo', 'Educación y cultura'),
  ('facilitacion-de-talleres', 'Facilitación de talleres', 'Educación y cultura'),
  ('logistica', 'Logística', 'Organización'),
  ('clasificacion-de-donaciones', 'Clasificación de donaciones', 'Organización'),
  ('fotografia', 'Fotografía', 'Comunicación'),
  ('diseno-grafico', 'Diseño gráfico', 'Comunicación'),
  ('jardineria', 'Jardinería', 'Medio ambiente')
ON CONFLICT (slug) DO NOTHING;

INSERT INTO resources (slug, name, category) VALUES
  ('carro', 'Carro', 'Transporte'),
  ('bicicleta', 'Bicicleta', 'Transporte'),
  ('computador', 'Computador', 'Tecnología'),
  ('camara-fotografica', 'Cámara fotográfica', 'Tecnología'),
  ('herramientas-manuales', 'Herramientas manuales', 'Equipo'),
  ('material-didactico', 'Material didáctico', 'Equipo'),
  ('espacio-para-reuniones', 'Espacio para reuniones', 'Espacios')
ON CONFLICT (slug) DO NOTHING;
