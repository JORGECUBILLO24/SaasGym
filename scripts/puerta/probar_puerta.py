"""python3 -m unittest probar_puerta: una API y un relé de mentira, sin tocar una puerta de verdad."""
import json
import threading
import unittest
from http.server import BaseHTTPRequestHandler, HTTPServer

from puerta import ConfiguracionMala, Puerta


class Simulador(BaseHTTPRequestHandler):
    def responder(self, codigo, cuerpo=None, **cabeceras):
        self.send_response(codigo)
        for nombre, valor in cabeceras.items():
            self.send_header(nombre, valor)
        self.end_headers()
        self.wfile.write(json.dumps(cuerpo or {}).encode())

    def do_GET(self):
        self.server.abiertas += 1
        self.responder(self.server.rele)

    def do_POST(self):
        token = json.loads(self.rfile.read(int(self.headers["Content-Length"])))["token"]
        self.server.pedidos.append((self.headers["X-Clave"], token))
        if self.headers["X-Clave"] != "buena":
            self.responder(401)
        elif token == "otro-sitio":
            self.responder(302, Location=f"http://localhost:{self.server.server_port}/abrir")
        elif token == "raro":
            self.responder(200, {"abrir": "false"})
        else:
            self.responder(200, {"abrir": token == "vale", "mensaje": "Bienvenido, Ana." if token == "vale" else "Ese código ya se usó."})

    def log_message(self, *_):
        pass


class PruebaPuerta(unittest.TestCase):
    def setUp(self):
        self.servidor = HTTPServer(("127.0.0.1", 0), Simulador)
        self.servidor.abiertas, self.servidor.pedidos, self.servidor.rele = 0, [], 200
        threading.Thread(target=self.servidor.serve_forever, daemon=True).start()
        self.base = f"http://127.0.0.1:{self.servidor.server_port}"
        self.hora = 0

    def tearDown(self):
        self.servidor.shutdown()
        self.servidor.server_close()

    def puerta(self, clave="buena", api=None):
        return Puerta(api or self.base, clave, abrir_url=self.base + "/abrir", reloj=lambda: self.hora)

    def test_abre_solo_si_la_api_dice_que_si(self):
        puerta = self.puerta()
        self.assertEqual((True, "Bienvenido, Ana."), puerta.leer("vale\r\n"))
        self.assertEqual((False, "Ese código ya se usó."), puerta.leer("usado"))
        self.assertFalse(puerta.leer("raro")[0])
        self.assertEqual(1, self.servidor.abiertas)

    def test_el_mismo_codigo_seguido_se_manda_una_vez(self):
        puerta = self.puerta()
        puerta.leer("vale")
        self.assertIsNone(puerta.leer("vale"))
        self.hora = 10
        self.assertIsNotNone(puerta.leer("vale"))
        self.assertEqual(2, len(self.servidor.pedidos))

    def test_sin_conexion_o_con_clave_mala_no_abre(self):
        self.assertIn("Sin conexión", self.puerta(api="http://127.0.0.1:9").leer("vale")[1])
        self.assertIn("clave", self.puerta(clave="mala").leer("vale")[1])
        self.assertEqual(0, self.servidor.abiertas)

    def test_no_sigue_a_otra_direccion(self):
        self.assertFalse(self.puerta().leer("otro-sitio")[0])
        self.assertEqual(0, self.servidor.abiertas)

    def test_si_el_rele_falla_lo_dice(self):
        self.servidor.rele = 500
        abrio, mensaje = self.puerta().leer("vale")
        self.assertFalse(abrio)
        self.assertIn("Ábrela a mano", mensaje)

    def test_no_manda_la_clave_sin_cifrar(self):
        with self.assertRaises(ConfiguracionMala):
            Puerta("http://ejemplo.test/api", "buena", abrir_url="http://rele")
        with self.assertRaises(ConfiguracionMala):
            Puerta("https://ejemplo.test/api", "buena")


if __name__ == "__main__":
    unittest.main()
