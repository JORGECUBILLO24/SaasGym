package com.saasgym.app.datos
import androidx.room.*
@Entity data class Nota(@PrimaryKey val id: String, val texto: String)
@Dao interface NotaDao { @Upsert suspend fun guardar(n: Nota); @Query("SELECT * FROM Nota WHERE id = :id") suspend fun leer(id: String): Nota? }
@Database(entities = [Nota::class], version = 1, exportSchema = false) abstract class PruebaDb : RoomDatabase() { abstract fun notas(): NotaDao }
