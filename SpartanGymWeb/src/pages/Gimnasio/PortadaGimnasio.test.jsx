import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../../App?raw';
import { estiloDeMarca } from '../../utils/marcaGimnasio';
import fuente from './PortadaGimnasio?raw';
import secciones from './SeccionesGimnasio?raw';
import vistaFuente from './VistaGimnasio?raw';
import PortadaGimnasio from './PortadaGimnasio';

const { obtenerDe, fotosDe } = vi.hoisted(() => ({ obtenerDe: vi.fn(), fotosDe: vi.fn() }));
vi.mock('../../services/api', () => ({ gimnasioPublicoApi: { obtenerDe, fotosDe }, imagenApi: (n) => `/imagenes/${n}`, configuracionApi: {} }));

const VACIO = { planes: [], horario: null, sucursales: [], pagina: null };
// Semana del lunes 21 al domingo 27 de diciembre de 2026; hoy es jueves 24.
const dia = (n, estado = 'ABIERTO') => ({ fecha: `2026-12-${n}`, estado, apertura: estado === 'ABIERTO' ? '05:00' : null, cierre: estado === 'ABIERTO' ? '21:00' : null });
const HORARIO = { hoy: '2026-12-24', abierto: true, semana: [dia(21), dia(22), dia(23), dia(24), dia(25, 'CERRADO'), dia(26), dia(27, 'SIN_HORARIO')] };

const PAGINA = { estilo: 'DISCO', titulo: '', descripcion: '', whatsapp: '', facebook: '', instagram: '', mapa: '', contacto: true, conFoto: false, galeria: [] };
const SEDE = { nombre: 'Principal', direccion: 'Frente al parque', telefono: null };

const mostrar = async (configuracion = {}) => {
  const contexto = { slug: 'ejemplo', configuracion: { gymName: 'Gimnasio de Ejemplo', ...configuracion } };
  const vista = render(
    <MemoryRouter>
      <Routes><Route element={<Outlet context={contexto} />}><Route path="/" element={<PortadaGimnasio />} /></Route></Routes>
    </MemoryRouter>,
  );
  await act(async () => {});
  expect(obtenerDe.mock.calls).toEqual([['ejemplo']]);
  return vista;
};

describe('página pública de un gimnasio', () => {
  beforeEach(() => {
    obtenerDe.mockReset().mockResolvedValue(VACIO);
    fotosDe.mockReset().mockResolvedValue({ principal: null, galeria: [] });
  });

  it('dice qué gimnasio es y deja crear la cuenta en él', async () => {
    await mostrar();
    expect(screen.getByRole('heading', { level: 1, name: 'Entrena en Gimnasio de Ejemplo' })).toBeInTheDocument();
    // Cada uno está arriba y en el pie, y los dos llevan al mismo gimnasio.
    const destinos = (name) => screen.getAllByRole('link', { name }).map((enlace) => enlace.getAttribute('href'));
    expect(destinos('Crear cuenta')).toEqual(['/registro?gimnasio=ejemplo', '/registro?gimnasio=ejemplo']);
    expect(destinos('Acceso del personal')).toEqual(['/login?gimnasio=ejemplo', '/login?gimnasio=ejemplo']);
  });

  it('el pie lleva su nombre, sus datos y las tres páginas legales, sin enlace', async () => {
    await mostrar({ email: 'hola@ejemplo.com', phone: '+505 1111 2222' });
    const pie = within(screen.getByRole('contentinfo'));
    const enlaces = (name) => within(pie.getByRole('navigation', { name })).getAllByRole('link').map((e) => [e.textContent, e.getAttribute('href')]);
    expect(pie.getByText('Gimnasio de Ejemplo')).toBeInTheDocument();
    expect(enlaces('Contacto')).toEqual([['+505 1111 2222', 'tel:+50511112222'], ['hola@ejemplo.com', 'mailto:hola@ejemplo.com']]);
    const legal = within(pie.getByRole('navigation', { name: 'Legal' }));
    ['Privacidad', 'Términos y condiciones', 'Cookies'].forEach((texto) => expect(legal.getByText(texto)).toHaveClass('pie-apagado'));
    expect(legal.queryAllByRole('link')).toHaveLength(0);
    expect(pie.getByText(`© ${new Date().getFullYear()} Gimnasio de Ejemplo`)).toBeInTheDocument();
    expect(pie.getByRole('link', { name: 'Hecho con SaasGym' })).toHaveAttribute('href', '/');
  });

  it('cada enlace lleva a algo que existe', async () => {
    const { container } = await mostrar({ email: 'hola@ejemplo.com' });
    const rutas = [...App.matchAll(/path="(\/[^":]*)"/g)].map(([, ruta]) => ruta);
    screen.getAllByRole('link').map((e) => e.getAttribute('href')).forEach((destino) => {
      if (destino.startsWith('#')) expect(container.querySelector(destino), destino).not.toBeNull();
      else if (!destino.startsWith('mailto:')) expect(rutas, destino).toContain(destino.split('?')[0]);
    });
  });

  it('muestra el contacto que configuró el gimnasio', async () => {
    await mostrar({ email: 'hola@ejemplo.com', phone: '+505 1111 2222' });
    const contacto = within(screen.getByRole('region', { name: 'Contacto' }));
    expect(contacto.getByRole('link', { name: 'hola@ejemplo.com' })).toHaveAttribute('href', 'mailto:hola@ejemplo.com');
    expect(contacto.getByRole('link', { name: '+505 1111 2222' })).toHaveAttribute('href', 'tel:+50511112222');
  });

  it.each([
    ['sin configurar', {}],
    ['vacío', { email: '', phone: '' }],
    ['de relleno', { email: 'admin@spartangym.com', phone: '+505 0000 0000' }],
  ])('no deja hueco ni enlace cuando el contacto está %s', async (_caso, configuracion) => {
    await mostrar(configuracion);
    expect(screen.queryByText('Contacto')).not.toBeInTheDocument();
  });

  it('sin logo ni foto usa el nombre, sin imágenes ajenas', async () => {
    const { container } = await mostrar();
    expect(container.querySelector('img')).toBeNull();
    expect(fuente + vistaFuente + secciones).not.toMatch(/imagenApi|spartan/i);
    expect(container.querySelector('.gx-disco')).not.toBeNull();
  });

  it('muestra su logo y su foto si los tiene', async () => {
    const { container } = await mostrar({ logoPrincipal: '/logo.png', logoPrincipalNombre: 'Gimnasio de Ejemplo', fondoLogin: '/foto.jpg' });
    expect(screen.getByRole('img', { name: 'Gimnasio de Ejemplo' })).toHaveAttribute('src', '/logo.png');
    expect(container.querySelector('.gx-foto')).toHaveAttribute('src', '/foto.jpg');
    expect(container.querySelector('.gx-disco')).toBeNull();
    // Una foto que ya no carga no deja el hueco: queda como quien no puso foto.
    fireEvent.error(container.querySelector('.gx-foto'));
    expect(container.querySelector('.gx-foto')).toBeNull();
    expect(container.querySelector('.gx-disco')).not.toBeNull();
  });

  it('nombra las sucursales solo si hay varias', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, sucursales: [
      { nombre: 'Centro', direccion: 'Frente al parque', telefono: '2255 0101' },
      { nombre: 'Norte', direccion: 'Km 10', telefono: '+505 0000 0000' },
    ] });
    await mostrar();
    const sedes = within(screen.getByRole('region', { name: 'Sucursales' }));
    expect(sedes.getAllByRole('heading', { level: 3 }).map((h) => h.textContent)).toEqual(['Centro', 'Norte']);
    expect(sedes.getByText('Km 10')).toBeInTheDocument();
    // El teléfono de relleno no se muestra.
    expect(sedes.getAllByRole('link').map((e) => e.getAttribute('href'))).toEqual(['tel:22550101']);
  });

  it('con una sola sucursal da la dirección, sin su nombre', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, sucursales: [{ nombre: 'Principal', direccion: 'Frente al parque', telefono: null }] });
    await mostrar();
    expect(within(screen.getByRole('region', { name: 'Dónde estamos' })).getByText('Frente al parque')).toBeInTheDocument();
    expect(screen.queryByText('Principal')).not.toBeInTheDocument();
  });

  it('muestra cada plan con su precio en la moneda del gimnasio y su duración', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, planes: [
      { nombre: 'Pase', precio: 5, duracionDias: 1 }, { nombre: 'Mensual', precio: 1200, duracionDias: 30 },
    ] });
    await mostrar({ currency: 'USD' });
    const [pase, mensual] = within(screen.getByRole('region', { name: 'Planes' })).getAllByRole('listitem');
    expect(pase).toHaveTextContent('PaseUS$ 5.001 día');
    expect(mensual).toHaveTextContent('MensualUS$ 1,200.0030 días');
    expect(within(mensual).getByRole('link', { name: 'Crear cuenta' })).toHaveAttribute('href', '/registro?gimnasio=ejemplo');
  });

  it('el horario marca el día de hoy y dice si está abierto', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, horario: HORARIO });
    await mostrar();
    const horario = within(screen.getByRole('region', { name: 'Horario' }));
    expect(horario.getByText('Abierto ahora, hasta las 09:00 PM')).toBeInTheDocument();
    const dias = horario.getAllByRole('listitem');
    expect(dias.filter((d) => d.hasAttribute('aria-current')).map((d) => d.textContent)).toEqual(['JuevesHoy05:00 AM a 09:00 PM']);
    expect(dias[4]).toHaveTextContent('ViernesCerrado');
    expect(dias[6]).toHaveTextContent('DomingoSin horario');
  });

  it('fuera de hora dice que está cerrado', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, horario: { ...HORARIO, abierto: false } });
    await mostrar();
    expect(screen.getByText('Cerrado ahora')).toBeInTheDocument();
  });

  it('lo que el gimnasio no tiene no deja sección, y los pasos para empezar están siempre', async () => {
    await mostrar();
    expect(screen.getAllByRole('region').map((r) => r.querySelector('h2')?.textContent).filter(Boolean))
      .toEqual(['Cómo empezar', 'Con tu cuenta, en la app para Android']);
    expect(within(screen.getByRole('region', { name: 'Cómo empezar' })).getAllByRole('heading', { level: 3 }).map((h) => h.textContent))
      .toEqual(['Crea tu cuenta', 'Activa tu plan en recepción', 'Entra con el QR']);
  });

  it('si esos datos fallan, la página sigue', async () => {
    obtenerDe.mockRejectedValue(new Error('sin red'));
    await mostrar();
    expect(screen.queryByText('Sucursales')).not.toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'Crear cuenta' })).not.toHaveLength(0);
  });

  it('sin editar no pide fotos', async () => {
    await mostrar();
    expect(fotosDe).not.toHaveBeenCalled();
  });

  it('enseña los textos y las redes que puso el gimnasio', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, sucursales: [SEDE], pagina: {
      ...PAGINA, titulo: 'Fuerza y constancia', descripcion: 'Pesas y funcional.', whatsapp: '50588881111',
      facebook: 'https://facebook.com/ejemplo', instagram: 'https://instagram.com/ejemplo', mapa: 'https://maps.app.goo.gl/abc',
    } });
    await mostrar();
    expect(screen.getByRole('heading', { level: 1, name: 'Fuerza y constancia' })).toBeInTheDocument();
    expect(screen.getByText('Pesas y funcional.')).toBeInTheDocument();
    const contacto = within(screen.getByRole('region', { name: 'Contacto' }));
    expect(contacto.getAllByRole('link').map((e) => [e.textContent, e.getAttribute('href')])).toEqual([
      ['WhatsApp', 'https://wa.me/50588881111'], ['Facebook', 'https://facebook.com/ejemplo'], ['Instagram', 'https://instagram.com/ejemplo'],
    ]);
    expect(screen.getByRole('link', { name: 'Ver en el mapa' })).toHaveAttribute('href', 'https://maps.app.goo.gl/abc');
  });

  it('un texto con HTML se ve como texto', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, pagina: { ...PAGINA, titulo: '<img src=x onerror=alert(1)>' } });
    const { container } = await mostrar();
    expect(container.querySelector('h1').innerHTML).toBe('&lt;img src=x onerror=alert(1)&gt;');
  });

  it('con el contacto escondido no sale ni el de la configuración', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, pagina: { ...PAGINA, contacto: false } });
    await mostrar({ email: 'hola@ejemplo.com', phone: '+505 1111 2222' });
    expect(screen.queryByText('Contacto')).not.toBeInTheDocument();
    expect(screen.queryByText('hola@ejemplo.com')).not.toBeInTheDocument();
  });

  it('estilo Foto: usa la del gimnasio, y una nuestra si no tiene o no carga', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, horario: HORARIO, sucursales: [SEDE], pagina: { ...PAGINA, estilo: 'FOTO', conFoto: true } });
    fotosDe.mockResolvedValue({ principal: 'data:image/webp;base64,AAAA', galeria: [] });
    const { container } = await mostrar();
    const foto = () => container.querySelector('.gx-cartel-foto > img');
    expect(foto()).toHaveAttribute('src', 'data:image/webp;base64,AAAA');
    expect(container.querySelector('.gx-hoy')).toHaveTextContent('Abierto ahora, hasta las 09:00 PMFrente al parque');
    expect(container.querySelector('.gx-disco')).toBeNull();
    fireEvent.error(foto());
    expect(foto().getAttribute('src')).toMatch(/sentadilla/);
  });

  it('estilo Recepción: el horario y la dirección van arriba y no se repiten abajo', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, horario: HORARIO, sucursales: [SEDE], pagina: { ...PAGINA, estilo: 'RECEPCION', mapa: 'https://maps.app.goo.gl/abc' } });
    const { container } = await mostrar();
    const tablero = within(container.querySelector('.gx-tablero'));
    expect(tablero.getByText('Abierto ahora, hasta las 09:00 PM')).toBeInTheDocument();
    expect(tablero.getByText('Frente al parque')).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'Ver en el mapa' })).toHaveLength(1);
    expect(screen.getAllByText('Frente al parque')).toHaveLength(1);
    expect(screen.getAllByText('Lunes')).toHaveLength(1);
  });

  it('la galería cambia de foto con las pestañas, los botones y el teclado', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, pagina: { ...PAGINA, galeria: ['Pesas', 'Funcional', 'Cardio'] } });
    fotosDe.mockResolvedValue({ principal: null, galeria: ['data:a', 'data:b', 'data:c'] });
    await mostrar();
    const elegida = () => screen.getByRole('tab', { selected: true }).textContent;
    expect(screen.getAllByRole('tab').map((t) => t.textContent)).toEqual(['Pesas', 'Funcional', 'Cardio']);
    expect(screen.getByRole('img', { name: 'Pesas' })).toHaveAttribute('src', 'data:a');
    expect(screen.getByRole('button', { name: 'Foto anterior' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Foto siguiente' }));
    expect(elegida()).toBe('Funcional');
    fireEvent.click(screen.getByRole('tab', { name: 'Cardio' }));
    expect(screen.getByRole('button', { name: 'Foto siguiente' })).toBeDisabled();
    expect(screen.getByText('3 / 3')).toBeInTheDocument();
    fireEvent.keyDown(screen.getByRole('tab', { selected: true }), { key: 'Home' });
    expect(elegida()).toBe('Pesas');
    expect(screen.getByRole('tab', { name: 'Pesas' })).toHaveFocus();
  });

  it('si las fotos no cargan, la página sigue sin galería', async () => {
    obtenerDe.mockResolvedValue({ ...VACIO, pagina: { ...PAGINA, conFoto: true, galeria: ['Pesas'] } });
    fotosDe.mockRejectedValue(new Error('sin red'));
    const { container } = await mostrar();
    expect(screen.queryByText('Conoce el lugar')).not.toBeInTheDocument();
    expect(container.querySelector('.gx-disco')).not.toBeNull();
  });

  it.each([['#facc15', '#000000'], ['#f8fafc', '#000000'], ['#1e1b4b', '#ffffff'], ['#e50914', '#ffffff']])(
    'sobre %s el texto va en %s', (accentColor, texto) => {
      expect(estiloDeMarca({ accentColor })['--accent-sobre']).toBe(texto);
    },
  );
});
