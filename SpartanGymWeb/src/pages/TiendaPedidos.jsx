import ValidarPedido from '../components/ValidarPedido';
import { formatearMoneda, useConfiguracionApp } from '../utils/configuracionApp';

const TiendaPedidos = () => {
  const configuracion = useConfiguracionApp();
  const formatearMonto = (valor) => formatearMoneda(valor, configuracion?.currency);

  return (
    <ValidarPedido
      formatearMonto={formatearMonto}
      onCambio={() => {}}
    />
  );
};

export default TiendaPedidos;
