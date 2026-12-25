import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import RegistrarGimnasio, { slugDesdeNombre } from './RegistrarGimnasio';

const mocks = vi.hoisted(() => ({
  registrar: vi.fn(),
  planes: vi.fn(),
}));

vi.mock('../../services/api', () => ({
  plataformaApi: mocks,
}));

const escribir = (etiqueta, valor) => {
  fireEvent.change(screen.getByLabelText(etiqueta), { target: { value: valor } });
};

describe('HU-01: registro de gimnasio por el superadministrador', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.planes.mockResolvedValue([
      { id: 'p1', nombre: 'Uno', precio: 20, moneda: 'USD', activo: true },
      { id: 'p2', nombre: 'Viejo', precio: 10, moneda: 'USD', activo: false },
    ]);
  });

  it('arma el slug desde el nombre comercial', () => {
    expect(slugDesdeNombre('  Gimnasio Ñandú Norte! ')).toBe('gimnasio-nandu-norte');
    expect(slugDesdeNombre('---')).toBe('');
  });

  it('no pide ninguna contraseña', () => {
    const { container } = render(<RegistrarGimnasio />, { wrapper: MemoryRouter });
    expect(container.textContent).not.toMatch(/clave|contraseña/i);
    expect(container.querySelector('[type="password"], [autocomplete="new-password"]')).toBeNull();
  });

  it('envía gimnasio, administrador y sucursal principal, y muestra el enlace de acceso', async () => {
    mocks.registrar.mockResolvedValue({
      gimnasioId: 'g2',
      nombreComercial: 'Gym Prueba Norte',
      slug: 'gym-prueba-norte',
      correoAdministrador: 'admin@ejemplo.com',
      administradorId: 'u1',
      sucursalPrincipalId: 's1',
      enlaceAcceso: 'https://web.ejemplo.com/r?token=abc',
      enlaceVence: '2026-12-22T02:30:00Z',
    });
    render(<RegistrarGimnasio />, { wrapper: MemoryRouter });

    escribir('Nombre comercial', 'Gym Prueba Norte');
    expect(screen.getByLabelText('Slug (identificador para iniciar sesión)')).toHaveValue('gym-prueba-norte');
    escribir('Correo del gimnasio', 'contacto@ejemplo.com');
    escribir('Teléfono', '+505 2222 0000');
    escribir('Nombres', 'Ana');
    escribir('Apellidos', 'Pérez');
    escribir('Correo (usuario)', 'admin@ejemplo.com');
    escribir('Ubicación', 'Managua');
    // Solo se ofrecen los planes activos.
    const plan = await screen.findByLabelText('Plan');
    expect(within(plan).getAllByRole('option').map((opcion) => opcion.textContent)).toEqual(['Sin plan: sin límites y con todo', 'Uno, US$ 20.00 al mes']);
    escribir('Plan', 'p1');
    escribir('Capacidad (aforo)', '120');
    // Horario elegido con selectores, sin escribir: abre de lunes a sábado de 5:30 AM a 9:00 PM.
    fireEvent.click(screen.getByRole('button', { name: 'Lun a vie' }));
    fireEvent.click(screen.getByRole('button', { name: 'Sábado' }));
    // La hora se elige en el reloj: toca la hora, luego los minutos, y Ok.
    fireEvent.click(screen.getByLabelText('Hora de apertura'));
    fireEvent.click(screen.getByRole('button', { name: '5 en punto' }));
    fireEvent.click(screen.getByRole('button', { name: '30 minutos' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));
    expect(screen.getByLabelText('Hora de apertura')).toHaveTextContent('05:30 AM');
    fireEvent.click(screen.getByLabelText('Hora de cierre'));
    fireEvent.click(screen.getByRole('button', { name: '9 en punto' }));
    fireEvent.click(screen.getByRole('button', { name: 'Ok' }));

    fireEvent.click(screen.getByRole('button', { name: /Registrar gimnasio/ }));

    await waitFor(() => expect(mocks.registrar).toHaveBeenCalledOnce());
    expect(mocks.registrar).toHaveBeenCalledWith({
      nombreComercial: 'Gym Prueba Norte',
      correo: 'contacto@ejemplo.com',
      telefono: '+505 2222 0000',
      slug: 'gym-prueba-norte',
      planId: 'p1',
      administrador: {
        nombres: 'Ana',
        apellidos: 'Pérez',
        correo: 'admin@ejemplo.com',
        telefono: undefined,
      },
      sucursalPrincipal: {
        nombre: 'Sucursal Central',
        ubicacion: 'Managua',
        telefono: undefined,
        capacidad: 120,
        horarioApertura: '05:30 AM',
        horarioCierre: '09:00 PM',
        diasAtencion: ['LU', 'MA', 'MI', 'JU', 'VI', 'SA'],
      },
    });
    const aviso = await screen.findByRole('status');
    expect(aviso).toHaveTextContent('gym-prueba-norte');
    expect(aviso).toHaveTextContent('admin@ejemplo.com');
    expect(screen.getByLabelText('Enlace de acceso')).toHaveValue('https://web.ejemplo.com/r?token=abc');
    expect(screen.getByRole('link', { name: 'Ver el gimnasio' })).toHaveAttribute('href', '/plataforma/gimnasios/g2');
    // El enlace no se repite: el formulario no vuelve hasta que se pida registrar otro.
    expect(screen.queryByLabelText('Nombre comercial')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Registrar otro gimnasio' }));
    expect(screen.getByLabelText('Nombre comercial')).toHaveValue('');
    expect(screen.queryByLabelText('Enlace de acceso')).not.toBeInTheDocument();
  });

  it('no deja registrar una sucursal sin días de atención', async () => {
    render(<RegistrarGimnasio />, { wrapper: MemoryRouter });
    ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo']
      .forEach((dia) => fireEvent.click(screen.getByRole('button', { name: dia })));

    expect(screen.getByText('Elige al menos un día.')).toBeInTheDocument();
    fireEvent.submit(screen.getByRole('button', { name: /Registrar gimnasio/ }).closest('form'));
    expect(await screen.findByText('Elige al menos un día en que abre la sucursal.')).toBeInTheDocument();
    expect(mocks.registrar).not.toHaveBeenCalled();
  });

  it('sin la lista de planes se puede registrar igual', async () => {
    mocks.planes.mockRejectedValue(new Error('sin conexión'));
    render(<RegistrarGimnasio />, { wrapper: MemoryRouter });
    await waitFor(() => expect(mocks.planes).toHaveBeenCalled());
    expect(screen.queryByLabelText('Plan')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Registrar gimnasio/ })).toBeEnabled();
  });

  it('muestra el error de la API (por ejemplo, slug repetido)', async () => {
    mocks.registrar.mockRejectedValue(new Error('Ya existe un gimnasio con ese slug.'));
    render(<RegistrarGimnasio />, { wrapper: MemoryRouter });

    escribir('Nombre comercial', 'Spartan Gym');
    escribir('Correo del gimnasio', 'otro@ejemplo.com');
    escribir('Teléfono', '2222');
    escribir('Nombres', 'Ana');
    escribir('Apellidos', 'Pérez');
    escribir('Correo (usuario)', 'admin2@ejemplo.com');
    escribir('Ubicación', 'Managua');
    escribir('Capacidad (aforo)', '50');
    fireEvent.click(screen.getByRole('button', { name: /Registrar gimnasio/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ya existe un gimnasio con ese slug.');
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });
});
