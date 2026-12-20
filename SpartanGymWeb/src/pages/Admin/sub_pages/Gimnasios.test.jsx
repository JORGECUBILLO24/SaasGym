import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Gimnasios, { slugDesdeNombre } from './Gimnasios';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(),
  registrar: vi.fn(),
}));

vi.mock('../../../services/api', () => ({
  gimnasiosApi: { listar: mocks.listar, registrar: mocks.registrar },
}));

const escribir = (etiqueta, valor) => {
  fireEvent.change(screen.getByLabelText(etiqueta), { target: { value: valor } });
};

describe('HU-01: registro de gimnasio por el superadministrador', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.listar.mockResolvedValue([
      { id: 'g1', nombreComercial: 'Spartan Gym', correo: 'contacto@ejemplo.com', slug: 'spartan-gym', activo: true },
    ]);
  });

  it('arma el slug desde el nombre comercial', () => {
    expect(slugDesdeNombre('  Gimnasio Ñandú Norte! ')).toBe('gimnasio-nandu-norte');
    expect(slugDesdeNombre('---')).toBe('');
  });

  it('lista los gimnasios existentes', async () => {
    render(<Gimnasios />);
    expect(await screen.findByText('Spartan Gym')).toBeInTheDocument();
    expect(screen.getByText('spartan-gym')).toBeInTheDocument();
  });

  it('envía gimnasio, administrador y sucursal principal, y muestra los datos de acceso', async () => {
    mocks.registrar.mockResolvedValue({
      gimnasioId: 'g2',
      nombreComercial: 'Gym Prueba Norte',
      slug: 'gym-prueba-norte',
      correoAdministrador: 'admin@ejemplo.com',
      administradorId: 'u1',
      sucursalPrincipalId: 's1',
    });
    render(<Gimnasios />);
    await screen.findByText('Spartan Gym');

    escribir('Nombre comercial', 'Gym Prueba Norte');
    expect(screen.getByLabelText('Slug (identificador para iniciar sesión)')).toHaveValue('gym-prueba-norte');
    escribir('Correo del gimnasio', 'contacto@ejemplo.com');
    escribir('Teléfono', '+505 2222 0000');
    escribir('Nombres', 'Ana');
    escribir('Apellidos', 'Pérez');
    escribir('Correo (usuario)', 'admin@ejemplo.com');
    escribir('Clave temporal', 'Temporal123!');
    escribir('Ubicación', 'Managua');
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
      administrador: {
        nombres: 'Ana',
        apellidos: 'Pérez',
        correo: 'admin@ejemplo.com',
        password: 'Temporal123!',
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
    expect(aviso).toHaveTextContent('Temporal123!');
    expect(mocks.listar).toHaveBeenCalledTimes(2);
  });

  it('no deja registrar una sucursal sin días de atención', async () => {
    render(<Gimnasios />);
    await screen.findByText('Spartan Gym');
    ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo']
      .forEach((dia) => fireEvent.click(screen.getByRole('button', { name: dia })));

    expect(screen.getByText('Elige al menos un día.')).toBeInTheDocument();
    fireEvent.submit(screen.getByRole('button', { name: /Registrar gimnasio/ }).closest('form'));
    expect(await screen.findByText('Elige al menos un día en que abre la sucursal.')).toBeInTheDocument();
    expect(mocks.registrar).not.toHaveBeenCalled();
  });

  it('muestra el error de la API (por ejemplo, slug repetido)', async () => {
    mocks.registrar.mockRejectedValue(new Error('Ya existe un gimnasio con ese slug.'));
    render(<Gimnasios />);
    await screen.findByText('Spartan Gym');

    escribir('Nombre comercial', 'Spartan Gym');
    escribir('Correo del gimnasio', 'otro@ejemplo.com');
    escribir('Teléfono', '2222');
    escribir('Nombres', 'Ana');
    escribir('Apellidos', 'Pérez');
    escribir('Correo (usuario)', 'admin2@ejemplo.com');
    escribir('Clave temporal', 'Temporal123!');
    escribir('Ubicación', 'Managua');
    escribir('Capacidad (aforo)', '50');
    fireEvent.click(screen.getByRole('button', { name: /Registrar gimnasio/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ya existe un gimnasio con ese slug.');
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });
});
