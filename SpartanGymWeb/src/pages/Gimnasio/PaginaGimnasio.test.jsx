import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import PaginaGimnasio from './PaginaGimnasio';

const { obtenerDe } = vi.hoisted(() => ({ obtenerDe: vi.fn() }));
vi.mock('../../services/api', async (original) => ({ ...(await original()), configuracionApi: { obtenerDe } }));
vi.mock('../../utils/despertarApi', async (original) => ({ ...(await original()), useDespertarApi: () => {} }));

describe('la página de un gimnasio suspendido', () => {
  it('dice que no está disponible por ahora, sin decir que no existe ni el motivo', async () => {
    obtenerDe.mockRejectedValue(Object.assign(new Error('El gimnasio no está disponible en este momento.'), { status: 403, codigo: 'GIMNASIO_NO_DISPONIBLE' }));
    render(
      <MemoryRouter initialEntries={['/g/iron-norte']}>
        <Routes><Route path="/g/:slug" element={<PaginaGimnasio />} /></Routes>
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { level: 1, name: 'Este gimnasio no está disponible por ahora' })).toBeInTheDocument();
    expect(screen.getByText('Habla con tu gimnasio para saber cuándo vuelve.')).toBeInTheDocument();
    expect(screen.queryByText(/no encontramos|suspend|pago/i)).not.toBeInTheDocument();
  });
});
