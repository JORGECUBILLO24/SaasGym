import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Sistema from './Sistema';

const mocks = vi.hoisted(() => ({ sistema: vi.fn(), resolverIncidente: vi.fn(), quitarCorreosFallidos: vi.fn() }));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const BIEN = { correo: { configurado: true, proveedor: 'brevo', pendientes: 0, fallidos: 0, ultimoError: null }, ultimoRespaldo: new Date().toISOString(), incidentes: [] };
const FALLO = { id: 'abc', origen: 'PagoService:80', mensaje: 'No se pudo cobrar a {}', excepcion: 'IllegalStateException', veces: 3, primeraVez: '2027-03-10T10:00:00Z', ultimaVez: '2027-03-10T12:00:00Z' };

describe('estado del sistema', () => {
  beforeEach(() => vi.resetAllMocks());

  it('dice que todo está bien', async () => {
    mocks.sistema.mockResolvedValue(BIEN);
    render(<Sistema />);
    expect(await screen.findByText('Sin fallos en los últimos 30 días.')).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Correo' })).toHaveTextContent('Funcionando');
    expect(screen.getByRole('region', { name: 'Respaldo' })).toHaveTextContent('Al día');
  });

  it('avisa de lo que falta configurar', async () => {
    mocks.sistema.mockResolvedValue({ ...BIEN, correo: { ...BIEN.correo, configurado: false }, ultimoRespaldo: null });
    render(<Sistema />);
    expect(await screen.findByRole('region', { name: 'Correo' })).toHaveTextContent('Sin configurar');
    expect(screen.getByRole('region', { name: 'Respaldo' })).toHaveTextContent('Sin configurar');
  });

  it('un respaldo viejo se ve como problema', async () => {
    mocks.sistema.mockResolvedValue({ ...BIEN, ultimoRespaldo: '2020-01-01T00:00:00Z' });
    render(<Sistema />);
    expect(await screen.findByRole('region', { name: 'Respaldo' })).toHaveTextContent('Atrasado');
  });

  it('enseña los fallos y deja marcarlos como resueltos', async () => {
    mocks.sistema.mockResolvedValue({ ...BIEN, incidentes: [FALLO] });
    mocks.resolverIncidente.mockResolvedValue(BIEN);
    render(<Sistema />);
    expect(await screen.findByText('No se pudo cobrar a {}')).toBeInTheDocument();
    expect(screen.getByText(/3 veces/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Marcar como resuelto: No se pudo cobrar a {}' }));
    await waitFor(() => expect(screen.getByText('Sin fallos en los últimos 30 días.')).toBeInTheDocument());
    expect(mocks.resolverIncidente).toHaveBeenCalledWith('abc');
  });

  it('enseña los correos que no salieron y su motivo', async () => {
    mocks.sistema.mockResolvedValue({ ...BIEN, correo: { ...BIEN.correo, fallidos: 2, pendientes: 1, ultimoError: 'clave inválida' } });
    mocks.quitarCorreosFallidos.mockResolvedValue(BIEN);
    render(<Sistema />);
    const correo = await screen.findByRole('region', { name: 'Correo' });
    expect(correo).toHaveTextContent('2 correos no salieron');
    expect(correo).toHaveTextContent('clave inválida');
    fireEvent.click(screen.getByRole('button', { name: 'Quitar de la lista' }));
    await waitFor(() => expect(correo).toHaveTextContent('Funcionando'));
  });
});
