import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import Seguimiento from './Seguimiento';

const api = vi.hoisted(() => ({ seguimiento: vi.fn() }));
vi.mock('../services/api', () => ({ sociosApi: api }));
vi.mock('../utils/configuracionApp', () => ({ useConfiguracionApp: () => ({}), obtenerNombreGimnasio: () => 'Gimnasio de ejemplo' }));
vi.mock('../utils/fechaLocal', async (original) => ({ ...(await original()), hoyLocal: () => '2026-12-25' }));

const socio = (datos) => ({ id: datos.nombre, telefono: '8888 0000', correo: 'a@ejemplo.test', sucursal: 'Centro', plan: 'Mensual', vence: '2026-12-28', ultimaEntrada: '2026-12-24', ...datos });

describe('a quién escribirle', () => {
  beforeEach(() => {
    api.seguimiento.mockResolvedValue({
      porVencer: [socio({ nombre: 'Ana Paz' }), socio({ nombre: 'Sin Teléfono', telefono: null, vence: '2026-12-25' })],
      vencidos: [socio({ nombre: 'Beto Ruiz', vence: '2026-12-20' })],
      sinVenir: [socio({ nombre: 'Carla Sol', vence: '2027-01-20', ultimaEntrada: '2026-12-01' }), socio({ nombre: 'Dora Mar', ultimaEntrada: null })],
    });
  });

  it('abre WhatsApp con el mensaje ya escrito', async () => {
    render(<Seguimiento />);
    const enlace = await screen.findByRole('link', { name: 'Escribir a Ana Paz por WhatsApp' });
    const url = new URL(enlace.href);
    expect(url.origin + url.pathname).toBe('https://wa.me/50588880000');
    expect(url.searchParams.get('text')).toBe('Hola, Ana. Te escribimos de Gimnasio de ejemplo: tu membresía Mensual vence el 28 dic 2026. ¿Te ayudamos a renovarla?');
    expect(enlace).toHaveAttribute('rel', 'noopener noreferrer');
    expect(screen.getByText('En 3 días')).toBeInTheDocument();
    expect(screen.getByText('Hoy')).toBeInTheDocument();
    // Sin teléfono queda el correo.
    expect(screen.getByRole('link', { name: 'Escribir a Sin Teléfono por correo' }).href).toContain('mailto:a@ejemplo.test');
  });

  it('sin nadie a quien escribirle, lo dice', async () => {
    api.seguimiento.mockResolvedValue({ porVencer: [], vencidos: [], sinVenir: [] });
    render(<Seguimiento />);
    expect(await screen.findByText('Ninguna membresía vence en los próximos 7 días.')).toBeInTheDocument();
  });

  it('separa los vencidos y los que dejaron de venir', async () => {
    render(<Seguimiento />);
    fireEvent.click(await screen.findByRole('button', { name: 'Vencidos (1)' }));
    expect(screen.getByText('Beto Ruiz')).toBeInTheDocument();
    expect(screen.getByText('Hace 5 días')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Dejaron de venir (2)' }));
    expect(screen.queryByText('Beto Ruiz')).not.toBeInTheDocument();
    expect(screen.getByText('Hace 24 días')).toBeInTheDocument();
    expect(screen.getByText('Nunca ha venido')).toBeInTheDocument();
    expect(new URL(screen.getByRole('link', { name: 'Escribir a Carla Sol por WhatsApp' }).href).searchParams.get('text')).toContain('Hace días que no te vemos');
  });
});
