import { Link } from 'react-router-dom';
import { UserPlus } from 'lucide-react';
import FichaSocios from '../../../components/FichaSocios';

const Socios = () => (
  <div className="workspace-page w-full text-white">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <h2 className="text-xl font-black">Buscar o registrar</h2>
      <Link
        to="/admin/socios/registrar"
        className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-red-600 px-5 text-sm font-black text-white transition-colors hover:bg-red-700"
      >
        <UserPlus size={18} aria-hidden="true" /> Registrar socio
      </Link>
    </div>
    <FichaSocios esAdministrador />
  </div>
);

export default Socios;
