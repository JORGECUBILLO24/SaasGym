package com.saasgym.app

import com.saasgym.app.util.formatoMoneda
import org.junit.Assert.assertEquals
import org.junit.Test

class MonedaTest {
    @Test
    fun `los positivos llevan el simbolo delante`() {
        assertEquals("US$ 1,234.50", formatoMoneda(1234.5, "USD"))
        assertEquals("C$ 0.00", formatoMoneda(null, "NIO"))
    }

    @Test
    fun `en los negativos el signo va delante del simbolo`() {
        assertEquals("- US$ 165.00", formatoMoneda(-165.0, "USD"))
        assertEquals("- C$ 1,234.50", formatoMoneda(-1234.5, "NIO"))
    }

    @Test
    fun `lo que redondea a cero no lleva signo`() {
        assertEquals("US$ 0.00", formatoMoneda(-0.001, "USD"))
    }
}
