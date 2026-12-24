package com.saasgym.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** El respaldo de Android no puede llevarse a otro teléfono la sesión ni los datos del socio. */
class RespaldoTest {
    private fun secciones(archivo: String, vararg etiquetas: String): List<Element> {
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$archivo"))
        return etiquetas.map { xml.getElementsByTagName(it).item(0) as Element }
    }

    @Test
    fun soloSeRespaldanLasPreferenciasSinLaSesionNiLaHuella() {
        val todas = secciones("backup_rules.xml", "full-backup-content") +
            secciones("data_extraction_rules.xml", "cloud-backup", "device-transfer")
        for (seccion in todas) {
            val incluye = seccion.getElementsByTagName("include")
            // Con un include, Android deja fuera todo lo demás: también las bases de datos.
            assertEquals(1, incluye.length)
            assertEquals("sharedpref", (incluye.item(0) as Element).getAttribute("domain"))
            val fuera = seccion.getElementsByTagName("exclude").let { l -> (0 until l.length).map { (l.item(it) as Element).getAttribute("path") } }
            assertTrue(fuera.containsAll(listOf("gym_session.xml", "acceso_biometrico.xml", "gym_branding.xml")))
        }
    }
}
