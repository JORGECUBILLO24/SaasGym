import { CUPOS } from '../utils/modulosPlan';
import './usoPlan.css';

const numero = new Intl.NumberFormat('en-US');

const nota = ({ usados, maximo, adicionales }) => [
  adicionales > 0 && maximo !== null && `Incluye ${numero.format(adicionales)} de más.`,
  maximo !== null && usados > maximo && 'Pasa del límite: lo que ya tiene sigue, pero no puede agregar.',
  maximo !== null && usados === maximo && 'Llegó al límite.',
].filter(Boolean).join(' ');

/** Cuánto usa un gimnasio de lo que su plan le da. */
const UsoPlan = ({ plan }) => (
  <dl className="uso-plan">
    {CUPOS.map(({ campo, nombre }) => {
      const cupo = plan[campo];
      const conLimite = cupo.maximo !== null;
      const lleno = conLimite && cupo.usados >= cupo.maximo;
      return (
        <div key={campo}>
          <dt>{nombre}</dt>
          <dd>
            {conLimite ? `${numero.format(cupo.usados)} de ${numero.format(cupo.maximo)}` : `${numero.format(cupo.usados)}, sin límite`}
          </dd>
          {conLimite && (
            <dd aria-hidden="true" className="uso-plan-barra" data-lleno={lleno || undefined}>
              <span style={{ width: `${Math.min(100, (cupo.usados / cupo.maximo) * 100)}%` }} />
            </dd>
          )}
          {nota(cupo) && <dd className="uso-plan-nota">{nota(cupo)}</dd>}
        </div>
      );
    })}
  </dl>
);

export default UsoPlan;
