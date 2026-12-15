-- Cada enlace de restablecimiento guarda la versión de sesión (usuarios.auth_version) del
-- momento en que se emitió. Esa versión sube cada vez que cambian la contraseña o el correo, así
-- que esos cambios anulan los enlaces pendientes: antes, quien controlara un buzón viejo podía
-- usar durante 30 minutos un enlace enviado antes de que el socio cambiara su correo.
-- Los enlaces emitidos antes de esta migración quedan en NULL y se aceptan hasta que venzan
-- (como mucho 30 minutos), para no romper los que estén en camino al desplegar.
ALTER TABLE password_reset_tokens ADD COLUMN IF NOT EXISTS auth_version INTEGER;
