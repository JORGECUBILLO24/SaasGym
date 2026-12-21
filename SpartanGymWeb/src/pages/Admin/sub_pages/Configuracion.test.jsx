import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import Configuracion from './Configuracion';
import { configuracionApi } from '../../../services/api';

vi.mock('../../../utils/configuracionApp', () => ({
  aplicarApariencia: vi.fn(),
  CONFIGURACION_DEFECTO: {
    gymName: 'Spartan Gym',
    email: 'admin@spartangym.com',
    phone: '',
    currency: 'USD',
    taxRate: '15',
    theme: 'system',
    themeSource: 'system',
    accentColor: '#e50914',
    accentHoverColor: '#b91c1c',
    accentSoftColor: '#450a0a',
    appName: '',
    appLogo: '',
    appLogoNombre: '',
    logoPrincipal: '',
    logoPrincipalNombre: '',
    logoAcceso: '',
    logoAccesoNombre: '',
    fondoLogin: '',
    sessionTimeout: '30',
  },
  guardarConfiguracionApp: vi.fn((configuracion) => configuracion),
  leerConfiguracionApp: vi.fn(() => ({})),
  MONEDAS_DISPONIBLES: [
    { codigo: 'USD', nombre: 'Dolares', simbolo: '$', locale: 'en-US' },
  ],
  reemplazarConfiguracionApp: vi.fn((configuracion) => ({ currency: 'USD', ...configuracion })),
}));

vi.mock('../../../utils/logosApp', () => ({
  LOGOS_APP_DEFECTO: { principal: '', acceso: '', fondoLogin: '' },
  obtenerLogosApp: () => ({ principal: '', acceso: '', fondoLogin: '' }),
  conservarLogosAlRenombrar: (configuracion) => configuracion,
}));

vi.mock('../../../utils/tema', () => ({
  aplicarPreferenciaTema: vi.fn(),
  obtenerPreferenciaTemaGuardada: () => 'system',
}));

vi.mock('../../../services/api', () => ({
  configuracionApi: { guardar: vi.fn(), obtenerDelGimnasio: vi.fn(() => Promise.resolve({ gymName: 'Spartan Gym' })) },
}));

describe('configuración del sistema', () => {
  it('oculta los controles de alertas y de autenticación de dos pasos no implementados', async () => {
    render(<Configuracion />);
    await screen.findByRole('button', { name: /Guardar configuración/ });

    expect(screen.queryByRole('button', { name: 'Notificaciones' })).not.toBeInTheDocument();
    expect(screen.queryByText('Correos de Bienvenida')).not.toBeInTheDocument();
    expect(screen.queryByText('Recordatorios por SMS / WhatsApp')).not.toBeInTheDocument();
    expect(screen.queryByText('Reporte Diario de Caja')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Seguridad y Datos' }));

    expect(screen.queryByText('Autenticacion de Dos Pasos (2FA)')).not.toBeInTheDocument();
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
  });

  it('el administrador edita el nombre, los logos y los colores de su gimnasio', async () => {
    render(<Configuracion />);

    expect(await screen.findByLabelText(/Nombre del Gimnasio/)).toHaveValue('Spartan Gym');
    expect(screen.queryByText(/superadmin/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Apariencia' }));

    expect(screen.getByText('Predeterminado')).toBeInTheDocument();
    expect(screen.getByText('Hover')).toBeInTheDocument();
    expect(screen.queryByText(/superadmin/i)).not.toBeInTheDocument();
  });

  it('explica por qué no se guardó cuando la API rechaza el nombre', async () => {
    configuracionApi.guardar.mockRejectedValueOnce(
      Object.assign(new Error('Ya hay otro gimnasio registrado con ese nombre.'), { status: 409 }),
    );
    render(<Configuracion />);

    fireEvent.click(await screen.findByRole('button', { name: /Guardar configuración/ }));

    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Ya hay otro gimnasio registrado con ese nombre.'));
  });
});
