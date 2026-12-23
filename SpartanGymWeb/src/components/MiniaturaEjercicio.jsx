import { useState } from 'react';
import { Dumbbell } from 'lucide-react';
import { urlArchivoApi } from '../services/api';

/** Animación del ejercicio. Si no tiene, o no carga, un icono limpio en su lugar. */
const MiniaturaEjercicio = ({ ejercicio }) => {
  const url = urlArchivoApi(ejercicio?.gifUrl);
  const [rota, setRota] = useState(null);
  const conImagen = Boolean(url) && rota !== url;
  return (
    <span className={`exercise-picker-thumb${conImagen ? '' : ' is-icon'}`}>
      {conImagen
        ? <img src={url} alt="" loading="lazy" onError={() => setRota(url)} />
        : <Dumbbell size={16} aria-hidden="true" />}
    </span>
  );
};

export default MiniaturaEjercicio;
