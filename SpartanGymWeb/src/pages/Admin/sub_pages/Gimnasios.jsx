import { useEffect, useState } from 'react';
import { AlertCircle, Building2, CheckCircle2, KeyRound, Mail, RefreshCw, Save, ShieldCheck } from 'lucide-react';
import { gimnasiosApi } from '../../../services/api';
import { SelectorDias } from '../../../components/SelectorHorario';
import { CampoHora } from '../../../components/SelectorFechaHora';
import { TODOS_LOS_DIAS } from '../../../utils/horario';

// HU-01: el superadministrador da de alta un gimnasio con su administrador y su sucursal
// principal en un solo paso. La cuenta del administrador nace con clave temporal: la recibe
// por correo (HU-03) y debe cambiarla al entrar por primera vez.

const FORMULARIO_VACIO = {
  nombreComercial: '',
  correo: '',
  telefono: '',
  slug: '',
  adminNombres: '',
  adminApellidos: '',
  adminCorreo: '',
  adminTelefono: '',
  adminPassword: '',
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

const generarClaveTemporal = () => {
  const bytes = new Uint8Array(12);
  crypto.getRandomValues(bytes);
  return `${Array.from(bytes, (byte) => (byte % 36).toString(36)).join('')}Gym!`;
};

const Gimnasios = () => {
  const [formulario, setFormulario] = useState(FORMULARIO_VACIO);
  const [slugEditado, setSlugEditado] = useState(false);
  const [gimnasios, setGimnasios] = useState([]);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const [registrado, setRegistrado] = useState(null);

  const cargarGimnasios = async () => {
    setGimnasios(await gimnasiosApi.listar());
  };

  useEffect(() => {
    Promise.resolve()
      .then(cargarGimnasios)
      .catch(() => setError('No se pudo cargar la lista de gimnasios.'));
  }, []);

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
    if (formulario.adminPassword.length < 8) {
      setError('La clave temporal debe tener al menos 8 caracteres.');
      return;
    }
    setGuardando(true);
    setError('');
    try {
      const respuesta = await gimnasiosApi.registrar({
        nombreComercial: formulario.nombreComercial.trim(),
        correo: formulario.correo.trim(),
        telefono: formulario.telefono.trim(),
        slug: formulario.slug.trim(),
        administrador: {
          nombres: formulario.adminNombres.trim(),
          apellidos: formulario.adminApellidos.trim(),
          correo: formulario.adminCorreo.trim(),
          password: formulario.adminPassword,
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
      setRegistrado({ ...respuesta, passwordTemporal: formulario.adminPassword });
      setFormulario(FORMULARIO_VACIO);
      setSlugEditado(false);
      await cargarGimnasios().catch(() => {});
    } catch (errorApi) {
      setError(errorApi.message || 'No se pudo registrar el gimnasio.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <div className="workspace-page text-white">
      {error && (
        <div role="alert" className="flex items-center gap-2 rounded-xl border border-red-500/20 bg-red-500/10 p-3 text-xs font-bold text-red-400">
          <AlertCircle size={15} />
          {error}
        </div>
      )}

      {registrado && (
        <div role="status" className="rounded-2xl border border-green-500/30 bg-green-500/10 p-5 text-sm">
          <p className="flex items-center gap-2 font-black text-green-400">
            <CheckCircle2 size={18} /> Gimnasio «{registrado.nombreComercial}» registrado
          </p>
          <dl className="mt-3 grid gap-2 text-gray-300 sm:grid-cols-3">
            <Dato etiqueta="Slug para iniciar sesión" valor={registrado.slug} />
            <Dato etiqueta="Usuario administrador" valor={registrado.correoAdministrador} />
            <Dato etiqueta="Clave temporal" valor={registrado.passwordTemporal} />
          </dl>
          <p className="mt-3 text-xs text-gray-400">
            Se envía un correo con estos datos al administrador. Si no le llega, compártelos por un canal seguro:
            al entrar por primera vez se le pedirá cambiar la clave.
          </p>
          <button type="button" onClick={() => setRegistrado(null)} className="mt-3 text-xs font-bold text-gray-400 underline hover:text-white">
            Ocultar
          </button>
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
          <div className="md:col-span-2">
            <label htmlFor="adminPassword" className="mb-2 block text-xs font-bold uppercase text-gray-500">Clave temporal</label>
            <div className="flex gap-2">
              <div className="relative flex-1">
                <KeyRound className="absolute left-4 top-3.5 text-gray-500" size={18} />
                <input
                  id="adminPassword"
                  name="adminPassword"
                  value={formulario.adminPassword}
                  onChange={cambiar}
                  required
                  minLength={8}
                  maxLength={72}
                  autoComplete="new-password"
                  className="w-full rounded-xl border border-white/5 bg-[#111] py-3 pl-12 pr-4 font-mono text-white outline-none transition-all focus:border-red-600"
                />
              </div>
              <button
                type="button"
                onClick={() => setFormulario((actual) => ({ ...actual, adminPassword: generarClaveTemporal() }))}
                className="flex items-center gap-2 rounded-xl border border-white/10 px-4 text-sm font-bold text-gray-300 transition-colors hover:bg-white/10"
              >
                <RefreshCw size={14} /> Generar
              </button>
            </div>
            <p className="mt-2 text-xs text-gray-500">Llega por correo al administrador y la cambia en su primer inicio de sesión.</p>
          </div>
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

      <section className="rounded-2xl border border-white/10 bg-[#090909] p-5 shadow-2xl sm:p-6">
        <div className="mb-5 flex items-center justify-between gap-2">
          <h3 className="text-lg font-black text-white">Gimnasios en la plataforma</h3>
          <span className="rounded-full bg-white/5 px-3 py-1 text-[10px] font-black text-gray-400">{gimnasios.length} gimnasios</span>
        </div>
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          {gimnasios.map((gimnasio) => (
            <article key={gimnasio.id} className="rounded-2xl border border-white/10 bg-[#111]/60 p-4">
              <div className="flex items-start justify-between gap-2">
                <h4 className="break-words text-sm font-black text-white">{gimnasio.nombreComercial}</h4>
                <span className={`shrink-0 rounded px-2 py-0.5 text-[9px] font-black uppercase ${gimnasio.activo === false ? 'bg-gray-500/10 text-gray-400' : 'bg-green-500/10 text-green-500'}`}>
                  {gimnasio.activo === false ? 'Inactivo' : 'Activo'}
                </span>
              </div>
              <p className="mt-1 font-mono text-xs text-amber-300">{gimnasio.slug}</p>
              <p className="mt-2 flex items-center gap-1 text-xs text-gray-400"><Mail size={12} /> {gimnasio.correo}</p>
            </article>
          ))}
          {!gimnasios.length && (
            <p className="rounded-2xl border border-white/5 bg-[#111]/60 p-8 text-center text-sm text-gray-500 md:col-span-2 xl:col-span-3">
              No hay gimnasios para mostrar.
            </p>
          )}
        </div>
      </section>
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
    <dt className="text-[9px] font-black uppercase tracking-widest text-gray-500">{etiqueta}</dt>
    <dd className="mt-1 break-all font-mono font-bold text-white">{valor}</dd>
  </div>
);

export default Gimnasios;
