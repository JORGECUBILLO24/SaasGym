import { useState } from 'react';
import { AlertCircle, Building2, CheckCircle2, Save, ShieldCheck } from 'lucide-react';
import { plataformaApi } from '../../services/api';
import { SelectorDias } from '../../components/SelectorHorario';
import { CampoHora } from '../../components/SelectorFechaHora';
import { TODOS_LOS_DIAS } from '../../utils/horario';
import EnlaceAcceso from './EnlaceAcceso';

// HU-01: la plataforma da de alta un gimnasio con su administrador y su sucursal principal en un
// solo paso. No se elige ninguna contraseña: el administrador pone la suya con un enlace.

const FORMULARIO_VACIO = {
  nombreComercial: '',
  correo: '',
  telefono: '',
  slug: '',
  adminNombres: '',
  adminApellidos: '',
  adminCorreo: '',
  adminTelefono: '',
  sucursalNombre: 'Sucursal Central',
  sucursalUbicacion: '',
  sucursalTelefono: '',
  sucursalCapacidad: '',
  horarioApertura: '06:00 AM',
  horarioCierre: '10:00 PM',
  diasAtencion: TODOS_LOS_DIAS,
};

/** «Spartan Gym Norte» → «spartan-gym-norte». Mismo formato que exige la API. */
export const slugDesdeNombre = (nombre) => String(nombre ?? '')
  .normalize('NFD')
  .replace(/[̀-ͯ]/g, '')
  .toLowerCase()
  .replace(/[^a-z0-9]+/g, '-')
  .replace(/^-+|-+$/g, '')
  .slice(0, 80)
  .replace(/-+$/, '');

const RegistrarGimnasio = () => {
  const [formulario, setFormulario] = useState(FORMULARIO_VACIO);
  const [slugEditado, setSlugEditado] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const [registrado, setRegistrado] = useState(null);

  const cambiar = (evento) => {
    const { name, value } = evento.target;
    setError('');
    setFormulario((actual) => {
      const siguiente = { ...actual, [name]: value };
      if (name === 'nombreComercial' && !slugEditado) siguiente.slug = slugDesdeNombre(value);
      return siguiente;
    });
    if (name === 'slug') setSlugEditado(true);
  };

  // Los selectores de hora y días entregan el valor ya armado, no un evento.
  const cambiarValor = (name, value) => cambiar({ target: { name, value } });

  const registrar = async (evento) => {
    evento.preventDefault();
    if (!formulario.diasAtencion.length) {
      setError('Elige al menos un día en que abre la sucursal.');
      return;
    }
    setGuardando(true);
    setError('');
    try {
      const respuesta = await plataformaApi.registrar({
        nombreComercial: formulario.nombreComercial.trim(),
        correo: formulario.correo.trim(),
        telefono: formulario.telefono.trim(),
        slug: formulario.slug.trim(),
        administrador: {
          nombres: formulario.adminNombres.trim(),
          apellidos: formulario.adminApellidos.trim(),
          correo: formulario.adminCorreo.trim(),
          telefono: formulario.adminTelefono.trim() || undefined,
        },
        sucursalPrincipal: {
          nombre: formulario.sucursalNombre.trim(),
          ubicacion: formulario.sucursalUbicacion.trim(),
          telefono: formulario.sucursalTelefono.trim() || undefined,
          capacidad: Number(formulario.sucursalCapacidad),
          horarioApertura: formulario.horarioApertura,
          horarioCierre: formulario.horarioCierre,
          diasAtencion: formulario.diasAtencion,
        },
      });
      setRegistrado(respuesta);
      setFormulario(FORMULARIO_VACIO);
      setSlugEditado(false);
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo registrar el gimnasio.');
    } finally {
      setGuardando(false);
    }
  };

  // El enlace no se puede volver a ver: ocupa la página hasta que se pida registrar otro.
  if (registrado) {
    return (
      <div className="workspace-page text-white">
        <section className="space-y-5 rounded-2xl border border-white/10 bg-[#090909] p-4 shadow-2xl sm:p-6">
          <div role="status">
            <p className="flex items-center gap-2 text-lg font-black text-white">
              <CheckCircle2 size={20} className="shrink-0 text-green-500" /> {registrado.nombreComercial} ya está registrado
            </p>
            <dl className="mt-4 grid gap-3 sm:grid-cols-2">
              <Dato etiqueta="Identificador para iniciar sesión" valor={registrado.slug} />
              <Dato etiqueta="Correo del administrador" valor={registrado.correoAdministrador} />
            </dl>
          </div>
          <p className="text-sm text-gray-300">
            Envíale este enlace al administrador para que elija su contraseña y entre.
          </p>
          <EnlaceAcceso enlace={registrado.enlaceAcceso} vence={registrado.enlaceVence} />
          <button
            type="button"
            onClick={() => setRegistrado(null)}
            className="rounded-xl border border-white/10 px-4 py-2.5 text-sm font-bold text-gray-300 transition-colors hover:bg-white/10"
          >
            Registrar otro gimnasio
          </button>
        </section>
      </div>
    );
  }

  return (
    <div className="workspace-page text-white">
      <h1 className="text-xl font-black tracking-tight text-white">Registrar gimnasio</h1>
      {error && (
        <div role="alert" className="flex items-center gap-2 rounded-xl border border-error/30 bg-error/10 p-3 text-xs font-bold text-error">
          <AlertCircle size={15} />
          {error}
        </div>
      )}

      <form onSubmit={registrar} className="space-y-6 rounded-2xl border border-white/10 bg-[#090909] p-4 shadow-2xl sm:p-6">
        <Seccion icono={<Building2 size={16} />} titulo="Gimnasio">
          <Campo etiqueta="Nombre comercial" name="nombreComercial" value={formulario.nombreComercial} onChange={cambiar} required maxLength={150} />
          <Campo etiqueta="Correo del gimnasio" name="correo" type="email" value={formulario.correo} onChange={cambiar} required maxLength={100} />
          <Campo etiqueta="Teléfono" name="telefono" type="tel" value={formulario.telefono} onChange={cambiar} required maxLength={30} />
          <Campo
            etiqueta="Slug (identificador para iniciar sesión)"
            name="slug"
            value={formulario.slug}
            onChange={cambiar}
            required
            maxLength={80}
            pattern="[a-z0-9]+(-[a-z0-9]+)*"
            title="Solo letras minúsculas, números y guiones."
          />
        </Seccion>

        <Seccion icono={<ShieldCheck size={16} />} titulo="Administrador del gimnasio">
          <Campo etiqueta="Nombres" name="adminNombres" value={formulario.adminNombres} onChange={cambiar} required maxLength={100} />
          <Campo etiqueta="Apellidos" name="adminApellidos" value={formulario.adminApellidos} onChange={cambiar} required maxLength={100} />
          <Campo etiqueta="Correo (usuario)" name="adminCorreo" type="email" value={formulario.adminCorreo} onChange={cambiar} required maxLength={100} />
          <Campo etiqueta="Teléfono (opcional)" name="adminTelefono" type="tel" value={formulario.adminTelefono} onChange={cambiar} maxLength={20} />
        </Seccion>

        <Seccion icono={<Building2 size={16} />} titulo="Sucursal principal">
          <Campo etiqueta="Nombre" name="sucursalNombre" value={formulario.sucursalNombre} onChange={cambiar} required maxLength={120} />
          <Campo etiqueta="Ubicación" name="sucursalUbicacion" value={formulario.sucursalUbicacion} onChange={cambiar} required maxLength={255} />
          <Campo etiqueta="Teléfono (opcional)" name="sucursalTelefono" type="tel" value={formulario.sucursalTelefono} onChange={cambiar} maxLength={25} />
          <Campo etiqueta="Capacidad (aforo)" name="sucursalCapacidad" type="number" min={0} value={formulario.sucursalCapacidad} onChange={cambiar} required />
          <div className="md:col-span-2">
            <SelectorDias value={formulario.diasAtencion} onChange={(dias) => cambiarValor('diasAtencion', dias)}
              error={formulario.diasAtencion.length ? '' : 'Elige al menos un día.'} />
          </div>
          <CampoHora formato12 id="horarioApertura" etiqueta="Hora de apertura" value={formulario.horarioApertura}
            onChange={(hora) => cambiarValor('horarioApertura', hora)} />
          <CampoHora formato12 id="horarioCierre" etiqueta="Hora de cierre" value={formulario.horarioCierre}
            onChange={(hora) => cambiarValor('horarioCierre', hora)} />
        </Seccion>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={guardando}
            className="flex items-center gap-2 rounded-xl bg-red-600 px-8 py-3 text-sm font-bold text-white shadow-lg shadow-red-900/20 transition-all hover:bg-red-700 disabled:cursor-wait disabled:opacity-70"
          >
            <Save size={18} /> {guardando ? 'Registrando...' : 'Registrar gimnasio'}
          </button>
        </div>
      </form>
    </div>
  );
};

const Seccion = ({ icono, titulo, children }) => (
  <fieldset className="space-y-4">
    <legend className="mb-3 flex items-center gap-2 text-xs font-black uppercase tracking-widest text-red-500">{icono} {titulo}</legend>
    <div className="grid grid-cols-1 gap-4 md:grid-cols-2">{children}</div>
  </fieldset>
);

const Campo = ({ etiqueta, name, ...props }) => (
  <div>
    <label htmlFor={name} className="mb-2 block text-xs font-bold uppercase text-gray-500">{etiqueta}</label>
    <input
      id={name}
      name={name}
      type="text"
      {...props}
      className="w-full rounded-xl border border-white/5 bg-[#111] px-4 py-3 text-white outline-none transition-all focus:border-red-600"
    />
  </div>
);

const Dato = ({ etiqueta, valor }) => (
  <div className="rounded-xl border border-white/5 bg-black/20 p-3">
    <dt className="text-xs font-black uppercase tracking-widest text-gray-500">{etiqueta}</dt>
    <dd className="mt-1 break-all font-mono font-bold text-white">{valor}</dd>
  </div>
);

export default RegistrarGimnasio;
