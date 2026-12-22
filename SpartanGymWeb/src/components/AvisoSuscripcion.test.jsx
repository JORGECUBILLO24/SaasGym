import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import AvisoSuscripcion from './AvisoSuscripcion';

const mocks = vi.hoisted(() => ({ aviso: vi.fn() }));
vi.mock('../services/api', () => ({ suscripcionApi: mocks }));

const AVISO = { avisar: true, estado: 'POR_VENCER', enPrueba: false, venceEl: '2027-03-15', diasRestantes: 5, seSuspendeEl: '2027-03-19' };

beforeEach(() => vi.resetAllMocks());

it.each([
  [{}, 'Tu suscripción vence el 15 mar 2027, en 5 días.'],
  [{ diasRestantes: 0 }, 'Tu suscripción vence hoy.'],
  [{ enPrueba: true, diasRestantes: 1 }, 'Tu periodo de prueba termina mañana.'],
  [{ estado: 'VENCIDO', diasRestantes: -2 }, 'Tu suscripción venció el 15 mar 2027. Si no se renueva, el acceso se cierra el 19 mar 2027.'],
])('el dueño ve cuándo vence: %o', async (cambios, texto) => {
  mocks.aviso.mockResolvedValue({ ...AVISO, ...cambios });
  render(<AvisoSuscripcion />);
  expect(await screen.findByRole('status')).toHaveTextContent(texto);
});

it.each([
  ['no hay nada que avisar', () => mocks.aviso.mockResolvedValue({ avisar: false, estado: null })],
  ['la API falla', () => mocks.aviso.mockRejectedValue(new Error('Error 404'))],
])('si %s, no sale nada', async (_, preparar) => {
  preparar();
  const { container } = render(<AvisoSuscripcion />);
  await waitFor(() => expect(mocks.aviso).toHaveBeenCalledOnce());
  expect(container).toBeEmptyDOMElement();
});
