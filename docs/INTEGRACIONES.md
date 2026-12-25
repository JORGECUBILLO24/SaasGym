# Conectar otros sistemas

Para que la contabilidad u otro programa del gimnasio lea sus datos. **Solo lee**: con esta clave no se puede cambiar nada.

1. En el panel: **Configuración → Puertas y sistemas → Crear clave**. Se muestra una sola vez.
2. Cada pedido lleva la clave en la cabecera `X-Clave`. La clave ya dice de qué gimnasio es.

```bash
curl -H "X-Clave: $CLAVE" "https://TU-API/api/v1/cobros?desde=2026-12-01&hasta=2026-12-31"
```

| Dirección | Qué trae |
| --- | --- |
| `GET /api/v1/socios` | Nombre, correo, teléfono, sucursal, plan, vencimiento y si puede entrar |
| `GET /api/v1/cobros?desde&hasta` | Membresías y ventas, con total, método, sucursal y si se anuló |
| `GET /api/v1/entradas?desde&hasta` | Entradas y si se permitieron |

- Responde `{ "datos": [...], "pagina": 1, "hayMas": true }`, de 100 en 100. La siguiente es `&pagina=2`.
- Las fechas son días (`2026-12-31`), con los dos incluidos, y hasta 366 días por pedido.
- `401`: la clave no vale o se quitó. `403`: el gimnasio no tiene servicio.

Trae datos personales de los socios: dale la clave solo a quien los necesite, una por sistema, y quítala cuando deje de usarse.

## Lo que no hay

- El otro sistema tiene que preguntar; SaasGym no le avisa cuando algo cambia.
- No se pueden crear socios ni cobros desde fuera.
