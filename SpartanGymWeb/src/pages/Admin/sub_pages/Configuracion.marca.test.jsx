import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Configuracion from './Configuracion';
import { sincronizarConfiguracionRemota } from '../../../utils/configuracionApp';
import { configuracionApi } from '../../../services/api';

// Con el almacenamiento real: aquí lo que importa es qué marca queda en el navegador y cuál se envía.
vi.mock('../../../services/api', () => ({
  imagenApi: (nombre) => `/imagenes/${nombre}`,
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
