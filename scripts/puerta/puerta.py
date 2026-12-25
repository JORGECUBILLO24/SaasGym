#!/usr/bin/env python3
"""Abre un torniquete o una puerta con el código QR que el socio muestra en su app.

Va en una computadora pequeña junto a la puerta. Lee el código, le pregunta a SaasGym y, solo si dice
que sí, manda abrir. Si no hay respuesta, no abre. Solo usa Python 3.9 o superior. Ver docs/PUERTAS.md.

    python3 puerta.py            trabaja con puerta.ini
    python3 puerta.py --probar   comprueba la conexión y la clave, y no abre nada
    python3 puerta.py --abrir    manda abrir una vez, para probar el relé
"""
import configparser
import json
import shlex
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path
from urllib.parse import urlsplit

ESPERA_API = 8
ESPERA_RELE = 5
# Quien deja el teléfono frente al lector manda el mismo código varias veces.
REPETIDO = 4
# Cada cuánto se llama a la API para notar si se cayó la conexión.
LATIDO = 300


class ConfiguracionMala(Exception):
    pass


class SinRedireccion(urllib.request.HTTPRedirectHandler):
    """La clave no se manda a otra dirección aunque el servidor lo pida."""

    def redirect_request(self, *_):
        return None


class Puerta:
    def __init__(self, api, clave, abrir_url="", abrir_comando="", reloj=time.monotonic):
        partes = urlsplit(api)
        if partes.scheme != "https" and partes.hostname not in ("localhost", "127.0.0.1"):
            raise ConfiguracionMala("La dirección de la API tiene que empezar con https://")
        if not clave:
            raise ConfiguracionMala("Falta la clave de la puerta.")
        if bool(abrir_url) == bool(abrir_comando):
            raise ConfiguracionMala("Pon abrir_url o abrir_comando, uno solo.")
        self.api = api.rstrip("/")
        self.clave = clave
        self.abrir_url = abrir_url
        self.comando = shlex.split(abrir_comando)
        self.reloj = reloj
        self.ultimo = ("", float("-inf"))
        self.red = urllib.request.build_opener(SinRedireccion)
        # El relé está en la red del gimnasio: no pasa por ningún proxy.
        self.red_local = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def pedir(self, ruta, cuerpo=None):
        datos = None if cuerpo is None else json.dumps(cuerpo).encode()
        pedido = urllib.request.Request(self.api + ruta, data=datos, headers={"X-Clave": self.clave, "Content-Type": "application/json"})
        with self.red.open(pedido, timeout=ESPERA_API) as respuesta:
            return json.load(respuesta)

    def leer(self, codigo):
        """Devuelve (abrió, mensaje)."""
        codigo = codigo.strip()
        ahora = self.reloj()
        if not codigo or (codigo == self.ultimo[0] and ahora - self.ultimo[1] < REPETIDO):
            return None
        self.ultimo = (codigo, ahora)
        try:
            decision = self.pedir("/puerta/entrada", {"token": codigo})
        except (OSError, ValueError) as fallo:
            self.ultimo = ("", float("-inf"))  # con otro intento puede funcionar
            return False, explicar(fallo)
        if not isinstance(decision, dict) or decision.get("abrir") is not True:
            mensaje = decision.get("mensaje") if isinstance(decision, dict) else None
            return False, mensaje or "No se puede pasar."
        try:
            self.abrir()
        except (OSError, subprocess.SubprocessError) as fallo:
            return False, f"Tiene permiso, pero la puerta no respondió ({type(fallo).__name__}). Ábrela a mano."
        return True, decision.get("mensaje") or "Adelante."

    def abrir(self):
        if self.abrir_url:
            with self.red_local.open(self.abrir_url, timeout=ESPERA_RELE):
                pass
        else:
            subprocess.run(self.comando, timeout=ESPERA_RELE, check=True)


def explicar(fallo):
    if isinstance(fallo, urllib.error.HTTPError):
        if fallo.code == 401:
            return "La clave de esta puerta no vale. Crea otra en el panel."
        if fallo.code == 403:
            return "El gimnasio no tiene servicio. Avisa a administración."
        return f"SaasGym respondió con un error ({fallo.code}). No se abre."
    return "Sin conexión con SaasGym. No se abre."


def lineas(lector):
    if lector == "teclado":
        yield from sys.stdin
        return
    with open(lector, encoding="ascii", errors="replace") as puerto:
        yield from puerto


def cargar(ruta):
    ini = configparser.ConfigParser(interpolation=None)
    if not ini.read(ruta, encoding="utf-8") or "puerta" not in ini:
        raise ConfiguracionMala(f"Falta {ruta}. Copia puerta.ejemplo.ini y complétalo.")
    datos = ini["puerta"]
    puerta = Puerta(datos.get("api", ""), datos.get("clave", ""), datos.get("abrir_url", ""), datos.get("abrir_comando", ""))
    return puerta, datos.get("lector", "teclado")


def anotar(texto):
    print(time.strftime("%Y-%m-%d %H:%M:%S"), texto, flush=True)


def latir(puerta):
    bien = True
    while True:
        time.sleep(LATIDO)
        try:
            puerta.pedir("/puerta/estado")
            if not bien:
                anotar("Volvió la conexión.")
            bien = True
        except (OSError, ValueError) as fallo:
            if bien:
                anotar(explicar(fallo))
            bien = False


def principal(argumentos):
    try:
        puerta, lector = cargar(Path(__file__).with_name("puerta.ini"))
        if "--abrir" in argumentos:
            puerta.abrir()
            anotar("Se mandó abrir.")
            return 0
        anotar(f"Conectada como «{puerta.pedir('/puerta/estado')['puerta']}».")
    except ConfiguracionMala as fallo:
        anotar(str(fallo))
        return 2
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as fallo:
        anotar(f"No se pudo mandar abrir ({type(fallo).__name__})." if "--abrir" in argumentos else explicar(fallo))
        if argumentos:
            return 1
    if "--probar" in argumentos:
        return 0
    threading.Thread(target=latir, args=(puerta,), daemon=True).start()
    while True:
        try:
            for linea in lineas(lector):
                resultado = puerta.leer(linea)
                if resultado:
                    anotar(("ABRE  " if resultado[0] else "CERRADA  ") + resultado[1])
        except OSError:
            anotar("No se encuentra el lector. Se vuelve a intentar.")
        if lector == "teclado":
            return 0
        time.sleep(5)


if __name__ == "__main__":
    try:
        sys.exit(principal(sys.argv[1:]))
    except KeyboardInterrupt:
        sys.exit(0)
