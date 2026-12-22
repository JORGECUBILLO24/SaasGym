import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import EditarSocioModal from './EditarSocioModal';

const mocks = vi.hoisted(() => ({
  actualizar: vi.fn(),
  cambios: vi.fn(),
  asignarEntrenador: vi.fn(),
  listarPersonal: vi.fn(),
}));

vi.mock('../services/api', () => ({
  sociosApi: {
    actualizar: mocks.actualizar,
    cambios: mocks.cambios,
    asignarEntrenador: mocks.asignarEntrenador,
  },
  personalApi: { listar: mocks.listarPersonal },
}));

const socio = {
  id: 'socio-1',
  nombres: 'Ana',
  apellidos: 'López',
  email: 'ana@ejemplo.com',
  telefono: '+505 8888 0000',
  direccion: null,
  cedula: '0010101900001A',
};

describe('HU-08 editar datos del socio', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.cambios.mockResolvedValue([
      { fecha: '2026-12-03T22:30:00Z', actorEmail: 'recepcion@ejemplo.com', campos: ['teléfono', 'dirección'] },
    ]);
    mocks.listarPersonal.mockResolvedValue([]);
    mocks.asignarEntrenador.mockResolvedValue(undefined);
  });

  it('precarga los datos, muestra quién hizo el último cambio y envía los datos limpios', async () => {
    const actualizado = { ...socio, telefono: '+505 8888 1111', direccion: 'Del parque 2c al sur' };
    mocks.actualizar.mockResolvedValue(actualizado);
    const onGuardado = vi.fn();
    render(<EditarSocioModal socio={socio} onCerrar={vi.fn()} onGuardado={onGuardado} />);

    expect(screen.getByLabelText('Nombres')).toHaveValue('Ana');
    expect(screen.getByLabelText('Correo electrónico')).toHaveValue('ana@ejemplo.com');
    expect(await screen.findByText(/recepcion@ejemplo\.com · teléfono, dirección/)).toBeInTheDocument();
    expect(mocks.cambios).toHaveBeenCalledWith('socio-1');

    fireEvent.change(screen.getByLabelText('Teléfono'), { target: { value: ' +505 8888 1111 ' } });
    fireEvent.change(screen.getByLabelText('Dirección'), { target: { value: 'Del parque 2c al sur' } });
    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));

    await waitFor(() => expect(onGuardado).toHaveBeenCalledWith(actualizado, { cambiaCorreo: false }));
    expect(mocks.actualizar).toHaveBeenCalledWith('socio-1', {
      nombres: 'Ana',
      apellidos: 'López',
      email: 'ana@ejemplo.com',
      telefono: '+505 8888 1111',
      direccion: 'Del parque 2c al sur',
      cedula: '0010101900001A',
    });
  });

  it('avisa que cambiar el correo cierra las sesiones y muestra el error de correo repetido', async () => {
    mocks.actualizar.mockRejectedValue(new Error('Ese correo ya lo usa otra cuenta.'));
    const onGuardado = vi.fn();
    render(<EditarSocioModal socio={socio} onCerrar={vi.fn()} onGuardado={onGuardado} />);

    fireEvent.change(screen.getByLabelText('Correo electrónico'), { target: { value: 'otro@ejemplo.com' } });
    expect(screen.getByText(/deberá entrar con el correo nuevo/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Guardar cambios/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ese correo ya lo usa otra cuenta.');
    expect(onGuardado).not.toHaveBeenCalled();
  });

  it('se cierra con Escape', async () => {
    const onCerrar = vi.fn();
    render(<EditarSocioModal socio={socio} onCerrar={onCerrar} onGuardado={vi.fn()} />);
    await screen.findByText(/recepcion@ejemplo\.com/);

    fireEvent.keyDown(window, { key: 'Escape' });

    expect(onCerrar).toHaveBeenCalledOnce();
  });
});
