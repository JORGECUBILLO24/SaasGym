/** Las partes de la web que un plan incluye o no. Las mismas que ModuloPlan en la API. */
export const MODULOS = [
  { valor: 'TIENDA', nombre: 'Tienda', detalle: 'Inventario, ventas en mostrador y pedidos de la app.' },
  { valor: 'FINANZAS', nombre: 'Finanzas', detalle: 'Ingresos y gastos del gimnasio.' },
  { valor: 'REPORTES', nombre: 'Reportes', detalle: 'Reportes para ver y descargar.' },
  { valor: 'RUTINAS', nombre: 'Rutinas', detalle: 'Crear rutinas y asignarlas a los socios.' },
  { valor: 'PAGINA', nombre: 'Página propia', detalle: 'Elegir fotos, textos y contacto de la página del gimnasio.' },
  { valor: 'COMIDAS_IA', nombre: 'Comidas con IA', detalle: 'En la app, calcular las calorías de una foto.' },
];

export const nombreModulo = (valor) => MODULOS.find((modulo) => modulo.valor === valor)?.nombre || valor;

/** Lo que un gimnasio usa de su plan. `campo` es como lo llama la API. */
export const CUPOS = [
  { campo: 'sucursales', nombre: 'Sucursales', enElPlan: 'maxSucursales', adicional: 'sucursalesAdicionales' },
  { campo: 'personal', nombre: 'Personal', enElPlan: 'maxPersonal', adicional: 'personalAdicional' },
  { campo: 'socios', nombre: 'Socios con membresía', enElPlan: 'maxSocios', adicional: 'sociosAdicionales' },
];
