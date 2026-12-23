-- Los ejercicios de la V1 no traían imagen. Solo la reciben los que tienen un dibujo que es de verdad
-- ese ejercicio. Sin ella quedan Curl bíceps y Extensión de tríceps (no dicen con qué equipo) e Hip
-- thrust, Plancha abdominal y Caminadora inclinada (no hay dibujo). No se borra ni se une ninguno.
UPDATE ejercicios SET gif_url = '/animaciones/0025.webp'
 WHERE nombre = 'Press banca' AND codigo IS NULL AND gif_url IS NULL;
UPDATE ejercicios SET gif_url = '/animaciones/0027.webp'
 WHERE nombre = 'Remo con barra' AND codigo IS NULL AND gif_url IS NULL;
UPDATE ejercicios SET gif_url = '/animaciones/0043.webp'
 WHERE nombre = 'Sentadilla libre' AND codigo IS NULL AND gif_url IS NULL;
UPDATE ejercicios SET gif_url = '/animaciones/1456.webp'
 WHERE nombre = 'Press militar' AND codigo IS NULL AND gif_url IS NULL;
UPDATE ejercicios SET gif_url = '/animaciones/0085.webp'
 WHERE nombre = 'Peso muerto rumano' AND codigo IS NULL AND gif_url IS NULL;

-- El dibujo de las aperturas en polea baja sube las manos sobre la cabeza y no sigue los pasos.
UPDATE ejercicios SET gif_url = NULL WHERE codigo = '0179' AND gif_url = '/animaciones/0179.webp';

-- Nombres con dos paréntesis seguidos. Los códigos y los alias no cambian.
UPDATE ejercicios SET nombre = 'Crunch abdominal con inclinación lateral en polea (sobre BOSU)'
 WHERE codigo = '0221' AND nombre = 'Abdominal (crunch) con inclinación lateral en polea (sobre BOSU)';
UPDATE ejercicios SET nombre = 'Crunch abdominal (manos sobre la cabeza)'
 WHERE codigo = '0267' AND nombre = 'Abdominal (crunch) (manos sobre la cabeza)';
UPDATE ejercicios SET nombre = 'Crunch abdominal sentado en máquina (con almohadilla de pecho)'
 WHERE codigo = '0595' AND nombre = 'Abdominal (crunch) sentado en máquina (con almohadilla de pecho)';
UPDATE ejercicios SET nombre = 'Flexión en pared (versión 2)'
 WHERE codigo = '0658' AND nombre = 'Flexión (en pared) (versión 2)';
UPDATE ejercicios SET nombre = 'Crunch abdominal lateral sentado (en pared)'
 WHERE codigo = '0691' AND nombre = 'Abdominal (crunch) lateral sentado (en pared)';
UPDATE ejercicios SET nombre = 'Crunch abdominal de pie en polea (con cuerda)'
 WHERE codigo = '0874' AND nombre = 'Abdominal (crunch) de pie en polea (con cuerda)';

-- El tipo se guarda como "Definicion"; en los nombres que se armaron con él se escribe con tilde.
UPDATE rutinas SET nombre = regexp_replace(nombre, '\m([Dd])efinicion\M', '\1efinición', 'g')
 WHERE nombre ~ '\m[Dd]efinicion\M';
UPDATE sesiones_entrenamiento SET rutina_nombre = regexp_replace(rutina_nombre, '\m([Dd])efinicion\M', '\1efinición', 'g')
 WHERE rutina_nombre ~ '\m[Dd]efinicion\M';
