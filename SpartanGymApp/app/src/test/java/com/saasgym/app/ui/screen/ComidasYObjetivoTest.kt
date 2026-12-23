package com.saasgym.app.ui.screen

import com.saasgym.app.network.IngredientePropuesto
import com.saasgym.app.network.ObjetivoFisicoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Simula en la app lo que el socio escribe al confirmar un guacamole y los pasos del objetivo. */
class ComidasYObjetivoTest {

    private val aguacate = IngredientePropuesto(nombre = "Aguacate", nombreIngles = "avocado raw", unidad = "G",
        cantidadEstimada = 120.0, gramosPorUnidad = 0.0, pregunta = "¿Cuántos gramos de aguacate?", kcal100g = 167.0, fuente = "USDA")
    private val huevo = IngredientePropuesto(nombre = "Huevo", nombreIngles = "egg whole cooked", unidad = "UNIDAD",
        cantidadEstimada = 2.0, gramosPorUnidad = 50.0, pregunta = "¿Cuántos huevos?", kcal100g = 155.0, fuente = "USDA")

    @Test
    fun sinPesarSePreguntanPiezasYSeCalculaConElPesoPorPieza() {
        val e = IngredienteEditable(huevo, textoInicial(huevo, pesada = false))
        assertEquals("2", e.texto)
        assertEquals("¿Cuántos huevos?", preguntaDe(huevo, pesada = false))
        val tres = e.copy(texto = "3")
        assertEquals(150.0, gramosDe(tres, pesada = false)!!, 0.001)
        assertEquals(232.5, kcalDe(tres, pesada = false), 0.001)
        val pedido = aPedido(tres, pesada = false)
        assertEquals("UNIDAD", pedido.unidad)
        assertEquals(50.0, pedido.gramosPorUnidad!!, 0.001)
    }

    @Test
    fun siLaPesoTodoVaEnGramos() {
        val e = IngredienteEditable(huevo, textoInicial(huevo, pesada = true))
        assertEquals("100", e.texto)
        assertEquals("¿Cuántos gramos de huevo?", preguntaDe(huevo, pesada = true))
        val pedido = aPedido(e.copy(texto = "110"), pesada = true)
        assertEquals("G", pedido.unidad)
        assertNull(pedido.gramosPorUnidad)
        assertEquals(250.5, kcalDe(IngredienteEditable(aguacate, "150"), pesada = true), 0.001)
    }

    @Test
    fun cantidadesInvalidasNoCuentan() {
        assertNull(gramosDe(IngredienteEditable(aguacate, ""), pesada = true))
        assertNull(gramosDe(IngredienteEditable(aguacate, "0"), pesada = true))
        assertEquals(0.0, kcalDe(IngredienteEditable(aguacate, "abc"), pesada = true), 0.0)
        assertEquals(37.5, gramosDe(IngredienteEditable(aguacate, "37,5"), pesada = false)!!, 0.001)
    }

    @Test
    fun laBarraVaDeVerdeARojo() {
        val verde = androidx.compose.ui.graphics.Color(0xFF22C55E)
        val ambar = androidx.compose.ui.graphics.Color(0xFFF5A524)
        val rojo = androidx.compose.ui.graphics.Color(0xFFEF4444)
        assertEquals(verde, mezclaProgreso(0f, verde, ambar, rojo))
        assertEquals(ambar, mezclaProgreso(0.5f, verde, ambar, rojo))
        assertEquals(rojo, mezclaProgreso(1f, verde, ambar, rojo))
        assertEquals(rojo, mezclaProgreso(1.4f, verde, ambar, rojo))
        // Un valor inválido (división entre cero) no rompe la barra.
        assertEquals(verde, mezclaProgreso(Float.NaN, verde, ambar, rojo))
    }

    @Test
    fun horaDeLaComida() {
        assertEquals("20:15", horaCorta("2026-12-19T20:15:30.123"))
        assertEquals("", horaCorta(null))
    }

    @Test
    fun datosInicialesConLosRangosDelServidor() {
        assertNull(validarDatosIniciales("175", "80", "30", "MASCULINO", "", ""))
        assertNull(validarDatosIniciales("175", "80,5", "30", "FEMENINO", "32", "78"))
        assertNotNull(validarDatosIniciales("", "80", "30", "MASCULINO", "", ""))
        assertEquals("Elige hombre o mujer: las fórmulas son distintas.", validarDatosIniciales("175", "80", "30", null, "", ""))
        assertEquals("El brazo debe estar entre 15 y 70 cm.", validarDatosIniciales("175", "80", "30", "MASCULINO", "5", ""))
        assertEquals("La cintura debe estar entre 40 y 200 cm.", validarDatosIniciales("175", "80", "30", "MASCULINO", "", "300"))
        assertEquals("Revisa tu peso y tu altura: con esos datos el IMC sería 85.6.", validarDatosIniciales("165", "233", "27", "FEMENINO", "", ""))
    }

    @Test
    fun losTresObjetivosYElTextoParaLaRutina() {
        assertEquals(listOf("BAJAR_PESO", "GANAR_MUSCULO", "CUERPO_ATLETICO"), OBJETIVOS.map { it.valor })
        val o = ObjetivoFisicoResponse(objetivo = "CUERPO_ATLETICO", grasaCorporalPct = 18.4, caloriasObjetivoKcal = 2450)
        assertEquals("Cuerpo atlético · grasa 18.4 % · aprox. 2,450 kcal/día", textoObjetivoRutina(o))
        assertEquals("con tu cintura (fórmula RFM)", textoMetodoGrasa("RFM"))
        assertEquals("Definición", tipoParaObjetivo("Bajar de peso · grasa 24 % · 1812 kcal/día"))
        assertEquals("Hipertrofia", tipoParaObjetivo("Ganar músculo"))
        assertEquals("Resistencia", tipoParaObjetivo("Cuerpo atlético"))
        assertEquals("Hipertrofia", tipoParaObjetivo(null))
    }
}
