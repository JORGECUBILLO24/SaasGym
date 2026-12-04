import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import Configuracion from './Configuracion';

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
  sincronizarConfiguracionRemota: vi.fn(() => Promise.resolve({})),
}));

vi.mock('../../../utils/logosApp', () => ({
  LOGOS_APP_DEFECTO: { principal: '', acceso: '', fondoLogin: '' },
  obtenerLogosApp: () => ({ principal: '', acceso: '', fondoLogin: '' }),
}));

vi.mock('../../../utils/tema', () => ({
  aplicarPreferenciaTema: vi.fn(),
  obtenerPreferenciaTemaGuardada: () => 'system',
}));

vi.mock('../../../services/api', () => ({
  authStorage: { getUser: () => ({ rol: 'ROLE_ADMIN' }) },
  configuracionApi: { guardar: vi.fn() },
}));

describe('configuración del sistema', () => {
  it('oculta los controles de alertas y de autenticación de dos pasos no implementados', () => {
    render(<Configuracion />);

    expect(screen.queryByRole('button', { name: 'Notificaciones' })).not.toBeInTheDocument();
    expect(screen.queryByText('Correos de Bienvenida')).not.toBeInTheDocument();
    expect(screen.queryByText('Recordatorios por SMS / WhatsApp')).not.toBeInTheDocument();
    expect(screen.queryByText('Reporte Diario de Caja')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Seguridad y Datos' }));

    expect(screen.queryByText('Autenticacion de Dos Pasos (2FA)')).not.toBeInTheDocument();
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
  });
});
