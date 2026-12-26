"""python3 -m unittest probar_puerta: una API y un relé de mentira, sin tocar una puerta de verdad."""
import json
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from unittest import mock
from urllib.parse import parse_qs, urlsplit

from puerta import ConfiguracionMala, Puerta, cargar, principal, servir


class Simulador(BaseHTTPRequestHandler):
    """La API y el relé. La respuesta a «¿alguien lo escaneó?» sale de servidor.escaneos."""

    def responder(self, codigo, cuerpo=None, **cabeceras):
        self.send_response(codigo)
        for nombre, valor in cabeceras.items():
            self.send_header(nombre, valor)
        self.end_headers()
        self.wfile.write(json.dumps(cuerpo or {}).encode())

    def clave_mala(self):
        if self.headers["X-Clave"] == "buena":
            return False
        self.responder(401)
        return True

    def do_GET(self):
        ruta = urlsplit(self.path)
        if ruta.path == "/abrir":
            self.server.abiertas += 1
            self.responder(self.server.rele)
        elif self.server.desvio:
            self.responder(302, Location=self.server.base + "/abrir")
        elif self.clave_mala():
            pass
        elif ruta.path == "/puerta/estado":
            self.responder(200, {"puerta": "Torniquete", "gimnasio": "Gimnasio Demo", "color": "#1f5cb8"})
        elif self.server.cortada:
            self.send_response(200)
            self.send_header("Content-Length", "500")
            self.end_headers()
            self.wfile.write(b'{"estado":')
        else:
            datos = parse_qs(ruta.query)
            self.server.preguntas.append(datos["qr"])
            self.server.esperas.append(int(datos["espera"][0]))
            self.responder(200, self.server.escaneos.pop(0) if self.server.escaneos else {"estado": "ESPERANDO", "qr": None, "abrir": False, "socio": None})

    def do_POST(self):
        self.rfile.read(int(self.headers["Content-Length"]))
        if not self.clave_mala():
            self.server.dados += 1
            self.responder(200, {"sesion": f"qr-{self.server.dados}", "imagen": f"data:image/png;base64,{self.server.dados}", "segundos": 60})

    def log_message(self, *_):
        pass


def usado(qr, abrir=True):
    return {"estado": "USADO", "qr": qr, "abrir": abrir, "socio": "Ana"}


class PruebaPuerta(unittest.TestCase):
    def setUp(self):
        self.api = HTTPServer(("127.0.0.1", 0), Simulador)
        self.api.base = f"http://127.0.0.1:{self.api.server_port}"
        self.api.abiertas = self.api.dados = 0
        self.api.escaneos, self.api.preguntas, self.api.esperas = [], [], []
        self.api.rele, self.api.desvio, self.api.cortada = 200, False, False
        threading.Thread(target=self.api.serve_forever, daemon=True).start()
        self.hora = 0
        self.notas = []

    def tearDown(self):
        self.api.shutdown()
        self.api.server_close()

    def puerta(self, clave="buena", api=None):
        return Puerta(api or self.api.base, clave, abrir_url=self.api.base + "/abrir",
                      reloj=lambda: self.hora, dormir=self.pasar, anotar=self.notas.append)

    def pasar(self, segundos):
        self.hora += segundos

    def test_ensena_el_qr_y_abre_cuando_lo_escanean(self):
        puerta = self.puerta()
        puerta.vuelta()
        vista = puerta.a_la_vista()
        self.assertEqual("data:image/png;base64,1", vista["imagen"])
        self.assertEqual("Gimnasio Demo", vista["gimnasio"])
        self.assertIsNone(vista["saludo"])
        self.assertEqual(0, self.api.abiertas)

        self.api.escaneos = [usado("qr-1")]
        puerta.vuelta()
        self.assertEqual(1, self.api.abiertas)
        self.assertEqual({"titulo": "¡Hola, Ana!", "texto": "Pasa. Buen entrenamiento.", "bien": True}, puerta.a_la_vista()["saludo"])

        puerta.vuelta()
        self.assertEqual("data:image/png;base64,2", puerta.a_la_vista()["imagen"])
        self.assertEqual(["qr-2"], self.api.preguntas[-1])
        self.assertEqual(1, self.api.abiertas)
        self.pasar(30)
        self.assertIsNone(puerta.a_la_vista()["saludo"])

    def test_no_abre_a_quien_no_puede_pasar(self):
        for abrir in (False, "true", None):
            self.api.escaneos = [usado("qr-1", abrir)]
            puerta = self.puerta()
            puerta.vuelta()
            self.assertFalse(puerta.a_la_vista()["saludo"]["bien"])
            self.assertEqual("Ana, pasa por recepción", puerta.a_la_vista()["saludo"]["titulo"])
        self.assertEqual(0, self.api.abiertas)

    def test_cambia_el_qr_antes_de_que_venza_y_sigue_atenta_al_anterior(self):
        puerta = self.puerta()
        puerta.vuelta()
        self.assertEqual(45, puerta.a_la_vista()["dura"])
        self.assertLessEqual(self.api.esperas[-1], 20)
        self.hora = 44
        puerta.vuelta()
        self.assertEqual(1, self.api.dados)
        self.assertEqual(1, self.api.esperas[-1])

        self.hora = 45
        puerta.vuelta()
        self.assertEqual("data:image/png;base64,2", puerta.a_la_vista()["imagen"])
        self.assertEqual(["qr-1", "qr-2"], self.api.preguntas[-1])

        # Lo escaneó justo cuando cambiaba: abre, y el nuevo sigue en la pantalla.
        self.api.escaneos = [usado("qr-1")]
        puerta.vuelta()
        self.assertEqual(1, self.api.abiertas)
        puerta.vuelta()
        self.assertEqual(["qr-2"], self.api.preguntas[-1])
        self.assertEqual(2, self.api.dados)

    def test_deja_de_mirar_los_vencidos(self):
        puerta = self.puerta()
        puerta.vuelta()
        self.hora = 45
        puerta.vuelta()
        self.hora = 61
        puerta.vuelta()
        self.assertEqual(["qr-2"], self.api.preguntas[-1])

    def test_sin_conexion_quita_el_qr_y_despues_no_abre_tarde(self):
        puerta = self.puerta()
        puerta.vuelta()
        buena, puerta.api = puerta.api, "http://127.0.0.1:9"
        puerta.vuelta()
        puerta.vuelta()
        self.assertIsNone(puerta.a_la_vista()["imagen"])
        self.assertEqual("Esta puerta no está funcionando.", puerta.a_la_vista()["aviso"])
        self.assertEqual(1, sum("Sin conexión" in nota for nota in self.notas))

        # Alguien lo escaneó mientras tanto. Ese QR ya no se mira.
        puerta.api = buena
        puerta.vuelta()
        self.assertEqual(["qr-2"], self.api.preguntas[-1])
        self.assertIsNone(puerta.a_la_vista()["aviso"])
        self.assertEqual("Volvió la conexión.", self.notas[-1])
        self.assertEqual(0, self.api.abiertas)

    def test_una_respuesta_cortada_no_la_detiene(self):
        self.api.cortada = True
        puerta = self.puerta()
        puerta.vuelta()
        self.assertIsNone(puerta.a_la_vista()["imagen"])
        self.api.cortada = False
        puerta.vuelta()
        self.assertEqual("data:image/png;base64,2", puerta.a_la_vista()["imagen"])

    def test_si_la_api_olvido_el_qr_pone_otro(self):
        puerta = self.puerta()
        self.api.escaneos = [{"estado": "VENCIDO", "qr": None, "abrir": False, "socio": None}]
        puerta.vuelta()
        puerta.vuelta()
        self.assertEqual(["qr-2"], self.api.preguntas[-1])

    def test_si_la_api_responde_enseguida_no_la_llena_de_preguntas(self):
        puerta = self.puerta()
        puerta.vuelta()
        self.assertEqual(1, self.hora)

    def test_con_la_clave_mala_lo_dice(self):
        puerta = self.puerta(clave="mala")
        puerta.vuelta()
        self.assertIn("La clave de esta puerta no vale", self.notas[0])
        self.assertIsNone(puerta.a_la_vista()["imagen"])
        self.assertNotIn("clave", puerta.a_la_vista()["aviso"])

    def test_no_sigue_a_otra_direccion(self):
        self.api.desvio = True
        self.puerta().vuelta()
        self.assertEqual(0, self.api.abiertas)

    def test_si_el_rele_falla_lo_dice(self):
        self.api.rele = 500
        self.api.escaneos = [usado("qr-1")]
        puerta = self.puerta()
        puerta.vuelta()
        self.assertFalse(puerta.a_la_vista()["saludo"]["bien"])
        self.assertIn("La puerta no respondió", puerta.a_la_vista()["saludo"]["texto"])
        self.assertIn("Ábrela a mano", self.notas[-1])

    def test_manda_abrir_con_un_programa(self):
        # En Windows las rutas llevan \\ y el sistema separa los argumentos.
        for windows, comando, esperado in ((False, "/usr/local/bin/abrir --segundos 3", ["/usr/local/bin/abrir", "--segundos", "3"]),
                                           (True, r"C:\rele\abrir.exe /s 3", r"C:\rele\abrir.exe /s 3")):
            with mock.patch("puerta.WINDOWS", windows), mock.patch("puerta.subprocess.run") as correr:
                Puerta(self.api.base, "buena", abrir_comando=comando).abrir()
            self.assertEqual(esperado, correr.call_args.args[0])
        with self.assertRaises(ConfiguracionMala):
            Puerta(self.api.base, "buena", abrir_comando="abrir 'sin cerrar")

    def test_no_manda_la_clave_sin_cifrar(self):
        with self.assertRaises(ConfiguracionMala):
            Puerta("http://ejemplo.test/api", "buena", abrir_url="http://rele")
        with self.assertRaises(ConfiguracionMala):
            Puerta("https://ejemplo.test/api", "buena")

    def test_la_pantalla_se_abre_en_el_navegador(self):
        puerta = self.puerta()
        puerta.vuelta()
        servidor = servir(puerta, ("127.0.0.1", 0))
        self.addCleanup(servidor.server_close)
        self.addCleanup(servidor.shutdown)
        base = f"http://127.0.0.1:{servidor.server_port}"
        with urllib.request.urlopen(base + "/") as pagina:
            self.assertIn("Escanea y entra", pagina.read().decode())
        with urllib.request.urlopen(base + "/estado") as respuesta:
            texto = respuesta.read().decode()
        self.assertEqual("data:image/png;base64,1", json.loads(texto)["imagen"])
        self.assertNotIn("buena", texto)
        with self.assertRaises(urllib.error.HTTPError):
            urllib.request.urlopen(base + "/puerta.ini")

    def escribir(self, codificacion="utf-8", pantalla="127.0.0.1:8123", clave="buena"):
        carpeta = tempfile.TemporaryDirectory()
        self.addCleanup(carpeta.cleanup)
        ruta = Path(carpeta.name, "puerta.ini")
        ruta.write_text(f"# Cópialo\n[puerta]\napi = {self.api.base}\nclave = {clave}\nabrir_url = {self.api.base}/abrir\npantalla = {pantalla}\n", codificacion)
        return ruta

    def test_lee_puerta_ini(self):
        # El Bloc de notas de Windows puede guardarlo con una marca al principio.
        for codificacion in ("utf-8", "utf-8-sig"):
            puerta, donde = cargar(self.escribir(codificacion))
            self.assertEqual("buena", puerta.clave)
            self.assertEqual(("127.0.0.1", 8123), donde)
        for mala in ("8123", "127.0.0.1:", "127.0.0.1:abc", "127.0.0.1:99999"):
            with self.assertRaises(ConfiguracionMala):
                cargar(self.escribir(pantalla=mala))
        for ruta in (self.escribir("latin-1"), Path("no-existe.ini")):
            with self.assertRaises(ConfiguracionMala):
                cargar(ruta)

    def test_probar_no_abre_nada(self):
        self.assertEqual(0, principal(["--probar"], self.escribir()))
        self.assertEqual(1, principal(["--probar"], self.escribir(clave="mala")))
        self.assertEqual(0, self.api.abiertas)
        self.assertEqual(0, principal(["--abrir"], self.escribir()))
        self.assertEqual(1, self.api.abiertas)

    def test_abierto_dos_veces_lo_dice_y_no_sigue(self):
        self.assertEqual(2, principal([], self.escribir(pantalla=f"127.0.0.1:{self.api.server_port}")))


if __name__ == "__main__":
    unittest.main()
