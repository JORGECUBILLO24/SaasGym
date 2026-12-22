import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Configuracion from './Configuracion';
import { sincronizarConfiguracionRemota } from '../../../utils/configuracionApp';
import { configuracionApi } from '../../../services/api';

// Con el almacenamiento real: aquí lo que importa es qué marca queda en el navegador y cuál se envía.
vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => `/imagenes/${nombre}`,
  authStorage: { getGymSlugConocido: () => 'iron-norte' },
  configuracionApi: { obtener: vi.fn(), obtenerDelGimnasio: vi.fn(), guardar: vi.fn() },
}));

const CLAVE = 'saasGym.settings';
const deOtroGimnasio = {
  gymName: 'Spartan Gym',
  appName: 'Spartan App',
  appLogo: '/imagenes/spartan-app.webp',
  appLogoNombre: 'Spartan App',
  fondoLogin: '/imagenes/spartan.webp',
};

const guardar = async () => {
  fireEvent.click(await screen.findByRole('button', { name: /Guardar configuración/ }));
  await waitFor(() => expect(configuracionApi.guardar).toHaveBeenCalled());
  return configuracionApi.guardar.mock.calls[0][0];
};

beforeEach(() => {
  localStorage.clear();
  vi.resetAllMocks();
  configuracionApi.guardar.mockImplementation((configuracion) => Promise.resolve(configuracion));
});

describe('marca del gimnasio', () => {
  it('no guarda en un gimnasio la marca de otro que quedó en el navegador', async () => {
    localStorage.setItem(CLAVE, JSON.stringify(deOtroGimnasio));
    configuracionApi.obtenerDelGimnasio.mockResolvedValue({ gymName: 'Gym Nuevo', phone: '+505 8888 1111' });
    render(<Configuracion />);

    const enviado = await guardar();

    expect(enviado).toMatchObject({ gymName: 'Gym Nuevo', appName: '', appLogo: '', appLogoNombre: '', fondoLogin: '' });
    expect(localStorage.getItem(CLAVE)).not.toContain('partan');
  });

  it('al sincronizar, la marca del gimnasio reemplaza a la que había', async () => {
    localStorage.setItem(CLAVE, JSON.stringify({ ...deOtroGimnasio, theme: 'light', themeSource: 'user' }));
    configuracionApi.obtener.mockResolvedValue({ gymName: 'Gym Nuevo' });

    const configuracion = await sincronizarConfiguracionRemota();

    expect(configuracion).toMatchObject({ gymName: 'Gym Nuevo', appName: '', fondoLogin: '' });
    // El tema es de quien usa el navegador, no del gimnasio: se conserva si la API no manda uno.
    expect(configuracion.theme).toBe('light');
    expect(localStorage.getItem(CLAVE)).not.toContain('partan');
  });

  it('si no se pudo leer la configuración no deja guardar encima, y permite reintentar', async () => {
    configuracionApi.obtenerDelGimnasio.mockRejectedValueOnce(new Error('sin conexión'));
    render(<Configuracion />);

    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo cargar la configuración');
    expect(screen.queryByRole('button', { name: /Guardar configuración/ })).not.toBeInTheDocument();

    configuracionApi.obtenerDelGimnasio.mockResolvedValue({ gymName: 'Gym Nuevo' });
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));

    expect(await screen.findByLabelText(/Nombre del Gimnasio/)).toHaveValue('Gym Nuevo');
  });

  it('un gimnasio sin nombre guardado no recibe uno inventado', async () => {
    configuracionApi.obtenerDelGimnasio.mockResolvedValue({});
    render(<Configuracion />);

    expect(await screen.findByLabelText(/Nombre del Gimnasio/)).toHaveValue('');
  });

  it('cambiar el nombre conserva los logos', async () => {
    configuracionApi.obtenerDelGimnasio.mockResolvedValue({
      gymName: 'Gym Nuevo',
      logoPrincipal: '/imagenes/a.webp',
      logoPrincipalNombre: 'Gym Nuevo',
      logoAcceso: '/imagenes/b.webp',
      logoAccesoNombre: 'gym nuevo',
      appLogo: '/imagenes/c.webp',
      appLogoNombre: 'Gym Nuevo',
    });
    render(<Configuracion />);

    fireEvent.change(await screen.findByLabelText(/Nombre del Gimnasio/), { target: { name: 'gymName', value: 'Gym Nuevo Managua' } });
    const enviado = await guardar();

    expect(enviado).toMatchObject({
      gymName: 'Gym Nuevo Managua',
      logoPrincipalNombre: 'Gym Nuevo Managua',
      logoAccesoNombre: 'Gym Nuevo Managua',
      appLogoNombre: 'Gym Nuevo Managua',
    });
  });

  it('un logo que ya no se mostraba no reaparece al cambiar el nombre', async () => {
    configuracionApi.obtenerDelGimnasio.mockResolvedValue({
      gymName: 'Gym Nuevo', logoPrincipal: '/imagenes/viejo.webp', logoPrincipalNombre: 'Gym Anterior',
    });
    render(<Configuracion />);

    fireEvent.change(await screen.findByLabelText(/Nombre del Gimnasio/), { target: { name: 'gymName', value: 'Otro' } });

    expect(await guardar()).toMatchObject({ gymName: 'Otro', logoPrincipalNombre: 'Gym Anterior' });
  });
});

describe('ajustes que la web ya no usa', () => {
  // Con valores distintos a los que traía la web: si se pierden o se pisan, se nota.
  const GUARDADOS = { emailAlerts: false, smsAlerts: true, dailyReports: false, twoFactor: true, sessionTimeout: '5' };
  const CLAVES = Object.keys(GUARDADOS);
  const cambiarNombre = async () => fireEvent.change(
    await screen.findByLabelText(/Nombre del Gimnasio/),
    { target: { name: 'gymName', value: 'Gym Renombrado' } },
  );

  it('si la API los devuelve, guardar otro cambio los reenvía iguales, también la segunda vez', async () => {
    configuracionApi.obtenerDelGimnasio.mockResolvedValue({ gymName: 'Gym Nuevo', ...GUARDADOS, claveDeLaApp: { a: 1 } });
    render(<Configuracion />);
    await cambiarNombre();

    expect(await guardar()).toMatchObject({ gymName: 'Gym Renombrado', ...GUARDADOS, claveDeLaApp: { a: 1 } });

    await screen.findByText(/guardad/i);
    fireEvent.submit(screen.getByLabelText(/Nombre del Gimnasio/).closest('form'));
    await waitFor(() => expect(configuracionApi.guardar).toHaveBeenCalledTimes(2));
    expect(configuracionApi.guardar.mock.calls[1][0]).toMatchObject({ ...GUARDADOS, claveDeLaApp: { a: 1 } });
  });

  it('si la API no los devuelve, la web no los inventa aunque queden en el navegador', async () => {
    localStorage.setItem(CLAVE, JSON.stringify(GUARDADOS));
    configuracionApi.obtenerDelGimnasio.mockResolvedValue({ gymName: 'Gym Nuevo' });
    render(<Configuracion />);
    await cambiarNombre();

    const enviado = await guardar();
    CLAVES.forEach((clave) => expect(enviado).not.toHaveProperty(clave));
  });
});
