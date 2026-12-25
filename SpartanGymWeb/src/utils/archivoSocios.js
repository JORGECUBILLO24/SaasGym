// El archivo de socios se lee en el navegador: a la API solo le llegan las filas.

const COLUMNAS = [
  { campo: 'nombres', titulo: 'Nombres', alias: ['nombres', 'nombre'], obligatoria: true },
  { campo: 'apellidos', titulo: 'Apellidos', alias: ['apellidos', 'apellido'], obligatoria: true },
  { campo: 'cedula', titulo: 'Cédula', alias: ['cedula', 'identificacion', 'numero de cedula'], obligatoria: true },
  { campo: 'correo', titulo: 'Correo', alias: ['correo', 'correo electronico', 'email', 'e-mail'], obligatoria: true },
  { campo: 'telefono', titulo: 'Teléfono', alias: ['telefono', 'celular', 'whatsapp', 'movil'] },
  { campo: 'sucursal', titulo: 'Sucursal', alias: ['sucursal', 'sede'] },
  { campo: 'plan', titulo: 'Plan', alias: ['plan', 'membresia', 'tipo de membresia'] },
  { campo: 'vence', titulo: 'Vence', alias: ['vence', 'vencimiento', 'fecha de vencimiento', 'fecha vencimiento'] },
];

const sinTildes = (valor) => String(valor ?? '').normalize('NFD').replace(/\p{M}/gu, '').trim().toLowerCase();

/** Excel guarda las fechas a medianoche UTC. */
const enTexto = (valor) => (valor instanceof Date ? valor.toISOString().slice(0, 10) : String(valor ?? '').trim());

const decodificar = (bytes) => {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    // El CSV que guarda Excel en Windows no va en UTF-8.
    return new TextDecoder('windows-1252').decode(bytes);
  }
};

const separadorDe = (linea) => [';', '\t', ','].reduce((mejor, uno) => (linea.split(uno).length > linea.split(mejor).length ? uno : mejor));

const filasDeCsv = (texto) => {
  const separador = separadorDe(texto.split(/\r?\n/, 1)[0]);
  const filas = [[]];
  let celda = '';
  let entreComillas = false;
  for (let i = 0; i < texto.length; i += 1) {
    const letra = texto[i];
    if (entreComillas) {
      if (letra !== '"') celda += letra;
      else if (texto[i + 1] === '"') { celda += '"'; i += 1; } else entreComillas = false;
    } else if (letra === '"') entreComillas = true;
    else if (letra === separador) { filas.at(-1).push(celda); celda = ''; }
    else if (letra === '\n') { filas.at(-1).push(celda); celda = ''; filas.push([]); }
    else if (letra !== '\r') celda += letra;
  }
  filas.at(-1).push(celda);
  return filas;
};

const leerCeldas = async (archivo) => {
  if (/\.xlsx$/i.test(archivo.name)) {
    try {
      const { readSheet } = await import('read-excel-file/browser');
      return await readSheet(archivo);
    } catch {
      throw new Error('No se pudo leer el archivo. Ábrelo en Excel, guárdalo otra vez como .xlsx y vuelve a intentarlo.');
    }
  }
  if (/\.(csv|txt)$/i.test(archivo.name)) return filasDeCsv(decodificar(await archivo.arrayBuffer()));
  throw new Error('Ese tipo de archivo no se puede leer. En Excel, usa «Guardar como» y elige .xlsx o CSV.');
};

/**
 * @returns {{ filas: object[], lineas: number[] }} los socios y en qué línea del archivo está cada uno (las vacías se saltan)
 */
export const leerArchivoSocios = async (archivo) => {
  const celdas = (await leerCeldas(archivo)).map((fila) => fila.map(enTexto));
  const inicio = celdas.findIndex((fila) => fila.some(Boolean));
  if (inicio < 0) throw new Error('El archivo está vacío.');
  const titulos = celdas[inicio].map((titulo) => sinTildes(titulo.replace(/^\uFEFF/, '')));
  const columnas = COLUMNAS.map((columna) => ({ ...columna, posicion: titulos.findIndex((titulo) => columna.alias.includes(titulo)) }));
  const faltan = columnas.filter(({ obligatoria, posicion }) => obligatoria && posicion < 0);
  if (faltan.length) {
    throw new Error(`Faltan estas columnas: ${faltan.map(({ titulo }) => titulo).join(', ')}. Los títulos van en la primera fila, como en la plantilla.`);
  }
  const filas = [];
  const lineas = [];
  celdas.slice(inicio + 1).forEach((fila, i) => {
    if (!fila.some(Boolean)) return;
    filas.push(Object.fromEntries(columnas.filter(({ posicion }) => posicion >= 0).map(({ campo, posicion }) => [campo, fila[posicion] ?? ''])));
    lineas.push(inicio + i + 2);
  });
  if (!filas.length) throw new Error('El archivo solo tiene los títulos: no hay ningún socio.');
  return { filas, lineas };
};

// Una celda que empieza así, Excel la ejecuta como fórmula.
const celdaCsv = (valor) => {
  const texto = String(valor ?? '');
  return `"${(/^[=+\-@\t\r]/.test(texto) ? `'${texto}` : texto).replaceAll('"', '""')}"`;
};

/** Las filas que no entran, con qué corregir, para arreglarlas y volver a subirlas. */
export const csvConProblemas = (filas, problemas) => [
  [...COLUMNAS.map(({ titulo }) => titulo), 'Qué corregir'],
  ...problemas.map(({ fila, motivo }) => [...COLUMNAS.map(({ campo }) => filas[fila - 1]?.[campo]), motivo]),
].map((fila) => fila.map(celdaCsv).join(',')).join('\r\n');
