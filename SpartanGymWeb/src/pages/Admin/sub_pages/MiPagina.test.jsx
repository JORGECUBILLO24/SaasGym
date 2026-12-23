import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({ obtener: vi.fn(), publicar: vi.fn(), obtenerDelGimnasio: vi.fn(), prepararFoto: vi.fn() }));
vi.mock('../../../services/api', () => ({
  paginaGimnasioApi: { obtener: mocks.obtener, publicar: mocks.publicar },
  configuracionApi: { obtenerDelGimnasio: mocks.obtenerDelGimnasio },
  imagenApi: (n) => `/imagenes/${n}`,
  authStorage: {},
}));
vi.mock('../../../utils/imagen', () => ({ prepararFoto: mocks.prepararFoto }));

import MiPagina from './MiPagina';

const EDITABLE = {
  slug: 'ejemplo', pagina: null, horario: null, sucursales: [],
  planes: [{ id: 1, nombre: 'Mensual', precio: 900, duracionDias: 30 }, { id: 2, nombre: 'Interno', precio: 1, duracionDias: 1 }],
};

const abrir = async () => {
  render(<MemoryRouter><MiPagina /></MemoryRouter>);
  await screen.findByRole('radio', { name: /^Disco/ });
};
const boton = (name) => screen.getByRole('button', { name });
const subir = (texto) => fireEvent.change(screen.getByLabelText(texto), { target: { files: [new File(['x'], 'foto.jpg', { type: 'image/jpeg' })] } });

describe('Mi página', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.obtener.mockResolvedValue(EDITABLE);
    mocks.obtenerDelGimnasio.mockResolvedValue({ gymName: 'Gimnasio Ejemplo', currency: 'NIO' });
    mocks.publicar.mockResolvedValue(null);
    mocks.prepararFoto.mockResolvedValue('data:image/webp;base64,AAAA');
  });

  it('sin cambios no hay nada que publicar', async () => {
    await abrir();
    expect(screen.getByRole('radio', { name: /^Disco/ })).toBeChecked();
    expect(boton('Publicar')).toBeDisabled();
    expect(screen.getByText(/se ve la página de siempre/)).toBeInTheDocument();
  });

  it('publica lo que se eligió', async () => {
    await abrir();
    fireEvent.click(screen.getByRole('radio', { name: /^Foto/ }));
    fireEvent.change(screen.getByLabelText(/^Título/), { target: { value: 'Fuerza' } });
    fireEvent.change(screen.getByLabelText(/^Facebook/), { target: { value: 'facebook.com/ejemplo' } });
    fireEvent.click(screen.getByRole('checkbox', { name: /^Horario/ }));
    fireEvent.click(screen.getByRole('checkbox', { name: /^Interno/ }));
    subir('Subir foto principal');
    await screen.findByAltText('Tu foto principal');
    subir('Agregar foto');
    fireEvent.change(await screen.findByLabelText('Nombre de la foto 1'), { target: { value: 'Pesas' } });
    fireEvent.click(boton('Publicar'));

    await screen.findByText(/Página publicada/);
    expect(mocks.publicar).toHaveBeenCalledWith(expect.objectContaining({
      estilo: 'FOTO', titulo: 'Fuerza', facebook: 'https://facebook.com/ejemplo', planesOcultos: [2],
      mostrar: { planes: true, horario: false, sucursales: true, galeria: true, contacto: true },
      fotoPrincipal: 'data:image/webp;base64,AAAA', galeria: [{ nombre: 'Pesas', imagen: 'data:image/webp;base64,AAAA' }],
    }));
    expect(boton('Publicar')).toBeDisabled();
  });

  it('la vista previa enseña los cambios sin publicarlos, y sus enlaces no sacan de ahí', async () => {
    await abrir();
    fireEvent.change(screen.getByLabelText(/^Título/), { target: { value: 'Fuerza' } });
    fireEvent.click(screen.getByRole('checkbox', { name: /^Interno/ }));
    fireEvent.click(boton('Vista previa'));
    const previa = within(screen.getByRole('dialog', { name: 'Vista previa de tu página' }));
    expect(previa.getByRole('heading', { level: 1, name: 'Fuerza' })).toBeInTheDocument();
    expect(previa.getByText('Mensual')).toBeInTheDocument();
    expect(previa.queryByText('Interno')).not.toBeInTheDocument();
    expect(fireEvent.click(previa.getByRole('link', { name: 'Hecho con SaasGym' }))).toBe(false);
    expect(mocks.publicar).not.toHaveBeenCalled();
    fireEvent.click(previa.getByRole('button', { name: 'Seguir editando' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByLabelText(/^Título/)).toHaveValue('Fuerza');
  });

  it('una foto sin nombre no se publica', async () => {
    await abrir();
    subir('Agregar foto');
    await screen.findByLabelText('Nombre de la foto 1');
    fireEvent.click(boton('Publicar'));
    expect(await screen.findByText('Escribe su nombre.')).toBeInTheDocument();
    expect(mocks.publicar).not.toHaveBeenCalled();
  });

  it('con seis fotos ya no deja agregar', async () => {
    mocks.obtener.mockResolvedValue({ ...EDITABLE, pagina: { estilo: 'DISCO', titulo: '', descripcion: '', whatsapp: '50588881111', facebook: '', instagram: '', mapa: '', planesOcultos: [], fotoPrincipal: null,
      mostrar: { planes: true, horario: true, sucursales: true, galeria: true, contacto: true }, galeria: Array.from({ length: 6 }, (_, i) => ({ nombre: `Foto ${i}`, imagen: 'data:a' })) } });
    await abrir();
    expect(screen.queryByLabelText('Agregar foto')).not.toBeInTheDocument();
    expect(screen.getByLabelText(/^WhatsApp/)).toHaveValue('+505 8888 1111');
    fireEvent.click(boton('Quitar la foto 6'));
    expect(screen.getByLabelText('Agregar foto')).toBeInTheDocument();
  });

  it('si la API la rechaza, dice por qué y no pierde lo escrito', async () => {
    mocks.publicar.mockRejectedValue(Object.assign(new Error('El WhatsApp debe ser un número de teléfono.'), { status: 400 }));
    await abrir();
    fireEvent.change(screen.getByLabelText(/^WhatsApp/), { target: { value: 'hola' } });
    fireEvent.click(boton('Publicar'));
    expect(await screen.findByRole('alert')).toHaveTextContent('El WhatsApp debe ser un número de teléfono.');
    expect(screen.getByLabelText(/^WhatsApp/)).toHaveValue('hola');
    expect(boton('Publicar')).toBeEnabled();
  });

  it('una foto que no sirve se avisa', async () => {
    mocks.prepararFoto.mockRejectedValue(new Error('Usa una foto PNG, JPG o WEBP.'));
    await abrir();
    subir('Agregar foto');
    expect(await screen.findByRole('alert')).toHaveTextContent('Usa una foto PNG, JPG o WEBP.');
  });

  it('copia el enlace de la página', async () => {
    const writeText = vi.fn().mockResolvedValue();
    vi.stubGlobal('navigator', Object.assign(Object.create(navigator), { clipboard: { writeText } }));
    await abrir();
    fireEvent.click(boton('Copiar enlace'));
    await waitFor(() => expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/g/ejemplo`));
    expect(await screen.findByText('Enlace copiado.')).toBeInTheDocument();
    vi.unstubAllGlobals();
  });
});
