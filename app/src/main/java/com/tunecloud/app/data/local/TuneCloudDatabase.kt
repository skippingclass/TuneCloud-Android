package com.tunecloud.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Dao
interface SearchHistoryDao {
    @Query("SELECT query FROM search_history ORDER BY timestampMs DESC LIMIT 12")
    fun observeRecent(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Database(
    entities = [SearchHistoryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class TuneCloudDatabase : RoomDatabase() {
    abstract fun searchHistoryDao(): SearchHistoryDao
}
