import VentaProductosCompartida from '../../../components/VentaProductosCompartida';

const VentaProductos = () => (
  <VentaProductosCompartida
    subtitulo="Administración"
    titulo="Venta de productos"
    descripcion="Factura productos desde administración, registra cliente eventual o socio y refleja el ingreso en finanzas."
    mostrarPedidos={false}
    puedeAnular
  />
);

export default VentaProductos;
