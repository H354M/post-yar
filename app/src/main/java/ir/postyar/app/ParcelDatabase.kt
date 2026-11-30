package ir.postyar.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "parcels",
    indices = [Index(value = ["trackingCode"], unique = true)]
)
data class Delivery(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val recipient: String,
    val address: String,
    val trackingCode: String,
    val phone: String,
    val status: String = "در انتظار تحویل",
    val failureReason: String? = null,
    val shiftId: String? = null,
    val deliveredAt: Long? = null,
    val note: String = "",
    val photoUri: String? = null,
    val photoCapturedAt: Long? = null,
    val deliveredTo: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Entity(tableName = "parcel_status_history", indices = [Index(value = ["parcelId"])])
data class ParcelStatusEvent(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val parcelId: Int,
    val status: String,
    val reason: String? = null,
    val deliveredTo: String? = null,
    val changedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "shifts")
data class ShiftRecord(
    @PrimaryKey val id: String,
    val employeeCode: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val totalCount: Int = 0,
    val deliveredCount: Int = 0,
    val failedCount: Int = 0,
    val pendingCount: Int = 0
)

@Dao
interface ParcelDao {
    @Query("SELECT * FROM parcels ORDER BY id DESC")
    fun observeAll(): Flow<List<Delivery>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(delivery: Delivery): Long

    @Update
    suspend fun update(delivery: Delivery)

    @Delete
    suspend fun delete(delivery: Delivery)

    @Query("SELECT COUNT(*) FROM parcels")
    suspend fun count(): Int

    @Query("SELECT * FROM parcels ORDER BY id ASC")
    suspend fun getAllParcels(): List<Delivery>

    @Query("SELECT * FROM shifts ORDER BY startedAt ASC")
    suspend fun getAllShifts(): List<ShiftRecord>

    @Query("SELECT * FROM parcel_status_history ORDER BY changedAt ASC")
    suspend fun getAllStatusEvents(): List<ParcelStatusEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShift(shift: ShiftRecord)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveShift(shift: ShiftRecord)

    @Query("SELECT * FROM shifts WHERE endedAt IS NOT NULL ORDER BY endedAt DESC")
    fun observeShiftHistory(): Flow<List<ShiftRecord>>

    @Insert
    suspend fun insertStatusEvent(event: ParcelStatusEvent)

    @Query("SELECT * FROM parcel_status_history ORDER BY changedAt DESC")
    fun observeStatusHistory(): Flow<List<ParcelStatusEvent>>

    @Query("SELECT * FROM parcel_status_history WHERE parcelId = :parcelId ORDER BY changedAt DESC, id DESC")
    suspend fun getStatusEventsForParcel(parcelId: Int): List<ParcelStatusEvent>

    @Delete
    suspend fun deleteStatusEvent(event: ParcelStatusEvent)

    @Query("DELETE FROM parcel_status_history")
    suspend fun clearStatusHistory()

    @Query("DELETE FROM parcels")
    suspend fun clearParcels()

    @Query("DELETE FROM shifts")
    suspend fun clearShifts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParcels(items: List<Delivery>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShifts(items: List<ShiftRecord>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStatusEvents(items: List<ParcelStatusEvent>)

    @Transaction
    suspend fun replaceAllData(
        parcels: List<Delivery>,
        shifts: List<ShiftRecord>,
        events: List<ParcelStatusEvent>
    ) {
        clearStatusHistory()
        clearParcels()
        clearShifts()
        if (parcels.isNotEmpty()) insertParcels(parcels)
        if (shifts.isNotEmpty()) insertShifts(shifts)
        if (events.isNotEmpty()) insertStatusEvents(events)
    }
}

@Database(entities = [Delivery::class, ShiftRecord::class, ParcelStatusEvent::class], version = 10, exportSchema = false)
abstract class ParcelDatabase : RoomDatabase() {
    abstract fun parcelDao(): ParcelDao

    companion object {
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN failureReason TEXT")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN shiftId TEXT")
                database.execSQL("ALTER TABLE parcels ADD COLUMN deliveredAt INTEGER")
            }
        }

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("""CREATE TABLE IF NOT EXISTS shifts (
                    id TEXT NOT NULL PRIMARY KEY,
                    employeeCode TEXT NOT NULL,
                    startedAt INTEGER NOT NULL,
                    endedAt INTEGER,
                    totalCount INTEGER NOT NULL,
                    deliveredCount INTEGER NOT NULL,
                    failedCount INTEGER NOT NULL,
                    pendingCount INTEGER NOT NULL
                )""".trimIndent())
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN photoUri TEXT")
            }
        }

        private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN photoCapturedAt INTEGER")
            }
        }

        private val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN deliveredTo TEXT")
            }
        }

        private val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("""CREATE TABLE IF NOT EXISTS parcel_status_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    parcelId INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    reason TEXT,
                    deliveredTo TEXT,
                    changedAt INTEGER NOT NULL
                )""".trimIndent())
                database.execSQL("CREATE INDEX IF NOT EXISTS index_parcel_status_history_parcelId ON parcel_status_history(parcelId)")
            }
        }

        private val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE parcels ADD COLUMN latitude REAL")
                database.execSQL("ALTER TABLE parcels ADD COLUMN longitude REAL")
            }
        }

        @Volatile private var INSTANCE: ParcelDatabase? = null

        fun get(context: Context): ParcelDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ParcelDatabase::class.java,
                    "postyar.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10).build().also { INSTANCE = it }
            }
    }
}
