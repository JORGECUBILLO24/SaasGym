import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useProducto } from './useProducto';

const mocks = vi.hoisted(() => ({ publico: vi.fn() }));
vi.mock('../services/api', () => ({ productoApi: mocks }));

describe('lo publicado del producto', () => {
  beforeEach(() => vi.resetAllMocks());

  it('los datos vacíos de la API no rompen la página', async () => {
    mocks.publico.mockResolvedValue({ contacto: { correo: null, whatsapp: '50555550100' }, planes: null, politicaReembolso: null });
    const { result } = renderHook(() => useProducto());
    expect(result.current).toMatchObject({ estado: 'cargando', planes: [], contacto: { correo: '', whatsapp: '' } });
    await waitFor(() => expect(result.current.estado).toBe('listo'));
    expect(result.current).toMatchObject({ contacto: { correo: '', whatsapp: '50555550100' }, planes: [], politicaReembolso: null });
  });

  it('si falla se puede reintentar', async () => {
    mocks.publico.mockRejectedValueOnce(new Error('sin conexión')).mockResolvedValue({ contacto: {}, planes: [{ id: 'a' }], politicaReembolso: null });
    const { result } = renderHook(() => useProducto());
    await waitFor(() => expect(result.current.estado).toBe('error'));
    act(() => result.current.reintentar());
    await waitFor(() => expect(result.current.planes).toHaveLength(1));
  });
});
