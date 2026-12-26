#!/usr/bin/env python3
"""Muestra el QR del gimnasio junto a una puerta y la abre cuando un socio lo escanea con su app.

Va en la computadora de la puerta: pone el QR en una página para el navegador de la pantalla, le pregunta a
SaasGym si alguien lo escaneó y, solo si dice que puede pasar, manda abrir. Si no hay respuesta, no abre.
Solo usa Python 3.9 o superior. Ver docs/PUERTAS.md.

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
from http.client import HTTPException
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import NamedTuple
from urllib.parse import urlencode, urlsplit

AQUI = Path(__file__).resolve().parent
WINDOWS = sys.platform == "win32"
# Segundos.
ESPERA_API = 8
ESPERA_RELE = 5
ESPERA_ESCANEO = 20
ENTRE_INTENTOS = 3
ENTRE_PREGUNTAS = 1
SALUDO = 6
# El QR se cambia antes de que venza: a quien ya lo estaba escaneando le da tiempo de entrar.
MARGEN = 15
FALLOS = (OSError, HTTPException, ValueError, KeyError, TypeError)


class ConfiguracionMala(Exception):
    pass


class SinRedireccion(urllib.request.HTTPRedirectHandler):
    """La clave no se manda a otra dirección aunque el servidor lo pida."""

    def redirect_request(self, *_):
        return None


class Qr(NamedTuple):
    sesion: str
    imagen: str
    dura: float
    cambia: float
    vence: float


class Puerta:
    def __init__(self, api, clave, abrir_url="", abrir_comando="", reloj=time.monotonic, dormir=time.sleep, anotar=print):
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
        try:
            # Windows separa él mismo los argumentos, y shlex se comería las \\ de las rutas.
            self.comando = abrir_comando if WINDOWS else shlex.split(abrir_comando)
        except ValueError:
            raise ConfiguracionMala("Falta cerrar una comilla en abrir_comando.") from None
        self.reloj, self.dormir, self.anotar = reloj, dormir, anotar
        self.red = urllib.request.build_opener(SinRedireccion)
        # El relé está en la red del gimnasio: no pasa por ningún proxy.
        self.red_local = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        self.datos = {}
        # El último es el que está en la pantalla. El anterior se sigue mirando hasta que vence.
        self.qrs = []
        self.saludo = None
        self.saludo_hasta = 0
        self.cortada = False

    def pedir(self, ruta, metodo="GET", espera=0):
        pedido = urllib.request.Request(self.api + ruta, data=b"" if metodo == "POST" else None, method=metodo,
                                        headers={"X-Clave": self.clave, "User-Agent": "SaasGym-Puerta"})
        with self.red.open(pedido, timeout=espera + ESPERA_API) as respuesta:
            return json.load(respuesta)

    def conectar(self):
        self.datos = self.pedir("/puerta/estado")
        return self.datos

    def vuelta(self):
        """Cambia el QR si toca y espera a que alguien lo escanee."""
        inicio = self.reloj()
        try:
            if not self.datos:
                self.conectar()
            if not self.qrs or inicio >= self.qrs[-1].cambia:
                nuevo = self.pedir("/puerta/qr", "POST")
                dura = nuevo["segundos"] - MARGEN
                self.qrs = [*self.qrs, Qr(nuevo["sesion"], nuevo["imagen"], dura, inicio + dura, inicio + nuevo["segundos"])]
            self.qrs = [qr for qr in self.qrs if qr.vence > inicio]
            if self.cortada:
                self.cortada = False
                self.anotar("Volvió la conexión.")
            espera = max(1, min(ESPERA_ESCANEO, int(self.qrs[-1].cambia - inicio)))
            consulta = urlencode([("qr", qr.sesion) for qr in self.qrs] + [("espera", espera)])
            entrada = self.pedir("/puerta/entrada?" + consulta, espera=espera)
            estado = entrada["estado"]
        except FALLOS as fallo:
            # Los QR de antes ya no se miran: si alguien los escaneó, la puerta no se abre sola más tarde.
            self.qrs = []
            if not self.cortada:
                self.cortada = True
                self.anotar(explicar(fallo))
            self.dormir(ENTRE_INTENTOS)
            return
        if estado == "USADO":
            self.qrs = [qr for qr in self.qrs if qr.sesion != entrada.get("qr")]
            self.recibir(entrada.get("socio") or "", entrada.get("abrir") is True)
            return
        if estado != "ESPERANDO":
            self.qrs = []
        self.dormir(max(0, ENTRE_PREGUNTAS - (self.reloj() - inicio)))

    def recibir(self, nombre, puede_pasar):
        hola = f"¡Hola, {nombre}!" if nombre else "¡Hola!"
        if not puede_pasar:
            self.saludar(f"{nombre}, pasa por recepción" if nombre else "Pasa por recepción", "Ahí te ayudan con tu entrada.", False)
            self.anotar("No abre: tiene que pasar por recepción.")
            return
        try:
            self.abrir()
        except (OSError, HTTPException, subprocess.SubprocessError) as fallo:
            self.saludar(hola, "Tu entrada quedó registrada. La puerta no respondió: avisa en recepción.", False)
            self.anotar(f"La puerta no respondió ({type(fallo).__name__}). Ábrela a mano.")
        else:
            self.saludar(hola, "Pasa. Buen entrenamiento.", True)
            self.anotar("Abre.")

    def saludar(self, titulo, texto, bien):
        self.saludo_hasta = self.reloj() + SALUDO
        self.saludo = {"titulo": titulo, "texto": texto, "bien": bien}

    def abrir(self):
        if self.abrir_url:
            with self.red_local.open(self.abrir_url, timeout=ESPERA_RELE):
                pass
        else:
            subprocess.run(self.comando, timeout=ESPERA_RELE, check=True)

    def a_la_vista(self):
        """Lo que enseña la pantalla. La ve cualquiera: ni la clave ni por qué alguien no puede pasar."""
        ahora = self.reloj()
        qr = next(iter(self.qrs[-1:]), None)
        return {
            "gimnasio": self.datos.get("gimnasio"),
            "color": self.datos.get("color"),
            "imagen": qr and qr.imagen,
            "dura": qr and qr.dura,
            "queda": qr and max(0, round(qr.cambia - ahora, 1)),
            "saludo": self.saludo if ahora < self.saludo_hasta else None,
            "aviso": "Esta puerta no está funcionando." if self.cortada else None,
        }


class Pantalla(BaseHTTPRequestHandler):
    timeout = 10

    def do_GET(self):
        if self.path == "/":
            self.responder("text/html; charset=utf-8", self.server.pagina)
        elif self.path == "/estado":
            self.responder("application/json", json.dumps(self.server.puerta.a_la_vista()).encode())
        else:
            self.send_error(404)

    def responder(self, tipo, cuerpo):
        self.send_response(200)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(cuerpo)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Security-Policy", "default-src 'none'; connect-src 'self'; img-src data:; "
                                                    "script-src 'unsafe-inline'; style-src 'unsafe-inline'; frame-ancestors 'none'")
        self.end_headers()
        self.wfile.write(cuerpo)

    def log_message(self, *_):
        pass


class ServidorPantalla(ThreadingHTTPServer):
    # En Windows, reutilizar la dirección deja abrir el programa dos veces y la pantalla alterna entre dos QR.
    allow_reuse_address = not WINDOWS


def servir(puerta, donde):
    pagina = (AQUI / "pantalla.html").read_bytes()
    servidor = ServidorPantalla(donde, Pantalla)
    servidor.puerta, servidor.pagina = puerta, pagina
    threading.Thread(target=servidor.serve_forever, daemon=True).start()
    return servidor


def explicar(fallo):
    if isinstance(fallo, urllib.error.HTTPError):
        if fallo.code == 401:
            return "La clave de esta puerta no vale. Crea otra en el panel."
        if fallo.code == 403:
            return "El gimnasio no tiene servicio. Avisa a administración."
        return f"SaasGym respondió con un error ({fallo.code}). No se abre."
    return "Sin conexión con SaasGym. No se abre."


def cargar(ruta):
    ini = configparser.ConfigParser(interpolation=None)
    try:
        ini.read(ruta, encoding="utf-8-sig")
        datos = ini["puerta"]
        equipo, puerto = datos.get("pantalla", "127.0.0.1:8123").split(":")
        donde = equipo, int(puerto)
        if not 0 < donde[1] < 65536:
            raise ValueError(puerto)
    except KeyError:
        raise ConfiguracionMala(f"Falta {ruta}. Copia puerta.ejemplo.ini y complétalo.") from None
    except (configparser.Error, UnicodeError) as fallo:
        raise ConfiguracionMala(f"No se entiende {ruta}: {fallo}") from None
    except ValueError:
        raise ConfiguracionMala("«pantalla» tiene que ser como 127.0.0.1:8123") from None
    return Puerta(datos.get("api", ""), datos.get("clave", ""), datos.get("abrir_url", ""), datos.get("abrir_comando", ""), anotar=anotar), donde


def anotar(texto):
    print(time.strftime("%Y-%m-%d %H:%M:%S"), texto, flush=True)


def principal(argumentos, ruta=AQUI / "puerta.ini"):
    try:
        puerta, donde = cargar(ruta)
        if "--abrir" in argumentos:
            puerta.abrir()
            anotar("Se mandó abrir.")
            return 0
        datos = puerta.conectar()
        anotar(f"Conectada: «{datos['puerta']}», de {datos['gimnasio']}.")
    except ConfiguracionMala as fallo:
        anotar(str(fallo))
        return 2
    except (*FALLOS, subprocess.SubprocessError) as fallo:
        anotar(f"No se pudo mandar abrir ({type(fallo).__name__})." if "--abrir" in argumentos else explicar(fallo))
        if argumentos:
            return 1
    if "--probar" in argumentos:
        return 0
    try:
        servir(puerta, donde)
    except FileNotFoundError:
        anotar("Falta pantalla.html. Va en la misma carpeta que puerta.py.")
        return 2
    except OSError as fallo:
        anotar(f"No se pudo usar {donde[0]}:{donde[1]} ({fallo.strerror}). ¿Ya está abierto este programa?")
        return 2
    anotar(f"Abre http://localhost:{donde[1]} en el navegador de la pantalla.")
    while True:
        puerta.vuelta()


if __name__ == "__main__":
    try:
        sys.exit(principal(sys.argv[1:]))
    except KeyboardInterrupt:
        sys.exit(0)
