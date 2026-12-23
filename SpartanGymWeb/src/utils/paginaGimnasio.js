// Lo que comparten la página pública de un gimnasio y su editor (Configuración, «Mi página»).

export const tituloDeSiempre = (nombre) => `Entrena en ${nombre}`;
export const DESCRIPCION_DE_SIEMPRE = 'Crea tu cuenta de socio en línea. El plan lo activas en recepción.';

/** Los dígitos que pide wa.me. Ocho son un número de Nicaragua, como en la API. */
const digitosWhatsapp = (valor) => {
  const digitos = String(valor || '').replace(/\D/g, '');
  return digitos.length === 8 ? `505${digitos}` : digitos;
};

export const enlaceWhatsapp = (valor) => {
  const digitos = digitosWhatsapp(valor);
  return digitos ? `https://wa.me/${digitos}` : '';
};

/** «+505 8888 1111» en el editor, en vez de los dígitos seguidos que guarda la API. */
export const whatsappLegible = (valor) => {
  const digitos = digitosWhatsapp(valor);
  if (/^505\d{8}$/.test(digitos)) return `+505 ${digitos.slice(3, 7)} ${digitos.slice(7)}`;
  return digitos && `+${digitos}`;
};

export const SECCIONES = ['planes', 'horario', 'sucursales', 'galeria', 'contacto'];

const PAGINA_DE_SIEMPRE = {
  estilo: 'DISCO', titulo: '', descripcion: '', whatsapp: '', facebook: '', instagram: '', mapa: '',
  mostrar: Object.fromEntries(SECCIONES.map((seccion) => [seccion, true])), planesOcultos: [], fotoPrincipal: null, galeria: [],
};

/** Lo guardado, o la página de siempre si nunca se editó, listo para el formulario. */
export const paginaParaEditar = (guardada) => ({
  ...PAGINA_DE_SIEMPRE,
  ...guardada,
  whatsapp: whatsappLegible(guardada?.whatsapp),
});

/** Un enlace copiado sin «https://» se completa; cualquier otra cosa la decide la API. */
export const completarEnlace = (valor) => {
  const limpio = valor.trim();
  return /^[\w-]+(\.[\w-]+)+(\/|$)/.test(limpio) ? `https://${limpio}` : limpio;
};

/**
 * Lo mismo que daría la API al publicar `pagina`, para la vista previa.
 * @param editable lo que da /api/pagina-gimnasio: todos los planes, el horario y las sucursales
 */
export const vistaPrevia = ({ planes, horario, sucursales }, pagina) => {
  const { mostrar } = pagina;
  const contacto = (valor) => (mostrar.contacto ? valor : '');
  return {
    datos: {
      planes: mostrar.planes ? planes.filter(({ id }) => !pagina.planesOcultos.includes(id)) : [],
      horario: mostrar.horario ? horario : null,
      sucursales: mostrar.sucursales ? sucursales : [],
      pagina: {
        estilo: pagina.estilo,
        titulo: pagina.titulo.trim(),
        descripcion: pagina.descripcion.trim(),
        whatsapp: contacto(pagina.whatsapp),
        facebook: contacto(completarEnlace(pagina.facebook)),
        instagram: contacto(completarEnlace(pagina.instagram)),
        mapa: mostrar.sucursales ? completarEnlace(pagina.mapa) : '',
        contacto: mostrar.contacto,
        conFoto: Boolean(pagina.fotoPrincipal),
        galeria: mostrar.galeria ? pagina.galeria.map(({ nombre }) => nombre) : [],
      },
    },
    fotos: { principal: pagina.fotoPrincipal, galeria: pagina.galeria.map(({ imagen }) => imagen) },
  };
};
