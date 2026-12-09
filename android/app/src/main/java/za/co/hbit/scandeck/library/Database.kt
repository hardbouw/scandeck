package za.co.hbit.scandeck.library

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scans")
data class Scan(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val style: ScanStyle,
    val pageCount: Int,
    val status: ScanStatus,
    /** Shared from another app, so its edges were never detected or straightened. */
    val imported: Boolean,
) {
    fun createdLocal(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(createdAt), ZoneId.systemDefault())
    fun defaultName(): String = ScanNames.default(createdLocal(), style)
    /** What files are called: the stored name, or the default if it was left empty. */
    fun fileName(): String = ScanNames.final(name, defaultName())
}

@Dao
interface ScanDao {
    @Query("SELECT * FROM scans ORDER BY createdAt DESC")
    fun all(): Flow<List<Scan>>

    @Query("SELECT * FROM scans WHERE id = :id")
    suspend fun get(id: String): Scan?

    @Query("SELECT id FROM scans")
    suspend fun ids(): List<String>

    @Insert
    suspend fun insert(scan: Scan)

    @Update
    suspend fun update(scan: Scan)

    @Query("DELETE FROM scans WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [Scan::class], version = 1)
abstract class ScanDatabase : RoomDatabase() {
    abstract fun scans(): ScanDao

    companion object {
        fun open(context: Context): ScanDatabase =
            Room.databaseBuilder(context, ScanDatabase::class.java, "scandeck.db").build()
    }
}
