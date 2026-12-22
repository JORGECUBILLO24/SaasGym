import { useEffect, useState } from 'react';
import { suscripcionApi } from '../services/api';
import { fechaDia } from '../utils/fechaLocal';
import { plazo } from '../utils/suscripcion';

const texto = ({ estado, enPrueba, venceEl, diasRestantes, seSuspendeEl }) => {
  const sujeto = enPrueba ? 'Tu periodo de prueba' : 'Tu suscripción';
  if (estado === 'VENCIDO') {
    return `${sujeto} ${enPrueba ? 'terminó' : 'venció'} el ${fechaDia(venceEl)}. Si no se renueva, el acceso se cierra el ${fechaDia(seSuspendeEl)}.`;
  }
  const cuando = diasRestantes < 2 ? plazo(diasRestantes) : `el ${fechaDia(venceEl)}, ${plazo(diasRestantes)}`;
  return `${sujeto} ${enPrueba ? 'termina' : 'vence'} ${cuando}.`;
};

/** Al dueño, desde 7 días antes: cuándo vence lo que le paga a la plataforma. Si no se sabe, no sale nada. */
const AvisoSuscripcion = () => {
  const [aviso, setAviso] = useState(null);

  useEffect(() => {
    let vigente = true;
    suscripcionApi.aviso()
      .then((datos) => { if (vigente && datos?.avisar) setAviso(datos); })
      .catch(() => { /* no es asunto de esta pantalla: se queda sin aviso */ });
    return () => { vigente = false; };
  }, []);

  if (!aviso) return null;
  return (
    <p role="status" className="border-b border-aviso/30 bg-aviso/10 px-4 py-2 text-sm text-aviso sm:px-6 lg:px-8">{texto(aviso)}</p>
  );
};

export default AvisoSuscripcion;
