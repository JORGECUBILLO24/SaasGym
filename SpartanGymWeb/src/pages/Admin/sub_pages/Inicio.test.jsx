import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import Inicio from './Inicio';

const enDias = (dias) => {
  const fecha = new Date();
  fecha.setDate(fecha.getDate() + dias);
  return `${fecha.getFullYear()}-${String(fecha.getMonth() + 1).padStart(2, '0')}-${String(fecha.getDate()).padStart(2, '0')}`;
};

vi.mock('../../../utils/configuracionApp', () => ({
  useConfiguracionApp: () => ({ currency: 'NIO' }),
  obtenerNombreGimnasio: () => 'Iron Norte',
  formatearMoneda: (valor) => `C$ ${valor}`,
}));
vi.mock('../../../services/api', () => ({
  reportesApi: { resumen: () => Promise.resolve({ totalSocios: 40, ingresosTotales: 1000, margenNeto: 30 }) },
  personalApi: { listar: () => Promise.resolve([{ activo: true }, { activo: false }]) },
  inventarioApi: {
    listar: () => Promise.resolve([
      { id: 'p1', nombre: 'Agua', stock: 2, unidad: 'unidad', sucursalId: 's1' },
      { id: 'p2', nombre: 'Proteína en polvo', stock: 2270, unidad: 'g', sucursalId: 's1' },
      { id: 'p3', nombre: 'Creatina', stock: 300, unidad: 'g', sucursalId: 's1' },
    ]),
  },
  operacionApi: {
    inicioRecepcion: () => Promise.resolve({
      proximosVencimientos: [{ id: 'm1', socio: 'Ana López', tipoMembresia: 'Mensual', fechaVencimiento: enDias(3) }],
    }),
  },
  membresiasApi: { tipos: () => Promise.resolve([{}, {}]) },
  sucursalesApi: { listar: () => Promise.resolve([{ id: 's1', nombre: 'Sucursal Centro' }]) },
}));

describe('inicio del administrador', () => {
  it('muestra lo que requiere atención en vez de repetir el menú', async () => {
    render(<MemoryRouter><Inicio /></MemoryRouter>);

    const vencimientos = await screen.findByRole('region', { name: 'Membresías por vencer' });
    expect(await within(vencimientos).findByText('Ana López')).toBeInTheDocument();
    expect(within(vencimientos).getByText('En 3 días')).toBeInTheDocument();

    const stock = screen.getByRole('region', { name: 'Productos por reponer' });
    expect(within(stock).getByText('Agua')).toBeInTheDocument();
    expect(within(stock).getByText('Creatina')).toBeInTheDocument();
    // 2270 g no es stock bajo aunque sea más de 5: el umbral va según la unidad.
    expect(within(stock).queryByText('Proteína en polvo')).not.toBeInTheDocument();
    expect(within(stock).getAllByText('Sucursal Centro')).toHaveLength(2);

    expect(screen.queryByText('Rendimiento')).not.toBeInTheDocument();
    expect(screen.queryByText('Turnos')).not.toBeInTheDocument();
    expect(screen.queryByText('Gestion de usuarios')).not.toBeInTheDocument();
  });
});
