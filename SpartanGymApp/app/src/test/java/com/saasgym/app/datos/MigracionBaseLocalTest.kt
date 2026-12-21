package com.saasgym.app.datos

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Actualizar la app no puede perder lo que falta subir. Se arma en disco la base tal como la crea la
 * versión 1 (con su esquema guardado en el repositorio) y se abre con la versión actual: Room
 * compara cada tabla migrada con la que espera, y falla si algo no coincide.
 */
@RunWith(RobolectricTestRunner::class)
class MigracionBaseLocalTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private val archivo = app.getDatabasePath(BaseLocal.NOMBRE)

    @After
    fun borrar() { app.deleteDatabase(BaseLocal.NOMBRE) }

    private fun esquema(version: Int): JsonObject =
        Gson().fromJson(File("schemas/${BaseLocal::class.java.name}/$version.json").readText(), JsonObject::class.java).getAsJsonObject("database")

    private fun crearComoVersion1(llenar: (SQLiteDatabase) -> Unit) {
        archivo.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { db ->
            val esquema = esquema(1)
            esquema.getAsJsonArray("entities").map { it.asJsonObject }.forEach {
                db.execSQL(it.get("createSql").asString.replace("\${TABLE_NAME}", it.get("tableName").asString))
            }
            esquema.getAsJsonArray("setupQueries").forEach { db.execSQL(it.asString) }
            db.version = 1
            llenar(db)
        }
    }

    private fun SQLiteDatabase.check(ejercicio: Int, estado: String, motivo: String?) = execSQL(
        "INSERT INTO checks_locales VALUES ('gym-1','ana','r1',$ejercicio,'2026-12-20',1,3,'$estado',${motivo?.let { "'$it'" }})"
    )

    @Test
    fun actualizarConservaLosChecksYLaRutina() = runBlocking {
        crearComoVersion1 { db ->
            db.execSQL("INSERT INTO rutinas_guardadas VALUES ('gym-1','ana','r1',0,'2026-12-14','{\"id\":\"r1\"}')")
            db.check(1, CheckLocal.PENDIENTE, null)
            db.check(2, CheckLocal.DETENIDO, "No pertenece a la rutina.")
            db.check(3, CheckLocal.SUBIDO, null)
        }
        val base = BaseLocal.abrir(app)
        try {
            assertEquals(
                listOf(
                    CheckLocal("gym-1", "ana", "r1", 1, "2026-12-20", true, 3, CheckLocal.PENDIENTE),
                    CheckLocal("gym-1", "ana", "r1", 2, "2026-12-20", true, 3, CheckLocal.DETENIDO, "No pertenece a la rutina."),
                    CheckLocal("gym-1", "ana", "r1", 3, "2026-12-20", true, 3, CheckLocal.SUBIDO)
                ),
                base.checks().de("gym-1", "ana")
            )
            assertEquals("""{"id":"r1"}""", base.rutinas().de("gym-1", "ana").single().contenido)
            assertTrue(base.series().de("gym-1", "ana").isEmpty())
            assertEquals(2, base.openHelper.readableDatabase.version)
        } finally {
            base.close()
        }
    }

    /** Las mismas tablas e índices, con las mismas columnas, que en una instalación nueva. */
    @Test
    fun laBaseMigradaQuedaIgualQueUnaNueva() {
        fun tablas(base: BaseLocal): Map<String, String> = base.openHelper.readableDatabase
            .query("SELECT name, sql FROM sqlite_master WHERE sql IS NOT NULL ORDER BY name").use { c ->
                buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1).replace(Regex("""\s+|`|IF NOT EXISTS """), "")) }
            }
        crearComoVersion1 {}
        val migrada = BaseLocal.abrir(app)
        val nueva = baseEnMemoria()
        try {
            assertEquals(tablas(nueva), tablas(migrada))
        } finally {
            migrada.close(); nueva.close()
        }
    }

    /** Sin una migración que sirva, la app falla; borrar lo pendiente en silencio sería peor. */
    @Test
    fun unaVersionDesconocidaNuncaSeBorra() {
        crearComoVersion1 { it.check(1, CheckLocal.PENDIENTE, null); it.version = 99 }
        val base = BaseLocal.abrir(app)
        try {
            base.openHelper.readableDatabase
            fail("Debía negarse a abrir una versión que no conoce")
        } catch (_: IllegalStateException) {
        } finally {
            base.close()
        }
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM checks_locales", null).use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        }
    }
}
