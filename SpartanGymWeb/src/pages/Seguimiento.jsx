import { useCallback, useState } from 'react';
import { Mail, MessageCircle, UserCheck } from 'lucide-react';
import { Encabezado, Opciones, Pantalla } from '../components/pantalla/Pantalla';
import { Lista } from '../components/pantalla/Estados';
import { sociosApi } from '../services/api';
import { obtenerNombreGimnasio, useConfiguracionApp } from '../utils/configuracionApp';
import { fechaDia, hoyLocal } from '../utils/fechaLocal';
import { enlaceWhatsapp } from '../utils/paginaGimnasio';
import { plural } from '../utils/textos';
import { useCarga } from '../utils/useCarga';

/** Días desde esa fecha hasta hoy; negativo si aún no llega. */
const hace = (dia) => Math.round((Date.parse(hoyLocal()) - Date.parse(dia.slice(0, 10))) / 86_400_000);

const enPalabras = (dia) => {
  const n = hace(dia);
  if (n === 0) return 'Hoy';
  if (n === -1) return 'Mañana';
  if (n === 1) return 'Ayer';
  return n < 0 ? `En ${plural(-n, 'día', 'días')}` : `Hace ${plural(n, 'día', 'días')}`;
};

const GRUPOS = {
  porVencer: {
    etiqueta: 'Por vencer', dato: 'Vence', valor: (s) => enPalabras(s.vence),
    vacio: 'Ninguna membresía vence en los próximos 7 días.',
    mensaje: (s) => `tu membresía ${s.plan} vence el ${fechaDia(s.vence)}. ¿Te ayudamos a renovarla?`,
  },
  vencidos: {
    etiqueta: 'Vencidos', dato: 'Venció', valor: (s) => enPalabras(s.vence),
    vacio: 'A nadie se le venció la membresía en los últimos 30 días.',
    mensaje: (s) => `tu membresía ${s.plan} venció el ${fechaDia(s.vence)}. ¿Quieres volver a activarla?`,
  },
  sinVenir: {
    etiqueta: 'Dejaron de venir', dato: 'Última visita',
    valor: (s) => (s.ultimaEntrada ? enPalabras(s.ultimaEntrada) : 'Nunca ha venido'),
    vacio: 'Todos los socios con membresía han venido en los últimos 14 días.',
    mensaje: () => 'Hace días que no te vemos. ¿Todo bien? Tu membresía sigue activa y te esperamos.',
  },
};

const Escribir = ({ socio, texto }) => {
  const whatsapp = enlaceWhatsapp(socio.telefono);
  if (whatsapp) {
    return (
      <a className="pantalla-boton" href={`${whatsapp}?text=${encodeURIComponent(texto)}`} target="_blank" rel="noopener noreferrer" aria-label={`Escribir a ${socio.nombre} por WhatsApp`}>
        <MessageCircle size={18} aria-hidden="true" /> WhatsApp
      </a>
    );
  }
  return socio.correo && (
    <a className="pantalla-boton" href={`mailto:${socio.correo}?body=${encodeURIComponent(texto)}`} aria-label={`Escribir a ${socio.nombre} por correo`}>
      <Mail size={18} aria-hidden="true" /> Correo
    </a>
  );
};

/** A quién escribirle hoy para que no se vaya. Recepción ve a los de su sucursal. */
const Seguimiento = () => {
  const [socios, setSocios] = useState({ porVencer: [], vencidos: [], sinVenir: [] });
  const [grupo, setGrupo] = useState('porVencer');
  const gimnasio = obtenerNombreGimnasio(useConfiguracionApp());
  const carga = useCarga(useCallback(async () => setSocios(await sociosApi.seguimiento()), []));
  const { dato, valor, vacio, mensaje } = GRUPOS[grupo];
  const texto = (socio) => `Hola, ${socio.nombre.split(' ')[0]}. Te escribimos de ${gimnasio}: ${mensaje(socio)}`;

  return (
    <Pantalla>
      <Encabezado titulo="Seguimiento" detalle="A quién escribirle hoy. El mensaje sale ya escrito y lo envías tú desde tu WhatsApp." />
      <Opciones
        etiqueta="Qué socios ver"
        valor={grupo}
        onCambio={setGrupo}
        opciones={Object.entries(GRUPOS).map(([id, { etiqueta }]) => ({ valor: id, etiqueta: carga.estado === 'listo' ? `${etiqueta} (${socios[id].length})` : etiqueta }))}
      />
      <Lista
        carga={carga}
        nombre="socios"
        etiqueta={GRUPOS[grupo].etiqueta}
        filas={socios[grupo]}
        total={socios[grupo].length}
        vacio={{ icono: UserCheck, titulo: 'Nadie por aquí', detalle: vacio }}
        columnas={[
          { id: 'nombre', titulo: 'Socio', principal: true, celda: (s) => <><strong>{s.nombre}</strong><small>{s.telefono || s.correo}</small></> },
          { id: 'plan', titulo: 'Plan', celda: (s) => s.plan },
          { id: 'sucursal', titulo: 'Sucursal', celda: (s) => s.sucursal },
          { id: 'dato', titulo: dato, celda: valor },
          { id: 'escribir', titulo: 'Escribirle', celda: (s) => <Escribir socio={s} texto={texto(s)} /> },
        ]}
      />
    </Pantalla>
  );
};

export default Seguimiento;
