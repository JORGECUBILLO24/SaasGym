import { Link } from 'react-router-dom';
import { FileSpreadsheet, UserPlus } from 'lucide-react';
import FichaSocios from '../../../components/FichaSocios';

const Socios = () => (
  <div className="workspace-page w-full text-white">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <h2 className="text-xl font-black">Buscar o registrar</h2>
      <div className="flex flex-wrap gap-3">
      <Link
        to="/admin/socios/importar"
        className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-white/15 px-5 text-sm font-bold text-gray-200 transition-colors hover:bg-white/10"
      >
        <FileSpreadsheet size={18} aria-hidden="true" /> Importar de Excel
      </Link>
      <Link
        to="/admin/socios/registrar"
        className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-red-600 px-5 text-sm font-black text-white transition-colors hover:bg-red-700"
      >
        <UserPlus size={18} aria-hidden="true" /> Registrar socio
      </Link>
      </div>
    </div>
    <FichaSocios />
  </div>
);

export default Socios;
