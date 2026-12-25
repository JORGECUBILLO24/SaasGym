import { useCallback, useEffect, useState } from 'react';
import QRCode from 'qrcode';
import { authStorage, plataformaApi } from '../../services/api';
import { plural } from '../../utils/textos';
import { Campo, Entrada } from './Campos';
import Dialogo from './Dialogo';
import Estado from './Estado';

/** El segundo paso para entrar: un código del teléfono además de la contraseña. */
const CuentaPlataforma = () => {
  const [estado, setEstado] = useState(null);
  const [error, setError] = useState(false);
  const [abierto, setAbierto] = useState('');
  const pedir = useCallback(() => plataformaApi.segundoFactor().then((datos) => { setEstado(datos); setError(false); }).catch(() => setError(true)), []);
  useEffect(() => { void pedir(); }, [pedir]);
  const cerrar = () => { setAbierto(''); void pedir(); };

  return (
    <div className="pf-pila">
      <h1 className="pf-h1">Mi cuenta</h1>
      <p className="pf-suave">{authStorage.getUser()?.email}</p>
      {error && (
        <div className="pf-titular">
          <p role="alert" className="pf-error">No se pudo cargar la seguridad de tu cuenta.</p>
          <button type="button" onClick={pedir} className="pf-boton">Reintentar</button>
        </div>
      )}
      {!estado && !error && <p role="status" className="pf-suave">Cargando…</p>}
      {estado && (
        <section aria-labelledby="titulo-codigo" className="pf-panel pf-pila-corta">
          <h2 id="titulo-codigo" className="pf-h2">Código al entrar</h2>
          <Estado {...(estado.activo ? { etiqueta: 'Activado', tono: 'ok' } : { etiqueta: 'Desactivado', tono: 'aviso' })} />
          <p>
            {estado.activo
              ? `Para entrar hace falta un código de tu teléfono. Te quedan ${plural(estado.codigosRestantes, 'código', 'códigos')} de respaldo.`
              : 'Desde esta cuenta se ven todos los gimnasios. Con el código, quien consiga tu contraseña no puede entrar sin tu teléfono.'}
          </p>
          <div>
            {estado.activo
              ? <button type="button" onClick={() => setAbierto('desactivar')} className="pf-boton">Desactivar</button>
              : <button type="button" onClick={() => setAbierto('activar')} className="pf-boton pf-boton-principal">Activar</button>}
          </div>
        </section>
      )}
      {abierto === 'activar' && <Activar onCerrar={cerrar} />}
      {abierto === 'desactivar' && <Desactivar onCerrar={cerrar} />}
    </div>
  );
};

const Activar = ({ onCerrar }) => {
  const [password, setPassword] = useState('');
  const [codigo, setCodigo] = useState('');
  const [inicio, setInicio] = useState(null);
  const [codigos, setCodigos] = useState(null);

  const enviar = async () => {
    if (!inicio) {
      const datos = await plataformaApi.iniciarSegundoFactor(password);
      setInicio({ ...datos, qr: await QRCode.toDataURL(datos.uri, { width: 200, margin: 2 }) });
      return;
    }
    setCodigos((await plataformaApi.activarSegundoFactor(codigo)).codigos);
  };

  return (
    <Dialogo titulo={codigos ? 'Guarda estos códigos' : 'Activar el código al entrar'} textoEnviar={inicio ? 'Activar el código' : 'Continuar'}
      textoEnviando="Comprobando…" onEnviar={enviar} onCerrar={onCerrar} terminado={Boolean(codigos)}>
      {!inicio && (
        <>
          <p>Necesitas una aplicación de autenticación en el teléfono, como Google Authenticator.</p>
          <Campo etiqueta="Tu contraseña"><Entrada type="password" autoComplete="current-password" required value={password} onValor={setPassword} /></Campo>
        </>
      )}
      {inicio && !codigos && (
        <>
          <p>Lee este QR con la aplicación y escribe el código que te da.</p>
          <img src={inicio.qr} alt="QR para la aplicación de autenticación" width="200" height="200" />
          <p className="pf-nota">¿No puedes leerlo? Escribe esta clave: <strong className="pf-cifra">{inicio.secreto.match(/.{1,4}/g).join(' ')}</strong></p>
          <Campo etiqueta="Código de 6 dígitos">
            <Entrada key="codigo" inputMode="numeric" autoComplete="one-time-code" autoFocus required maxLength={7} value={codigo} onValor={setCodigo} />
          </Campo>
        </>
      )}
      {codigos && (
        <>
          <p>Si pierdes el teléfono, cada uno te deja entrar una vez. No se vuelven a mostrar: guárdalos fuera de esta computadora.</p>
          <ul className="pf-codigos">{codigos.map((uno) => <li key={uno}>{uno}</li>)}</ul>
        </>
      )}
    </Dialogo>
  );
};

const Desactivar = ({ onCerrar }) => {
  const [password, setPassword] = useState('');
  const [codigo, setCodigo] = useState('');
  const enviar = async () => {
    await plataformaApi.desactivarSegundoFactor(password, codigo);
    onCerrar();
  };
  return (
    <Dialogo titulo="Desactivar el código al entrar" textoEnviar="Sí, desactivar" peligro onEnviar={enviar} onCerrar={onCerrar}>
      <p>Bastará con la contraseña para entrar en la plataforma.</p>
      <Campo etiqueta="Tu contraseña"><Entrada type="password" autoComplete="current-password" required value={password} onValor={setPassword} /></Campo>
      <Campo etiqueta="Código de tu aplicación o de respaldo"><Entrada autoComplete="one-time-code" required maxLength={12} value={codigo} onValor={setCodigo} /></Campo>
    </Dialogo>
  );
};

export default CuentaPlataforma;
