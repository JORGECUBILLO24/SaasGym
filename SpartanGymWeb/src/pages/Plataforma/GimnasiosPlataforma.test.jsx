import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import GimnasiosPlataforma from './GimnasiosPlataforma';

const mocks = vi.hoisted(() => ({
  listar: vi.fn(), cambiarEstado: vi.fn(), cambiarMoneda: vi.fn(), administradores: vi.fn(), enlaceAcceso: vi.fn(),
}));

vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const NORTE = {
  id: 'g1', nombre: 'Iron Norte', slug: 'iron-norte', activo: true, fechaAlta: '2026-07-10T15:00:00Z',
  moneda: 'NIO',
  sucursales: 3, sociosRegistrados: 128, sociosConAccesoHoy: 97, ultimaActividad: '2026-12-21T02:15:00Z',
};
const SUR = {
  id: 'g2', nombre: 'Titan Sur', slug: 'titan-sur', activo: false, fechaAlta: '2026-12-01T15:00:00Z',
  moneda: 'NIO',
  sucursales: 1, sociosRegistrados: 0, sociosConAccesoHoy: 0, ultimaActividad: null,
};
const ADMINS = [
  { id: 'u1', nombre: 'Ana Pérez', correo: 'ana@ejemplo.com' },
  { id: 'u2', nombre: 'Luis Mora', correo: 'luis@ejemplo.com' },
];

const tarjeta = async (nombre) => (await screen.findByRole('heading', { name: nombre })).closest('article');
const renderizar = () => render(<MemoryRouter><GimnasiosPlataforma /></MemoryRouter>);
const boton = (dentro, name) => within(dentro).getByRole('button', { name });

describe('gimnasios de la plataforma', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mocks.listar.mockResolvedValue([NORTE, SUR]);
    mocks.administradores.mockResolvedValue(ADMINS);
  });

  it('muestra los ocho datos de cada gimnasio', async () => {
    renderizar();
    const norte = await tarjeta('Iron Norte');
    expect(norte).toHaveTextContent('iron-norte');
    expect(norte).toHaveTextContent('Activo');
    expect(within(norte).getByText('Alta').parentElement).toHaveTextContent(/10.*jul.*2026/i);
    expect(within(norte).getByText('Sucursales').parentElement).toHaveTextContent('3');
    expect(within(norte).getByText('Socios registrados').parentElement).toHaveTextContent('128');
    expect(within(norte).getByText('Con acceso hoy').parentElement).toHaveTextContent('97');
    // 02:15 UTC del 21 es todavía el 20 en Managua.
    expect(within(norte).getByText('Última actividad').parentElement).toHaveTextContent(/20.*dic.*8:15/i);

    const sur = await tarjeta('Titan Sur');
    expect(sur).toHaveTextContent('Suspendido');
    expect(within(sur).getByText('Última actividad').parentElement).toHaveTextContent('Sin actividad');
  });

  it('suspender pide confirmación con el nombre; cancelar no llama a la API', async () => {
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.click(boton(norte, 'Suspender'));
    expect(within(norte).getByText(/¿Suspender Iron Norte\?/)).toBeInTheDocument();
    fireEvent.click(boton(norte, 'Cancelar'));
    expect(within(norte).queryByText(/¿Suspender/)).not.toBeInTheDocument();
    expect(mocks.cambiarEstado).not.toHaveBeenCalled();
  });

  it('al confirmar lo suspende solo a él', async () => {
    mocks.cambiarEstado.mockResolvedValue({ id: 'g1', activo: false });
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.click(boton(norte, 'Suspender'));
    fireEvent.click(boton(norte, 'Sí, suspender'));
    expect(await within(norte).findByText('Suspendido')).toBeInTheDocument();
    expect(mocks.cambiarEstado).toHaveBeenCalledExactlyOnceWith('g1', false);
    expect(boton(norte, 'Reactivar')).toBeInTheDocument();
  });

  it('la plataforma puede cambiar la moneda y avisa que no convierte los montos', async () => {
    mocks.cambiarMoneda.mockResolvedValue({ id: 'g1', moneda: 'USD' });
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.change(within(norte).getByLabelText('Moneda del gimnasio'), { target: { value: 'USD' } });
    fireEvent.click(boton(norte, 'Guardar moneda'));

    expect(mocks.cambiarMoneda).toHaveBeenCalledExactlyOnceWith('g1', 'USD');
    expect(await within(norte).findByRole('status')).toHaveTextContent(/montos guardados no se convierten/i);
  });

  it('reactivar avisa que cada quien vuelve a iniciar sesión', async () => {
    mocks.cambiarEstado.mockResolvedValue({ id: 'g2', activo: true });
    renderizar();
    const sur = await tarjeta('Titan Sur');
    fireEvent.click(boton(sur, 'Reactivar'));
    expect(await within(sur).findByText('Activo')).toBeInTheDocument();
    expect(mocks.cambiarEstado).toHaveBeenCalledWith('g2', true);
    expect(within(sur).getByRole('status')).toHaveTextContent(/volver a iniciar sesión/);
  });

  it('si no se pudo cambiar, lo dice y deja el estado como estaba', async () => {
    mocks.cambiarEstado.mockRejectedValue(new Error('Gimnasio no encontrado.'));
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.click(boton(norte, 'Suspender'));
    fireEvent.click(boton(norte, 'Sí, suspender'));
    expect(await within(norte).findByRole('alert')).toHaveTextContent('Gimnasio no encontrado.');
    expect(within(norte).getByText('Activo')).toBeInTheDocument();
  });

  it('restaurar acceso: se elige al administrador y aparece su enlace', async () => {
    mocks.enlaceAcceso.mockResolvedValue({ enlace: 'https://web.ejemplo.com/r?token=abc', vence: '2026-12-22T02:30:00Z' });
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.click(boton(norte, 'Restaurar acceso'));
    fireEvent.click(await within(norte).findByRole('radio', { name: /Luis Mora/ }));
    expect(norte).toHaveTextContent(/sesiones abiertas/);
    fireEvent.click(boton(norte, 'Generar enlace'));

    expect(await within(norte).findByLabelText('Enlace de acceso')).toHaveValue('https://web.ejemplo.com/r?token=abc');
    expect(mocks.enlaceAcceso).toHaveBeenCalledExactlyOnceWith('g1', 'u2');
    expect(within(norte).getByText(/Se muestra una sola vez/)).toBeInTheDocument();
    expect(boton(norte, 'Copiar')).toBeInTheDocument();
    expect(norte).toHaveTextContent('Luis Mora');
  });

  it('no genera nada hasta elegir a alguien', async () => {
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.click(boton(norte, 'Restaurar acceso'));
    await within(norte).findByRole('radio', { name: /Ana Pérez/ });
    expect(boton(norte, 'Generar enlace')).toBeDisabled();
  });

  it('un 409 (suspendido) enseña el mensaje de la API', async () => {
    mocks.enlaceAcceso.mockRejectedValue(new Error('Reactiva el gimnasio antes de restaurar el acceso.'));
    renderizar();
    const sur = await tarjeta('Titan Sur');
    fireEvent.click(boton(sur, 'Restaurar acceso'));
    fireEvent.click(await within(sur).findByRole('radio', { name: /Ana Pérez/ }));
    fireEvent.click(boton(sur, 'Generar enlace'));
    expect(await within(sur).findByRole('alert')).toHaveTextContent('Reactiva el gimnasio antes de restaurar el acceso.');
  });

  it('actualizar la lista no borra un enlace que todavía no se copió', async () => {
    mocks.enlaceAcceso.mockResolvedValue({ enlace: 'https://web.ejemplo.com/r?token=abc', vence: '2026-12-22T02:30:00Z' });
    renderizar();
    const norte = await tarjeta('Iron Norte');
    fireEvent.click(boton(norte, 'Restaurar acceso'));
    fireEvent.click(await within(norte).findByRole('radio', { name: /Ana Pérez/ }));
    fireEvent.click(boton(norte, 'Generar enlace'));
    await within(norte).findByLabelText('Enlace de acceso');
    fireEvent.click(screen.getByRole('button', { name: 'Actualizar' }));
    await waitFor(() => expect(mocks.listar).toHaveBeenCalledTimes(2));
    expect(screen.getByLabelText('Enlace de acceso')).toHaveValue('https://web.ejemplo.com/r?token=abc');
  });

  it('si la lista falla se puede reintentar', async () => {
    mocks.listar.mockRejectedValueOnce(new Error('Error 503'));
    renderizar();
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo cargar la lista de gimnasios.');
    expect(screen.queryByText(/Todavía no hay gimnasios/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Actualizar' }));
    expect(await screen.findByRole('heading', { name: 'Iron Norte' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
