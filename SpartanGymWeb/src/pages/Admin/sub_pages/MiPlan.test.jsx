import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import RequiereModulo from '../../../components/RequiereModulo';
import { ModulosProvider } from '../../../context/ModulosContext';
import MiPlan from './MiPlan';

const mocks = vi.hoisted(() => ({ plan: vi.fn(), modulos: vi.fn() }));
const producto = vi.hoisted(() => ({ publico: vi.fn() }));
vi.mock('../../../services/api', () => ({
  suscripcionApi: mocks, productoApi: producto,
  puestosApi: { mio: () => Promise.resolve({ todo: true, puesto: null, permisos: [] }) }, fiscalApi: { activa: () => Promise.resolve({ activa: false }) },
}));

const PLAN = {
  id: 'p1', nombre: 'Uno', sucursales: { usados: 1, maximo: 1, adicionales: 0 }, personal: { usados: 2, maximo: 6, adicionales: 1 },
  socios: { usados: 1200, maximo: null, adicionales: 0 }, modulos: ['TIENDA'], modulosAdicionales: [],
};

describe('mi plan', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    producto.publico.mockRejectedValue(new Error('sin conexión'));
  });

  it('dice a quién escribirle y enlaza la política de reembolso, si están puestos', async () => {
    mocks.plan.mockResolvedValue({ plan: PLAN, estado: 'AL_DIA', enPrueba: false, venceEl: null, diasRestantes: null });
    producto.publico.mockResolvedValue({ contacto: { correo: null, whatsapp: '50555550100' }, planes: [], politicaReembolso: { texto: 'Hola', cambiadaEl: '2027-01-01' } });
    render(<MiPlan />);
    expect(await screen.findByRole('link', { name: 'WhatsApp +50555550100' })).toHaveAttribute('href', expect.stringContaining('https://wa.me/50555550100?text='));
    expect(screen.getByRole('link', { name: 'política de reembolso' })).toHaveAttribute('href', '/reembolsos');
  });

  it('dice cuánto usa, qué incluye y cuándo vence', async () => {
    mocks.plan.mockResolvedValue({ plan: PLAN, estado: 'AL_DIA', enPrueba: false, venceEl: '2027-03-15', diasRestantes: 12 });
    render(<MiPlan />);
    expect(await screen.findByRole('heading', { name: 'Uno' })).toBeInTheDocument();
    expect(screen.getByText('Tu suscripción vence el 15 mar 2027, en 12 días.')).toBeInTheDocument();
    expect(screen.getByText('1 de 1')).toBeInTheDocument();
    expect(screen.getByText('Llegó al límite.')).toBeInTheDocument();
    expect(screen.getByText('2 de 6')).toBeInTheDocument();
    expect(screen.getByText('1,200, sin límite')).toBeInTheDocument();
    expect(screen.getByText('Tienda').closest('li')).not.toHaveTextContent('no incluido');
    expect(screen.getByText('Finanzas').closest('li')).toHaveTextContent('no incluido');
  });

  it('si no carga, deja reintentar', async () => {
    mocks.plan.mockRejectedValue(new Error('sin conexión'));
    render(<MiPlan />);
    expect(await screen.findByRole('button', { name: /Reintentar/ })).toBeInTheDocument();
  });
});

describe('una parte que el plan no trae', () => {
  const abrir = (modulos) => {
    if (modulos) mocks.modulos.mockResolvedValue({ modulos });
    else mocks.modulos.mockRejectedValue(new Error('sin conexión'));
    render(
      <MemoryRouter initialEntries={['/admin/tienda']}>
        <ModulosProvider>
          <Routes>
            <Route element={<RequiereModulo modulo="TIENDA" />}><Route path="/admin/tienda" element={<p>La tienda</p>} /></Route>
          </Routes>
        </ModulosProvider>
      </MemoryRouter>,
    );
  };

  it('se explica, con el camino a su plan', async () => {
    abrir(['RUTINAS']);
    expect(await screen.findByRole('heading', { name: 'Tienda no viene en tu plan' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ver mi plan' })).toHaveAttribute('href', '/admin/configuracion/plan');
    expect(screen.queryByText('La tienda')).not.toBeInTheDocument();
  });

  it.each([[['TIENDA']], [null]])('con %j se abre como siempre', async (modulos) => {
    abrir(modulos);
    expect(await screen.findByText('La tienda')).toBeInTheDocument();
  });
});
