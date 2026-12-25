import { useCallback, useState } from 'react';
import { AlertCircle, Bell, CheckCircle2, Info, Mail } from 'lucide-react';
import { AvisoCarga, ErrorCarga, Vacio } from '../../../components/pantalla/Estados';
import { Encabezado, Pantalla } from '../../../components/pantalla/Pantalla';
import { operacionApi } from '../../../services/api';
import { plural } from '../../../utils/textos';
import { useCarga } from '../../../utils/useCarga';
import './notificaciones.css';

const ICONOS = { info: Info, alerta: AlertCircle, global: Mail, exito: CheckCircle2 };

const normalizarTipo = (tipo) => {
  const valor = String(tipo || 'info').toLowerCase();
  if (valor.includes('alert') || valor.includes('pago') || valor.includes('venc')) return 'alerta';
  if (valor.includes('exito') || valor.includes('éxito') || valor.includes('check')) return 'exito';
  if (valor.includes('global')) return 'global';
  return 'info';
};

const formatearTiempo = (fecha) => {
  if (!fecha) return 'Reciente';
  return new Date(fecha).toLocaleString('es-NI');
};

const Notificaciones = () => {
  const [notificaciones, setNotificaciones] = useState([]);
  const cargar = useCallback(async () => {
    const items = await operacionApi.notificaciones();
    setNotificaciones(items.map((notif) => ({
      ...notif,
      tipo: normalizarTipo(notif.tipo),
      tiempo: formatearTiempo(notif.fechaCreacion),
      categoria: notif.tipo || 'Sistema',
    })));
  }, []);
  const carga = useCarga(cargar);
  const sinLeer = notificaciones.filter((notif) => !notif.leida).length;

  return (
    <Pantalla>
      <Encabezado titulo="Notificaciones" detalle={carga.estado === 'listo' && sinLeer > 0 ? `${plural(sinLeer, 'aviso', 'avisos')} sin leer` : ''} />
      <section className="pantalla-panel" aria-label="Lista de notificaciones" aria-busy={carga.estado === 'cargando'}>
        {carga.estado === 'cargando' ? (
          <>
            <AvisoCarga>Cargando notificaciones…</AvisoCarga>
            <p className="pantalla-vacio" aria-hidden="true">…</p>
          </>
        ) : carga.estado === 'error' ? (
          <ErrorCarga titulo="No se pudieron cargar las notificaciones" detalle={carga.detalle} onReintentar={carga.reintentar} />
        ) : !notificaciones.length ? (
          <Vacio icono={Bell} titulo="No tienes notificaciones nuevas." />
        ) : (
          <ul className="notificaciones">
            {notificaciones.map((notif) => {
              const Icono = ICONOS[notif.tipo];
              return (
                <li key={notif.id} className={notif.leida ? '' : 'es-nueva'}>
                  <span className={`notificacion-icono notificacion-icono--${notif.tipo}`}><Icono size={20} aria-hidden="true" /></span>
                  <div>
                    <div className="notificacion-titulo">
                      <h3>{notif.titulo}</h3>
                      {notif.tipo === 'global' && <span className="notificacion-etiqueta">{notif.categoria}</span>}
                      {!notif.leida && <span className="notificacion-etiqueta notificacion-etiqueta--nueva">Sin leer</span>}
                    </div>
                    <p>{notif.mensaje}</p>
                    <small>{notif.tiempo}</small>
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </section>
    </Pantalla>
  );
};

export default Notificaciones;
