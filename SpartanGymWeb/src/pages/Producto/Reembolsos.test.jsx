import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import Reembolsos from './Reembolsos';

const mocks = vi.hoisted(() => ({ publico: vi.fn() }));
vi.mock('../../services/api', () => ({ productoApi: mocks }));

const abrir = () => render(
  <MemoryRouter initialEntries={['/reembolsos']}>
    <Routes><Route path="/reembolsos" element={<Reembolsos />} /><Route path="/" element={<p>Inicio</p>} /></Routes>
  </MemoryRouter>,
);
const respuesta = (politicaReembolso) => ({ contacto: { correo: null, whatsapp: null }, planes: [], politicaReembolso });

describe('política de reembolso', () => {
  it('se lee con sus subtítulos y puntos, y nada de lo escrito se vuelve HTML', async () => {
    mocks.publico.mockResolvedValue(respuesta({ texto: 'Hola\nsigue\n\n# Cuándo\n- Uno\n- <b>Dos</b>\n\nFin', cambiadaEl: '2027-03-10' }));
    const { container } = abrir();
    expect(await screen.findByText('Vigente desde el 10 mar 2027.')).toBeInTheDocument();
    expect(screen.getByText('Hola sigue')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'Cuándo' })).toBeInTheDocument();
    expect([...container.querySelectorAll('article li')].map((punto) => punto.textContent)).toEqual(['Uno', '<b>Dos</b>']);
    expect(screen.getByRole('link', { name: 'Reembolsos' })).toHaveAttribute('href', '/reembolsos');
  });

  it('sin publicar lleva al inicio', async () => {
    mocks.publico.mockResolvedValue(respuesta(null));
    abrir();
    expect(await screen.findByText('Inicio')).toBeInTheDocument();
  });

  it('si no carga lo dice, en vez de llevar al inicio', async () => {
    mocks.publico.mockRejectedValue(new Error('sin conexión'));
    abrir();
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo cargar.');
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeInTheDocument();
  });
});
