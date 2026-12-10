package za.co.hbit.scandeck.library

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.LocalDate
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
    /** The pages are sections of one long slip, shown and exported joined into one page. */
    @ColumnInfo(defaultValue = "0") val joined: Boolean = false,
    /** Kept in the slips archive, where its text is read and searchable. */
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    /** The text read from the pages; null until it has been read. Empty when there was none. */
    val ocrText: String? = null,
) {
    /** Pages as shown and exported: one when the sections are joined. */
    fun shownPageCount(): Int = if (joined) 1 else pageCount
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

/**
 * Something bought with a warranty. [slipId] is the scan of its slip, if one was kept; deleting
 * that scan clears it and leaves the warranty.
 */
@Entity(tableName = "warranties")
data class Warranty(
    @PrimaryKey val id: String,
    val item: String,
    val store: String,
    /** Days since 1970-01-01 (LocalDate.toEpochDay). */
    val purchasedOn: Long,
    val months: Int,
    val notes: String,
    val slipId: String?,
    val createdAt: Long,
) {
    fun purchased(): LocalDate = LocalDate.ofEpochDay(purchasedOn)
    fun expires(): LocalDate = WarrantyRules.expires(purchased(), months)
}

@Dao
interface WarrantyDao {
    @Query("SELECT * FROM warranties")
    fun all(): Flow<List<Warranty>>

    @Query("SELECT * FROM warranties WHERE id = :id")
    suspend fun get(id: String): Warranty?

    @Insert
    suspend fun insert(warranty: Warranty)

    @Update
    suspend fun update(warranty: Warranty)

    @Query("DELETE FROM warranties WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE warranties SET slipId = NULL WHERE slipId = :scanId")
    suspend fun unlinkSlip(scanId: String)
}

@Database(entities = [Scan::class, Warranty::class], version = 2)
abstract class ScanDatabase : RoomDatabase() {
    abstract fun scans(): ScanDao
    abstract fun warranties(): WarrantyDao

    /** Removes a scan and clears it from any warranty, together. */
    @Transaction
    open suspend fun deleteScan(id: String) {
        warranties().unlinkSlip(id)
        scans().delete(id)
    }

    companion object {
        /** Joined slips, the slips archive and warranties. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scans ADD COLUMN joined INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scans ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scans ADD COLUMN ocrText TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS warranties (id TEXT NOT NULL, item TEXT NOT NULL, store TEXT NOT NULL, " +
                        "purchasedOn INTEGER NOT NULL, months INTEGER NOT NULL, notes TEXT NOT NULL, slipId TEXT, " +
                        "createdAt INTEGER NOT NULL, PRIMARY KEY(id))",
                )
            }
        }

        fun open(context: Context): ScanDatabase =
            Room.databaseBuilder(context, ScanDatabase::class.java, "scandeck.db").addMigrations(MIGRATION_1_2).build()
    }
}
