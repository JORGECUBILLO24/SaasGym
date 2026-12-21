package com.saasgym.app.datos
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
@RunWith(RobolectricTestRunner::class)
class PruebaTest {
    @Test fun guardaYLee() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PruebaDb::class.java).build()
        db.notas().guardar(Nota("a", "hola")); assertEquals("hola", db.notas().leer("a")!!.texto); db.close()
    }
}
