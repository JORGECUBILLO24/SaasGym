import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';

interface TarjetaMetricaProps {
  titulo: string;
  valor: ReactNode;
  detalle?: ReactNode;
  icono: LucideIcon;
  /** Clase de Tailwind con el color del icono. */
  color?: string;
}

const TarjetaMetrica = ({ titulo, valor, detalle, icono: Icono, color = 'text-gray-400' }: TarjetaMetricaProps) => (
  <article className="relative flex min-w-0 items-start justify-between gap-4 rounded-2xl border border-white/10 bg-[#090909] p-4 sm:p-5">
    <div className="min-w-0">
      <h3 className="text-sm font-medium leading-5 text-gray-400">{titulo}</h3>
      {/* En el celular van dos por fila: con el número grande y el icono, un monto se partía en varias líneas. */}
      <p className="mt-2 break-words text-lg font-bold tracking-tight text-white tabular-nums sm:text-3xl">{valor}</p>
      {detalle && <p className="mt-2 text-xs leading-5 text-gray-400">{detalle}</p>}
    </div>
    <div aria-hidden="true" className={`hidden shrink-0 rounded-xl sm:block bg-white/5 p-3 ${color}`}>
      <Icono size={20} />
    </div>
  </article>
);

export default TarjetaMetrica;
