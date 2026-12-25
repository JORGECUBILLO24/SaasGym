import { describe, expect, it, vi } from 'vitest';
import { csvConProblemas, leerArchivoSocios } from './archivoSocios';

const excel = vi.hoisted(() => ({ leer: vi.fn() }));
vi.mock('read-excel-file/browser', () => ({ readSheet: excel.leer }));

const csv = (texto, nombre = 'socios.csv') => new File([texto], nombre, { type: 'text/csv' });

describe('leer el archivo de socios', () => {
  it('reconoce las columnas aunque cambien de nombre y de orden', async () => {
    const { filas } = await leerArchivoSocios(csv('Correo electrónico;Cédula;NOMBRE;Apellidos;Celular;Membresía;Fecha de vencimiento\nana@ejemplo.test;001-010190-0001A;Ana;"López; Paz";8888 0000;Mensual;31/12/2026\n;;;;;;\n'));
    expect(filas).toEqual([{ nombres: 'Ana', apellidos: 'López; Paz', cedula: '001-010190-0001A', correo: 'ana@ejemplo.test', telefono: '8888 0000', plan: 'Mensual', vence: '31/12/2026' }]);
  });

  it('lee con comas, con tildes guardadas por Excel y con comillas dentro', async () => {
    const bytes = Uint8Array.from('Nombres,Apellidos,Cedula,Correo\nJos\xe9,"El ""Rayo""",1234567,j@ejemplo.test', (letra) => letra.charCodeAt(0));
    const { filas } = await leerArchivoSocios(new File([bytes], 'a.csv'));
    expect(filas[0]).toMatchObject({ nombres: 'José', apellidos: 'El "Rayo"' });
  });

  it('en Excel, las fechas llegan como fecha y la cédula puede ser un número', async () => {
    excel.leer.mockResolvedValue([['Nombres', 'Apellidos', 'Cédula', 'Correo', 'Plan', 'Vence'], ['Ana', 'Paz', 1234567, 'a@ejemplo.test', 'Mensual', new Date(Date.UTC(2026, 11, 31))], [null, null, null, null, null, null]]);
    const { filas } = await leerArchivoSocios(new File(['x'], 'socios.xlsx'));
    expect(filas).toHaveLength(1);
    expect(filas[0]).toMatchObject({ cedula: '1234567', vence: '2026-12-31' });
  });

  it('explica qué columna falta, y qué hacer con un Excel viejo o dañado', async () => {
    await expect(leerArchivoSocios(csv('Nombres,Correo\nAna,a@ejemplo.test'))).rejects.toThrow('Faltan estas columnas: Apellidos, Cédula.');
    await expect(leerArchivoSocios(csv(''))).rejects.toThrow('El archivo está vacío.');
    await expect(leerArchivoSocios(new File(['x'], 'socios.xls'))).rejects.toThrow('.xlsx');
    excel.leer.mockRejectedValue(new Error('zip'));
    await expect(leerArchivoSocios(new File(['x'], 'socios.xlsx'))).rejects.toThrow('No se pudo leer');
  });

  it('devuelve las filas con problemas en un archivo, sin fórmulas', () => {
    const texto = csvConProblemas([{ nombres: 'Ana', apellidos: '=1+1', cedula: '', correo: 'a@ejemplo.test' }, { nombres: 'Otro' }], [{ fila: 1, motivo: 'Falta la "cédula"' }]);
    expect(texto.split('\r\n')).toEqual([
      '"Nombres","Apellidos","Cédula","Correo","Teléfono","Sucursal","Plan","Vence","Qué corregir"',
      '"Ana","\'=1+1","","a@ejemplo.test","","","","","Falta la ""cédula"""',
    ]);
  });
});
