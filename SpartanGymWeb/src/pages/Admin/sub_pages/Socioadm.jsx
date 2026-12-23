import { Link } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import RegistroSocioCompartido from '../../../components/RegistroSocioCompartido';

const RegistrarSocioadm = () => (
  <>
    <Link to="/admin/socios" className="mb-2 inline-flex min-h-11 items-center gap-2 text-sm font-bold text-gray-300 hover:text-white">
      <ArrowLeft size={16} aria-hidden="true" /> Volver a Socios
    </Link>
    <RegistroSocioCompartido
      subtitulo="Administración"
      titulo="Registrar socio"
      descripcion="Sus datos, su plan y su acceso a la app."
      puedeDesbloquear
    />
  </>
);

export default RegistrarSocioadm;
