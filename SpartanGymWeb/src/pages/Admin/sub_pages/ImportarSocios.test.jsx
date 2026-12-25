import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import ImportarSocios from './ImportarSocios';

const api = vi.hoisted(() => ({ listar: vi.fn(), revisar: vi.fn(), importar: vi.fn(), deshacer: vi.fn(), invitar: vi.fn() }));
vi.mock('../../../services/api', () => ({ importacionesApi: api }));

const ANTERIOR = { id: 'i1', archivo: 'viejos.xlsx', importados: 12, creadaEn: '2026-12-20T10:00:00-06:00', invitadosEn: null, deshechaEn: null, sePuedeDeshacer: true };
const archivo = new File(['Nombres,Apellidos,Cédula,Correo\nAna,Paz,1234567,a@ejemplo.test\nBeto,Paz,,b@ejemplo.test'], 'socios.csv');
const elegir = () => fireEvent.change(screen.getByLabelText('Archivo de socios'), { target: { files: [archivo] } });
const pantalla = () => render(<MemoryRouter><ImportarSocios /></MemoryRouter>);

describe('importar socios', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.listar.mockResolvedValue([]);
    api.revisar.mockResolvedValue({ entran: 1, vencidas: 0, sinMembresia: 1, problemas: [{ fila: 2, motivo: 'El campo cédula es obligatorio.' }], aviso: null });
  });

  it('revisa antes de guardar, dice qué filas no entran y luego importa', async () => {
    api.importar.mockResolvedValue({ ...ANTERIOR, importados: 1 });
    pantalla();
    elegir();
    expect(await screen.findByText('Entra 1 socio')).toBeInTheDocument();
    expect(screen.getByText('El campo cédula es obligatorio.')).toBeInTheDocument();
    // La fila 2 de datos es la línea 3 del archivo.
    expect(screen.getByText('Línea 3')).toBeInTheDocument();
    expect(api.importar).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Importar 1 socio' }));
    expect(await screen.findByText(/Se importó 1 socio/)).toBeInTheDocument();
    expect(api.importar.mock.calls[0][0]).toMatchObject({ archivo: 'socios.csv', filas: [{ nombres: 'Ana' }, { nombres: 'Beto' }] });
    expect(api.listar).toHaveBeenCalledTimes(2);
  });

  it('si el plan no alcanza, no deja importar', async () => {
    api.revisar.mockResolvedValue({ entran: 1, vencidas: 0, sinMembresia: 0, problemas: [], aviso: 'El plan incluye 1 socio' });
    pantalla();
    elegir();
    expect(await screen.findByText('El plan incluye 1 socio')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Importar 1 socio' })).toBeDisabled();
  });

  it('deshace una importación reciente y pide confirmación', async () => {
    api.listar.mockResolvedValue([ANTERIOR]);
    api.deshacer.mockResolvedValue({});
    pantalla();
    fireEvent.click(await screen.findByRole('button', { name: 'Deshacer' }));
    expect(api.deshacer).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Quitar 12 socios' }));
    await waitFor(() => expect(api.deshacer).toHaveBeenCalledWith('i1'));
  });

  it('invita por correo una sola vez', async () => {
    api.listar.mockResolvedValue([{ ...ANTERIOR, sePuedeDeshacer: false }]);
    api.invitar.mockResolvedValue({});
    pantalla();
    fireEvent.click(await screen.findByRole('button', { name: 'Invitar por correo' }));
    fireEvent.click(screen.getByRole('button', { name: 'Escribir a 12 socios' }));
    await waitFor(() => expect(api.invitar).toHaveBeenCalledWith('i1'));
    expect(screen.queryByRole('button', { name: 'Deshacer' })).not.toBeInTheDocument();
  });
});
