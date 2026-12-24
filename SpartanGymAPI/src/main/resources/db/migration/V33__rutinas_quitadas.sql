-- Una rutina quitada deja de verse, pero no se borra: sus series y checks siguen siendo historial.
ALTER TABLE rutinas ADD COLUMN quitada_en TIMESTAMPTZ;
