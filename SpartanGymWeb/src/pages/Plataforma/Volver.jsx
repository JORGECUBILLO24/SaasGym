import { Link, useLocation } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';

/** Vuelve a la lista como estaba, con su búsqueda, su filtro y su orden. */
const Volver = () => {
  const { state } = useLocation();
  return (
    <p>
      <Link to={{ pathname: '/plataforma', search: state?.lista }} className="pf-enlace inline-flex items-center gap-1">
        <ArrowLeft size={16} aria-hidden="true" /> Gimnasios
      </Link>
    </p>
  );
};

export default Volver;
