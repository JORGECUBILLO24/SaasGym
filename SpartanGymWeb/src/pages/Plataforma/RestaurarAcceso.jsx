import { useState } from 'react';
import { plataformaApi } from '../../services/api';
import Dialogo from './Dialogo';
import EnlaceAcceso from './EnlaceAcceso';

/** Devolverle la entrada a un administrador: se elige a la persona y sale un enlace para enviarle. */
const RestaurarAcceso = ({ gimnasio, administradores, onHecho, onCerrar }) => {
  const [elegido, setElegido] = useState(null);
  const [resultado, setResultado] = useState(null);

  const generar = async () => setResultado(await plataformaApi.enlaceAcceso(gimnasio.id, elegido.id));

  if (resultado) {
    return (
      <Dialogo key="enlace" titulo="Enlace listo" terminado onCerrar={() => onHecho(`Enlace generado para ${elegido.nombre}.`)}>
        <p>Envíale este enlace a <strong>{elegido.nombre}</strong> para que elija una contraseña nueva.</p>
        <EnlaceAcceso enlace={resultado.enlace} vence={resultado.vence} />
      </Dialogo>
    );
  }

  return (
    <Dialogo titulo={`Restaurar acceso a ${gimnasio.nombre}`} textoEnviar="Generar enlace" textoEnviando="Generando…" deshabilitado={!elegido} onEnviar={generar} onCerrar={onCerrar}>
      <fieldset>
        <legend>¿A quién le devuelves el acceso?</legend>
        {administradores.length === 0 && <p className="pf-suave mt-2">Este gimnasio no tiene administradores activos.</p>}
        {administradores.map((administrador) => (
          <label key={administrador.id} className="pf-opcion">
            <input type="radio" name="administrador" checked={elegido?.id === administrador.id} onChange={() => setElegido(administrador)} />
            <span className="min-w-0"><strong>{administrador.nombre}</strong><span className="pf-nota block break-all">{administrador.correo}</span></span>
          </label>
        ))}
      </fieldset>
      {elegido && (
        <p className="pf-aviso">
          Solo afecta a {elegido.nombre}: se cierran sus sesiones abiertas y deja de servir cualquier enlace anterior. Su contraseña actual sigue hasta que elija otra.
        </p>
      )}
    </Dialogo>
  );
};

export default RestaurarAcceso;
