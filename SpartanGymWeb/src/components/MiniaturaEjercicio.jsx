import { useState } from 'react';
import { Dumbbell } from 'lucide-react';
import { urlArchivoApi } from '../services/api';

// La imagen quieta de cada animación pesa unas diez veces menos: en una lista es la que va.
const quieta = (ruta) => ruta?.replace(/\/animaciones\/(?!fijas\/)/, '/animaciones/fijas/');

/** Imagen del ejercicio. Mientras carga, si no tiene o si no llega, un icono sobre fondo neutro. */
const MiniaturaEjercicio = ({ ejercicio }) => {
  const url = urlArchivoApi(quieta(ejercicio?.gifUrl));
  const [rota, setRota] = useState(null);
  const [lista, setLista] = useState(null);
  const conImagen = Boolean(url) && rota !== url;
  const cargada = conImagen && lista === url;
  return (
    <span className={`exercise-picker-thumb${cargada ? '' : ' is-icon'}`}>
      {!cargada && <Dumbbell size={16} aria-hidden="true" />}
      {conImagen && (
        <img src={url} alt="" loading="lazy" className={cargada ? undefined : 'is-loading'}
          onLoad={() => setLista(url)} onError={() => setRota(url)} />
      )}
    </span>
  );
};

export default MiniaturaEjercicio;
