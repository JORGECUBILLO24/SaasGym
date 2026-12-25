import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PaginaPrincipal from './PaginaPrincipal';

const mocks = vi.hoisted(() => ({ producto: vi.fn(), guardarProducto: vi.fn(), planes: vi.fn() }));
vi.mock('../../services/api', () => ({ plataformaApi: mocks }));

const VACIO = { correo: null, whatsapp: null, politicaReembolso: null, politicaPublicada: false, politicaCambiadaEl: null, actualizadoPor: null, actualizadoEn: null };
const abrir = async () => {
  mocks.producto.mockResolvedValue(VACIO);
  mocks.planes.mockResolvedValue([{ id: 'a', nombre: 'Uno', publico: true, activo: true }, { id: 'b', nombre: 'Especial', publico: false, activo: true }]);
  render(<PaginaPrincipal />, { wrapper: MemoryRouter });
  await screen.findByRole('button', { name: 'Guardar' });
};
const guardar = () => fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));

describe('lo que se ve en la página principal', () => {
  beforeEach(() => vi.resetAllMocks());

  it('dice qué planes se ven y guarda el contacto en limpio', async () => {
    await abrir();
    expect(screen.getByRole('region', { name: 'Planes que se ven' })).toHaveTextContent('Uno.');
    expect(screen.queryByText(/Especial/)).not.toBeInTheDocument();
    mocks.guardarProducto.mockResolvedValue({ ...VACIO, whatsapp: '50555550100' });
    fireEvent.change(screen.getByLabelText('WhatsApp, con código de país'), { target: { value: '+505 5555-0100' } });
    guardar();
    await waitFor(() => expect(mocks.guardarProducto).toHaveBeenCalledWith({ correo: null, whatsapp: '50555550100', politicaReembolso: null, politicaPublicada: false }));
    expect(await screen.findByRole('status')).toHaveTextContent('Guardado.');
  });

  it('el borrador no se publica con espacios sin llenar', async () => {
    await abrir();
    fireEvent.click(screen.getByRole('button', { name: 'Empezar con un borrador' }));
    fireEvent.click(screen.getByRole('checkbox', { name: /^Publicarla/ }));
    guardar();
    expect(await screen.findByRole('alert')).toHaveTextContent('falta llenar: [número]');
    expect(mocks.guardarProducto).not.toHaveBeenCalled();

    mocks.guardarProducto.mockResolvedValue({ ...VACIO, politicaPublicada: true, politicaCambiadaEl: '2027-03-10' });
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: '# Plazo\n- Siete días' } });
    expect(screen.getByRole('heading', { name: 'Plazo' })).toBeInTheDocument();
    guardar();
    expect(await screen.findByRole('link', { name: 'Verla' })).toHaveAttribute('href', '/reembolsos');
  });

  it('el error de la API se ve', async () => {
    await abrir();
    mocks.guardarProducto.mockRejectedValue(Object.assign(new Error('Revisa el correo.'), { status: 400 }));
    guardar();
    expect(await screen.findByRole('alert')).toHaveTextContent('Revisa el correo.');
  });
});
