package ir.postyar.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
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
    val status: String = "در انتظار تحویل"
)

@Dao
interface ParcelDao {
    @Query("SELECT * FROM parcels ORDER BY id DESC")
    fun observeAll(): Flow<List<Delivery>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(delivery: Delivery): Long

    @Update
    suspend fun update(delivery: Delivery)

    @Query("DELETE FROM parcels WHERE id = :parcelId")
    suspend fun deleteById(parcelId: Int)

    suspend fun delete(delivery: Delivery) = deleteById(delivery.id)

    @Query("SELECT COUNT(*) FROM parcels")
    suspend fun count(): Int
}

@Database(entities = [Delivery::class], version = 1, exportSchema = false)
abstract class ParcelDatabase : RoomDatabase() {
    abstract fun parcelDao(): ParcelDao

    companion object {
        @Volatile private var INSTANCE: ParcelDatabase? = null

        fun get(context: Context): ParcelDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ParcelDatabase::class.java,
                    "postyar.db"
                ).build().also { INSTANCE = it }
            }
    }
}
