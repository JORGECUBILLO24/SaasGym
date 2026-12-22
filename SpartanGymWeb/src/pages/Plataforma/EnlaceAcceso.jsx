import { useRef, useState } from 'react';
import { Check, Copy } from 'lucide-react';
import { fechaYHora } from '../../utils/fechaLocal';

/**
 * El enlace de un solo uso que la plataforma le envía a un administrador. Quien lo tenga entra a esa
 * cuenta: vive solo en la memoria de la página, nunca en el almacenamiento del navegador.
 */
const EnlaceAcceso = ({ enlace, vence }) => {
  const campo = useRef(null);
  const [copia, setCopia] = useState('');

  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(enlace);
      setCopia('hecha');
    } catch {
      // Sin permiso o sin https no hay portapapeles: queda seleccionado para copiarlo a mano.
      campo.current?.select();
      setCopia('manual');
    }
  };

  return (
    <div className="space-y-2">
      <div className="flex flex-col gap-2 sm:flex-row">
        <input
          ref={campo}
          aria-label="Enlace de acceso"
          readOnly
          value={enlace}
          onFocus={(evento) => evento.target.select()}
          className="pf-entrada min-w-0 flex-1"
        />
        <button
          type="button"
          onClick={copiar}
          className="pf-boton pf-boton-principal shrink-0"
        >
          {copia === 'hecha' ? <Check size={16} /> : <Copy size={16} />}
          {copia === 'hecha' ? 'Copiado' : 'Copiar'}
        </button>
      </div>
      {copia === 'manual' && (
        <p role="status" className="pf-nota font-bold">
          No se pudo copiar. El enlace quedó seleccionado: cópialo a mano.
        </p>
      )}
      <p className="pf-nota">
        Vence el {fechaYHora(vence)} y sirve una sola vez. Se muestra una sola vez: cópialo antes de salir de aquí.
      </p>
    </div>
  );
};

export default EnlaceAcceso;
